package ru.potolki.draw.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.geometry.CORNICE_DROP_ATTRIBUTE
import ru.potolki.draw.geometry.DOOR_OPENING_ATTRIBUTE
import ru.potolki.draw.geometry.LIGHT_COLOR_ATTRIBUTE
import ru.potolki.draw.geometry.ObjectOutlineKind
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.bearingToClosestVertex
import ru.potolki.draw.geometry.copyForPlacement
import ru.potolki.draw.geometry.depthCm
import ru.potolki.draw.geometry.fitsWallSeries
import ru.potolki.draw.geometry.followsWholeWall
import ru.potolki.draw.geometry.isWallOpening
import ru.potolki.draw.geometry.nearestObjectWall
import ru.potolki.draw.geometry.objectShape
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.offsetCopies
import ru.potolki.draw.geometry.onWall
import ru.potolki.draw.geometry.onWholeWall
import ru.potolki.draw.geometry.prefersWall
import ru.potolki.draw.geometry.wallPlacement
import ru.potolki.draw.geometry.wallSeries
import ru.potolki.draw.geometry.widthCm
import ru.potolki.draw.geometry.withDimensions
import ru.potolki.draw.geometry.withoutObjectWall
import kotlin.math.abs
import kotlin.math.min

val DrawingObjectKind.displayName: String get() = when (this) {
    DrawingObjectKind.SPOTLIGHT -> "Точечный свет"
    DrawingObjectKind.CHANDELIER -> "Люстра"
    DrawingObjectKind.VENT -> "Вентиляция"
    DrawingObjectKind.PIPE -> "Труба"
    DrawingObjectKind.DOOR -> "Дверь"
    DrawingObjectKind.WINDOW -> "Окно"
    DrawingObjectKind.CORNICE -> "Карниз"
    DrawingObjectKind.LIGHT_LINE -> "Световая линия"
    DrawingObjectKind.TRACK -> "Трековое освещение"
    DrawingObjectKind.PROFILE -> "Профиль"
    DrawingObjectKind.CONTOUR_LIGHT -> "Контурная подсветка"
}

private val objectKinds = listOf(
    DrawingObjectKind.DOOR, DrawingObjectKind.WINDOW, DrawingObjectKind.CORNICE,
    DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER, DrawingObjectKind.LIGHT_LINE,
    DrawingObjectKind.TRACK, DrawingObjectKind.CONTOUR_LIGHT, DrawingObjectKind.PROFILE,
    DrawingObjectKind.VENT, DrawingObjectKind.PIPE
)

private val doorOpenings = linkedMapOf(
    "INWARD_LEFT" to "Внутрь, петли слева",
    "INWARD_RIGHT" to "Внутрь, петли справа",
    "OUTWARD_LEFT" to "Наружу, петли слева",
    "OUTWARD_RIGHT" to "Наружу, петли справа"
)

private val lightColors = linkedMapOf(
    "#E8A73D" to "Тёплый белый",
    "#D8EAF2" to "Холодный белый",
    "#E77869" to "Красный",
    "#68C99E" to "Зелёный",
    "#669EF6" to "Синий"
)

private enum class ObjectEditorPage { PARAMETERS, COPIES }
private const val DIMENSION_PRECISION_CM = 0.001

@Composable
fun DrawingObjectEditorDialog(
    position: Vec2,
    contour: DrawingContour?,
    existing: DrawingObject? = null,
    onDismiss: () -> Unit,
    onSave: (DrawingObject) -> Unit,
    onCopies: (List<DrawingObject>) -> Unit = {},
    onDelete: (() -> Unit)? = null,
    objects: List<DrawingObject> = emptyList(),
    onSaveAll: ((List<DrawingObject>) -> Unit)? = null,
    onPlaceCopy: ((DrawingObject) -> Unit)? = null,
    initialKind: DrawingObjectKind = DrawingObjectKind.SPOTLIGHT
) {
    val walls = remember(contour) { contour?.objectWalls().orEmpty() }
    val seed = remember(existing, position, initialKind) {
        existing ?: DrawingObject(kind = initialKind, position = position, diameterCm = initialKind.objectShape.widthCm)
    }
    val placement = seed.wallPlacement
    val nearest = walls.nearestObjectWall(seed.position)
    val seedWall = walls.firstOrNull { it.index == placement?.wallIndex } ?: nearest?.takeIf { seed.kind.prefersWall }
    var kind by remember(seed) { mutableStateOf(seed.kind) }
    var width by remember(seed) {
        mutableStateOf(if (existing == null && seed.kind.followsWholeWall && seedWall != null) seedWall.lengthCm.fieldText()
        else if (existing == null && seed.kind.prefersWall && seedWall != null) min(seed.widthCm, seedWall.lengthCm).fieldText()
        else seed.widthCm.fieldText())
    }
    var depth by remember(seed) { mutableStateOf(seed.depthCm.fieldText()) }
    var angle by remember(seed) { mutableStateOf((placement?.angleDeg ?: seed.rotationDeg).fieldText()) }
    var x by remember(seed) { mutableStateOf(seed.position.x.fieldText()) }
    var y by remember(seed) { mutableStateOf(seed.position.y.fieldText()) }
    var wallIndex by remember(seed, walls) { mutableStateOf(seedWall?.index) }
    var along by remember(seed, walls) {
        val initialAlong = if (seedWall != null && seed.kind.followsWholeWall) seedWall.lengthCm / 2 else seedWall?.along(seed.position)
        mutableStateOf((placement?.alongCm ?: initialAlong ?: 0.0).fieldText())
    }
    var offset by remember(seed, walls) { mutableStateOf((placement?.offsetCm ?: 0.0).fieldText()) }
    var allWalls by remember(seed) { mutableStateOf(false) }
    var color by remember(seed) { mutableStateOf(seed.attributes[LIGHT_COLOR_ATTRIBUTE] ?: lightColors.keys.first()) }
    var opening by remember(seed) { mutableStateOf(seed.attributes[DOOR_OPENING_ATTRIBUTE] ?: doorOpenings.keys.first()) }
    var corniceDrop by remember(seed) { mutableStateOf(seed.attributes[CORNICE_DROP_ATTRIBUTE] ?: "10") }
    var page by remember(seed) { mutableStateOf(ObjectEditorPage.PARAMETERS) }
    var copyCount by remember(seed) { mutableStateOf("1") }
    var copyX by remember(seed) { mutableStateOf("30") }
    var copyY by remember(seed) { mutableStateOf("0") }
    var copyAngle by remember(seed) { mutableStateOf("0") }
    val wall = walls.firstOrNull { it.index == wallIndex }
    val outline = kind.objectShape.outlineKind
    val allowAllWalls = existing == null && kind.followsWholeWall && walls.isNotEmpty() && onSaveAll != null
    val occupiedWallIndices = objects.filter { it.kind == kind }.mapNotNull { it.wallPlacement?.wallIndex }.toSet()
    val freeWalls = walls.filter { it.index !in occupiedWallIndices }
    val isBatch = allWalls && allowAllWalls
    val widthValue = width.objectNumber()?.takeIf { it > 0 }
    val depthValue = if (outline == ObjectOutlineKind.ROUND) widthValue else depth.objectNumber()?.takeIf { it > 0 }
    val angleValue = if (kind.isWallOpening) 0.0 else angle.objectNumber()
    val alongValue = along.objectNumber()
    val offsetValue = offset.objectNumber()
    val xValue = x.objectNumber()
    val yValue = y.objectNumber()
    val dropValue = corniceDrop.objectNumber()?.takeIf { it >= 0 }

    fun toObject(): DrawingObject? {
        val newWidth = if (isBatch) kind.objectShape.widthCm else widthValue ?: return null
        val newDepth = depthValue ?: return null
        val turn = angleValue ?: return null
        val attributes = (seed.attributes - LIGHT_COLOR_ATTRIBUTE - DOOR_OPENING_ATTRIBUTE - CORNICE_DROP_ATTRIBUTE).toMutableMap()
        if (kind == DrawingObjectKind.LIGHT_LINE || kind == DrawingObjectKind.CONTOUR_LIGHT) attributes[LIGHT_COLOR_ATTRIBUTE] = color
        if (kind == DrawingObjectKind.DOOR) attributes[DOOR_OPENING_ATTRIBUTE] = opening
        if (kind == DrawingObjectKind.CORNICE) attributes[CORNICE_DROP_ATTRIBUTE] = (dropValue ?: return null).toString()
        val prepared = seed.copy(kind = kind, rotationDeg = turn, attributes = attributes).withDimensions(newWidth, newDepth)
        if (isBatch) return prepared.takeIf { freeWalls.isNotEmpty() && offsetValue != null }
        if (wall != null) {
            if (kind.prefersWall && newWidth > wall.lengthCm + DIMENSION_PRECISION_CM) return null
            val inset = if (kind.isWallOpening) 0.0 else offsetValue ?: return null
            val centerAlong = alongValue ?: return null
            if (kind.followsWholeWall && abs(newWidth - wall.lengthCm) < DIMENSION_PRECISION_CM && abs(turn) < Vec2.EPS) {
                return prepared.onWholeWall(wall, inset)
            }
            return prepared.onWall(wall, centerAlong, inset, turn)
        }
        if (kind.prefersWall) return null
        return prepared.withoutObjectWall().copy(position = Vec2(xValue ?: return null, yValue ?: return null))
    }

    val draft = toObject()
    val seriesCount = copyCount.toIntOrNull()?.takeIf { it in 1..50 }
    val seriesStep = copyX.objectNumber()?.let { dx -> copyY.objectNumber()?.let { dy -> Vec2(dx, dy) } }
    val seriesAngle = if (kind.isWallOpening) 0.0 else copyAngle.objectNumber()
    val usesWallSeries = kind.prefersWall && wall != null
    val wallStep = copyX.objectNumber()
    val fitsWallSeries = draft != null && wall != null && seriesCount != null && wallStep != null &&
        draft.fitsWallSeries(wall, seriesCount, wallStep)
    val canCopy = draft != null && seriesCount != null && seriesAngle != null && if (usesWallSeries) {
        fitsWallSeries
    } else seriesStep != null && (seriesStep.length() > Vec2.EPS || abs(seriesAngle) > Vec2.EPS)

    AlertDialog(
        onDismissRequest = { if (page == ObjectEditorPage.COPIES) page = ObjectEditorPage.PARAMETERS else onDismiss() },
        title = { Text(if (page == ObjectEditorPage.COPIES) "Копия · ${kind.displayName}" else if (existing == null) "Добавить объект" else kind.displayName) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (page == ObjectEditorPage.COPIES) {
                    if (onPlaceCopy != null) {
                        OutlinedButton(onClick = { draft?.copyForPlacement()?.let(onPlaceCopy) }, enabled = draft != null) {
                            Text("Разместить копию на чертеже")
                        }
                    }
                    Text("Серия со смещением", style = MaterialTheme.typography.titleSmall)
                    ObjectNumberField("Количество копий", copyCount, { copyCount = it }, keyboard = KeyboardType.Number)
                    if (usesWallSeries) {
                        ObjectNumberField("Шаг вдоль стены, см", copyX, { copyX = it }, signed = true)
                        if (!fitsWallSeries) Text("Копии не помещаются на выбранной стене.")
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ObjectNumberField("Шаг X, см", copyX, { copyX = it }, Modifier.weight(1f), signed = true)
                            ObjectNumberField("Шаг Y, см", copyY, { copyY = it }, Modifier.weight(1f), signed = true)
                        }
                    }
                    if (!kind.isWallOpening) ObjectNumberField("Поворот на шаг, °", copyAngle, { copyAngle = it }, signed = true)
                } else {
                    ObjectMenu("Тип", kind.displayName, objectKinds, { it.displayName }) { next ->
                        if (next == kind) return@ObjectMenu
                        kind = next
                        val nextWall = if (next.prefersWall) wall ?: nearest else wall
                        wallIndex = nextWall?.index
                        if (nextWall != null) {
                            along = (if (next.followsWholeWall) nextWall.lengthCm / 2 else nextWall.along(seed.position)).fieldText()
                            offset = "0"
                            angle = "0"
                        }
                        width = when {
                            nextWall != null && next.followsWholeWall -> nextWall.lengthCm
                            nextWall != null && next.prefersWall -> min(next.objectShape.widthCm, nextWall.lengthCm)
                            else -> next.objectShape.widthCm
                        }.fieldText()
                        depth = next.objectShape.depthCm.fieldText()
                        allWalls = false
                    }
                    if (allowAllWalls) {
                        ObjectMenu("Размещение", if (isBatch) "На все свободные стены" else "На одну стену",
                            listOf(false, true), { if (it) "На все свободные стены" else "На одну стену" }) { allWalls = it }
                    }
                    if (!isBatch && walls.isNotEmpty()) {
                        val wallOptions = if (kind.prefersWall) walls.map { it.index } else listOf(null) + walls.map { it.index }
                        fun wallLabel(index: Int?): String = walls.firstOrNull { it.index == index }?.label ?: "Без привязки"
                        ObjectMenu("Стена", wallLabel(wallIndex), wallOptions, ::wallLabel) { index ->
                            val next = walls.firstOrNull { it.index == index }
                            wallIndex = index
                            if (next != null) {
                                along = (if (kind.followsWholeWall) next.lengthCm / 2 else next.along(seed.position)).fieldText()
                                offset = (if (kind.prefersWall) 0.0 else next.offset(seed.position)).fieldText()
                                angle = "0"
                                if (kind.followsWholeWall) width = next.lengthCm.fieldText()
                                else if (kind.prefersWall && (widthValue ?: 0.0) > next.lengthCm) width = next.lengthCm.fieldText()
                            } else {
                                draft?.let { x = it.position.x.fieldText(); y = it.position.y.fieldText(); angle = it.rotationDeg.fieldText() }
                            }
                        }
                    }
                    if (kind.prefersWall && walls.isEmpty()) Text("Добавьте стену, чтобы разместить объект.")
                    if (isBatch) Text(if (freeWalls.isEmpty()) "Свободных стен нет" else "Свободных стен: ${freeWalls.size}")
                    val widthLabel = when {
                        outline == ObjectOutlineKind.ROUND -> "Диаметр, см"
                        kind.isWallOpening -> "Ширина проёма, см"
                        else -> "Длина, см"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isBatch) ObjectNumberField(widthLabel, width, { width = it }, Modifier.weight(1f),
                            error = wall != null && kind.prefersWall && widthValue != null && widthValue > wall.lengthCm + DIMENSION_PRECISION_CM)
                        if (outline != ObjectOutlineKind.ROUND) {
                            ObjectNumberField(if (kind.isWallOpening) "Глубина, см" else "Ширина, см", depth, { depth = it }, Modifier.weight(1f))
                        }
                    }
                    if (kind == DrawingObjectKind.CORNICE) ObjectNumberField("Глубина карниза, см", corniceDrop, { corniceDrop = it })
                    if (kind == DrawingObjectKind.DOOR) ObjectMenu("Открытие", doorOpenings[opening] ?: opening, doorOpenings.keys.toList(), { doorOpenings.getValue(it) }) { opening = it }
                    if (kind == DrawingObjectKind.LIGHT_LINE || kind == DrawingObjectKind.CONTOUR_LIGHT) {
                        ObjectMenu("Цвет", lightColors[color] ?: color, lightColors.keys.toList(), { lightColors.getValue(it) }) { color = it }
                    }
                    if (wall != null || isBatch) {
                        if (!isBatch) ObjectNumberField("Центр от начала стены, см", along, { along = it })
                        if (!kind.isWallOpening) ObjectNumberField("Отступ от стены до центра, см", offset, { offset = it }, signed = true)
                    } else if (!kind.prefersWall) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ObjectNumberField("X, см", x, { x = it }, Modifier.weight(1f), signed = true)
                            ObjectNumberField("Y, см", y, { y = it }, Modifier.weight(1f), signed = true)
                        }
                    }
                    if (!isBatch && !kind.isWallOpening) {
                        ObjectNumberField(if (wall == null) "Поворот, °" else "Поворот от стены, °", angle, { angle = it }, signed = true)
                    }
                    if (wall != null && !kind.isWallOpening && !isBatch) {
                        Row {
                            TextButton(onClick = { angle = "0" }) { Text("Вдоль стены") }
                            val bearing = draft?.let { wall.bearingToClosestVertex(it.position) }
                            TextButton(enabled = bearing != null, onClick = { if (bearing != null) angle = (bearing - wall.angleDeg).fieldText() }) { Text("На угол") }
                        }
                    }
                    if (existing != null) {
                        Row {
                            TextButton(enabled = draft != null, onClick = { page = ObjectEditorPage.COPIES }) { Text("Копия") }
                            if (onDelete != null) TextButton(onClick = onDelete) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (page == ObjectEditorPage.COPIES) {
                Button(enabled = canCopy, onClick = {
                    if (draft != null && seriesCount != null && seriesAngle != null) {
                        if (usesWallSeries && wall != null && wallStep != null) {
                            onCopies(draft.wallSeries(wall, seriesCount, wallStep, seriesAngle))
                        } else if (seriesStep != null) onCopies(draft.offsetCopies(seriesCount, seriesStep, seriesAngle))
                    }
                }, colors = aprioriButtonColors()) { Text("Создать серию") }
            } else {
                Button(enabled = draft != null, onClick = {
                    if (draft != null) {
                        if (isBatch && offsetValue != null) {
                            onSaveAll?.invoke(freeWalls.map { segment ->
                                draft.copyForPlacement().onWholeWall(segment, offsetValue)
                            })
                        } else onSave(draft)
                    }
                }, colors = aprioriButtonColors()) { Text("Готово") }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (page == ObjectEditorPage.COPIES) page = ObjectEditorPage.PARAMETERS else onDismiss() }) {
                Text(if (page == ObjectEditorPage.COPIES) "Назад" else "Отмена")
            }
        }
    )
}

@Composable
private fun <T> ObjectMenu(label: String, current: String, options: List<T>, title: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $current") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(title(option)) }, onClick = { expanded = false; select(option) })
            }
        }
    }
}

@Composable
private fun ObjectNumberField(
    label: String,
    value: String,
    change: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Decimal,
    error: Boolean = false,
    signed: Boolean = false
) {
    OutlinedTextField(value, change, modifier = modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (signed) KeyboardType.Text else keyboard), isError = error, colors = aprioriTextFieldColors())
}

private fun String.objectNumber(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
private fun Double.fieldText(): String = if (isFinite()) {
    java.math.BigDecimal.valueOf(this).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
} else "0"
