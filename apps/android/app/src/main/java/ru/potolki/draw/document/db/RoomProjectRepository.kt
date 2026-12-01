package ru.potolki.draw.document.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientDirectory
import ru.potolki.draw.document.ClientKind
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.document.Order
import ru.potolki.draw.document.Project
import ru.potolki.draw.document.ProjectJson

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
                val fresh = Project()
                writeAll(fresh)
                RoomLoad(fresh, preservedRejected = true)
            }
        }

        val fresh = Project()
        writeAll(fresh)
        return RoomLoad(fresh)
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
            val ceilings = ceilingsByOrder[entity.id].orEmpty().mapNotNull { row ->
                runCatching { row.toDrawing() }.getOrNull()
            }
            if (ceilings.isEmpty()) null else entity.toOrder(ceilings)
        }
        if (orders.isEmpty()) return null
        val active = db.metaDao().get(KEY_ACTIVE_ORDER)
        val activeId = active?.takeIf { id -> orders.any { it.id == id } } ?: orders.first().id
        return Project(orders = orders, activeOrderId = activeId, clients = ClientDirectory(clients)).renumbered()
    }

    private fun writeAll(project: Project) = runBlocking(Dispatchers.IO) {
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
        }
    }

    private companion object {
        const val KEY_ACTIVE_ORDER = "activeOrderId"
        const val KEY_PROJECT = "project"
        const val KEY_PROJECT_BACKUP = "project_backup"
        const val KEY_PROJECT_REJECTED = "project_rejected"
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
