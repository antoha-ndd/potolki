package ru.potolki.draw.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.potolki.draw.photo.PhotoCapture
import ru.potolki.draw.photo.PhotoLinks
import ru.potolki.draw.photo.PhotoStore
import ru.potolki.draw.photo.readOrderPhoto
import java.util.UUID

internal data class PhotoTarget(val orderId: String? = null, val ceilingId: String? = null)

internal data class PhotoActions(
    val enabled: Boolean,
    val working: Boolean,
    val error: String?,
    val capture: (PhotoTarget) -> Unit,
    val attach: (PhotoTarget) -> Unit,
    val changeLinks: (String, (PhotoLinks) -> PhotoLinks) -> Unit,
    val saveComment: (String, String) -> Unit,
    val delete: (String) -> Unit,
)

@Composable
internal fun rememberPhotoActions(
    store: PhotoStore,
    blocked: Boolean,
    onAdded: (PhotoTarget) -> Unit,
): PhotoActions {
    val context = LocalContext.current.applicationContext
    val capture = remember(context) { PhotoCapture(context) }
    val scope = rememberCoroutineScope()
    val writesBlocked by rememberUpdatedState(blocked)
    val showSaved by rememberUpdatedState(onAdded)
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPicker by rememberSaveable { mutableStateOf(false) }
    var orderId by rememberSaveable { mutableStateOf<String?>(null) }
    var ceilingId by rememberSaveable { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun rememberTarget(target: PhotoTarget) {
        orderId = target.orderId
        ceilingId = target.ceilingId
        error = null
    }

    fun savePhoto(cameraId: String? = null, readJpeg: () -> ByteArray) {
        val target = PhotoTarget(orderId, ceilingId)
        working = true
        scope.launch {
            try {
                if (writesBlocked) {
                    error = "Проект доступен только для чтения."
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    store.save(readJpeg(), target.orderId, target.ceilingId)
                }
                showSaved(target)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Не удалось сохранить фото. Попробуйте выбрать другой снимок или проверьте свободное место."
            } finally {
                if (cameraId != null) capture.file(cameraId).delete()
                pendingCamera = null
                pendingPicker = false
                working = false
            }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { successful ->
        pendingCamera?.let { id ->
            if (successful) {
                savePhoto(cameraId = id) { readOrderPhoto { capture.file(id).inputStream() } }
            } else {
                capture.file(id).delete()
                pendingCamera = null
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pendingPicker) {
            savePhoto { readOrderPhoto(context.contentResolver, uri) }
        } else {
            pendingPicker = false
        }
    }
    val canWrite = !blocked && !working && pendingCamera == null && !pendingPicker
    fun update(failure: String, action: () -> Unit) {
        if (!canWrite) return
        error = null
        working = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = failure
            } finally {
                working = false
            }
        }
    }
    return PhotoActions(
        enabled = canWrite,
        working = working,
        error = error,
        capture = { target ->
            if (canWrite) {
                rememberTarget(target)
                val id = UUID.randomUUID().toString()
                pendingCamera = id
                try {
                    camera.launch(capture.prepare(id))
                } catch (_: Exception) {
                    capture.file(id).delete()
                    pendingCamera = null
                    error = "Не удалось открыть камеру. Можно прикрепить готовое фото."
                }
            }
        },
        attach = { target ->
            if (canWrite) {
                rememberTarget(target)
                pendingPicker = true
                try {
                    picker.launch(arrayOf("image/*"))
                } catch (_: Exception) {
                    pendingPicker = false
                    error = "Не удалось открыть список изображений."
                }
            }
        },
        changeLinks = { id, change ->
            update("Не удалось сохранить связи снимка.") { store.changeLinks(id, change) }
        },
        saveComment = { id, comment ->
            update("Не удалось сохранить комментарий.") { store.updateComment(id, comment) }
        },
        delete = { id ->
            update("Не удалось удалить снимок.") { store.delete(id) }
        },
    )
}
