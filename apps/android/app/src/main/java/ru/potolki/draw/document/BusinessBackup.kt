package ru.potolki.draw.document

import org.json.JSONArray
import org.json.JSONObject
import ru.potolki.draw.photo.PhotoBackup
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.production.catalogFromJson
import ru.potolki.draw.production.catalogToJson
import java.security.MessageDigest

internal data class BusinessBackup(
    val createdAt: Long,
    val project: Project,
    val catalog: MaterialCatalog,
    val photos: List<PhotoBackup>? = null,
) {
    fun encode(): String {
        val data = JSONObject().put("createdAt", createdAt)
            .put("project", JSONObject(ProjectJson.encode(project)))
            .put("catalog", catalogToJson(catalog))
            .apply { photos?.let { put("photos", JSONArray(it.map(PhotoBackup::toJson))) } }
            .toString()
        return JSONObject().put("format", "apriori-backup").put("version", 1)
            .put("sha256", digest(data)).put("data", data).toString()
    }

    companion object {
        fun decode(raw: String): BusinessBackup {
            val file = JSONObject(raw)
            require(file.optString("format") == "apriori-backup") { "Выберите файл резервной копии Априори. Архив заказов открывается через «Обмен данными»." }
            require(file.getInt("version") == 1) { "Эта версия резервной копии не поддерживается." }
            val data = file.getString("data")
            require(digest(data) == file.getString("sha256")) { "Файл повреждён. Выберите другую копию." }
            val payload = JSONObject(data)
            val catalog = payload.getJSONObject("catalog")
            listOf("fabrics", "profiles", "items").forEach { catalog.getJSONArray(it) }
            catalog.getJSONObject("details")
            val photos = if (payload.has("photos")) payload.getJSONArray("photos").let { array ->
                List(array.length()) { PhotoBackup.fromJson(array.getJSONObject(it)) }.also { images ->
                    require(images.map { it.photo.id }.toSet().size == images.size) { "В резервной копии повторяются фотографии." }
                }
            } else null
            return BusinessBackup(payload.getLong("createdAt"),
                decodeCompleteProject(payload.getJSONObject("project").toString(), assignMissingNumbers = false),
                catalogFromJson(catalog), photos)
        }

        private fun digest(data: String): String = MessageDigest.getInstance("SHA-256")
            .digest(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
