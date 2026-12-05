package ru.potolki.draw.ui

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CatalogImageField(imageUri: String, readOnly: Boolean = false, onImageChange: (String) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var pickerError by remember { mutableStateOf(false) }
    val openImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                .onSuccess {
                    pickerError = false
                    onImageChange(uri.toString())
                }
                .onFailure { pickerError = true }
        }
    }

    val preview by produceState<Result<Bitmap>?>(null, imageUri, resolver) {
        value = null
        if (imageUri.isNotEmpty()) {
            value = withContext(Dispatchers.IO) {
                runCatching { requireNotNull(decodePreview(resolver, Uri.parse(imageUri))) }
            }
        }
    }
    Text("Изображение", style = MaterialTheme.typography.titleMedium)
    preview?.getOrNull()?.let { bitmap ->
        Image(
            bitmap.asImageBitmap(),
            contentDescription = "Изображение материала",
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
        )
    }
    if (pickerError || preview?.isFailure == true) {
        Text("Изображение не удалось открыть. Выберите другой файл.", color = MaterialTheme.colorScheme.error)
    }
    OutlinedButton(onClick = { openImage.launch(arrayOf("image/*")) }, enabled = !readOnly) {
        Text(if (imageUri.isEmpty()) "Прикрепить изображение" else "Заменить изображение")
    }
    if (imageUri.isNotEmpty()) {
        TextButton(onClick = {
            pickerError = false
            onImageChange("")
        }, enabled = !readOnly) { Text("Убрать изображение") }
    }
}

private fun decodePreview(resolver: ContentResolver, uri: Uri): Bitmap? {
    val maxEdge = 640
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            if (largest > maxEdge) {
                val scale = maxEdge.toFloat() / largest
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > maxEdge * 2) {
        options.inSampleSize *= 2
    }
    options.inJustDecodeBounds = false
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}
