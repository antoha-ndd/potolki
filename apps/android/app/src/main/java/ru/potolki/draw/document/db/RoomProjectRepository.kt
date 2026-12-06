package ru.potolki.draw.document.db

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONArray
import ru.potolki.draw.document.ClientAddress
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientDirectory
import ru.potolki.draw.document.ClientKind
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.document.Order
import ru.potolki.draw.document.OrderNumberFormat
import ru.potolki.draw.document.NumberComponent
import ru.potolki.draw.document.NumberPeriod
import ru.potolki.draw.document.MAX_ORDER_NUMBER
import ru.potolki.draw.document.formatOrderNumber
import ru.potolki.draw.document.Project
import ru.potolki.draw.document.ProjectJson
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import java.time.LocalDate

/** What opening the stored project produced. */
internal data class RoomLoad(
    val project: Project,
    /** Old whole-project JSON was imported into SQLite on this run. */
    val migrated: Boolean = false,
    /** Legacy data existed but could not be read; it was set aside, not overwritten. */
    val preservedRejected: Boolean = false,
)

/**
 * SQLite-backed replacement for the old "one big JSON in SharedPreferences" store.
 *
 * The screen layer still works with an immutable [Project] snapshot, and keeps unchanged orders
 * and ceilings by the same reference. That lets [saveProject] compare by identity (`!==`) and
 * write only the entities that actually changed — editing one ceiling touches one row, not the
 * whole 1000-order project.
 */
internal class RoomProjectRepository(context: Context) {
    private val db = AppDatabase.get(context)
    private val preferences = context.getSharedPreferences("drawing_editor", Context.MODE_PRIVATE)
    private val deviceCode by lazy { readDeviceCode(context.applicationContext) }

    fun loadProject(): RoomLoad {
        val existing = runBlocking(Dispatchers.IO) { assembleOrNull() }
        if (existing != null) return RoomLoad(existing)

        // First run on the Room schema: import the legacy SharedPreferences project if present.
        val legacy = preferences.getString(KEY_PROJECT, null)
        if (legacy != null) {
            val decoded = runCatching { ProjectJson.decode(legacy) }.getOrNull()
            return if (decoded != null) {
                writeAll(decoded)
                preferences.edit().remove(KEY_PROJECT).remove(KEY_PROJECT_BACKUP).apply()
                RoomLoad(decoded, migrated = true)
            } else {
                // Corrupt legacy data: keep it aside so nothing is lost, start from a clean project.
                preferences.edit().putString(KEY_PROJECT_REJECTED, legacy).remove(KEY_PROJECT).apply()
                val fresh = freshProject()
                RoomLoad(fresh, preservedRejected = true)
            }
        }

        return RoomLoad(freshProject())
    }

    private fun freshProject(): Project {
        val first = Project(listOf(Order(number = 0)))
        writeAll(first, pendingInitialOrder = true)
        return first
    }

    fun orderNumberFormat(): OrderNumberFormat = numberTransaction { readNumberFormat() }

    fun configureOrderNumberFormat(format: OrderNumberFormat): Boolean = numberTransaction {
        if (!format.isValid()) return@numberTransaction false
        val pendingId = db.metaDao().get(KEY_PENDING_INITIAL_ORDER)
        val pendingOrder = pendingId?.let { db.orderDao().byId(it) }
        if (pendingOrder != null && pendingOrder.number == 0) {
            val allocated = allocateNumber(format, pendingOrder.id) ?: return@numberTransaction false
            db.orderDao().upsert(pendingOrder.copy(
                number = allocated.first,
                numberDeviceCode = deviceCode,
                numberDisplay = allocated.second,
            ))
        }
        if (pendingId != null) db.metaDao().put(MetaEntity(KEY_PENDING_INITIAL_ORDER, ""))
        val json = JSONObject()
            .put("tabletCode", format.tabletCode)
            .put("components", JSONArray(format.components.map { it.name }))
            .put("separators", JSONArray(format.separators))
            .put("period", format.period.name)
            .put("sequenceWidth", format.sequenceWidth)
            .put("yearWidth", format.yearWidth)
            .put("startingNumber", format.startingNumber)
        db.metaDao().put(MetaEntity("numberFormat:$deviceCode", json.toString()))
        true
    }

    fun createOrder(): Order? = numberTransaction {
        val format = readNumberFormat()
        if (!format.isValid()) return@numberTransaction null
        val today = LocalDate.now()
        val id = UUID.randomUUID().toString()
        val allocated = allocateNumber(format, id, today) ?: return@numberTransaction null
        val order = Order(id = id, number = allocated.first, numberDeviceCode = deviceCode, numberDisplay = allocated.second, date = today.toString(), ceilings = emptyList())
        db.orderDao().upsert(order.toEntity())
        order.ceilings.forEachIndexed { index, ceiling ->
            db.ceilingDao().upsert(ceiling.toEntity(order.id, index))
        }
        db.metaDao().put(MetaEntity(KEY_ACTIVE_ORDER, order.id))
        order
    }

    private fun allocateNumber(format: OrderNumberFormat, orderId: String, today: LocalDate = LocalDate.now()): Pair<Int, String>? {
        val counterKey = "orderCounter:${format.tabletCode}:${format.effectivePeriod.name}:${format.effectivePeriodKey(today)}"
        var next = (db.metaDao().get(counterKey)?.toLongOrNull() ?: 0L) + 1
        val oldLabels = db.orderDao().all().mapTo(HashSet()) {
            it.numberDisplay.ifEmpty { formatOrderNumber(it.numberPrefix, it.numberDeviceCode, it.number) }
        }
        var label = ""
        while (next <= MAX_ORDER_NUMBER) {
            label = format.format(today, next.toInt())
            if (label !in oldLabels && db.metaDao().get("issuedOrder:$label") == null) break
            next++
        }
        if (next > MAX_ORDER_NUMBER) return null
        db.metaDao().put(MetaEntity(counterKey, next.toString()))
        db.metaDao().put(MetaEntity("issuedOrder:$label", orderId))
        return next.toInt() to label
    }

    private fun readNumberFormat(): OrderNumberFormat {
        val raw = db.metaDao().get("numberFormat:$deviceCode") ?: return OrderNumberFormat()
        return runCatching {
            val json = JSONObject(raw)
            val components = json.getJSONArray("components")
            val separators = json.getJSONArray("separators")
            OrderNumberFormat(
                tabletCode = json.getString("tabletCode"),
                components = (0 until components.length()).map { NumberComponent.valueOf(components.getString(it)) },
                separators = (0 until separators.length()).map { separators.getString(it) },
                period = NumberPeriod.valueOf(json.getString("period")),
                sequenceWidth = json.getInt("sequenceWidth"),
                yearWidth = json.getInt("yearWidth"),
                startingNumber = json.optInt("startingNumber", 1),
            ).takeIf { it.isValid() } ?: OrderNumberFormat()
        }.getOrDefault(OrderNumberFormat())
    }

    private fun <T> numberTransaction(block: () -> T): T = runBlocking(Dispatchers.IO) {
        db.runInTransaction(Callable { block() })
    }

    /** Writes the changed entities only, comparing against [previous] by reference. */
    fun saveProject(project: Project, previous: Project?) = runBlocking(Dispatchers.IO) {
        db.runInTransaction {
            val prevClients = previous?.clients?.clients?.associateBy { it.id } ?: emptyMap()
            project.clients.clients.forEach { client ->
                val old = prevClients[client.id]
                if (old == null || old !== client) db.clientDao().upsert(client.toEntity())
            }
            val nextClientIds = project.clients.clients.mapTo(HashSet()) { it.id }
            prevClients.keys.filter { it !in nextClientIds }.forEach { db.clientDao().delete(it) }

            val prevOrders = previous?.orders?.associateBy { it.id } ?: emptyMap()
            project.orders.forEach { order ->
                val old = prevOrders[order.id]
                if (old == null || old !== order) {
                    db.orderDao().upsert(order.toEntity())
                    // Re-write this order's ceilings (positions may have shifted); drop removed ones.
                    val prevCeilings = old?.ceilings?.associateBy { it.id } ?: emptyMap()
                    order.ceilings.forEachIndexed { index, ceiling ->
                        db.ceilingDao().upsert(ceiling.toEntity(order.id, index))
                    }
                    val nextCeilingIds = order.ceilings.mapTo(HashSet()) { it.id }
                    prevCeilings.keys.filter { it !in nextCeilingIds }.forEach { db.ceilingDao().delete(it) }
                }
            }
            val nextOrderIds = project.orders.mapTo(HashSet()) { it.id }
            prevOrders.keys.filter { it !in nextOrderIds }.forEach { db.orderDao().delete(it) }

            db.metaDao().put(MetaEntity(KEY_ACTIVE_ORDER, project.activeOrderId))
        }
    }

    private fun assembleOrNull(): Project? {
        val orderEntities = db.orderDao().all()
        if (orderEntities.isEmpty()) return null
        val clients = db.clientDao().all().map { it.toClient() }
        val ceilingsByOrder = db.ceilingDao().all().groupBy { it.orderId }
        val orders = orderEntities.mapNotNull { entity ->
            val storedCeilings = ceilingsByOrder[entity.id].orEmpty()
            val ceilings = storedCeilings.mapNotNull { row ->
                runCatching { row.toDrawing() }.getOrNull()
            }
            if (storedCeilings.isNotEmpty() && ceilings.isEmpty()) null else entity.toOrder(ceilings)
        }
        if (orders.isEmpty()) return null
        val active = db.metaDao().get(KEY_ACTIVE_ORDER)
        val activeId = active?.takeIf { id -> orders.any { it.id == id } } ?: orders.first().id
        return Project(orders = orders, activeOrderId = activeId, clients = ClientDirectory(clients))
    }

    private fun writeAll(project: Project, pendingInitialOrder: Boolean = false) = runBlocking(Dispatchers.IO) {
        db.runInTransaction {
            db.ceilingDao().clear()
            db.orderDao().clear()
            db.clientDao().clear()
            db.clientDao().insertAll(project.clients.clients.map { it.toEntity() })
            project.orders.forEach { order ->
                db.orderDao().insertAll(listOf(order.toEntity()))
                order.ceilings.forEachIndexed { index, ceiling ->
                    db.ceilingDao().upsert(ceiling.toEntity(order.id, index))
                }
            }
            db.metaDao().put(MetaEntity(KEY_ACTIVE_ORDER, project.activeOrderId))
            if (pendingInitialOrder) db.metaDao().put(MetaEntity(KEY_PENDING_INITIAL_ORDER, project.activeOrderId))
        }
    }

    private companion object {
        const val KEY_ACTIVE_ORDER = "activeOrderId"
        const val KEY_PENDING_INITIAL_ORDER = "pendingInitialOrder"
        const val KEY_PROJECT = "project"
        const val KEY_PROJECT_BACKUP = "project_backup"
        const val KEY_PROJECT_REJECTED = "project_rejected"
        val deviceCodePattern = Regex("[0-9A-F]{12}")

        // The order stores its original code. Restore to another installation assigns a new code
        // to that installation only, so the two copies cannot continue the same sequence.
        @Synchronized
        fun readDeviceCode(context: Context): String {
            val file = AtomicFile(File(context.noBackupFilesDir, "order-device-code"))
            val existing = try {
                file.readFully().toString(Charsets.US_ASCII)
            } catch (_: FileNotFoundException) {
                ""
            }
            if (deviceCodePattern.matches(existing)) return existing
            val code = UUID.randomUUID().toString().replace("-", "").take(12).uppercase(Locale.ROOT)
            val stream = file.startWrite()
            try {
                stream.write(code.toByteArray(Charsets.US_ASCII))
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
            return code
        }
    }
}

// --- model ↔ row mapping ----------------------------------------------------

private fun Client.toEntity() = ClientEntity(
    id = id,
    kind = kind.name,
    lastName = lastName,
    firstName = firstName,
    middleName = middleName,
    organizationName = organizationName,
    inn = inn,
    kpp = kpp,
    legalAddress = legalAddress,
    contactPerson = contactPerson,
    phone = phone,
    email = email,
    addresses = JSONArray().also { a -> addresses.forEach { a.put(JSONObject().put("label", it.label).put("address", it.address)) } }.toString(),
)

private fun ClientEntity.toClient() = Client(
    id = id,
    kind = runCatching { ClientKind.valueOf(kind) }.getOrDefault(ClientKind.Person),
    lastName = lastName,
    firstName = firstName,
    middleName = middleName,
    organizationName = organizationName,
    inn = inn,
    kpp = kpp,
    legalAddress = legalAddress,
    contactPerson = contactPerson,
    phone = phone,
    email = email,
    addresses = runCatching { JSONArray(addresses).let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { ClientAddress(it.optString("label"), it.optString("address")) } } } }.getOrDefault(emptyList()),
)

private fun Order.toEntity() = OrderEntity(
    id = id,
    number = number,
    clientId = clientId,
    address = address,
    comment = comment,
    status = status,
    date = date,
    surveyDate = surveyDate,
    installDate = installDate,
    activeCeilingId = activeCeilingId,
    archived = archived,
    numberDeviceCode = numberDeviceCode,
    numberPrefix = numberPrefix,
    numberDisplay = numberDisplay,
)

private fun OrderEntity.toOrder(ceilings: List<DrawingDocument>) = Order(
    id = id,
    number = number,
    clientId = clientId,
    address = address,
    comment = comment,
    status = status,
    date = date,
    surveyDate = surveyDate,
    installDate = installDate,
    archived = archived,
    ceilings = ceilings,
    activeCeilingId = ceilings.firstOrNull { it.id == activeCeilingId }?.id ?: ceilings.firstOrNull()?.id.orEmpty(),
    numberDeviceCode = numberDeviceCode,
    numberPrefix = numberPrefix,
    numberDisplay = numberDisplay,
)

private fun DrawingDocument.toEntity(orderId: String, position: Int): CeilingEntity {
    val document = this
    return CeilingEntity(
        id = document.id,
        orderId = orderId,
        position = position,
        title = document.title,
        areaCm2 = document.netAreaCm2,
        perimeterCm = document.netPerimeterCm,
        data = with(DrawingLibraryJson) { document.toJson() }.toString(),
    )
}

private fun CeilingEntity.toDrawing(): DrawingDocument = with(DrawingLibraryJson) {
    JSONObject(data).toDrawing()
}
