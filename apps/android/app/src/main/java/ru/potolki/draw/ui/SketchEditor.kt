package ru.potolki.draw.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.potolki.draw.R
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.*
import ru.potolki.draw.measurement.RangefinderController
import ru.potolki.draw.production.*
import ru.potolki.draw.ui.components.*
import ru.potolki.draw.ui.theme.Sizes
import ru.potolki.draw.ui.theme.NumericText
import ru.potolki.draw.ui.theme.PotolkiTheme
import kotlin.math.abs

private enum class Placement { None, Object, Note, Cutout }
private enum class ToolDialog { Template, Replace, Form, FormList, Clear, ObjectType, Object, Seam, Combine, PolygonCutout, Rangefinder }

/** Keys of the tools shown on the rail / bottom bar and in the overflow menu. */
private object ToolKey {
    const val Shape = "shape"
    const val Ruler = "ruler"
    const val Forms = "forms"
    const val Layers = "layers"
    const val Seam = "seam"
    const val Cut = "cut"
    const val Materials = "materials"
    const val Object = "object"
    const val Note = "note"
    const val Pdf = "pdf"
    const val More = "more"
}

/**
 * The ceiling drawing screen. It knows only its own ceiling and the other ceilings of the same
 * order; storing and navigating live one level up, in the order screen.
 */
@Composable
internal fun SketchEditor(
    document: DrawingDocument,
    order: Order,
    client: Client?,
    orderCeilings: List<DrawingDocument>,
    catalog: MaterialCatalog,
    onCatalogSave: (MaterialCatalog) -> Boolean,
    onDocumentChange: (DrawingDocument) -> Unit,
    onMoveToCeiling: (CeilingDestination, DrawingDocument?) -> Boolean,
    onBack: () -> Unit,
) {
    // Keep the connection while replacing the room-specific editor and its input state.
    var receiveDistance by remember { mutableStateOf<(Double) -> Unit>({}) }
    val rangefinder = rememberRangefinder { receiveDistance(it) }
    key(document.id) {
        CeilingSketchEditor(
            document, order, client, orderCeilings, catalog, onCatalogSave, onDocumentChange, onMoveToCeiling, onBack, rangefinder,
            setDistanceReceiver = { receiveDistance = it },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CeilingSketchEditor(
    document: DrawingDocument,
    order: Order,
    client: Client?,
    orderCeilings: List<DrawingDocument>,
    catalog: MaterialCatalog,
    onCatalogSave: (MaterialCatalog) -> Boolean,
    onDocumentChange: (DrawingDocument) -> Unit,
    onMoveToCeiling: (CeilingDestination, DrawingDocument?) -> Boolean,
    onBack: () -> Unit,
    rangefinder: RangefinderController,
    setDistanceReceiver: ((Double) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var history by remember(document.id) { mutableStateOf(DrawingHistory(document)) }
    /** Last state that was explicitly saved; edits stay local until «Сохранить» is pressed. */
    var lastSaved by remember(document.id) { mutableStateOf(document) }
    var leaveConfirm by remember(document.id) { mutableStateOf(false) }
    val doc = history.document
    val dirty = doc != lastSaved
    var selection by remember { mutableStateOf<MeasureSelection?>(null) }
    var choosingDiagonal by remember { mutableStateOf(false) }
    var diagonalStart by remember { mutableStateOf<Int?>(null) }
    var canvasBounds by remember { mutableStateOf<Rect?>(null) }
    var historyControlBounds by remember { mutableStateOf<Rect?>(null) }
    var canvasControlBounds by remember { mutableStateOf<Rect?>(null) }
    var diagonalButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var editorCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun cancelDiagonal() {
        choosingDiagonal = false
        diagonalStart = null
    }
    var showInitial by remember { mutableStateOf(false) }
    var guided by remember { mutableStateOf<GuidedConstruction?>(null) }
    var guidedProblem by remember(guided) { mutableStateOf<String?>(null) }
    var vertex by remember { mutableStateOf<Int?>(null) }
    var edge by remember { mutableStateOf<Int?>(null) }
    var dialog by remember { mutableStateOf<ToolDialog?>(null) }
    var selectingObjectSide by remember { mutableStateOf<Int?>(null) }
    var objectSideSelection by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pendingTemplate by remember { mutableStateOf<DrawingContour?>(null) }
    var place by remember { mutableStateOf(Placement.None) }
    var position by remember { mutableStateOf<Vec2?>(null) }
    var editingObject by remember { mutableStateOf<DrawingObject?>(null) }
    var objectType by remember { mutableStateOf(DrawingObjectKind.SPOTLIGHT) }
    var pendingCopy by remember { mutableStateOf<DrawingObject?>(null) }
    var noteEditorOpen by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }
    var pendingCutout by remember { mutableStateOf<Triple<DrawingEdits.CutoutShape, Double, Double>?>(null) }
    var anglesVisible by remember { mutableStateOf(true) }
    var diagonalsVisible by remember { mutableStateOf(true) }
    var objectsVisible by remember { mutableStateOf(true) }
    var contourLightVisible by remember { mutableStateOf(true) }
    var notesVisible by remember { mutableStateOf(true) }
    var levelsVisible by remember { mutableStateOf(true) }
    var seamsVisible by remember { mutableStateOf(true) }
    var markingVisible by remember { mutableStateOf(true) }
    var dimensionsVisible by remember { mutableStateOf(true) }
    var fit by remember { mutableIntStateOf(0) }
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTablet = configuration.smallestScreenWidthDp >= 600
    var showToolLabels by rememberSaveable { mutableStateOf(isTablet) }
    var zoomRequest by remember { mutableStateOf<Pair<Int, Float>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var cutOpen by remember { mutableStateOf(false) }
    var layersOpen by remember { mutableStateOf(false) }
    var ellipseEditorOpen by remember { mutableStateOf(false) }
    var ellipseTargetId by remember { mutableStateOf<String?>(null) }
    var materialsOpen by rememberSaveable { mutableStateOf(false) }
    var materialInitialCategory by remember { mutableStateOf<String?>(null) }
    var sideTab by rememberSaveable { mutableIntStateOf(0) }
    var offerPerimeterProfile by remember { mutableStateOf<Pair<Int, MaterialProduct>?>(null) }
    var materialTarget by rememberSaveable { mutableStateOf("canvas") }
    var copyMaterialSource by remember { mutableStateOf<String?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val base = doc.base
    val points = base?.vertices.orEmpty()
    val closed = base?.closed == true
    val measurements = remember(base, doc.contours) { drawingMeasurements(base, doc.contours) }
    val solved = measurements.solved
    val displayContour = measurements.contour
    val display = displayContour?.vertices.orEmpty()
    val objectWalls = remember(displayContour) { displayContour?.objectWalls().orEmpty() }
    val cutoutLoops = remember(doc.contours) { doc.contours.filter { it.isCutout }.map { it.vertices } }
    val netArea = measurements.areaCm2
    val cutSpec = doc.cutSpec ?: CutSpec()
    val cuttingParameters = remember(cutSpec) { cutSpec.copy(materials = emptyList()) }
    val exportReady = measurements.ready
    val productionObjects = remember(doc.objects, objectWalls) { doc.objects.map { it.resolveObjectWall(objectWalls).resolveReferences(objectWalls) } }
    val cutResult = remember(exportReady, display, cutoutLoops, cuttingParameters, productionObjects) {
        if (exportReady) calculateCut(display, cutoutLoops, cuttingParameters, productionObjects) else CutResult()
    }
    val installation = remember(cuttingParameters, doc.levels, productionObjects, doc.contours, doc.euroKraabMarks) {
        buildList {
            addAll(installationIssues(cutSpec, doc.levels.map { it.heightCm }, productionObjects)
                .filterNot { it.objectId == null && !it.contour && it.message == "Выберите профиль" })
            if (doc.contours.any { it.closed && !it.isCutout }) {
                add(InstallationIssue("Вынесите отдельный контур в свой потолок", contour = true))
            }
            if (doc.euroKraabMarks.any { it.compensationCm != 0.0 }) {
                add(InstallationIssue("Проверьте поправку ЕвроKraab на чертеже", contour = true))
            }
        }
    }
    val cutReady = cutResult.plan != null && installation.isEmpty()
    val configuredSeams = remember(display, closed, doc.seamSettings, cutoutLoops, cutResult.plan, cutSpec.fabric) {
        if (cutSpec.fabric != null) return@remember cutResult.plan?.seams.orEmpty().map {
            DrawingSeam(start = it.start, end = it.end)
        }
        val preview = if (closed && doc.seamSettings.offsetsCm.isNotEmpty()) {
            SeamGeometry.preview(display, doc.seamSettings, cutoutLoops)
        } else null
        preview?.segments.orEmpty().map {
            DrawingSeam(start = it.start, end = it.end)
        }
    }
    val outputDocument = remember(doc, configuredSeams, productionObjects) {
        doc.copy(objects = productionObjects, seams = if (cutSpec.fabric != null) configuredSeams else doc.seams + configuredSeams)
    }
    val count = points.size
    val curvedEdges = base?.curvedEdges.orEmpty()
    val constructionNames = remember(base) { base?.constructionVertexNames.orEmpty() }
    val conflict = measurements.conflict
    val measurementIssue = remember(solved) {
        solved?.let { largestMeasurementIssue(it.residuals, it.angleResiduals) }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            message = runCatching {
                val export = outputDocument.copy(objects = productionObjects.map { it.withoutObjectWall() })
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { DrawingPdfExport.write(export, display, it, order, client) }
                "PDF сохранён"
            }.getOrElse { "Не удалось сохранить PDF" }
        }
    }

    fun commit(next: DrawingDocument) {
        // Правки живут в памяти до явного сохранения — автосохранения нет.
        history = history.edit(next.pruneMaterialAssignments(history.document))
    }
    fun save() {
        onDocumentChange(history.document)
        lastSaved = history.document
        message = null
    }
    fun goBack() {
        if (selectingObjectSide != null) { selectingObjectSide = null; message = null; return }
        if (dirty) leaveConfirm = true else onBack()
    }
    fun show(mode: MeasureMode) {
        if (!closed) { message = "Сначала замкните контур касанием вершины A"; return }
        if (curvedEdges.isNotEmpty()) {
            message = "Для правки исходных промеров восстановите контур из истории форм."
            return
        }
        if (mode == MeasureMode.Steps && base?.measuredSides?.size != count) {
            message = "Для пошагового построения сначала введите все стороны"
            return
        }
        if (mode == MeasureMode.Diagonal && count < 4) return
        place = Placement.None
        message = null
        showInitial = false
        guided = null
        if (mode == MeasureMode.Steps) {
            selection = null
            guided = GuidedConstruction(display)
            return
        }
        selection = MeasureSelection(mode, if (mode == MeasureMode.Side) edge ?: 0 else vertex ?: 0).let {
            if (mode == MeasureMode.Diagonal) MeasureSelection(mode) else it
        }
    }
    fun saveContour(contour: DrawingContour) = commit(doc.copy(base = contour))
    fun replaceDrawing(contour: DrawingContour?) {
        commit(doc.replaceDrawingContent(contour))
        pendingTemplate = null
        selection = contour?.takeIf { !it.fixedGeometry }?.let { MeasureSelection(MeasureMode.Side) }
        showInitial = false
        vertex = null
        edge = null
        guided = null
        dialog = null
        place = Placement.None
        pendingCopy = null
        pendingCutout = null
        position = null
        editingObject = null
        message = null
        fit++
    }
    fun applyContourForm(name: String, vertices: List<Vec2>, preliminarySource: Boolean = false, newCurves: Set<Int> = emptySet()) {
        DrawingEdits.validateCutouts(vertices, doc.contours.filter { it.isCutout }.map { it.vertices })
        val original = requireNotNull(base)
        val modified = DrawingContour(
            vertices = vertices,
            closed = true,
            measuredSides = vertices.indices.associateWith { vertices[it].dist(vertices[(it + 1) % vertices.size]) },
            fixedGeometry = true,
            curvedEdges = newCurves + if (name == "Сдвиг стены") original.curvedEdges else carryCurveSegments(display, original.curvedEdges, vertices),
            hasPreliminaryCompensation = original.hasPreliminaryCompensation || name == "АнтиЛинза" || preliminarySource,
        )
        val sameVertexOrder = name == "Сдвиг стены"
        val beforeContour = original.copy(vertices = display)
        val raw = doc.withContourEdit(name, beforeContour, modified, sameVertexOrder = sameVertexOrder)
        val oldWalls = beforeContour.objectWalls()
        val newWalls = modified.objectWalls()
        val remappedObjects = doc.objects.zip(raw.objects).map { (before, after) ->
            remapObjectReferences(before.resolveObjectWall(oldWalls), after, oldWalls, newWalls, sameVertexOrder)
        }
        val wallChanges = doc.objects.zip(remappedObjects).mapNotNull { (before, after) ->
            if (before == after) null else WallAttachmentChange(before, after)
        }
        val updated = raw.copy(objects = remappedObjects, formHistory = raw.formHistory.dropLast(1) + raw.formHistory.last().copy(wallChanges = wallChanges))
        val detached = updated.formHistory.last().wallChanges.count { it.before.wallPlacement != null && it.after.wallPlacement == null }
        val missingReferences = doc.objects.zip(remappedObjects).count { (before, after) ->
            before.attributes.containsKey("referenceWall1") && !after.attributes.containsKey("referenceWall1")
        }
        message = buildList {
            if (detached > 0) add("Объекты без привязки: $detached. Их положение на плане сохранено.")
            if (missingReferences > 0) add("Для объектов ($missingReferences) стороны разметки изменились. Проверьте привязки.")
            if (doc.seamSettings.offsetsCm.isNotEmpty() && updated.seamSettings.offsetsCm.isEmpty()) {
                add("Опора шва исчезла. Выберите новую в разделе «Швы».")
            }
        }.joinToString(" ").ifEmpty { null }
        commit(updated)
        selection = null
        vertex = null
        edge = null
    }
    fun undo(redo: Boolean = false) {
        history = if (redo) history.redo() else history.undo()
        if (doc.base?.id != history.document.base?.id) fit++
        selection = null
        guided = null
        place = Placement.None
        pendingCopy = null
        pendingCutout = null
        vertex = null
        edge = null
        message = null
    }
    fun tapBlank(p: Vec2) {
        when (place) {
            Placement.None -> if (!closed && selection == null && points.size < 60) {
                saveContour((base ?: DrawingContour()).copy(vertices = points + p))
            }
            Placement.Note -> {
                commit(doc.copy(notes = doc.notes + DrawingNote(position = p, text = noteText.trim())))
                noteText = ""
                place = Placement.None
            }
            Placement.Object -> {
                val copy = pendingCopy
                if (place == Placement.Object && copy != null) {
                    val moved = copy.moveObjectTo(p, objectWalls)
                    val pair = moved.referenceWalls(objectWalls)
                    val invalid = closed && (!pointInOrOnContour(moved.position, display) || pair?.let { (a, b) ->
                        listOf(a, b).any { it.offset(moved.position) < -1e-6 || it.along(moved.position) < -1e-6 || it.along(moved.position) > it.lengthCm + 1e-6 }
                    } == true)
                    if (invalid) message = "Проверьте положение относительно выбранных сторон."
                    else {
                        commit(doc.addMaterialObjectCopies(copyMaterialSource, listOf(moved.updateReferenceDistances(objectWalls))))
                        pendingCopy = null
                        place = Placement.None
                        message = null
                    }
                    return
                }
                position = p
                editingObject = null
                dialog = ToolDialog.Object
            }
            Placement.Cutout -> pendingCutout?.let { (kind, a, b) ->
                try {
                    val cutout = DrawingEdits.placeCutout(display, kind, p, a, b, doc.contours.filter { it.isCutout }.map { it.vertices })
                    val curved = if (kind == DrawingEdits.CutoutShape.RECTANGLE) emptySet() else cutout.indices.toSet()
                    commit(doc.copy(contours = doc.contours + DrawingContour(name = "Вырез", vertices = cutout,
                        closed = true, isCutout = true, curvedEdges = curved)))
                    place = Placement.None
                    pendingCutout = null
                    message = null
                } catch (e: IllegalArgumentException) {
                    message = e.message ?: "Нельзя разместить вырез здесь"
                }
            }
        }
    }
    fun measureCommit(item: MeasureSelection, value: Double?, advance: Boolean = true): Boolean {
        val contour = base ?: return false
        if (item.index !in points.indices) return false
        if (item.mode == MeasureMode.Diagonal && value != null) {
            val error = diagonalMeasurementProblem(contour, doc.contours, item.index, item.other, value)
            if (error != null) {
                message = error
                return false
            }
        }
        val next = when (item.mode) {
            MeasureMode.Side -> contour.copy(measuredSides = if (value == null) contour.measuredSides - item.index else contour.measuredSides + (item.index to value))
            MeasureMode.Angle, MeasureMode.Steps -> contour.copy(measuredAngles = if (value == null) contour.measuredAngles - item.index else contour.measuredAngles + (item.index to value))
            MeasureMode.Diagonal -> contour.copy(diagonals = contour.diagonals.filterNot {
                minOf(it.from, it.to) == item.index && maxOf(it.from, it.to) == item.other
            } +
                listOfNotNull(value?.let { Diagonal(item.index, item.other, it) }))
        }
        val updated = if (next != contour) next.copy(fixedGeometry = false) else next
        if (value != null && item.mode != MeasureMode.Diagonal && updated.diagonals.isNotEmpty()) {
            val before = drawingMeasurements(contour, doc.contours).solved
            val after = drawingMeasurements(updated, doc.contours).solved
            if (before != null && after != null &&
                diagonalsMatchConstruction(before.vertices, contour.diagonals) &&
                !diagonalsMatchConstruction(after.vertices, updated.diagonals)) {
                message = "Размер не совпадает с назначенными диагоналями с точностью до 1 см."
                return false
            }
        }
        if (updated != contour) saveContour(updated)
        message = null
        if (advance && value == null) {
            selection = null
            showInitial = false
        }
        return true
    }
    SideEffect {
        setDistanceReceiver { length ->
            val active = selection
            if (active != null && (active.mode == MeasureMode.Side || active.mode == MeasureMode.Diagonal) &&
                (dialog == null || dialog == ToolDialog.Rangefinder) &&
                !drawerState.isOpen && drawerState.targetValue == DrawerValue.Closed
            ) {
                if (dialog == ToolDialog.Rangefinder) dialog = null
                measureCommit(active, length)
            }
        }
    }

    BackHandler {
        when {
            selectingObjectSide != null -> { selectingObjectSide = null; message = null }
            choosingDiagonal -> cancelDiagonal()
            layersOpen -> layersOpen = false
            ellipseEditorOpen -> ellipseEditorOpen = false
            noteEditorOpen -> { noteEditorOpen = false; noteText = "" }
            materialsOpen -> materialsOpen = false
            cutOpen -> cutOpen = false
            selection != null -> { selection = null; showInitial = false }
            place != Placement.None -> { place = Placement.None; pendingCopy = null; pendingCutout = null }
            guided != null -> guided = null
            else -> goBack()
        }
    }

    val status = if (selectingObjectSide != null) message ?: "Выберите сторону $selectingObjectSide на чертеже" else when (place) {
        Placement.Object -> message ?: "Коснитесь места установки объекта"
        Placement.Note -> "Укажите расположение подсказки на чертеже"
        Placement.Cutout -> message ?: "Укажите центр выреза на холсте"
        Placement.None -> message ?: if (choosingDiagonal) "Выберите второй угол для создания диагонали" else solved?.problem ?: if (solved?.selfIntersecting == true) "Контур пересекает себя" else when {
            points.isEmpty() -> "Коснитесь холста, чтобы поставить первую точку"
            !closed && count >= 3 -> "Контур открыт"
            !closed -> "Добавьте следующую вершину"
            !measurements.cutoutsValid -> "После изменения контура проверьте расположение вырезов"
            conflict -> measurementIssue?.let { "Промеры не сходятся\n${it.label(count)}" }
                ?: "Промеры не сходятся"
            !exportReady -> "Не хватает промеров"
            else -> null
        }
    }
    val suggestion = measurements.suggestion
    val cornerCount = if (curvedEdges.isEmpty()) count else points.indices.count { base?.showsAngle(it) == true }

    val visibleObjects = productionObjects.filter { if (it.kind == DrawingObjectKind.CONTOUR_LIGHT) contourLightVisible else objectsVisible }
    val profileMarks = doc.euroKraabMarks.filter { it.contourId == base?.id && it.from in display.indices && it.to in display.indices }
    val objectGraphics = visibleObjects.filter { it.outlineKind == ObjectOutlineKind.ROUND }.map {
        val style = when (it.kind) {
            DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER -> SketchCanvasObjectStyle.Light
            DrawingObjectKind.VENT -> SketchCanvasObjectStyle.Vent
            DrawingObjectKind.PIPE -> SketchCanvasObjectStyle.Pipe
            else -> SketchCanvasObjectStyle.Fixture
        }
        SketchCanvasObject(it.position, objectLabel(it.kind), style, it.diameterCm, it.rotationDeg)
    } + (if (notesVisible) doc.notes.map { SketchCanvasObject(it.position, it.text, SketchCanvasObjectStyle.Note) } else emptyList()) +
        (if (levelsVisible) doc.levels.map { SketchCanvasObject((it.start + it.end) * 0.5, "Перепад ${fmt(it.heightCm)} см", SketchCanvasObjectStyle.Note) } else emptyList()) +
        (if (notesVisible) profileMarks else emptyList()).map { mark ->
            val correction = mark.compensationCm.takeIf { value -> value != 0.0 }
                ?.let { value -> " ${if (value > 0) "+" else "−"}${fmt(abs(value))} см" }.orEmpty()
            SketchCanvasObject(
                (display[mark.from] + display[mark.to]) * 0.5,
                "ЕвроKraab ${vertexName(mark.from)} → ${vertexName(mark.to)}$correction",
                SketchCanvasObjectStyle.Note,
            )
        }
    val objectPaths = visibleObjects.mapNotNull {
        when (it.outlineKind) {
            ObjectOutlineKind.LINE -> if (it.kind == DrawingObjectKind.CONTOUR_LIGHT) {
                contourLightDisplay(it, objectWalls)?.let { line ->
                    SketchCanvasPath(listOf(line.start, line.end), style = SketchCanvasPathStyle.ContourLight, inward = line.inward, wallOffsetCm = line.wallOffsetCm)
                }
            } else it.axisEndpoints().let { (a, b) -> SketchCanvasPath(listOf(a, b), style = SketchCanvasPathStyle.Object) }
            ObjectOutlineKind.RECTANGLE -> SketchCanvasPath(it.outlineVertices(), true, SketchCanvasPathStyle.Object)
            ObjectOutlineKind.ROUND -> null
        }
    }
    val referenceMarks = if (markingVisible) productionObjects.flatMap { obj ->
        val pair = obj.referenceWalls(objectWalls)
        listOfNotNull(pair?.first, pair?.second).map { wall -> SketchReferenceMark(obj.position, perpendicularFoot(wall, obj.position)) }
    } else emptyList()
    val guide = guided

    val drawerScope = rememberCoroutineScope()
    val activeMeasure = selection?.takeIf { it.index in points.indices }
    val selectedCornerForDiagonal = diagonalCreationStart(
        activeMeasure, closed, count, curvedEdges.isNotEmpty(), guide != null, place != Placement.None,
    )
    val ellipseTargets = remember(base, doc.contours) {
        buildList {
            base?.let { contour -> ellipseDimensions(contour)?.let { add(Triple(contour, "", it)) } }
            doc.contours.filter { it.isCutout }.forEachIndexed { index, contour ->
                ellipseDimensions(contour)?.let { add(Triple(contour, "Вырез ${index + 1} · ", it)) }
            }
        }
    }
    val ellipseTarget = ellipseTargets.firstOrNull { it.first.id == ellipseTargetId }
    val panelOpen = ellipseEditorOpen || layersOpen || noteEditorOpen || materialsOpen || cutOpen || (activeMeasure != null && !choosingDiagonal)
    val targets = remember(materialsOpen, doc, displayContour, exportReady, cutResult.plan, configuredSeams) {
        if (materialsOpen) materialTargets(doc, displayContour, exportReady, cutResult.plan, configuredSeams) else emptyList()
    }
    val selectedMaterial = targets.firstOrNull { it.key == materialTarget }

    fun closeMeasurements() {
        selection = null
        showInitial = false
    }

    fun closeContour() {
        if (base == null) return
        saveContour(base.copy(closed = true))
        message = null
        showInitial = false
        selection = MeasureSelection(MeasureMode.Side)
    }

    val canEdit = guided == null && selectingObjectSide == null
    val railTools = listOf(
        ToolItem(ToolKey.Shape, "Фигура", R.drawable.ic_shape, enabled = canEdit),
        ToolItem(ToolKey.Forms, "Формы", R.drawable.ic_forms, enabled = closed && canEdit),
        ToolItem(ToolKey.Layers, "Слои", R.drawable.ic_layers, selected = layersOpen),
        ToolItem(ToolKey.Seam, "Швы", R.drawable.ic_seam, enabled = closed && canEdit),
        ToolItem(ToolKey.Cut, "Раскрой", R.drawable.ic_tag, enabled = canEdit, selected = cutOpen),
        ToolItem(ToolKey.Object, "Объекты", R.drawable.ic_object, enabled = canEdit),
        ToolItem(ToolKey.Note, "Подсказка", R.drawable.ic_note, enabled = canEdit),
        ToolItem(ToolKey.Pdf, "PDF", R.drawable.ic_pdf, enabled = exportReady),
        ToolItem(ToolKey.More, "Ещё", R.drawable.ic_more),
    )
    val bottomTools = listOf(
        ToolItem(ToolKey.Shape, "Фигура", R.drawable.ic_shape, enabled = canEdit),
        ToolItem(ToolKey.Forms, "Формы", R.drawable.ic_forms, enabled = closed && canEdit),
        ToolItem(ToolKey.Layers, "Слои", R.drawable.ic_layers, selected = layersOpen),
        ToolItem(ToolKey.Object, "Объекты", R.drawable.ic_object, enabled = canEdit),
        ToolItem(ToolKey.Cut, "Раскрой", R.drawable.ic_tag, enabled = canEdit, selected = cutOpen),
        ToolItem(ToolKey.More, "Ещё", R.drawable.ic_more),
    )

    fun onTool(key: String) {
        if (selectingObjectSide != null) return
        noteEditorOpen = false
        ellipseEditorOpen = false
        if (key != ToolKey.Layers) layersOpen = false
        if (key != ToolKey.Materials) materialsOpen = false
        if (key != ToolKey.Cut && !(key == ToolKey.Seam && cutSpec.fabric != null)) cutOpen = false
        when (key) {
            ToolKey.Materials -> {
                materialInitialCategory = null
                if (!materialsOpen) {
                    if (base != null && edge != null) materialTarget = "wall:${base.id}:$edge"
                    else if (base != null && vertex != null) materialTarget = "corner:${base.id}:$vertex"
                    closeMeasurements()
                    cancelDiagonal()
                    place = Placement.None
                    pendingCopy = null
                    pendingCutout = null
                }
                materialsOpen = !materialsOpen
            }
            ToolKey.Shape -> dialog = ToolDialog.Template
            ToolKey.Ruler -> if (activeMeasure != null) closeMeasurements() else {
                show(MeasureMode.Side)
                if (selection != null && edge == null && suggestion != null) selection = suggestion
            }
            ToolKey.Forms -> dialog = ToolDialog.Form
            ToolKey.Layers -> {
                closeMeasurements()
                cancelDiagonal()
                place = Placement.None
                layersOpen = !layersOpen
            }
            ToolKey.Seam -> {
                closeMeasurements()
                place = Placement.None
                if (cutSpec.fabric == null) dialog = ToolDialog.Seam else cutOpen = true
            }
            ToolKey.Cut -> {
                closeMeasurements()
                place = Placement.None
                pendingCopy = null
                pendingCutout = null
                cutOpen = !cutOpen
            }
            ToolKey.Object -> { selection = null; pendingCopy = null; place = Placement.None; dialog = ToolDialog.ObjectType }
            ToolKey.Note -> { selection = null; place = Placement.None; noteText = ""; noteEditorOpen = true }
            ToolKey.Pdf -> if (exportReady) pdf.launch(orderPdfFilename(order, client, doc))
            ToolKey.More -> moreOpen = true
        }
    }

    fun onMore(action: String) {
        moreOpen = false
        when (action) {
            "steps" -> show(MeasureMode.Steps)
            "fit" -> fit++
            "pdf" -> if (exportReady) pdf.launch(orderPdfFilename(order, client, doc))
            "clear" -> dialog = ToolDialog.Clear
            "seam" -> onTool(ToolKey.Seam)
            "note" -> onTool(ToolKey.Note)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = selectingObjectSide == null && (orderCeilings.size > 1 || drawerState.isOpen),
        drawerContent = {
            CeilingDrawer(
                open = drawerState.isOpen,
                current = doc,
                currentMeasurements = measurements,
                ceilings = orderCeilings,
                dirty = dirty,
                onClose = { drawerScope.launch { drawerState.close() } },
                onMove = onMoveToCeiling,
                onRename = { title -> commit(history.document.copy(title = title)) },
            )
        },
    ) {
        val canvasContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.onGloballyPositioned { canvasBounds = it.boundsInRoot() }) {
            SketchCanvas(
                    vertices = guide?.points ?: if (selection != null && showInitial) points else display,
                    curvedEdges = curvedEdges,
                    vertexNames = constructionNames,
                    closed = closed, modifier = Modifier.fillMaxSize(),
                    emptyHint = null,
                    sides = (0 until count).map { base?.measuredSides?.get(it) },
                    profileSides = remember(doc) { (0 until count).filter { doc.sideProfile(it) != null }.toSet() },
                    angles = when {
                        selection != null && showInitial && closed -> SketchGeometry.interiorAnglesDeg(points)
                        curvedEdges.isNotEmpty() && displayContour != null -> displayContour.angles.map { it.computedDeg }
                        else -> solved?.interiorAnglesDeg
                    },
                    jointTangents = if (curvedEdges.isEmpty()) emptyMap() else displayContour?.jointTangents.orEmpty(),
                    showAngles = anglesVisible,
                    measuredAngles = base?.measuredAngles.orEmpty(),
                    diagonals = if (diagonalsVisible) base?.diagonals.orEmpty() else emptyList(),
                    objects = objectGraphics,
                    referenceMarks = referenceMarks,
                    materialOutlines = remember(selectedMaterial?.key, doc, displayContour, visibleObjects, configuredSeams) {
                        selectedMaterial?.let { materialOutlines(it.key, doc, displayContour, visibleObjects, configuredSeams) }.orEmpty()
                    },
                    extraContours = doc.contours.map {
                        SketchCanvasPath(it.vertices, it.closed, if (it.isCutout) SketchCanvasPathStyle.Cutout else SketchCanvasPathStyle.Contour)
                    } + objectPaths + (if (levelsVisible) doc.levels.map { SketchCanvasPath(listOf(it.start, it.end)) } else emptyList()) +
                        listOfNotNull(guide?.let { SketchCanvasPath(it.triangle, true, SketchCanvasPathStyle.Guide) }) + (if (seamsVisible) outputDocument.seams else emptyList()).map {
                        SketchCanvasPath(listOf(it.start, it.end), style = SketchCanvasPathStyle.Seam)
                    },
                    selectedVertex = if (materialsOpen) selectedMaterial?.vertexIndex else if (choosingDiagonal) diagonalStart else if (activeMeasure == null) vertex
                        else activeMeasure.takeIf { it.mode == MeasureMode.Angle || it.mode == MeasureMode.Steps }?.index,
                    selectedSide = if (materialsOpen) selectedMaterial?.sideStart else if (activeMeasure == null) edge
                        else activeMeasure.takeIf { it.mode == MeasureMode.Side }?.index,
                    selectedDiagonal = selection?.takeIf { diagonalsVisible && it.mode == MeasureMode.Diagonal }?.let { it.index to it.other },
                    fitKey = fit to panelOpen,
                    zoomRequest = zoomRequest,
                    selectGeometry = selectingObjectSide != null || (place == Placement.None && guide == null && !(materialsOpen && materialInitialCategory in setOf("profiles", "harpoons"))), showDimensions = dimensionsVisible,
                    onNonVertexInteraction = {},
                    onBlankTap = { point ->
                        if (selectingObjectSide != null) message = "Коснитесь прямой стороны чертежа"
                        else if (choosingDiagonal) cancelDiagonal()
                        else if (materialsOpen && materialInitialCategory !in setOf("profiles", "harpoons")) materialTarget = "canvas"
                        else if (!materialsOpen && guided == null) {
                            if (selection != null && place == Placement.None) {
                                selection = null
                                showInitial = false
                                edge = null
                                vertex = null
                                cancelDiagonal()
                            } else tapBlank(point)
                        }
                    },
                    objectAt = { point, maxDistance ->
                        if (selectingObjectSide != null || selection != null || place != Placement.None) null else visibleObjects.minByOrNull { it.hitDistanceCm(point) }
                            ?.takeIf { it.hitDistanceCm(point) <= maxDistance }?.id
                    },
                    onObjectTap = { id ->
                        if (materialsOpen) materialTarget = "object:$id"
                        else visibleObjects.firstOrNull { it.id == id }?.let { hit ->
                            editingObject = hit
                            position = hit.position
                            dialog = ToolDialog.Object
                        }
                    },
                    onObjectDragEnd = { id, delta ->
                        val original = visibleObjects.firstOrNull { it.id == id }
                        if (original != null && !materialsOpen) {
                            val moved = original.moveObjectTo(original.position + delta, objectWalls)
                            val pair = moved.referenceWalls(objectWalls)
                            if (closed && (!pointInOrOnContour(moved.position, display) || pair?.let { (a, b) ->
                                    listOf(a, b).any { it.offset(moved.position) < -1e-6 || it.along(moved.position) < -1e-6 || it.along(moved.position) > it.lengthCm + 1e-6 }
                                } == true)) {
                                message = "Объект должен оставаться внутри контура и с выбранной стороны стен."
                            } else {
                                commit(doc.copy(objects = doc.objects.map { if (it.id == id) moved.updateReferenceDistances(objectWalls) else it }))
                                message = null
                            }
                        }
                    },
                    onVertexTap = { i ->
                        if (selectingObjectSide != null) {
                            message = "Коснитесь стороны между углами"
                        } else if (materialsOpen) {
                            targets.firstOrNull { it.vertexIndex == i }?.let { materialTarget = it.key }
                        } else if (choosingDiagonal) {
                            val first = diagonalStart
                            val target = first?.let { diagonalSelection(count, it, i) }
                            if (target == null) {
                                message = "Выберите второй угол, не соседний с первым"
                            } else {
                                cancelDiagonal()
                                selection = target
                                vertex = null
                                edge = null
                                message = null
                            }
                        } else if (!closed && i == 0 && count >= 3 && base != null) {
                            closeContour()
                        } else {
                            edge = null
                            vertex = i
                            if (closed && base?.showsAngle(i) == true) {
                                showInitial = false
                                selection = MeasureSelection(MeasureMode.Angle, i)
                                message = null
                            }
                        }
                    },
                    onSideTap = { i ->
                        if (selectingObjectSide != null) {
                            if (objectWalls.any { it.index == i }) {
                                objectSideSelection = selectingObjectSide!! to i
                                selectingObjectSide = null
                                message = null
                            } else message = "Выберите прямую сторону"
                        } else {
                        if (choosingDiagonal) cancelDiagonal()
                        if (materialsOpen) {
                            targets.firstOrNull { it.sideStart == i }?.let { materialTarget = it.key }
                        } else if (closed && i !in curvedEdges) {
                            edge = i
                            vertex = null
                            if (selection == null) showInitial = false
                            selection = MeasureSelection(MeasureMode.Side, i)
                            message = null
                        } else { edge = i; vertex = null }
                        }
                    },
                    onDiagonalTap = { from, to ->
                        if (selectingObjectSide != null) message = "Коснитесь прямой стороны чертежа"
                        else if (closed && !materialsOpen) {
                            choosingDiagonal = false
                            diagonalStart = null
                            cutOpen = false
                            edge = null
                            vertex = null
                            show(MeasureMode.Diagonal)
                            if (curvedEdges.isEmpty() && selection?.mode == MeasureMode.Diagonal) {
                                selection = MeasureSelection(MeasureMode.Diagonal, minOf(from, to), maxOf(from, to))
                            }
                        }
                    },
                    onVertexDragEnd = if (selectingObjectSide == null && !materialsOpen && base != null && curvedEdges.isEmpty() && place == Placement.None && selection == null) { i, p ->
                        if (base.canMoveVertex(i)) {
                            saveContour(base.copy(vertices = display.mapIndexed { j, old -> if (i == j) p else old }, fixedGeometry = false))
                        }
                    } else null,
                    canDragVertex = { i -> base?.canMoveVertex(i) == true },
            )
                Column(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier.onGloballyPositioned { historyControlBounds = it.boundsInRoot() },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 2.dp,
                    ) {
                        Row {
                            IconButton(onClick = { cancelDiagonal(); undo() }, enabled = selectingObjectSide == null && history.canUndo) {
                                Icon(painterResource(R.drawable.ic_undo), contentDescription = "Отменить")
                            }
                            IconButton(onClick = { cancelDiagonal(); undo(true) }, enabled = selectingObjectSide == null && history.canRedo) {
                                Icon(painterResource(R.drawable.ic_redo), contentDescription = "Вернуть")
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.onGloballyPositioned { canvasControlBounds = it.boundsInRoot() },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 2.dp,
                    ) {
                        val zoomControls: @Composable () -> Unit = {
                            IconButton({ zoomRequest = ((zoomRequest?.first ?: 0) + 1) to 1.25f }) {
                                Text("+", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "Увеличить масштаб" })
                            }
                            IconButton({ zoomRequest = ((zoomRequest?.first ?: 0) + 1) to (1f / 1.25f) }) {
                                Text("−", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "Уменьшить масштаб" })
                            }
                            IconButton({ fit++ }) {
                                Icon(painterResource(R.drawable.ic_fit), contentDescription = "Вписать чертёж")
                            }
                            if (selectedCornerForDiagonal != null) {
                                IconButton(modifier = Modifier.onGloballyPositioned { diagonalButtonBounds = it.boundsInRoot() }, onClick = {
                                    if (choosingDiagonal) {
                                        cancelDiagonal()
                                    } else {
                                        diagonalStart = selectedCornerForDiagonal
                                        choosingDiagonal = true
                                    }
                                    message = null
                                }) {
                                    Icon(
                                        painterResource(R.drawable.ic_diagonal),
                                        contentDescription = if (choosingDiagonal) "Отменить создание диагонали" else "Создать диагональ",
                                        tint = if (choosingDiagonal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (!isTablet && panelOpen) Row { zoomControls() } else Column { zoomControls() }
                    }
                }
                if (ellipseTargets.isNotEmpty() && !ellipseEditorOpen && !panelOpen && place == Placement.None && !choosingDiagonal) {
                    Column(Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 60.dp).heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                        ellipseTargets.forEach { (contour, prefix, size) ->
                            OutlinedButton(onClick = { ellipseTargetId = contour.id; ellipseEditorOpen = true; message = null }) {
                                Text(prefix + if (abs(size.first - size.second) < 0.001) "Диаметр: ${fmt(size.first)} см · Изменить"
                                    else "Оси: ${fmt(size.first)} × ${fmt(size.second)} см · Изменить")
                            }
                        }
                    }
                }
                if (place == Placement.Note || choosingDiagonal || selectingObjectSide != null || message != null) {
                    status?.let { text ->
                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(0.65f).padding(8.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text, Modifier.weight(1f).padding(12.dp), color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                if (selectingObjectSide != null) TextButton({ selectingObjectSide = null; message = null }) { Text("Отмена") }
                            }
                        }
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 2.dp,
                ) {
                    val openings = doc.contours.count { it.isCutout } + doc.objects.count {
                        it.kind == DrawingObjectKind.CHANDELIER || it.kind == DrawingObjectKind.SPOTLIGHT
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Text("Площадь: ${measurements.areaLabel ?: "—"}", style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        Text("Углы: $cornerCount", style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        Text("Периметр: ${measurements.perimeterLabel ?: "—"}", style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        Text("Вырезы: $openings", style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    }
                }
            }
        }

        val panelContent: @Composable (Modifier) -> Unit = { modifier ->
            if (ellipseEditorOpen && base != null && ellipseTarget != null) {
                val target = ellipseTarget.first
                EllipseSizePanel(modifier, ellipseTarget.third, onClose = { ellipseEditorOpen = false }) { width, height ->
                    val resized = resizeEllipse(target, width, height)
                    if (resized == null) {
                        message = "Проверьте размеры фигуры"
                        false
                    } else {
                        val outer = if (target.id == base.id) resized.vertices else display
                        val holes = doc.contours.filter { it.isCutout }.map { if (it.id == target.id) resized.vertices else it.vertices }
                        runCatching { DrawingEdits.validateCutouts(outer, holes) }
                            .fold(onSuccess = {
                                if (target.id == base.id) saveContour(resized)
                                else commit(doc.copy(contours = doc.contours.map { if (it.id == target.id) resized else it }))
                                ellipseEditorOpen = false; message = null; fit++; true
                            },
                                onFailure = { message = it.message ?: "Проверьте расположение вырезов"; false })
                    }
                }
            } else if (layersOpen) {
                Surface(modifier, color = PotolkiTheme.drawingPanels.panel) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Слои чертежа", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton({ layersOpen = false }) { Text("Закрыть") }
                        }
                        LayerToggle("Размеры", dimensionsVisible) { dimensionsVisible = it }
                        LayerToggle("Углы", anglesVisible) { anglesVisible = it }
                        LayerToggle("Диагонали", diagonalsVisible) { diagonalsVisible = it }
                        LayerToggle("Объекты", objectsVisible) { objectsVisible = it }
                        LayerToggle("Контурная подсветка", contourLightVisible) { contourLightVisible = it }
                        LayerToggle("Подсказки и пометки", notesVisible) { notesVisible = it }
                        LayerToggle("Перепады", levelsVisible) { levelsVisible = it }
                        LayerToggle("Швы", seamsVisible) { seamsVisible = it }
                        LayerToggle("Разметка", markingVisible) { markingVisible = it }
                    }
                }
            } else if (noteEditorOpen) {
                Surface(modifier, color = PotolkiTheme.drawingPanels.panel) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Подсказка", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(noteText, { noteText = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("Текст подсказки") }, colors = aprioriTextFieldColors())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton({ noteEditorOpen = false; noteText = "" }) { Text("Отмена") }
                            Button({ noteEditorOpen = false; place = Placement.Note }, enabled = noteText.isNotBlank(), colors = aprioriButtonColors()) { Text("Указать расположение") }
                        }
                    }
                }
            } else if (materialsOpen && materialInitialCategory in setOf("profiles", "harpoons") && selectedMaterial?.sideStart != null) {
                val category = requireNotNull(materialInitialCategory)
                SideProfilePicker(modifier, doc, catalog, selectedMaterial, category,
                    onConfirm = { updated ->
                        val side = selectedMaterial.sideStart
                        val profile = updated.sideMaterial(side, category)
                        val offer = profile != null && doc.shouldOfferPerimeterMaterial(side, category)
                        commit(updated)
                        materialsOpen = false
                        if (offer && profile != null) offerPerimeterProfile = side to profile
                    },
                    onClose = { materialsOpen = false })
            } else if (materialsOpen) {
                DrawingMaterialsPanel(modifier, doc, catalog, targets, materialTarget, { materialTarget = it }, ::commit,
                    onClose = { materialsOpen = false }, initialCategory = materialInitialCategory)
            } else if (cutOpen) {
                CuttingPanel(
                    modifier, cutSpec, cutResult, exportReady, cutReady, installation, productionObjects,
                    doc.levels, display.firstOrNull(), catalog, doc, ::commit,
                    onUpdate = { commit(doc.copy(cutSpec = it)) },
                    onObjectUpdate = { updated ->
                        commit(doc.copy(objects = doc.objects.map {
                            // Keep source wall-placement coordinates and update the installation data.
                            if (it.id != updated.id) it else {
                                val node = it.copy(
                                    attributes = it.attributes - installationAttributes + updated.attributes.filterKeys { key -> key in installationAttributes },
                                )
                                if (node.kind == DrawingObjectKind.CORNICE) node.withDimensions(node.widthCm, updated.depthCm) else node
                            }
                        }))
                    },
                    onSurvey = {
                        cutOpen = false
                        show(MeasureMode.Side)
                        if (selection != null) selection = measurementIssue?.target ?: suggestion ?: selection
                    },
                    onRecommend = {
                        val finish = cutSpec.fabric?.finish
                        val matching = catalog.fabrics.filter { finish == null || it.finish.equals(finish, ignoreCase = true) }
                        val recommendation = recommendCut(display, cutoutLoops, cutSpec, matching, productionObjects)
                        recommendation?.let { plan ->
                            val product = catalog.materialProducts().firstOrNull { it.category == "fabrics" && it.id == plan.fabric.id }
                            if (product != null) {
                                val assigned = doc.assignMaterial(MaterialTarget("canvas", "Полотно потолка", listOf("fabrics")), product, catalog)
                                commit(assigned.copy(cutSpec = assigned.cutSpec?.copy(manual = null)))
                            }
                        }
                        recommendation != null
                    },
                    onClose = { cutOpen = false },
                )
            } else if (activeMeasure != null) {
                val item = activeMeasure
                val i = item.index
                fun savedValue(target: MeasureSelection): Double? = when (target.mode) {
                    MeasureMode.Side -> base?.measuredSides?.get(target.index)
                    MeasureMode.Diagonal -> base?.diagonals?.firstOrNull {
                        minOf(it.from, it.to) == target.index && maxOf(it.from, it.to) == target.other
                    }?.lengthCm
                    else -> base?.measuredAngles?.get(target.index)
                }
                val previewPoints = if (showInitial) points else display
                val actual = when (item.mode) {
                    MeasureMode.Side -> previewPoints[i].dist(previewPoints[(i + 1) % count])
                    MeasureMode.Diagonal -> previewPoints.getOrNull(item.other)?.let { previewPoints[i].dist(it) }
                    else -> if (showInitial) SketchGeometry.interiorAnglesDeg(points).getOrNull(i) else solved?.interiorAnglesDeg?.getOrNull(i)
                }
                val panelScroll = rememberScrollState()
                key(item.mode, item.index, item.other) {
                    MeasureSheet(
                        item, count, savedValue(item), actual,
                        { measureCommit(item, it) }, { measureCommit(item, it, advance = false) },
                        { closeMeasurements() }, showInitial, choosingDiagonal, diagonalStart,
                        scrollState = panelScroll,
                        error = message.takeIf { item.mode == MeasureMode.Diagonal },
                        scrollWholePanel = !isTablet && landscape,
                        assignedProfile = doc.sideProfile(item.index)?.takeIf { item.mode == MeasureMode.Side }?.let {
                            listOf(it.article, it.name).filter(String::isNotBlank).joinToString(" · ")
                        },
                        assignedHarpoon = doc.sideMaterial(item.index, "harpoons")?.takeIf { item.mode == MeasureMode.Side }?.let {
                            listOf(it.article, it.name).filter(String::isNotBlank).joinToString(" · ")
                        },
                        sideTab = sideTab,
                        onSideTab = { sideTab = it },
                        onClearProfile = { commit(doc.clearSideMaterial(item.index, "profiles")) },
                        onClearHarpoon = { commit(doc.clearSideMaterial(item.index, "harpoons")) },
                        onAssignHarpoon = if (base != null && item.mode == MeasureMode.Side) {
                            {
                                materialTarget = "wall:${base.id}:${item.index}"
                                materialInitialCategory = "harpoons"
                                cutOpen = false
                                materialsOpen = true
                            }
                        } else null,
                        onAssignProfile = if (base != null && item.mode == MeasureMode.Side) {
                            {
                                materialTarget = "wall:${base.id}:${item.index}"
                                materialInitialCategory = "profiles"
                                cutOpen = false
                                materialsOpen = true
                            }
                        } else null,
                        onBreakSide = if (closed && base != null && item.mode == MeasureMode.Side) {
                            {
                                runCatching { openContourAt(doc, base.copy(vertices = display), item.index) }
                                    .onSuccess { opened ->
                                        commit(opened)
                                        selection = null
                                        showInitial = false
                                        edge = null
                                        vertex = null
                                        message = "Сторона удалена. Добавьте точки и замкните контур."
                                    }
                                    .onFailure { message = it.message ?: "Не удалось разорвать контур" }
                            }
                        } else null,
                        modifier = modifier,
                    )
                }
            }
        }

        Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .onGloballyPositioned { editorCoordinates = it }
            .pointerInput(choosingDiagonal) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val touchPosition = editorCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position)
                    if (choosingDiagonal && touchPosition != null) {
                        val onCanvas = canvasBounds?.contains(touchPosition) == true
                        val onOtherControl = historyControlBounds?.contains(touchPosition) == true
                        if (!onCanvas || onOtherControl) cancelDiagonal()
                    }
                }
            }) {
            if (landscape) ToolRail(railTools, { onTool(it) }, separatorsAfter = setOf(6),
                showLabels = showToolLabels, onToggleLabels = { showToolLabels = !showToolLabels }, onBack = { goBack() })
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Surface(color = PotolkiTheme.drawingPanels.header, contentColor = MaterialTheme.colorScheme.onSurface) {
                    Column(Modifier.fillMaxWidth()) {
                        Surface(color = PotolkiTheme.app.brand, contentColor = PotolkiTheme.app.onBrand) {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                            val titleButton: @Composable (Modifier) -> Unit = { modifier ->
                                TextButton(
                                    onClick = { if (selectingObjectSide == null) drawerScope.launch { drawerState.open() } },
                                    modifier = modifier,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.textButtonColors(contentColor = PotolkiTheme.app.onBrand),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Spacer(Modifier.width(20.dp))
                                        Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(doc.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            measurements.readyLabel?.let { label ->
                                                Text(label, style = MaterialTheme.typography.bodySmall, color = PotolkiTheme.app.onBrand)
                                            }
                                        }
                                        Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = "Потолки заказа", modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            val leftControls: @Composable (Modifier) -> Unit = { modifier ->
                                Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                                    if (!landscape) TextButton({ goBack() }, colors = ButtonDefaults.textButtonColors(contentColor = PotolkiTheme.app.onBrand)) { Text("‹ Заказ") }
                                    if (dirty || doc.hasDrawingContent) {
                                        Text(
                                            if (dirty) "Не сохранено" else "Сохранено",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PotolkiTheme.app.onBrand,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (maxWidth >= 560.dp) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    leftControls(Modifier.weight(1f))
                                    titleButton(Modifier.weight(1f))
                                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                                        if (dirty) Button({ save() }, colors = ButtonDefaults.buttonColors(containerColor = PotolkiTheme.app.onBrand, contentColor = PotolkiTheme.app.brand)) { Text("Сохранить") }
                                    }
                                }
                            } else if (!isTablet) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (!landscape) IconButton({ goBack() }) {
                                        Icon(painterResource(R.drawable.ic_chevron_right), "Вернуться в заказ", Modifier.rotate(180f))
                                    }
                                    titleButton(Modifier.weight(1f))
                                    if (dirty) Button(
                                        onClick = { save() },
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = PotolkiTheme.app.onBrand, contentColor = PotolkiTheme.app.brand),
                                    ) { Text("Сохранить") }
                                }
                            } else {
                                Column(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        leftControls(Modifier.weight(1f))
                                        if (dirty) Button({ save() }, colors = ButtonDefaults.buttonColors(containerColor = PotolkiTheme.app.onBrand, contentColor = PotolkiTheme.app.brand)) { Text("Сохранить") }
                                    }
                                    titleButton(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    if (panelOpen && (isTablet && maxWidth >= 640.dp || landscape && maxWidth >= 560.dp)) {
                        val availablePanelHeight = maxHeight
                        val panelWidth = if (cutOpen || materialsOpen) (maxWidth * .36f).coerceIn(300.dp, 380.dp)
                            else (maxWidth * .28f).coerceIn(260.dp, 300.dp)
                        Row(Modifier.fillMaxSize()) {
                            canvasContent(Modifier.weight(1f).fillMaxHeight())
                            VerticalDivider()
                            Box(Modifier.width(panelWidth).fillMaxHeight().background(PotolkiTheme.drawingPanels.panel)) {
                                panelContent(if (cutOpen || materialsOpen) Modifier.fillMaxSize()
                                    else Modifier.fillMaxWidth().heightIn(max = availablePanelHeight))
                            }
                        }
                    } else {
                        val maxPanelHeight = if (isTablet) maxHeight * 0.60f
                            else maxOf(maxHeight * 0.60f, (maxHeight - 170.dp).coerceAtMost(maxHeight * 0.78f))
                        Column(Modifier.fillMaxSize()) {
                            canvasContent(Modifier.weight(1f).fillMaxWidth())
                            if (panelOpen) {
                                HorizontalDivider()
                                panelContent(Modifier.fillMaxWidth().heightIn(max = maxPanelHeight))
                            }
                        }
                    }
                }
                if (!landscape && !panelOpen) BottomToolBar(bottomTools, { onTool(it) })
            }
        }
    }

    offerPerimeterProfile?.let { (side, profile) ->
        AlertDialog(
            onDismissRequest = { offerPerimeterProfile = null },
            title = { Text(if (profile.category == "profiles") "Назначить профиль на весь периметр?" else "Назначить гарпун на весь периметр?") },
            text = { Text("Остальные стороны пока без ${if (profile.category == "profiles") "профиля" else "гарпуна"}. Назначить «${profile.name}» на весь периметр?") },
            confirmButton = {
                TextButton({
                    commit(history.document.assignMaterialToPerimeter(side, profile, catalog))
                    offerPerimeterProfile = null
                }) { Text("Да") }
            },
            dismissButton = { TextButton({ offerPerimeterProfile = null }) { Text("Нет") } },
        )
    }

    if (moreOpen) {
        AlertDialog(
            onDismissRequest = { moreOpen = false },
            title = { Text("Ещё") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (!landscape) {
                        if (!isTablet) {
                            MoreAction("Формы", closed && canEdit) { moreOpen = false; onTool(ToolKey.Forms) }
                            MoreAction("Раскрой", canEdit) { moreOpen = false; onTool(ToolKey.Cut) }
                        }
                        MoreAction("Шов", closed && canEdit) { onMore("seam") }
                        MoreAction("Подсказка", canEdit) { onMore("note") }
                    }
                    MoreAction("Вписать чертёж", true) { onMore("fit") }
                    MoreAction("Очистить чертёж", doc.hasDrawingContent) { onMore("clear") }
                }
            },
            confirmButton = { TextButton({ moreOpen = false }) { Text("Закрыть") } },
        )
    }

    // Выход из редактора с несохранёнными изменениями — спросить подтверждение.
    if (leaveConfirm) {
        AlertDialog(
            onDismissRequest = { leaveConfirm = false },
            title = { Text("Выйти без сохранения?") },
            text = { Text("В чертеже есть несохранённые изменения. Если выйти сейчас, они будут потеряны.") },
            dismissButton = { TextButton({ leaveConfirm = false }) { Text("Отмена") } },
            confirmButton = {
                TextButton({
                    leaveConfirm = false
                    onBack()
                }) { Text("Выйти без сохранения") }
            },
        )
    }

    // Панель пошагового построения.
    if (guide != null) GuidedConstructionPanel(guide, guidedProblem, onAnswer = { accepted ->
        if (!accepted) {
            guided = guide.alternate()
        } else if (guide.hasNext) {
            guided = guide.advance()
        } else {
            if (base != null) {
                val problem = guide.completionProblem(base, cutoutLoops)
                if (problem != null) {
                    guidedProblem = problem
                } else {
                    if (guide.points != display) saveContour(base.copy(vertices = guide.points))
                    guided = null
                }
            }
        }
    }, onBack = { guided = guide.back() }, onCancel = { guided = null })

    when (dialog) {
        ToolDialog.Template -> TemplateDialog({ dialog = null }) { type, a, b ->
            val shape = when (type) {
                "Прямоугольник" -> DrawingForms.rectangle(a, b)
                "Эллипс" -> DrawingForms.ellipse(a, b)
                "Круг" -> DrawingForms.ellipse(a, a)
                else -> DrawingForms.regularPolygon(a.toInt(), b)
            }
            val measured = if (type == "По размеру") emptyMap() else shape.indices.associateWith { shape[it].dist(shape[(it + 1) % shape.size]) }
            val angleMap = if (type == "Прямоугольник") shape.indices.associateWith { 90.0 } else emptyMap()
            val curves = if (type == "Эллипс" || type == "Круг") shape.indices.toSet() else emptySet()
            val template = DrawingContour(vertices = shape, closed = true, measuredSides = measured, measuredAngles = angleMap,
                fixedGeometry = type != "По размеру", curvedEdges = curves)
            if (doc.hasDrawingContent) {
                pendingTemplate = template
                dialog = ToolDialog.Replace
            } else replaceDrawing(template)
        }
        ToolDialog.Replace -> {
            val dismiss: () -> Unit = { pendingTemplate = null; dialog = null }
            AlertDialog(onDismissRequest = dismiss, title = { Text("Заменить чертёж?") },
                text = { Text("Новая фигура заменит текущий контур, вырезы, швы, объекты и заметки. Замену можно отменить в редакторе.") },
                dismissButton = { TextButton(dismiss) { Text("Отмена") } },
                confirmButton = { TextButton({ pendingTemplate?.let(::replaceDrawing) }) { Text("Заменить") } })
        }
        ToolDialog.Form -> FormDialog(count, vertex, edge, constructionNames, curvedEdges, { dialog = null }) { type, index, a, b, end ->
            val shape = when (type) {
                "Дуга стены" -> DrawingForms.bendWall(display, index, a)
                "АнтиЛинза" -> DrawingForms.antiLens(display, index, a, b)
                "Плюс потолок" -> {
                    dialog = ToolDialog.Combine
                    return@FormDialog
                }
                "Вырез многоугольный" -> {
                    dialog = ToolDialog.PolygonCutout
                    return@FormDialog
                }
                "Добавить точку" -> DrawingEdits.insertPoint(display, index, a)
                "Удалить угол" -> DrawingEdits.deleteCorner(display, index)
                "Сдвиг стены" -> DrawingEdits.shiftWall(display, index, a)
                "Уровень" -> {
                    require(end in display.indices && end != index && a > 0) { "Укажите разные вершины и положительную высоту" }
                    val startPoint = display[index]
                    val endPoint = display[end]
                    commit(doc.copy(levels = doc.levels + DrawingLevel(startPoint, endPoint, a)))
                    null
                }
                "ЕвроKraab" -> {
                    require(index in display.indices) { "Выберите сторону контура" }
                    require(a.isFinite()) { "Введите поправку числом" }
                    val endIndex = (index + 1) % display.size
                    commit(doc.copy(euroKraabMarks = doc.euroKraabMarks +
                        EuroKraabMark(requireNotNull(base).id, index, endIndex, compensationCm = a)))
                    null
                }
                "Вырез прямоугольный", "Вырез круглый", "Вырез эллиптический" -> {
                    val kind = when (type) {
                        "Вырез прямоугольный" -> DrawingEdits.CutoutShape.RECTANGLE
                        "Вырез круглый" -> DrawingEdits.CutoutShape.CIRCLE
                        else -> DrawingEdits.CutoutShape.ELLIPSE
                    }
                    require(a > 0 && b > 0) { "Размеры выреза должны быть положительными" }
                    pendingCutout = Triple(kind, a, b)
                    place = Placement.Cutout
                    message = null
                    null
                }
                "Отдельный прямоугольник" -> {
                    val center = display.reduce(Vec2::plus) * (1.0 / display.size)
                    val extra = DrawingForms.rectangle(a, b).map { it + center - Vec2(a / 2, b / 2) }
                    commit(doc.copy(contours = doc.contours + DrawingContour(name = "Доп. форма", vertices = extra, closed = true)))
                    null
                }
                else -> {
                    val operation = when (type) {
                        "Скругление" -> DrawingForms.CornerOperation.ROUND
                        "Срез" -> DrawingForms.CornerOperation.CHAMFER
                        "Вырез" -> DrawingForms.CornerOperation.NOTCH
                        else -> DrawingForms.CornerOperation.EXTENSION
                    }
                    DrawingForms.editCorner(display, index, operation, a, b)
                }
            }
            if (shape != null && shape != display) {
                val added = shape.size - display.size
                val curves = when (type) {
                    "Дуга стены" -> (index..index + added).toSet()
                    "Скругление", "АнтиЛинза" -> (index until index + added).toSet()
                    else -> emptySet()
                }
                applyContourForm(type, shape, newCurves = curves)
            }
            selection = null; vertex = null; edge = null; dialog = null
        }
        ToolDialog.FormList -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Дополнительные контуры и вырезы") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                doc.contours.forEachIndexed { index, contour ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${contour.name} ${index + 1}", Modifier.weight(1f))
                        TextButton({ commit(doc.copy(contours = doc.contours.filterNot { it.id == contour.id })) }) { Text("Удалить") }
                    }
                }
                doc.levels.forEach { level ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Перепад ${fmt(level.heightCm)} см", Modifier.weight(1f))
                        TextButton({ commit(doc.copy(levels = doc.levels.filterNot { it.id == level.id })) }) { Text("Удалить") }
                    }
                }
                doc.euroKraabMarks.forEach { mark ->
                    val application = displayContour?.euroKraabApplications(listOf(mark))?.singleOrNull()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val label = buildString {
                            append("ЕвроKraab ${vertexName(mark.from)} → ${vertexName(mark.to)}")
                            when {
                                mark.contourId != base?.id -> append(" · предыдущий контур")
                                application == null -> append(" · не сторона, поправка не применяется")
                                else -> {
                                    append(": ${fmt(application.nominalCm)} см")
                                    if (mark.compensationCm != 0.0) append(" → ${fmt(application.productionCm)} см для раскроя")
                                    if (!application.withinDocumentedLimit) append(" · длиннее ${fmt(EURO_KRAAB_MAX_SIDE_CM)} см")
                                }
                            }
                        }
                        Text(label, Modifier.weight(1f))
                        TextButton({ commit(doc.copy(euroKraabMarks = doc.euroKraabMarks.filterNot { it.id == mark.id })) }) { Text("Удалить") }
                    }
                }
                doc.formHistory.asReversed().forEachIndexed { index, change ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(change.name, Modifier.weight(1f))
                        TextButton({
                            commit(doc.removeLastContourEdit(change))
                            message = null
                            selection = null
                            vertex = null
                            edge = null
                        }, enabled = index == 0 && base == change.after && runCatching {
                            val restored = SketchGeometry.solve(change.before.vertices, change.before.measuredSides, change.before.diagonals, change.before.measuredAngles)
                            DrawingEdits.validateCutouts(restored.vertices, doc.contours.filter { it.isCutout }.map { it.vertices })
                        }.isSuccess) { Text("Убрать") }
                    }
                }
            }
        }, confirmButton = { TextButton({ dialog = null }) { Text("Готово") } })
        ToolDialog.Clear -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Очистить чертёж?") },
            text = {
                Text("Контур, объекты и заметки будут удалены. Отменить можно кнопкой «Отменить», пока приложение открыто. " +
                    "После перезапуска вернуть состояние поможет «Восстановить предыдущую версию» в списке чертежей.")
            }, dismissButton = { TextButton({ dialog = null }) { Text("Отмена") } },
            confirmButton = { TextButton({ replaceDrawing(null) }) { Text("Очистить") } })
        ToolDialog.ObjectType -> ObjectTypeSheet({ dialog = null }) { kind ->
            objectType = kind
            place = Placement.Object
            dialog = null
        }
        ToolDialog.Object -> position?.let { point ->
            val selected = editingObject
            fun closeObject() { dialog = null; place = Placement.None; editingObject = null; selectingObjectSide = null; objectSideSelection = null }
            DrawingObjectEditorDialog(
                position = point, contour = displayContour, existing = selected, objects = doc.objects, initialKind = objectType,
                selectingSide = selectingObjectSide,
                sideSelection = objectSideSelection,
                onChooseSide = { selectingObjectSide = it; message = null },
                onConsumeSide = { objectSideSelection = null },
                onDismiss = ::closeObject,
                onSave = { edited ->
                    val existing = doc.objects.any { it.id == edited.id }
                    commit(doc.copy(objects = if (existing) doc.objects.map { if (it.id == edited.id) edited else it } else doc.objects + edited))
                    closeObject()
                },
                onCopies = { commit(doc.addMaterialObjectCopies(selected?.id, it)); closeObject() },
                onSaveAll = { commit(doc.copy(objects = doc.objects + it)); closeObject() },
                onDelete = selected?.let { { commit(doc.copy(objects = doc.objects.filterNot { obj -> obj.id == it.id })); closeObject() } },
                onPlaceCopy = { copy -> copyMaterialSource = selected?.id; closeObject(); pendingCopy = copy; place = Placement.Object },
            )
        }
        ToolDialog.Rangefinder -> RangefinderDialog(controller = rangefinder, onDismiss = { dialog = null })
        ToolDialog.Seam -> SeamSettingsDialog(display, doc.seamSettings, cutoutLoops, constructionNames, curvedEdges, netArea, { dialog = null }) {
            commit(doc.copy(seamSettings = it))
            dialog = null
        }
        ToolDialog.Combine, ToolDialog.PolygonCutout -> {
            val cutout = dialog == ToolDialog.PolygonCutout
            CombineCeilingsDialog(orderCeilings.filter { it.id != doc.id }, cutout, { dialog = null }) { source, x, y, angle ->
                val sketch = requireNotNull(source.base)
                val sourceFit = SketchGeometry.solve(sketch.vertices, sketch.measuredSides, sketch.diagonals, sketch.measuredAngles)
                require(sourceFit.problem == null && (sketch.fixedGeometry || sourceFit.remainingDegreesOfFreedom == 0) &&
                    sourceFit.maxResidualCm <= SketchGeometry.TOLERANCE_CM && sourceFit.maxResidualDeg <= SketchGeometry.TOLERANCE_DEG) {
                    "Сначала завершите построение второго потолка"
                }
                require(exportReady) { "Сначала завершите построение текущего потолка" }
                val radians = Math.toRadians(angle)
                val axis = Vec2(kotlin.math.cos(radians), kotlin.math.sin(radians))
                val origin = sourceFit.vertices.first()
                val anchor = display.first() + Vec2(x, y)
                val positioned = sourceFit.vertices.map { point ->
                    val relative = point - origin
                    anchor + Vec2(relative.x * axis.x - relative.y * axis.y, relative.x * axis.y + relative.y * axis.x)
                }
                if (cutout) {
                    DrawingEdits.validateCutouts(display, doc.contours.filter { it.isCutout }.map { it.vertices } + listOf(positioned))
                    val opening = DrawingContour(
                        name = source.title,
                        vertices = positioned,
                        closed = true,
                        isCutout = true,
                        hasPreliminaryCompensation = sketch.hasPreliminaryCompensation,
                        curvedEdges = sketch.curvedEdges,
                    )
                    commit(doc.copy(contours = doc.contours + opening))
                } else {
                    val combined = CeilingUnion.combine(display, positioned)
                    applyContourForm("Плюс потолок", combined, sketch.hasPreliminaryCompensation,
                        carryCurveSegments(positioned, sketch.curvedEdges, combined))
                }
                fit++
                dialog = null
            }
        }
        null -> Unit
    }
}

private fun objectLabel(kind: DrawingObjectKind): String = kind.displayName

@Composable
private fun MoreAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(label, textAlign = androidx.compose.ui.text.style.TextAlign.Start, modifier = Modifier.fillMaxWidth())
    }
}

private fun objectIcon(kind: DrawingObjectKind): Int = when (kind) {
    DrawingObjectKind.SPOTLIGHT -> R.drawable.ic_spotlight
    DrawingObjectKind.CHANDELIER -> R.drawable.ic_chandelier
    DrawingObjectKind.VENT -> R.drawable.ic_vent
    DrawingObjectKind.PIPE -> R.drawable.ic_pipe
    DrawingObjectKind.DOOR -> R.drawable.ic_door
    DrawingObjectKind.WINDOW -> R.drawable.ic_window
    DrawingObjectKind.CORNICE -> R.drawable.ic_cornice
    DrawingObjectKind.LIGHT_LINE -> R.drawable.ic_lightline
    DrawingObjectKind.TRACK -> R.drawable.ic_track
    DrawingObjectKind.PROFILE -> R.drawable.ic_profile
    DrawingObjectKind.CONTOUR_LIGHT -> R.drawable.ic_object
}

private fun formIcon(type: String): Int = when (type) {
    "Скругление" -> R.drawable.ic_form_round
    "Срез" -> R.drawable.ic_form_chamfer
    "Вырез" -> R.drawable.ic_form_notch
    "Выступ" -> R.drawable.ic_form_protrusion
    "Дуга стены" -> R.drawable.ic_form_wall_arc
    "Добавить точку" -> R.drawable.ic_form_point_add
    "Удалить угол" -> R.drawable.ic_form_corner_remove
    "Сдвиг стены" -> R.drawable.ic_form_wall_move
    "Вырез прямоугольный" -> R.drawable.ic_form_cut_rect
    "Вырез круглый" -> R.drawable.ic_form_cut_circle
    "Вырез эллиптический" -> R.drawable.ic_form_cut_ellipse
    "Вырез многоугольный" -> R.drawable.ic_form_cut_polygon
    "Отдельный прямоугольник" -> R.drawable.ic_form_rectangle
    "Уровень" -> R.drawable.ic_form_level
    "Плюс потолок" -> R.drawable.ic_form_plus_ceiling
    "ЕвроKraab" -> R.drawable.ic_form_kraab
    "АнтиЛинза" -> R.drawable.ic_form_antilens
    else -> R.drawable.ic_shape
}

/** Сетка выбора вида объекта (spec §6). */
@Composable
private fun ObjectTypeSheet(close: () -> Unit, onPick: (DrawingObjectKind) -> Unit) {
    val groups = listOf(
        "Свет" to listOf(DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER, DrawingObjectKind.LIGHT_LINE, DrawingObjectKind.TRACK, DrawingObjectKind.CONTOUR_LIGHT),
        "Инженерка" to listOf(DrawingObjectKind.VENT, DrawingObjectKind.PIPE),
        "Проёмы и карниз" to listOf(DrawingObjectKind.DOOR, DrawingObjectKind.WINDOW, DrawingObjectKind.CORNICE),
    )
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Добавить на чертёж") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                groups.forEach { (group, kinds) ->
                    TileGroupLabel(group)
                    kinds.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { kind ->
                                ToolTile(kind.displayName, objectIcon(kind), onClick = { onPick(kind) }, modifier = Modifier.weight(1f))
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Отмена") } },
    )
}

@Composable
private fun CombineCeilingsDialog(drawings: List<DrawingDocument>, cutout: Boolean, close: () -> Unit, combine: (DrawingDocument, Double, Double, Double) -> Unit) {
    val candidates = drawings.filter { it.base?.closed == true }
    var chosen by remember { mutableStateOf(candidates.firstOrNull()?.id) }
    var x by remember { mutableStateOf("0") }
    var y by remember { mutableStateOf("0") }
    var angle by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf<String?>(null) }
    val source = candidates.firstOrNull { it.id == chosen }
    AlertDialog(onDismissRequest = close, title = { Text(if (cutout) "Вырез многоугольный" else "Плюс потолок") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (candidates.isEmpty()) Text("Нет другого замкнутого контура")
            else {
                candidates.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = item.id == chosen, onClick = { chosen = item.id }, role = Role.RadioButton).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(item.id == chosen, onClick = null)
                        Text(item.title, Modifier.padding(start = 8.dp))
                    }
                }
                Text("Укажите положение вершины A выбранного чертежа относительно вершины A текущего потолка.")
                NumericField(x, { x = it }, "Смещение X, см")
                NumericField(y, { y = it }, "Смещение Y, см")
                NumericField(angle, { angle = it }, "Поворот, °")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, dismissButton = { TextButton(close) { Text("Отмена") } }, confirmButton = {
        Button({
            val dx = x.number(); val dy = y.number(); val rotation = angle.number()
            if (source != null && dx != null && dy != null && rotation != null) {
                try { combine(source, dx, dy, rotation) } catch (e: IllegalArgumentException) { error = e.message ?: "Объединение невозможно" }
            } else error = "Проверьте положение второго потолка"
        }, enabled = source != null, colors = aprioriButtonColors()) { Text(if (cutout) "Создать вырез" else "Объединить") }
    })
}

@Composable
private fun LayerToggle(name: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null)
        Text(name)
    }
}

@Composable
private fun EllipseSizePanel(modifier: Modifier, dimensions: Pair<Double, Double>, onClose: () -> Unit, onApply: (Double, Double) -> Boolean) {
    val circle = abs(dimensions.first - dimensions.second) < 0.001
    var width by remember(dimensions) { mutableStateOf(dimensions.first.toString()) }
    var height by remember(dimensions) { mutableStateOf(dimensions.second.toString()) }
    val a = width.number()
    val b = if (circle) a else height.number()
    Surface(modifier, color = PotolkiTheme.drawingPanels.panel) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (circle) "Размер круга" else "Размер эллипса", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClose) { Text("Закрыть") }
            }
            NumericField(width, { width = it }, if (circle) "Диаметр, см" else "Ширина, см")
            if (!circle) NumericField(height, { height = it }, "Длина, см")
            Button({ if (a != null && b != null) onApply(a, b) }, enabled = a != null && a > 0 && b != null && b > 0, colors = aprioriButtonColors()) { Text("Применить") }
        }
    }
}

@Composable
private fun TemplateDialog(close: () -> Unit, create: (String, Double, Double) -> Unit) {
    val types = listOf("Прямоугольник", "Эллипс", "Круг", "По размеру")
    var type by remember { mutableStateOf("Прямоугольник") }
    var first by remember(type) { mutableStateOf(if (type == "По размеру") "4" else "") }
    var second by remember(type) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text("Фигура") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Column {
                types.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { t ->
                            val icon = when (t) {
                                "Прямоугольник" -> R.drawable.ic_form_rectangle
                                "Эллипс" -> R.drawable.ic_template_ellipse
                                "Круг" -> R.drawable.ic_template_circle
                                else -> R.drawable.ic_template_polygon
                            }
                            ToolTile(t, icon, selected = type == t, onClick = { type = t; error = null }, modifier = Modifier.weight(1f))
                        }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            NumericField(first, { first = it }, when (type) {
                "По размеру" -> "Число углов"
                "Круг" -> "Диаметр, см"
                else -> "Ширина, см"
            })
            if (type == "Прямоугольник" || type == "Эллипс") NumericField(second, { second = it }, "Длина, см")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, dismissButton = { TextButton(close) { Text("Отмена") } }, confirmButton = {
        Button({
            val a = first.number()
            val b = when (type) {
                "По размеру" -> 100.0
                "Круг" -> a
                else -> second.number()
            }
            if (a == null || b == null || a <= 0 || b <= 0 || (type == "По размеру" && (a !in 3.0..36.0 || a != a.toInt().toDouble()))) {
                error = "Проверьте размеры и число углов"
            } else try { create(type, a, b) } catch (e: IllegalArgumentException) { error = e.message ?: "Фигура не построена" }
        }, colors = aprioriButtonColors()) { Text("Построить") }
    })
}

@Composable
private fun FormDialog(count: Int, vertex: Int?, edge: Int?, vertexNames: Map<Int, String>, curvedEdges: Set<Int>, close: () -> Unit, apply: (String, Int, Double, Double, Int) -> Unit) {
    val types = listOf("Скругление", "Срез", "Вырез", "Выступ", "Дуга стены", "Добавить точку", "Удалить угол", "Сдвиг стены",
        "Вырез прямоугольный", "Вырез круглый", "Вырез эллиптический", "Вырез многоугольный", "Отдельный прямоугольник", "Уровень", "Плюс потолок", "ЕвроKraab", "АнтиЛинза")
    var type by remember { mutableStateOf(types.first()) }
    val anchoredToWall = type in listOf("Дуга стены", "Добавить точку", "Сдвиг стены", "ЕвроKraab")
    val anchors = if (anchoredToWall) (0 until count).filterNot { it in curvedEdges } else vertexNames.keys.sorted()
    var index by remember(type) { mutableIntStateOf((if (anchoredToWall) edge else vertex)?.takeIf { it in anchors } ?: anchors.firstOrNull() ?: -1) }
    var end by remember(type) { mutableIntStateOf(2.takeIf { it in anchors && it != index } ?: anchors.firstOrNull { it != index } ?: -1) }
    var first by remember(type) { mutableStateOf(if (type == "АнтиЛинза") "50" else "20") }
    var second by remember(type) { mutableStateOf(if (type == "АнтиЛинза") "10" else "20") }
    var error by remember { mutableStateOf<String?>(null) }
    val standalone = type in listOf("Отдельный прямоугольник", "Плюс потолок") || type.startsWith("Вырез ")
    val needsDimensions = type !in listOf("Удалить угол", "Плюс потолок", "Вырез многоугольный")
    val two = needsDimensions && ((standalone && type != "Вырез круглый") || type in listOf("Вырез", "Выступ", "Срез", "АнтиЛинза"))
    AlertDialog(onDismissRequest = close, title = { Text("Дополнительная форма") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            types.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { t ->
                        ToolTile(t, formIcon(t), selected = type == t, onClick = { type = t; error = null }, modifier = Modifier.weight(1f))
                    }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (!standalone) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                anchors.forEach { i -> FilterChip(index == i, { index = i }, { Text(if (anchoredToWall) "${vertexNames[i]}–${vertexNames[(i + 1) % count]}" else vertexNames.getValue(i)) }) }
            }
            if (type == "Уровень") {
                Text("Конец линии перепада")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    anchors.forEach { i -> FilterChip(end == i, { end = i }, { Text(vertexNames.getValue(i)) }, enabled = i != index) }
                }
            }
            if (needsDimensions) NumericField(first, { first = it }, when (type) {
                "Дуга стены" -> "Стрела дуги со знаком, см"
                "Скругление" -> "Радиус, см"
                "Сдвиг стены" -> "Смещение внутрь (+) или наружу (−), см"
                "Добавить точку" -> "Расстояние от начала стены, см"
                "Вырез круглый" -> "Диаметр, см"
                "Вырез прямоугольный", "Вырез эллиптический", "Отдельный прямоугольник" -> "Ширина, см"
                "Уровень" -> "Высота перепада, см"
                "АнтиЛинза" -> "L1 · захват по сторонам, см"
                "ЕвроKraab" -> "Поправка к длине стороны, см"
                else -> "Размер A, см"
            })
            if (two) NumericField(second, { second = it }, when (type) {
                "АнтиЛинза" -> "L2 · глубина от хорды, см"
                "Вырез прямоугольный", "Вырез эллиптический", "Отдельный прямоугольник" -> "Длина, см"
                else -> "Размер B, см"
            })
            if (type == "АнтиЛинза") Text("Предварительная геометрия. Для раскроя требуется сверка с эталоном.")
            if (type == "ЕвроKraab") Text(
                "Поправка войдёт в длину стороны для раскроя, контур помещения не меняется. " +
                    "Автоматически применяется к сторонам до ${fmt(EURO_KRAAB_MAX_SIDE_CM)} см; величину поправки задаёт цех.",
                style = MaterialTheme.typography.bodySmall,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, dismissButton = { TextButton(close) { Text("Отмена") } }, confirmButton = {
        Button({
            val a = if (needsDimensions) first.number() else 0.0; val b = if (two) second.number() else a
            if (a == null || b == null) error = "Введите размеры"
            else try { apply(type, index, a, b, end) } catch (e: IllegalArgumentException) { error = e.message ?: "Фигура не построена" }
        }, enabled = standalone || index in anchors, colors = aprioriButtonColors()) { Text("Применить") }
    })
}

@Composable
private fun TextEntryDialog(title: String, label: String, close: () -> Unit, save: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = {
        OutlinedTextField(value, { value = it.take(160) }, label = { Text(label) }, colors = aprioriTextFieldColors())
    }, dismissButton = { TextButton(close) { Text("Отмена") } }, confirmButton = {
        Button({ save(value.trim()) }, enabled = value.isNotBlank(), colors = aprioriButtonColors()) { Text("Добавить") }
    })
}

@Composable
private fun NumericField(value: String, set: (String) -> Unit, label: String) {
    OutlinedTextField(value, { set(it.take(12)) }, Modifier.fillMaxWidth(), label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, colors = aprioriTextFieldColors())
}

private fun String.number() = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
