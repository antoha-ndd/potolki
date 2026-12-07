package ru.potolki.draw.photo

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

internal data class PhotoDrawing(val orderId: String, val ceilingId: String)

internal data class PhotoLinks(
    val orders: Set<String> = emptySet(),
    val drawings: Set<PhotoDrawing> = emptySet(),
) {
    fun belongsTo(orderId: String, ceilingId: String? = null): Boolean =
        if (ceilingId == null) orderId in orders || drawings.any { it.orderId == orderId }
        else PhotoDrawing(orderId, ceilingId) in drawings

    fun forExistingTargets(targets: Map<String, Set<String>>): PhotoLinks = PhotoLinks(
        orders.intersect(targets.keys),
        drawings.filterTo(linkedSetOf()) { it.ceilingId in targets[it.orderId].orEmpty() },
    )

    fun toggleOrder(id: String): PhotoLinks = copy(orders = if (id in orders) orders - id else orders + id)

    fun selectDrawing(orderId: String, ceilingId: String): PhotoLinks = copy(
        orders = orders + orderId,
        drawings = drawings.filterNot { it.orderId == orderId }.toSet() + PhotoDrawing(orderId, ceilingId),
    )

    fun toggleDrawing(orderId: String, ceilingId: String): PhotoLinks {
        val drawing = PhotoDrawing(orderId, ceilingId)
        return copy(drawings = if (drawing in drawings) drawings - drawing else drawings + drawing)
    }

    fun encode(): String = JSONObject()
        .put("orders", JSONArray(orders.toList()))
        .put("drawings", JSONArray(drawings.map { JSONObject().put("order", it.orderId).put("ceiling", it.ceilingId) }))
        .toString()

    companion object {
        fun decode(raw: String): PhotoLinks {
            val json = JSONObject(raw)
            val orders = json.getJSONArray("orders")
            val drawings = json.getJSONArray("drawings")
            return PhotoLinks(
                (0 until orders.length()).mapTo(linkedSetOf(), orders::getString),
                (0 until drawings.length()).mapTo(linkedSetOf()) { index ->
                    val link = drawings.getJSONObject(index)
                    PhotoDrawing(link.getString("order"), link.getString("ceiling"))
                },
            )
        }
    }
}

internal data class OrderPhoto(val id: String, val createdAt: Long, val links: PhotoLinks, val comment: String = "")

internal const val MAX_PHOTO_BYTES = 640 * 1024

internal data class PhotoBackup private constructor(val photo: OrderPhoto, private val encodedJpeg: String) {
    fun jpeg(): ByteArray = Base64.getDecoder().decode(encodedJpeg)

    fun toJson(): JSONObject = JSONObject()
        .put("id", photo.id).put("createdAt", photo.createdAt)
        .put("links", JSONObject(photo.links.encode())).put("jpeg", encodedJpeg).put("comment", photo.comment)

    companion object {
        fun fromJpeg(photo: OrderPhoto, jpeg: ByteArray): PhotoBackup {
            require(photo.id.isNotBlank() && jpeg.isJpeg()) { "В резервной копии есть повреждённое фото." }
            return PhotoBackup(photo, Base64.getEncoder().encodeToString(jpeg))
        }

        fun fromJson(json: JSONObject): PhotoBackup {
            val photo = OrderPhoto(json.getString("id"), json.getLong("createdAt"),
                PhotoLinks.decode(json.getJSONObject("links").toString()), json.optString("comment"))
            val data = json.getString("jpeg")
            require(data.length <= ((MAX_PHOTO_BYTES + 2) / 3) * 4) { "Снимок в копии превышает допустимый размер." }
            return fromJpeg(photo, Base64.getDecoder().decode(data))
        }

        private fun ByteArray.isJpeg(): Boolean =
            size in 4..MAX_PHOTO_BYTES && this[0] == 0xff.toByte() && this[1] == 0xd8.toByte() &&
                this[lastIndex - 1] == 0xff.toByte() && last() == 0xd9.toByte()
    }
}
