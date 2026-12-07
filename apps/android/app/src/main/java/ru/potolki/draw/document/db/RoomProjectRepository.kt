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
import ru.potolki.draw.document.readLegacyProject
import ru.potolki.draw.document.BackupFiles.Slot
import ru.potolki.draw.document.BusinessBackup
import ru.potolki.draw.photo.PhotoBackup
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.production.MaterialStore
import ru.potolki.draw.production.catalogFromJson
import ru.potolki.draw.production.catalogToJson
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
    val fromBackup: Boolean = false,
    val readOnly: Boolean = false,
)

/**
 * SQLite-backed replacement for the old "one big JSON in SharedPreferences" store.
 *
 * The screen layer still works with an immutable [Project] snapshot, and keeps unchanged orders
 * and ceilings by the same reference. That lets [saveProject] compare by identity (`!==`) and
 * write only the entities that actually changed — editing one ceiling touches one row, not the
 * whole 1000-order project.
 */
internal class RoomProjectRepository(context: Context, private val db: AppDatabase = AppDatabase.get(context)) {
    private val preferences = context.getSharedPreferences("drawing_editor", Context.MODE_PRIVATE)
    private val deviceCode by lazy { readDeviceCode(context.applicationContext) }

    fun loadProject(): RoomLoad {
        val existing = numberTransaction { assembleOrNull() }
        if (existing != null) return existing
        val primary = preferences.getString(KEY_PROJECT, null)
        val backup = preferences.getString(KEY_PROJECT_BACKUP, null)
        if (primary != null || backup != null) {
            val migrated = readLegacyProject(primary, backup)
                ?: return RoomLoad(Project(), preservedRejected = true, readOnly = true)
            writeAll(migrated.first)
            val edit = preferences.edit()
            if (migrated.second && primary != null) edit.putString(KEY_PROJECT_REJECTED, primary)
            edit.remove(KEY_PROJECT).remove(KEY_PROJECT_BACKUP).apply()
            return RoomLoad(migrated.first, migrated = true, fromBackup = migrated.second)
        }
        return RoomLoad(freshProject())
    }

    fun recoveryData(): String = numberTransaction {
        val tables = JSONObject()
        for (table in listOf("orders", "ceilings", "clients", "meta")) {
            val rows = JSONArray()
            db.query("SELECT * FROM " + table, emptyArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    cursor.columnNames.forEachIndexed { i, name -> row.put(name, cursor.getString(i) ?: JSONObject.NULL) }
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
        JSONObject().put("format", "apriori-recovery").put("version", 1).put("tables", tables)
            .put("project", preferences.getString(KEY_PROJECT, null))
            .put("project_backup", preferences.getString(KEY_PROJECT_BACKUP, null))
            .put("photos", JSONArray(photoSnapshot().map(PhotoBackup::toJson))).toString()
    }

    private fun freshProject(): Project {
        val first = Project(listOf(Order(number = 0)))
        writeAll(first, pendingInitialOrder = true)
        return first
    }

    fun updateComment(id: String, comment: String) { check(db.orderDao().updateComment(id, comment) == 1) }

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
        val order = Order(id = id, number = allocated.first, numberDeviceCode = deviceCode, numberDisplay = allocated.second, date = today.toString())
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
                    // A metadata-only edit leaves the ceiling rows intact.
                    val prevCeilings = old?.ceilings?.withIndex()?.associateBy { it.value.id }.orEmpty()
                    order.ceilings.forEachIndexed { index, ceiling ->
                        val before = prevCeilings[ceiling.id]
                        if (before?.index != index || before.value !== ceiling) db.ceilingDao().upsert(ceiling.toEntity(order.id, index))
                    }
                    val nextCeilingIds = order.ceilings.mapTo(HashSet()) { it.id }
                    prevCeilings.keys.filter { it !in nextCeilingIds }.forEach { db.ceilingDao().delete(it, order.id) }
                }
            }
            val nextOrderIds = project.orders.mapTo(HashSet()) { it.id }
            prevOrders.keys.filter { it !in nextOrderIds }.forEach { id ->
                db.ceilingDao().deleteForOrder(id)
                db.orderDao().delete(id)
            }

            db.metaDao().put(MetaEntity(KEY_ACTIVE_ORDER, project.activeOrderId))
        }
    }

    private fun assembleOrNull(): RoomLoad? {
        val orderEntities = db.orderDao().all()
        val clients = db.clientDao().all().map { it.toClient() }
        val ceilingsByOrder = db.ceilingDao().all().groupBy { it.orderId }
        if (orderEntities.isEmpty() && clients.isEmpty() && ceilingsByOrder.isEmpty()) return null
        val orders = orderEntities.mapNotNull { entity ->
            val ceilings = ceilingsByOrder[entity.id].orEmpty().mapNotNull { row ->
                runCatching { row.toDrawing().also { require(it.id == row.id) } }.getOrNull()
            }
            if (ceilings.isEmpty()) null else entity.toOrder(ceilings)
        }
        if (orders.isEmpty()) return RoomLoad(Project(clients = ClientDirectory(clients)), readOnly = true)
        val active = db.metaDao().get(KEY_ACTIVE_ORDER)
        val activeId = active?.takeIf { id -> orders.any { it.id == id } } ?: orders.first().id
        val incomplete = orders.size != orderEntities.size || orders.sumOf { it.ceilings.size } != orderEntities.sumOf { ceilingsByOrder[it.id].orEmpty().size }
        return RoomLoad(Project(orders, activeId, ClientDirectory(clients)), readOnly = incomplete)
    }

    fun captureBackup(): BusinessBackup = numberTransaction {
        val loaded = assembleOrNull()
        require(loaded != null && !loaded.readOnly) { "Часть заказов не удалось прочитать." }
        val catalog = db.metaDao().get(MaterialStore.KEY)?.let { catalogFromJson(JSONObject(it)) } ?: MaterialCatalog()
        BusinessBackup(System.currentTimeMillis(), loaded.project, catalog, photoSnapshot())
    }

    private fun photoSnapshot(): List<PhotoBackup> = db.photoDao().let { photos ->
        photos.headers().map { header -> PhotoBackup.fromJpeg(header.toPhoto(), requireNotNull(photos.jpeg(header.id))) }
    }

    fun previousBackupSlot(): Slot? = numberTransaction {
        when (db.metaDao().get(KEY_PREVIOUS_BACKUP)) {
            Slot.BeforeRestore.name -> Slot.BeforeRestore
            Slot.Alternate.name -> Slot.Alternate
            else -> null
        }
    }

    fun restoreBackup(backup: BusinessBackup, previousSlot: Slot? = null) {
        writeAll(backup.project, catalog = backup.catalog, previousSlot = previousSlot, photos = backup.photos,
            pendingInitialOrder = backup.project.orders.size == 1 && backup.project.current.number == 0)
    }

    private fun writeAll(project: Project, pendingInitialOrder: Boolean = false, catalog: MaterialCatalog? = null,
        previousSlot: Slot? = null, photos: List<PhotoBackup>? = null,
    ) = runBlocking(Dispatchers.IO) {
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
            db.metaDao().put(MetaEntity(KEY_PENDING_INITIAL_ORDER, if (pendingInitialOrder) project.activeOrderId else ""))
            if (previousSlot != null) db.metaDao().put(MetaEntity(KEY_PREVIOUS_BACKUP, previousSlot.name))
            if (catalog != null) db.metaDao().put(MetaEntity(MaterialStore.KEY, catalogToJson(catalog).toString()))
            if (photos != null) {
                val dao = db.photoDao()
                dao.deleteAll()
                photos.forEach { saved ->
                    val photo = saved.photo
                    dao.insert(PhotoEntity(photo.id, photo.createdAt, photo.links.encode(), saved.jpeg(), photo.comment))
                }
            }
        }
    }

    private companion object {
        const val KEY_ACTIVE_ORDER = "activeOrderId"
        const val KEY_PREVIOUS_BACKUP = "previous-backup-slot"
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
    activeCeilingId = ceilings.firstOrNull { it.id == activeCeilingId }?.id ?: ceilings.first().id,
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
