package ru.potolki.draw.photo

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.InvalidationTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import ru.potolki.draw.document.db.AppDatabase
import ru.potolki.draw.document.db.PhotoEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

internal class PhotoStore(context: Context) {
    private val db = AppDatabase.get(context)
    private val photos = db.photoDao()

    val library = callbackFlow {
        val observer = object : InvalidationTracker.Observer("order_photos") {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        db.invalidationTracker.addObserver(observer)
        trySend(Unit)
        awaitClose { db.invalidationTracker.removeObserver(observer) }
    }.conflate().map { photos.headers().map { it.toPhoto() } }.flowOn(Dispatchers.IO)

    fun thumbnail(id: String, preview: Boolean): Bitmap? =
        photos.jpeg(id)?.let { data ->
            BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply {
                inSampleSize = if (preview) 1 else 4
            })
        }

    fun save(jpeg: ByteArray, orderId: String?, ceilingId: String?) {
        require(jpeg.size in 4..MAX_PHOTO_BYTES)
        val links = when {
            orderId == null -> PhotoLinks()
            ceilingId == null -> PhotoLinks(orders = setOf(orderId))
            else -> PhotoLinks(drawings = setOf(PhotoDrawing(orderId, ceilingId)))
        }
        photos.insert(PhotoEntity(UUID.randomUUID().toString(), System.currentTimeMillis(), links.encode(), jpeg))
    }

    fun updateComment(id: String, comment: String) {
        check(photos.updateComment(id, comment) == 1)
    }

    fun delete(id: String) {
        check(photos.delete(id) == 1)
    }

    fun changeLinks(id: String, change: (PhotoLinks) -> PhotoLinks) {
        db.runInTransaction {
            val saved = photos.header(id)?.toPhoto() ?: return@runInTransaction
            photos.updateLinks(id, change(saved.links).encode())
        }
    }
}

internal class PhotoCapture(private val context: Context) {
    fun file(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(File(context.cacheDir, "photo-capture"), "$id.jpg")
    }

    fun prepare(id: String): Uri {
        val file = file(id)
        file.parentFile?.mkdirs()
        check(file.createNewFile())
        return FileProvider.getUriForFile(context, "${context.packageName}.photo-capture", file)
    }
}

/** Re-encode supported images into bounded JPEGs and apply the camera's orientation tag. */
internal fun readOrderPhoto(resolver: ContentResolver, uri: Uri): ByteArray =
    readOrderPhoto { requireNotNull(resolver.openInputStream(uri)) }

internal fun readOrderPhoto(open: () -> java.io.InputStream): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Не удалось прочитать изображение." }
    val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
    val targetEdge = 1600
    var sample = 1
    while (longEdge / sample > targetEdge * 2) sample *= 2
    val orientation = runCatching {
        open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val bitmap = requireNotNull(open().use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }) { "Не удалось прочитать изображение." }
    val scale = (targetEdge.toFloat() / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1f)
    val transform = photoOrientation(orientation).apply { postScale(scale, scale) }
    val image = try {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
    } catch (e: Exception) {
        bitmap.recycle()
        throw e
    }
    try {
        val buffer = ByteArrayOutputStream()
        for (quality in 92 downTo 32 step 10) {
            buffer.reset()
            check(image.compress(Bitmap.CompressFormat.JPEG, quality, buffer))
            if (buffer.size() <= MAX_PHOTO_BYTES) return buffer.toByteArray()
        }
        throw IllegalArgumentException("Изображение слишком большое.")
    } finally {
        if (image !== bitmap) image.recycle()
        bitmap.recycle()
    }
}

private fun photoOrientation(value: Int): Matrix = Matrix().apply {
    when (value) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
    }
}
