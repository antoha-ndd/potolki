package ru.potolki.draw.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.potolki.draw.ui.components.DataRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.potolki.draw.R
import ru.potolki.draw.document.Order
import ru.potolki.draw.photo.OrderPhoto
import ru.potolki.draw.photo.PhotoStore
import ru.potolki.draw.ui.theme.PotolkiTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun PhotoList(
    photos: List<OrderPhoto>?,
    store: PhotoStore,
    actions: PhotoActions,
    target: PhotoTarget,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    loadError: String? = null,
) {
    Column(modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 350.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PhotoButtons(actions, target) }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { PhotoButtons(actions, target, Modifier.fillMaxWidth()) }
            }
        }
        PhotoStatus(loadError ?: actions.error, actions.working || (photos == null && loadError == null))
        if (photos != null && photos.isEmpty()) {
            Text("Фото пока нет", Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(144.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(photos.orEmpty(), key = { it.id }) { photo ->
                Card(onClick = { onOpen(photo.id) }) {
                    PhotoImage(store, photo.id, preview = false, Modifier.fillMaxWidth().aspectRatio(4f / 3))
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            photo.comment.ifBlank { "Без комментария" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (photo.comment.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(photoDate(photo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoButtons(actions: PhotoActions, target: PhotoTarget, modifier: Modifier = Modifier) {
    Button({ actions.capture(target) }, modifier, enabled = actions.enabled) {
        Icon(painterResource(R.drawable.ic_photo_camera), null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Сделать фото")
    }
    OutlinedButton({ actions.attach(target) }, modifier, enabled = actions.enabled) { Text("Прикрепить фото") }
}

@Composable
internal fun PhotoPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().background(PotolkiTheme.app.brand).heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = PotolkiTheme.app.onBrand, maxLines = 1)
            TextButton(onBack, Modifier.align(Alignment.CenterStart),
                colors = ButtonDefaults.textButtonColors(contentColor = PotolkiTheme.app.onBrand)) { Text("‹ Назад") }
        }
        content()
    }
}

@Composable
internal fun PhotoDetails(photo: OrderPhoto, order: Order?, store: PhotoStore, actions: PhotoActions, onFullScreen: () -> Unit) {
    var comment by rememberSaveable(photo.id) { mutableStateOf(photo.comment) }
    var choosing by rememberSaveable(photo.id) { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingDeletion by remember { mutableStateOf(false) }
    val drawings = order?.ceilings.orEmpty()
    val selected = order?.let { current ->
        drawings.filter { photo.links.belongsTo(current.id, it.id) }
    }.orEmpty()
    val latestComment by rememberUpdatedState(comment)
    val savedComment by rememberUpdatedState(photo.comment)
    val latestActions by rememberUpdatedState(actions)
    DisposableEffect(photo.id) {
        onDispose {
            if (latestComment != savedComment) latestActions.saveComment(photo.id, latestComment)
        }
    }
    LaunchedEffect(comment, photo.comment, actions.enabled) {
        if (comment != photo.comment && actions.enabled) {
            delay(600)
            actions.saveComment(photo.id, comment)
        }
    }
    BackHandler(enabled = choosing) { choosing = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = minOf(maxWidth * 0.9f, 360.dp)
        LazyColumn(
            Modifier.widthIn(max = 920.dp).fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                    PhotoImage(store, photo.id, preview = true, Modifier.fillMaxWidth().heightIn(max = 340.dp).aspectRatio(4f / 3).clickable(onClick = onFullScreen))
                }
            }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("Комментарий", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        BasicTextField(
                            value = comment,
                            onValueChange = { comment = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                            enabled = actions.enabled,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner ->
                                Box {
                                    if (comment.isEmpty()) Text("Добавить комментарий", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    inner()
                                }
                            },
                        )
                    }
                }
            }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    DataRow(
                        label = "Чертёж",
                        value = selected.joinToString(", ") { it.title },
                        placeholder = if (drawings.isEmpty()) "Нет доступных чертежей" else "Выбрать",
                        onClick = { if (drawings.isNotEmpty() && actions.enabled) choosing = true },
                    )
                }
            }
            if (actions.error != null) item { PhotoStatus(actions.error, working = false) }
            item {
                TextButton(
                    onClick = {
                        pendingDeletion = true
                        scope.launch {
                            val result = snackbar.showSnackbar("Удалить фотографию?", "Отменить", duration = SnackbarDuration.Long)
                            if (result == SnackbarResult.Dismissed) actions.delete(photo.id)
                            pendingDeletion = false
                        }
                    },
                    enabled = actions.enabled && !pendingDeletion,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Удалить фото") }
            }
        }
        if (choosing) {
            Surface(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(panelWidth),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Выбрать чертёж", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton({ choosing = false }) {
                            Icon(painterResource(R.drawable.ic_close), "Закрыть выбор чертежа")
                        }
                    }
                    HorizontalDivider()
                    LazyColumn {
                        items(drawings, key = { it.id }) { drawing ->
                            ListItem(
                                headlineContent = { Text(drawing.title) },
                                modifier = Modifier.fillMaxWidth().clickable {
                                    choosing = false
                                    if (order != null) actions.changeLinks(photo.id) {
                                        it.selectDrawing(order.id, drawing.id)
                                    }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun FullScreenPhoto(store: PhotoStore, id: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        PhotoImage(store, id, preview = true, Modifier.fillMaxSize())
        TextButton(
            onClose,
            Modifier.align(Alignment.TopStart).statusBarsPadding(),
            colors = ButtonDefaults.textButtonColors(contentColor = androidx.compose.ui.graphics.Color.White),
        ) { Text("‹ Назад") }
    }
}

@Composable
private fun PhotoStatus(error: String?, working: Boolean) {
    if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun PhotoImage(store: PhotoStore, id: String, preview: Boolean, modifier: Modifier) {
    val bitmap by produceState<Bitmap?>(null, store, id, preview) {
        value = withContext(Dispatchers.IO) {
            try {
                store.thumbnail(id, preview)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    val image = bitmap
    if (image != null) {
        Image(image.asImageBitmap(), "Снимок", modifier, contentScale = if (preview) ContentScale.Fit else ContentScale.Crop)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_photo_camera), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val photoDateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm")

private fun photoDate(photo: OrderPhoto): String =
    photoDateFormat.format(Instant.ofEpochMilli(photo.createdAt).atZone(ZoneId.systemDefault()))
