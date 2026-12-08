package ru.potolki.draw.document

import ru.potolki.draw.production.toCutSpec
import ru.potolki.draw.production.toJson

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import ru.potolki.draw.document.db.RoomProjectRepository
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.SeamReference
import ru.potolki.draw.geometry.SeamSettings
import ru.potolki.draw.geometry.Vec2

/** Where the library that is now open came from. */
enum class LibrarySource { PRIMARY, BACKUP, EMPTY }

data class LibraryLoad(
    val library: DrawingLibrary,
    val source: LibrarySource,
    /** Number of drawings skipped because their stored form could not be read. */
    val skippedDrawings: Int = 0,
    /** True when unreadable data was set aside instead of being overwritten. */
    val preservedRejectedCopy: Boolean = false,
) {
    /** Message for the surveyor, or null when everything loaded normally. */
    val warning: String?
        get() = when {
            source == LibrarySource.BACKUP -> "Основной список чертежей не прочитался. Открыта предыдущая копия — проверьте замеры."
            source == LibrarySource.EMPTY && preservedRejectedCopy ->
                "Сохранённые чертежи не прочитались. Данные сохранены на устройстве для восстановления."
            skippedDrawings > 0 -> "Часть чертежей повреждена и пропущена: $skippedDrawings. Остальные открыты."
            else -> null
        }
}

/** Where the opened hierarchy came from. */
enum class ProjectSource { PRIMARY, BACKUP, MIGRATED, EMPTY }

data class ProjectLoad(
    val project: Project,
    val source: ProjectSource,
    val preservedRejectedCopy: Boolean = false,
    val readOnly: Boolean = false,
) {
    val warning: String?
        get() = when {
            readOnly -> "Часть данных не удалось прочитать. Открыт режим просмотра. Сохраните исходные данные в разделе «Обмен данными»."
            source == ProjectSource.BACKUP -> "Основной список заказов не прочитался. Открыта предыдущая копия — проверьте замеры."
            source == ProjectSource.MIGRATED -> "Чертежи прошлой версии собраны в заказ «Заказ из прошлой версии»."
            source == ProjectSource.EMPTY -> if (preservedRejectedCopy) {
                "Сохранённые данные не прочитались. Они оставлены на устройстве для восстановления."
            } else null
            else -> null
        }
}

/**
 * Decides which stored library to open. Kept free of org.json so the recovery policy can be
 * tested on the JVM, where the android.org.json stub does not store values.
 */
internal fun chooseLibrary(
    primaryRaw: String?,
    backupRaw: String?,
    decode: (String) -> DrawingLibrary,
): LibraryLoad {
    if (primaryRaw != null) {
        val result = runCatching { decode(primaryRaw) }
        result.getOrNull()?.let { return LibraryLoad(it, LibrarySource.PRIMARY) }
    }
    if (backupRaw != null) {
        val result = runCatching { decode(backupRaw) }
        result.getOrNull()?.let { return LibraryLoad(it, LibrarySource.BACKUP) }
    }
    return LibraryLoad(DrawingLibrary(), LibrarySource.EMPTY, preservedRejectedCopy = primaryRaw != null)
}

/**
 * Saves the current snapshots and the active drawing together under one preference key.
 *
 * The previous value is kept as one generation of backup, so a failed or interrupted write can
 * never leave the surveyor with nothing. Data that cannot be decoded is set aside instead of
 * being silently replaced.
 */
class DrawingStore internal constructor(context: Context, private val room: RoomProjectRepository) {
    constructor(context: Context) : this(context, RoomProjectRepository(context))

    internal val backupFiles = BackupFiles(java.io.File(context.noBackupFilesDir, "business-backups"))
    private val preferences = context.getSharedPreferences("drawing_editor", Context.MODE_PRIVATE)

    /** Result of the last [load], including any warning worth showing. */
    var lastLoad: LibraryLoad? = null
        private set

    fun load(): DrawingLibrary {
        val report = chooseLibrary(
            primaryRaw = preferences.getString(KEY, null),
            backupRaw = preferences.getString(KEY_BACKUP, null),
            decode = DrawingLibraryJson::decode,
        )
        lastLoad = report
        if (report.preservedRejectedCopy) {
            // Keep the unreadable text under its own key: a later save must not erase it.
            preferences.getString(KEY, null)?.let {
                preferences.edit().putString(KEY_REJECTED, it).apply()
            }
        }
        return report.library
    }

    fun save(library: DrawingLibrary) {
        val encoded = DrawingLibraryJson.encode(library)
        val editor = preferences.edit()
        // Only rotate the backup when something is actually stored, so an empty first write
        // does not replace a good backup with nothing.
        val current = preferences.getString(KEY, null)
        if (current != null && current != encoded) editor.putString(KEY_BACKUP, current)
        editor.putString(KEY, encoded).apply()
    }

    /** True when a previous version is stored and can be brought back by [restoreBackup]. */
    fun hasBackup(): Boolean = preferences.getString(KEY_BACKUP, null) != null

    /**
     * Brings back the previous saved version, for example after an accidental "Очистить".
     * The current (possibly ruined) state becomes the backup, so the swap is reversible once.
     */
    fun restoreBackup(): DrawingLibrary? {
        val backup = preferences.getString(KEY_BACKUP, null) ?: return null
        val restored = runCatching { DrawingLibraryJson.decode(backup) }.getOrNull() ?: return null
        val current = preferences.getString(KEY, null)
        val editor = preferences.edit()
        if (current != null) editor.putString(KEY_BACKUP, current)
        editor.putString(KEY, backup).apply()
        lastLoad = LibraryLoad(restored, LibrarySource.PRIMARY)
        return restored
    }


    // --- Заказы и потолки (SQLite через Room) --------------------------------


    /** Last state written to the database, so a save only touches the entities that changed. */
    private var snapshot: Project? = null

    /** Result of opening the order list, including any warning worth showing. */
    var lastProjectLoad: ProjectLoad? = null
        private set

    /**
     * Opens the saved hierarchy from SQLite. The first run on the new schema imports the old
     * whole-project JSON from SharedPreferences, so nothing is lost on upgrade.
     */
    fun loadProject(): Project {
        val result = try { writer.submit<ru.potolki.draw.document.db.RoomLoad> { room.loadProject() }.get() } catch (_: Exception) {
            ru.potolki.draw.document.db.RoomLoad(Project(), readOnly = true)
        }
        snapshot = result.project
        lastProjectLoad = ProjectLoad(
            project = result.project,
            source = when {
                result.fromBackup -> ProjectSource.BACKUP
                result.preservedRejected -> ProjectSource.EMPTY
                else -> ProjectSource.PRIMARY
            },
            preservedRejectedCopy = result.preservedRejected,
            readOnly = result.readOnly,
        )
        return result.project
    }

    private val pendingComments = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun queueComment(id: String, value: String, failure: () -> Unit) {
        check(lastProjectLoad?.readOnly != true)
        pendingComments[id] = value
        writer.execute {
            if (pendingComments.remove(id, value)) {
                try { room.updateComment(id, value) } catch (_: Exception) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { failure() }
                }
            }
        }
    }

    fun recoveryData() = room.recoveryData()

    fun saveProject(project: Project) {
        check(lastProjectLoad?.readOnly != true) { "Проект доступен только для чтения" }
        writer.submit { room.saveProject(project, snapshot) }.get()
        snapshot = project
    }

    internal fun orderNumberFormat(): OrderNumberFormat = room.orderNumberFormat()

    internal fun configureOrderNumberFormat(format: OrderNumberFormat): Boolean =
        lastProjectLoad?.readOnly != true && room.configureOrderNumberFormat(format)

    internal fun createOrder(project: Project): Project? {
        if (lastProjectLoad?.readOnly == true) return null
        val order = room.createOrder() ?: return null
        return project.save(order).also { snapshot = it }
    }

    internal fun captureBackup(): BusinessBackup = writer.submit<BusinessBackup> {
        check(lastProjectLoad?.readOnly != true) { "Проект доступен только для чтения." }
        room.captureBackup()
    }.get()

    internal fun previousBackupSlot() = room.previousBackupSlot()?.takeIf(backupFiles::exists)

    internal fun restoreBackup(backup: BusinessBackup, preserveRaw: Boolean) {
        writer.submit {
            val nextSlot = if (preserveRaw) {
                backupFiles.write(BackupFiles.Slot.Recovery, room.recoveryData())
                null
            } else {
                // Keep the active rollback file until the transaction commits its successor.
                val slot = if (room.previousBackupSlot() == BackupFiles.Slot.BeforeRestore)
                    BackupFiles.Slot.Alternate else BackupFiles.Slot.BeforeRestore
                backupFiles.write(slot, room.captureBackup().encode())
                slot
            }
            room.restoreBackup(backup, nextSlot)
        }.get()
        snapshot = backup.project
        lastProjectLoad = ProjectLoad(backup.project, ProjectSource.PRIMARY)
    }

    private companion object {
        val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
        const val KEY = "library"
        const val KEY_BACKUP = "library_backup"
        const val KEY_REJECTED = "library_rejected"
    }
}

internal object DrawingLibraryJson {
    fun encode(library: DrawingLibrary): String = JSONObject()
        .put("activeId", library.activeId)
        .put("drawings", library.drawings.toJsonArray { it.toJson() })
        .toString()

    /**
     * Reads the stored library, skipping individual drawings that cannot be decoded so one bad
     * entry does not cost the surveyor every other drawing.
     */
    fun decode(serialized: String): DrawingLibrary {
        val root = JSONObject(serialized)
        val array: JSONArray = root.getJSONArray("drawings")
        val drawings = ArrayList<DrawingDocument>(array.length())
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            runCatching { entry.toDrawing() }.onSuccess { drawings += it }
        }
        if (drawings.isEmpty()) throw JSONException("ни одного читаемого чертежа")
        val active = root.optString("activeId")
        return DrawingLibrary(drawings, drawings.firstOrNull { it.id == active }?.id ?: drawings.first().id)
    }

    internal fun DrawingDocument.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("base", base?.toJson())
        .put("contours", contours.toJsonArray { it.toJson() })
        .put("objects", objects.toJsonArray { it.toJson() })
        .put("notes", notes.toJsonArray { it.toJson() })
        .put("seams", seams.toJsonArray { it.toJson() })
        .put("seamSettings", seamSettings.toJson())
        .put("cutSpec", cutSpec?.toJson())
        .put("formHistory", formHistory.toJsonArray { change ->
            JSONObject().put("name", change.name).put("before", change.before.toJson()).put("after", change.after.toJson())
                .put("wallChanges", change.wallChanges.toJsonArray {
                    JSONObject().put("before", it.before.toJson()).put("after", it.after.toJson())
                })
                .put("seamBefore", change.seamBefore?.toJson())
                .put("seamAfter", change.seamAfter?.toJson())
        })
        .put("euroKraabMarks", euroKraabMarks.toJsonArray { mark ->
            JSONObject().put("id", mark.id).put("contourId", mark.contourId).put("from", mark.from).put("to", mark.to)
                .put("compensation", mark.compensationCm)
        })
        .put("levels", levels.toJsonArray { level ->
            JSONObject().put("id", level.id).put("start", level.start.toJson()).put("end", level.end.toJson()).put("height", level.heightCm)
        })

    internal fun JSONObject.toDrawing(): DrawingDocument {
        var inheritedCompensation = false
        fun decodeContour(json: JSONObject, fallback: Boolean): DrawingContour = json.toContour().let {
            if (fallback && !json.has("preliminaryCompensation")) it.copy(hasPreliminaryCompensation = true) else it
        }
        val history = optJSONArray("formHistory").objects { change ->
            val name = change.getString("name")
            val before = decodeContour(change.getJSONObject("before"), inheritedCompensation)
            val after = decodeContour(change.getJSONObject("after"), before.hasPreliminaryCompensation || name == "АнтиЛинза")
            inheritedCompensation = after.hasPreliminaryCompensation
            val wallChanges = change.optJSONArray("wallChanges").objects {
                WallAttachmentChange(it.getJSONObject("before").toDrawingObject(), it.getJSONObject("after").toDrawingObject())
            }
            ContourChange(name, before, after, wallChanges,
                change.optJSONObject("seamBefore")?.toSeamSettings(), change.optJSONObject("seamAfter")?.toSeamSettings())
        }
        return DrawingDocument(
            id = getString("id"),
            title = getString("title"),
            base = optJSONObject("base")?.let { decodeContour(it, inheritedCompensation) },
            contours = optJSONArray("contours").objects { it.toContour() },
            objects = optJSONArray("objects").objects { it.toDrawingObject() },
            notes = optJSONArray("notes").objects { it.toNote() },
            seams = optJSONArray("seams").objects { it.toSeam() },
            seamSettings = optJSONObject("seamSettings")?.toSeamSettings() ?: SeamSettings(),
            cutSpec = optJSONObject("cutSpec")?.toCutSpec(),
            formHistory = history,
            euroKraabMarks = optJSONArray("euroKraabMarks").objects {
                EuroKraabMark(
                    it.getString("contourId"), it.getInt("from"), it.getInt("to"), it.getString("id"),
                    it.optDouble("compensation", 0.0).takeIf { value -> value.isFinite() } ?: 0.0,
                )
            },
            levels = optJSONArray("levels").objects {
                DrawingLevel(it.getJSONObject("start").toPoint(), it.getJSONObject("end").toPoint(), it.getDouble("height"), it.getString("id"))
            }
        )
    }

    private fun SeamSettings.toJson(): JSONObject {
        val json = JSONObject().put("offsets", JSONArray(offsetsCm)).put("x", shrinkXPercent).put("y", shrinkYPercent)
        return when (val ref = reference) {
            is SeamReference.Wall -> json.put("wall", ref.sideIndex)
            is SeamReference.Diagonal -> json.put("from", ref.from).put("to", ref.to)
            is SeamReference.Axis -> json.put("axis", ref.name)
        }
    }

    private fun JSONObject.toSeamSettings(): SeamSettings {
        val offsets = optJSONArray("offsets")
        return SeamSettings(
            reference = when {
                has("axis") -> SeamReference.Axis.valueOf(getString("axis"))
                has("wall") -> SeamReference.Wall(getInt("wall"))
                else -> SeamReference.Diagonal(getInt("from"), getInt("to"))
            },
            offsetsCm = List(offsets?.length() ?: 0) { offsets!!.getDouble(it) },
            shrinkXPercent = optDouble("x", 7.0),
            shrinkYPercent = optDouble("y", 7.0)
        )
    }

    private fun DrawingContour.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("vertices", vertices.toJsonArray { it.toJson() })
        .put("closed", closed)
        .put("fixedGeometry", fixedGeometry)
        .put("isCutout", isCutout)
        .put("preliminaryCompensation", hasPreliminaryCompensation)
        .put("curvedEdges", JSONArray(curvedEdges.sorted()))
        .put("positioningWalls", JSONArray(positioningWalls))
        .put("unconfirmedSides", JSONArray(unconfirmedSides.sorted()))
        .put("unconfirmedAngles", JSONArray(unconfirmedAngles.sorted()))
        .put("sides", measuredSides.toJson())
        .put("diagonals", diagonals.toJsonArray { diagonal ->
            JSONObject().put("from", diagonal.from).put("to", diagonal.to).put("length", diagonal.lengthCm)
        })
        .put("angles", measuredAngles.toJson())

    private fun JSONObject.toContour(): DrawingContour = DrawingContour(
        id = getString("id"),
        name = getString("name"),
        vertices = getJSONArray("vertices").objects { it.toPoint() },
        closed = optBoolean("closed"),
        measuredSides = optJSONObject("sides").measurements(),
        diagonals = optJSONArray("diagonals").objects {
            Diagonal(it.getInt("from"), it.getInt("to"), it.getDouble("length"))
        },
        measuredAngles = optJSONObject("angles").measurements(),
        fixedGeometry = optBoolean("fixedGeometry"),
        isCutout = optBoolean("isCutout"),
        hasPreliminaryCompensation = optBoolean("preliminaryCompensation"),
        curvedEdges = optJSONArray("curvedEdges")?.let { values ->
            (0 until values.length()).mapNotNull { i -> values.optInt(i, -1).takeIf { it >= 0 } }.toSet()
        }.orEmpty(),
        positioningWalls = optJSONArray("positioningWalls")?.let { values ->
            (0 until values.length()).mapNotNull { i -> values.optInt(i, -1).takeIf { it >= 0 } }
        }.orEmpty(),
        unconfirmedSides = optJSONArray("unconfirmedSides")?.let { values ->
            (0 until values.length()).mapNotNull { i -> values.optInt(i, -1).takeIf { it >= 0 } }.toSet()
        }.orEmpty(),
        unconfirmedAngles = optJSONArray("unconfirmedAngles")?.let { values ->
            (0 until values.length()).mapNotNull { i -> values.optInt(i, -1).takeIf { it >= 0 } }.toSet()
        }.orEmpty(),
    )

    private fun DrawingObject.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("kind", kind.name)
        .put("position", position.toJson())
        .put("diameter", diameterCm)
        .put("rotation", rotationDeg)
        .put("attributes", JSONObject(attributes))

    private fun JSONObject.toDrawingObject(): DrawingObject = DrawingObject(
        id = getString("id"),
        kind = DrawingObjectKind.valueOf(getString("kind")),
        position = getJSONObject("position").toPoint(),
        diameterCm = optDouble("diameter", 8.0),
        rotationDeg = optDouble("rotation", 0.0),
        attributes = optJSONObject("attributes")?.let { attributes ->
            attributes.keys().asSequence().associateWith { attributes.getString(it) }
        }.orEmpty()
    )

    private fun DrawingNote.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("position", position.toJson())
        .put("text", text)

    private fun JSONObject.toNote(): DrawingNote = DrawingNote(
        id = getString("id"),
        position = getJSONObject("position").toPoint(),
        text = getString("text")
    )

    private fun DrawingSeam.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("start", start.toJson())
        .put("end", end.toJson())

    private fun JSONObject.toSeam(): DrawingSeam = DrawingSeam(
        id = getString("id"),
        start = getJSONObject("start").toPoint(),
        end = getJSONObject("end").toPoint()
    )

    private fun Vec2.toJson(): JSONObject = JSONObject().put("x", x).put("y", y)

    private fun JSONObject.toPoint(): Vec2 = Vec2(getDouble("x"), getDouble("y"))

    private fun Map<Int, Double>.toJson(): JSONObject = JSONObject().also { json ->
        forEach { (index, value) -> json.put(index.toString(), value) }
    }

    private fun JSONObject?.measurements(): Map<Int, Double> {
        if (this == null) return emptyMap()
        return keys().asSequence().associate { it.toInt() to getDouble(it) }
    }

    private fun <T> List<T>.toJsonArray(encode: (T) -> JSONObject): JSONArray = JSONArray().also { json ->
        forEach { json.put(encode(it)) }
    }


    private fun <T> JSONArray?.objects(decode: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return List(length()) { decode(getJSONObject(it)) }
    }
}

/** Serialises the order → ceilings hierarchy, keeping the drawing format unchanged. */
internal object ProjectJson {
    fun encode(project: Project): String = JSONObject()
        .put("activeOrderId", project.activeOrderId)
        .put("clients", JSONArray().also { array ->
            project.clients.clients.forEach { client -> array.put(JSONObject()
                .put("id", client.id)
                .put("kind", client.kind.name)
                .put("lastName", client.lastName)
                .put("firstName", client.firstName)
                .put("middleName", client.middleName)
                .put("organizationName", client.organizationName)
                .put("inn", client.inn)
                .put("kpp", client.kpp)
                .put("legalAddress", client.legalAddress)
                .put("contactPerson", client.contactPerson)
                .put("phone", client.phone)
                .put("email", client.email)
                .put("addresses", JSONArray().also { a -> client.addresses.forEach { a.put(JSONObject().put("label", it.label).put("address", it.address)) } }))
            }
        })
        .put("orders", JSONArray().also { array ->
            project.orders.forEach { order ->
                array.put(JSONObject()
                    .put("id", order.id)
                    .put("number", order.number)
                    .put("numberDeviceCode", order.numberDeviceCode)
                    .put("numberPrefix", order.numberPrefix)
                    .put("numberDisplay", order.numberDisplay)
                    .put("clientId", order.clientId)
                    .put("address", order.address)
                    .put("comment", order.comment)
                    .put("status", order.status)
                    .put("date", order.date)
                    .put("surveyDate", order.surveyDate)
                    .put("installDate", order.installDate)
                    .put("archived", order.archived)
                    .put("activeCeilingId", order.activeCeilingId)
                    .put("ceilings", JSONArray().also { ceilings ->
                        order.ceilings.forEach { ceilings.put(with(DrawingLibraryJson) { it.toJson() }) }
                    }))
            }
        })
        .toString()

    fun decode(serialized: String, assignMissingNumbers: Boolean = true): Project {
        val root = JSONObject(serialized)
        val orders = ArrayList<Order>()
        val array = root.getJSONArray("orders")
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            // Skip a broken order instead of losing every other order.
            runCatching {
                val rawCeilings = entry.getJSONArray("ceilings")
                val ceilings = ArrayList<DrawingDocument>(rawCeilings.length())
                for (position in 0 until rawCeilings.length()) {
                    val item = rawCeilings.optJSONObject(position) ?: continue
                    runCatching { with(DrawingLibraryJson) { item.toDrawing() } }.onSuccess { ceilings += it }
                }
                if (rawCeilings.length() > 0 && ceilings.isEmpty()) throw JSONException("нет читаемых потолков")
                val active = entry.optString("activeCeilingId")
                Order(
                    id = entry.getString("id"),
                    number = entry.optInt("number", 0),
                    numberDeviceCode = entry.optString("numberDeviceCode"),
                    numberPrefix = entry.optString("numberPrefix"),
                    numberDisplay = entry.optString("numberDisplay"),
                    clientId = entry.optString("clientId").takeIf { it.isNotBlank() },
                    address = entry.optString("address"),
                    comment = entry.optString("comment"),
                    status = entry.optString("status"),
                    date = entry.optString("date"),
                    surveyDate = entry.optString("surveyDate"),
                    installDate = entry.optString("installDate"),
                    archived = entry.optBoolean("archived", false),
                    ceilings = ceilings,
                    activeCeilingId = ceilings.firstOrNull { it.id == active }?.id ?: ceilings.firstOrNull()?.id.orEmpty(),
                )
            }.onSuccess { orders += it }
        }
        if (orders.isEmpty()) throw JSONException("ни одного читаемого заказа")
        val rawClients = root.optJSONArray("clients")
        val clients = ArrayList<Client>(rawClients?.length() ?: 0)
        if (rawClients != null) {
            for (index in 0 until rawClients.length()) {
                val entry = rawClients.optJSONObject(index) ?: continue
                // Один битый клиент не должен стоить всего справочника.
                runCatching {
                    Client(
                        id = entry.getString("id"),
                        kind = runCatching { ClientKind.valueOf(entry.getString("kind")) }.getOrDefault(ClientKind.Person),
                        lastName = entry.optString("lastName"),
                        firstName = entry.optString("firstName"),
                        middleName = entry.optString("middleName"),
                        organizationName = entry.optString("organizationName"),
                        inn = entry.optString("inn"),
                        kpp = entry.optString("kpp"),
                        legalAddress = entry.optString("legalAddress"),
                        contactPerson = entry.optString("contactPerson"),
                        phone = entry.optString("phone"),
                        email = entry.optString("email"),
                        addresses = entry.optJSONArray("addresses")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { ClientAddress(it.optString("label"), it.optString("address")) } } }.orEmpty(),
                    )
                }.onSuccess { clients += it }
            }
        }
        val active = root.optString("activeOrderId")
        return Project(
            orders = if (assignMissingNumbers) orders.withMissingOrderNumbers() else orders,
            activeOrderId = orders.firstOrNull { it.id == active }?.id ?: orders.first().id,
            clients = ClientDirectory(clients),
        )
    }
}
