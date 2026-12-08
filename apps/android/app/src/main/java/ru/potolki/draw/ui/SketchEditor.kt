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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private enum class Placement { None, Object, Note }
private enum class ToolDialog { Template, Form, FormList, Layers, Clear, ObjectType, Object, Note, Seam, Rangefinder }

/** Keys of the tools shown on the rail / bottom bar and in the overflow menu. */
private object ToolKey {
    const val Shape = "shape"
    const val Ruler = "ruler"
    const val Forms = "forms"
    const val Seam = "seam"
    const val Cut = "cut"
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
    orderCeilings: List<DrawingDocument>,
    catalog: MaterialCatalog,
    onCatalogSave: (MaterialCatalog) -> Boolean,
    onDocumentChange: (DrawingDocument) -> Boolean,
    onMoveToCeiling: (CeilingDestination, DrawingDocument?) -> Boolean,
    onBack: () -> Unit,
) {
    // Keep the connection while replacing the room-specific editor and its input state.
    var receiveDistance by remember { mutableStateOf<(Double) -> Unit>({}) }
    val rangefinder = rememberRangefinder { receiveDistance(it) }
    key(document.id) {
        CeilingSketchEditor(
            document, orderCeilings, catalog, onCatalogSave, onDocumentChange, onMoveToCeiling, onBack, rangefinder,
            setDistanceReceiver = { receiveDistance = it },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CeilingSketchEditor(
    document: DrawingDocument,
    orderCeilings: List<DrawingDocument>,
    catalog: MaterialCatalog,
    onCatalogSave: (MaterialCatalog) -> Boolean,
    onDocumentChange: (DrawingDocument) -> Boolean,
    onMoveToCeiling: (CeilingDestination, DrawingDocument?) -> Boolean,
    onBack: () -> Unit,
    rangefinder: RangefinderController,
    setDistanceReceiver: ((Double) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val drafts = remember { DrawingDrafts(context.applicationContext) }
    var recovered by remember(document.id) { mutableStateOf(drafts.read(document)) }
    var history by remember(document.id) { mutableStateOf(recovered?.let { DrawingHistory(document).edit(it) } ?: DrawingHistory(document)) }
    /** Last state that was explicitly saved; edits stay local until «Сохранить» is pressed. */
    var lastSaved by remember(document.id) { mutableStateOf(document) }
    var leaveConfirm by remember(document.id) { mutableStateOf(false) }
    val doc = history.document
    val dirty = doc != lastSaved
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(doc, lastSaved) {
        if (dirty) {
            kotlinx.coroutines.delay(300)
            val baseAtEdit = lastSaved
            val data = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { drafts.encode(baseAtEdit, doc) }
            if (lastSaved == baseAtEdit && history.document == doc) drafts.put(doc.id, data)
        }
        else drafts.discard(doc.id)
    }
    DisposableEffect(owner, document.id) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && history.document != lastSaved)
                drafts.write(lastSaved, history.document)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var selection by remember { mutableStateOf<MeasureSelection?>(null) }
    var choosingDiagonal by remember { mutableStateOf(false) }
    var diagonalStart by remember { mutableStateOf<Int?>(null) }
    var canvasBounds by remember { mutableStateOf<Rect?>(null) }
    var historyControlBounds by remember { mutableStateOf<Rect?>(null) }
    var canvasControlBounds by remember { mutableStateOf<Rect?>(null) }
    var vertexEditorBounds by remember { mutableStateOf<Rect?>(null) }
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
    var pendingTemplate by remember { mutableStateOf<DrawingContour?>(null) }
    var place by remember { mutableStateOf(Placement.None) }
    var position by remember { mutableStateOf<Vec2?>(null) }
    var editingObject by remember { mutableStateOf<DrawingObject?>(null) }
    var objectType by remember { mutableStateOf(DrawingObjectKind.SPOTLIGHT) }
    var pendingCopy by remember { mutableStateOf<DrawingObject?>(null) }
    var selectFormEnd by remember { mutableStateOf(false) }
    var choosingFormAnchor by remember { mutableStateOf(false) }
    var pendingFormAnchor by remember { mutableStateOf<Int?>(null) }
    var formAnchorPosition by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var formEditing by remember { mutableStateOf<FormEditing?>(null) }
    var formInput by remember { mutableStateOf<FormInput?>(null) }
    var selectedFormId by remember { mutableStateOf<String?>(null) }
    var selectedFormSide by remember { mutableStateOf<Int?>(null) }
    var curveEditor by remember { mutableStateOf<Int?>(null) }
    var materialPicker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var perimeterOffer by remember { mutableStateOf<Pair<Int, MaterialProduct>?>(null) }
    var selectedOutlineEdge by remember { mutableStateOf<Int?>(null) }
    var formProblem by remember { mutableStateOf<String?>(null) }
    var anglesVisible by remember { mutableStateOf(false) }
    var diagonalsVisible by remember { mutableStateOf(true) }
    var objectsVisible by remember { mutableStateOf(true) }
    var dimensionsVisible by remember { mutableStateOf(true) }
    var fit by remember { mutableIntStateOf(0) }
    var showToolLabels by rememberSaveable { mutableStateOf(true) }
    var zoomRequest by remember { mutableStateOf<Pair<Int, Float>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var cutOpen by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val objectSnackbar = remember { SnackbarHostState() }
    val objectPanelOpen = dialog == ToolDialog.ObjectType || dialog == ToolDialog.Object
    var canvasPick by remember(dialog) { mutableStateOf<Vec2?>(null) }
    var choosingPosition by remember(dialog) { mutableStateOf(false) }
    var compactPanel by remember(dialog) { mutableStateOf(false) }
    val formPanelOpen = dialog == ToolDialog.Form || dialog == ToolDialog.FormList
    val templatePanelOpen = dialog == ToolDialog.Template
    val inlinePanelOpen = objectPanelOpen || formPanelOpen || templatePanelOpen || curveEditor != null || materialPicker != null
    fun closeTemplate() {
        pendingTemplate = null
        dialog = null
    }

    fun closeForm(cancel: Boolean = false) {
        choosingFormAnchor = false
        pendingFormAnchor = null
        if (cancel) formEditing?.let { history = it.origin }
        formEditing = null
        formInput = null
        selectedFormId = null
        selectedFormSide = null
        perimeterOffer = null
        selectedOutlineEdge = null
        formProblem = null
        message = null
        dialog = null
    }
    var objectOrigin by remember { mutableStateOf<DrawingHistory?>(null) }
    fun closeObjectPanel() {
        objectOrigin = null
        dialog = null
        editingObject = null
        canvasPick = null
        choosingPosition = false
        place = Placement.None
    }

    fun dismissObjectPanel() {
        objectOrigin?.let { history = it }
        closeObjectPanel()
    }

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
    val exportReady = measurements.ready || measurements.confirmedReady
    val productionObjects = remember(doc.objects, objectWalls) { doc.objects.map { it.resolveObjectWall(objectWalls) } }
    val cutResult = remember(exportReady, display, cutoutLoops, cutSpec, productionObjects) {
        if (exportReady) calculateCut(display, cutoutLoops, cutSpec, productionObjects) else CutResult()
    }
    val installation = remember(cutSpec, doc.levels, productionObjects, doc.contours, doc.euroKraabMarks) {
        buildList {
            addAll(installationIssues(cutSpec, doc.levels.map { it.heightCm }, productionObjects))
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
    val outputDocument = remember(doc, configuredSeams) {
        doc.copy(seams = if (cutSpec.fabric != null) configuredSeams else doc.seams + configuredSeams)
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
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { DrawingPdfExport.write(outputDocument, display, it, if (cutSpec.fabric != null && !cutReady) "Замерный план. Раскрой не подтверждён: " + (cutResult.problem?.label() ?: installation.firstOrNull()?.message.orEmpty()) else null) }
                "PDF сохранён"
            }.getOrElse { "Не удалось сохранить PDF" }
        }
    }

    fun commit(next: DrawingDocument) {
        // Правки живут в памяти до явного сохранения — автосохранения нет.
        objectSnackbar.currentSnackbarData?.dismiss()
        if (formPanelOpen) closeForm()
        history = history.edit(next)
    }
    fun commitMaterial(next: DrawingDocument) {
        objectSnackbar.currentSnackbarData?.dismiss()
        if (formPanelOpen) formEditing = formEditing?.withMaterials(next)
        history = history.edit(next)
    }
    fun save() {
        if (formPanelOpen) closeForm()
        if (objectOrigin != null) closeObjectPanel()
        if (!onDocumentChange(history.document)) {
            message = "Не удалось записать чертёж. Проверьте доступность хранилища и режим просмотра."
            drafts.write(lastSaved, history.document)
            return
        }
        drafts.discard(history.document.id)
        lastSaved = history.document
        message = null
    }
    fun goBack() {
        if (dirty) leaveConfirm = true else onBack()
    }
    fun show(mode: MeasureMode) {
        if (!closed) { message = "Сначала замкните контур касанием вершины A"; return }
        if (curvedEdges.isNotEmpty() && mode != MeasureMode.Diagonal) {
            if (doc.formHistory.isNotEmpty()) {
                dialog = ToolDialog.FormList
                message = null
            } else message = "У этого криволинейного контура нет исходных прямых сторон для ввода промеров."
            return
        }
        if (mode == MeasureMode.Steps && base?.measuredSides?.size != count) {
            message = "Для пошагового построения сначала введите все стороны"
            return
        }
        if (mode == MeasureMode.Diagonal) {
            val contour = base ?: return
            val names = contour.constructionVertexNames.keys
            val first = vertex?.takeIf { drawingDiagonalStart(contour, it, false) != null }
                ?: names.firstOrNull { drawingDiagonalStart(contour, it, false) != null } ?: return
            selection = names.firstNotNullOfOrNull { drawingDiagonalTarget(contour, first, it) }
            showInitial = false
            message = null
            return
        }
        place = Placement.None
        message = null
        showInitial = false
        guided = null
        if (mode == MeasureMode.Steps) {
            selection = null
            guided = GuidedConstruction(display)
            return
        }
        selection = MeasureSelection(mode, if (mode == MeasureMode.Side) edge ?: 0 else vertex ?: 0)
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
        position = null
        editingObject = null
        message = null
        fit++
    }
    fun updateForm(input: FormInput) {
        val edit = formEditing ?: return
        formInput = input
        try {
            val next = edit.apply(input)
            history = next
            formProblem = null
            val change = next.document.formHistory.lastOrNull()?.takeIf {
                it.after != edit.origin.document.formHistory.lastOrNull()?.after && next.document.base?.matchesRecordedShape(it.after) == true
            }
            val detached = change?.wallChanges?.count { it.before.wallPlacement != null && it.after.wallPlacement == null } ?: 0
            message = buildList {
                if (detached > 0) add("Объекты без привязки: $detached. Их положение на плане сохранено.")
                if (edit.origin.document.seamSettings.offsetsCm.isNotEmpty() && next.document.seamSettings.offsetsCm.isEmpty()) {
                    add("Опора шва исчезла. Выберите новую в разделе «Швы».")
                }
            }.joinToString(" ").ifEmpty { null }
        } catch (e: IllegalArgumentException) {
            history = edit.origin
            message = null
            formProblem = e.message ?: "Не удалось построить форму"
        }
    }
    fun addForm(kind: FormKind) {
        val original = displayContour ?: return
        val edit = FormEditing(history, original, exportReady, orderCeilings.filter { it.id != doc.id && it.base?.closed == true })
        formEditing = edit
        selectedFormId = null
        selectFormEnd = false
        updateForm(edit.newInput(kind))
        vertex = null
        edge = null
    }
    var hitContourLineEditor by remember { mutableStateOf<Pair<FormEditing, FormInput>?>(null) }
    var hitFormPoint by remember { mutableStateOf<Vec2?>(null) }
    fun closeCurrentEditor() {
        materialPicker = null
        curveEditor = null
        perimeterOffer = null
        if (formPanelOpen) closeForm(cancel = formProblem != null)
        if (objectPanelOpen) closeObjectPanel()
        if (templatePanelOpen) closeTemplate()
        cutOpen = false
        compactPanel = false
    }

    fun findContourEditor(point: Vec2, tolerance: Double, includeHistory: Boolean): Pair<FormEditing, FormInput>? =
        existingContourLineEditor(history, exportReady, orderCeilings.filter { it.id != doc.id && it.base?.closed == true },
            point, tolerance, display, includeHistory)

    fun openExistingForm(id: String, contourLine: Pair<FormEditing, FormInput>? = hitContourLineEditor, hitPoint: Vec2? = null) {
        fun hitSide(): Int? = if (id == "contourLine" && hitPoint != null && displayContour != null && display.isNotEmpty()) {
            display.indices.minByOrNull { i -> formHitDistance(hitPoint, listOf(display[i], display[(i + 1) % display.size]), false) }
                ?.let { displayContour.materialEdgeStart(it) }
        } else null
        val outline = doc.contours.firstOrNull { "contour:${it.id}" == id }
        val outlineEdge = if (hitPoint != null && outline != null && outline.vertices.size >= 2) {
            val outlinePoints = outline.vertices
            val edgeCount = if (outline.closed) outlinePoints.size else outlinePoints.lastIndex
            (0 until edgeCount).minByOrNull { i ->
                formHitDistance(hitPoint, listOf(outlinePoints[i], outlinePoints[(i + 1) % outlinePoints.size]), false)
            }
        } else null
        if (formPanelOpen && selectedFormId == id) {
            if (id != "contourLine") {
                if (outlineEdge != null) selectedOutlineEdge = outlineEdge
                return
            }
            val active = formEditing?.editedContour
            val target = contourLine?.first?.editedContour
            if (active == target ||
                (formEditing?.origin !== history && target == history.document.formHistory.lastOrNull())) {
                selectedFormSide = hitSide()
                return
            }
        }
        val contour = displayContour ?: return
        val sources = orderCeilings.filter { it.id != doc.id && it.base?.closed == true }
        val editor = when {
            id == "contourLine" -> contourLine
            id.startsWith("contour:") -> outline?.let { existingContourEditor(history, contour, it, exportReady, sources) }
            id.startsWith("level:") -> doc.levels.firstOrNull { it.id == id.removePrefix("level:") }
                ?.let { existingLevelEditor(history, contour, it, exportReady, sources) }
            id.startsWith("kraab:") -> doc.euroKraabMarks.firstOrNull { it.id == id.removePrefix("kraab:") }
                ?.let { existingKraabEditor(history, contour, it, exportReady, sources) }
            else -> null
        }
        if (editor == null && !id.startsWith("contour:") && !id.startsWith("level:") && !id.startsWith("kraab:")) {
            message = "Не удалось открыть форму для редактирования."
            return
        }
        closeCurrentEditor()
        selection = null
        vertex = null
        edge = null
        guided = null
        message = null
        formEditing = editor?.first
        formInput = editor?.second
        selectedFormId = id
        selectedFormSide = hitSide()
        selectedOutlineEdge = outlineEdge
        formProblem = null
        selectFormEnd = false
        dialog = ToolDialog.Form
    }

    fun deleteDrawingElement(label: String, origin: DrawingHistory = history, change: () -> DrawingDocument) {
        val updated = try {
            change()
        } catch (e: IllegalArgumentException) {
            message = e.message ?: "Не удалось удалить элемент"
            return
        }
        objectSnackbar.currentSnackbarData?.dismiss()
        cancelDiagonal()
        if (formPanelOpen) closeForm()
        history = origin.edit(updated)
        selection = null
        showInitial = false
        vertex = null
        edge = null
        message = null
        val afterDeletion = history
        drawerScope.launch {
            val result = objectSnackbar.showSnackbar(label, actionLabel = "Отменить", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed && history === afterDeletion) history = origin
        }
    }

    fun deleteExistingForm(id: String) {
        val origin = formEditing?.origin ?: history
        val original = origin.document
        deleteDrawingElement("Форма удалена", origin) {
            when {
                id == "contourLine" -> {
                    val change = requireNotNull(formEditing?.editedContour) { "Форма больше не найдена на чертеже" }
                    removeDrawingForm(original, requireNotNull(original.base), change)
                }
                id.startsWith("contour:") -> original.copy(contours = original.contours.filterNot { it.id == id.removePrefix("contour:") })
                id.startsWith("level:") -> original.copy(levels = original.levels.filterNot { it.id == id.removePrefix("level:") })
                else -> original.copy(euroKraabMarks = original.euroKraabMarks.filterNot { it.id == id.removePrefix("kraab:") })
            }
        }
    }

    fun undo(redo: Boolean = false) {
        objectSnackbar.currentSnackbarData?.dismiss()
        if (objectPanelOpen) closeObjectPanel()
        cancelDiagonal()
        history = if (redo) history.redo() else history.undo()
        if (doc.base?.id != history.document.base?.id) fit++
        selection = null
        guided = null
        place = Placement.None
        pendingCopy = null
        vertex = null
        edge = null
        message = null
    }
    fun tapBlank(p: Vec2) {
        when (place) {
            Placement.None -> if (!closed && selection == null && points.size < 60) {
                vertex = null
                edge = null
                saveContour((base ?: DrawingContour()).copy(vertices = points + p))
            } else {
                vertex = null
                edge = null
            }
            Placement.Object, Placement.Note -> {
                val copy = pendingCopy
                if (place == Placement.Object && copy != null) {
                    commit(doc.copy(objects = doc.objects + copy.moveObjectTo(p, objectWalls)))
                    pendingCopy = null
                    place = Placement.None
                    return
                }
                position = p
                editingObject = null
                dialog = if (place == Placement.Object) ToolDialog.Object else ToolDialog.Note
                if (dialog == ToolDialog.Object) place = Placement.None
            }

        }
    }
    fun measureCommit(item: MeasureSelection, value: Double?, advance: Boolean = true) {
        val contour = base ?: return
        if (item.index !in points.indices) return
        if (item.mode in listOf(MeasureMode.Angle, MeasureMode.Steps) && !contour.isCorner(item.index)) return
        val next = when (item.mode) {
            MeasureMode.Side -> contour.copy(
                measuredSides = if (value == null) contour.measuredSides - item.index else contour.measuredSides + (item.index to value),
                unconfirmedSides = contour.unconfirmedSides - item.index,
            )
            MeasureMode.Angle, MeasureMode.Steps -> contour.copy(
                measuredAngles = if (value == null) contour.measuredAngles - item.index else contour.measuredAngles + (item.index to value),
                unconfirmedAngles = contour.unconfirmedAngles - item.index,
            )
            MeasureMode.Diagonal -> contour.copy(diagonals = contour.diagonals.filterNot {
                minOf(it.from, it.to) == item.index && maxOf(it.from, it.to) == item.other
            } +
                listOfNotNull(value?.let { Diagonal(item.index, item.other, it) }))
        }
        val updated = if (next != contour && (item.mode != MeasureMode.Diagonal || contour.curvedEdges.isEmpty()))
            next.copy(fixedGeometry = false) else next
        if (updated != contour) saveContour(updated)
        message = null
        if (!advance || !contour.closed) return
        if (value == null) return
        var nextTarget = nextUnmeasured(updated, item)
        if (nextTarget != null && item.mode != MeasureMode.Side && !exportReady &&
            drawingMeasurements(updated, doc.contours).ready
        ) nextTarget = null
        selection = nextTarget
        if (selection == null) showInitial = false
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
            materialPicker != null -> materialPicker = null
            curveEditor != null -> curveEditor = null
            choosingFormAnchor -> { choosingFormAnchor = false; pendingFormAnchor = null }
            choosingPosition -> choosingPosition = false
            formPanelOpen -> closeForm(cancel = formProblem != null)
            objectPanelOpen -> dismissObjectPanel()
            templatePanelOpen -> if (pendingTemplate != null) pendingTemplate = null else closeTemplate()
            choosingDiagonal -> cancelDiagonal()
            cutOpen -> cutOpen = false
            selection != null || vertex != null && place == Placement.None && guided == null -> {
                selection = null
                vertex = null
                showInitial = false
            }
            place != Placement.None -> { place = Placement.None; pendingCopy = null }
            guided != null -> guided = null
            else -> goBack()
        }
    }

    val status = when (place) {
        Placement.Object -> "Коснитесь места установки объекта"
        Placement.Note -> "Коснитесь места для подписи"

        Placement.None -> message ?: solved?.problem ?: if (solved?.selfIntersecting == true) "Контур пересекает себя" else when {
            points.isEmpty() -> "Коснитесь холста, чтобы поставить первую точку"
            !closed && count >= 3 -> "Контур открыт"
            !closed -> "Добавьте следующую вершину"
            !measurements.cutoutsValid -> "После изменения контура проверьте расположение вырезов"
            conflict -> measurementIssue?.let { "Промеры не сходятся\n${it.label(count)}" }
                ?: "Промеры не сходятся"
            !measurements.confirmedReady -> measurements.statusLabel
            else -> null
        }
    }
    val suggestion = measurements.suggestion
    val cornerCount = if (curvedEdges.isEmpty()) count else points.indices.count { base?.isCorner(it) == true }

    val visibleObjects = if (objectsVisible) productionObjects else emptyList()
    var objectPreview by remember(dialog, editingObject, position) { mutableStateOf(emptyList<DrawingObject>()) }
    val canvasObjects = if (objectOrigin != null || objectPreview.isEmpty()) visibleObjects
        else visibleObjects.filterNot { it.id == editingObject?.id } + objectPreview
    val profileMarks = doc.euroKraabMarks.filter { it.contourId == base?.id && it.from in display.indices && it.to in display.indices }
    val objectGraphics = canvasObjects.map {
        val style = when (it.kind) {
            DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER -> SketchCanvasObjectStyle.Light
            DrawingObjectKind.VENT -> SketchCanvasObjectStyle.Vent
            DrawingObjectKind.PIPE -> SketchCanvasObjectStyle.Pipe
            else -> if (it.outlineKind == ObjectOutlineKind.ROUND) SketchCanvasObjectStyle.Fixture else SketchCanvasObjectStyle.Note
        }
        val name = objectLabel(it.kind)
        val size = when (it.outlineKind) {
            ObjectOutlineKind.ROUND -> "Ø ${fmt(it.widthCm)} см"
            ObjectOutlineKind.LINE -> "${fmt(it.widthCm)} см"
            ObjectOutlineKind.RECTANGLE -> "${fmt(it.widthCm)} × ${fmt(it.depthCm)} см"
        }
        SketchCanvasObject(it.position, name.takeIf { style != SketchCanvasObjectStyle.Note }.orEmpty(), style,
            if (it.outlineKind == ObjectOutlineKind.ROUND) it.widthCm else null, it.rotationDeg,
            dimensionLabel = "$name · $size", hit = SketchHit.Object(it.id))
    } + (if (objectsVisible) doc.notes.map { SketchCanvasObject(it.position, it.text, SketchCanvasObjectStyle.Note) } else emptyList()) +
        doc.levels.map { SketchCanvasObject((it.start + it.end) * 0.5, "Перепад ${fmt(it.heightCm)} см", SketchCanvasObjectStyle.Note,
            hit = SketchHit.Form("level:${it.id}")) } +
        profileMarks.map { mark ->
            val correction = mark.compensationCm.takeIf { value -> value != 0.0 }
                ?.let { value -> " ${if (value > 0) "+" else "−"}${fmt(abs(value))} см" }.orEmpty()
            SketchCanvasObject(
                (display[mark.from] + display[mark.to]) * 0.5,
                "ЕвроKraab ${vertexName(mark.from)} → ${vertexName(mark.to)}$correction",
                SketchCanvasObjectStyle.Note,
                hit = SketchHit.Form("kraab:${mark.id}"),
            )
        }
    val objectPaths = canvasObjects.mapNotNull {
        when (it.outlineKind) {
            ObjectOutlineKind.LINE -> it.axisEndpoints().let { (a, b) -> SketchCanvasPath(listOf(a, b), style = SketchCanvasPathStyle.Object) }
            ObjectOutlineKind.RECTANGLE -> SketchCanvasPath(it.outlineVertices(), true, SketchCanvasPathStyle.Object)
            ObjectOutlineKind.ROUND -> null
        }
    }
    val guide = guided

    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val activeMeasure = selection?.takeIf { it.index in points.indices }
    val selectedPoint = drawingVertexEditorIndex(base, vertex, activeMeasure)
    val selectedSegment = if (activeMeasure == null) edge else activeMeasure.takeIf { it.mode == MeasureMode.Side }?.index
    val canvasActionsBlocked = inlinePanelOpen || cutOpen || guide != null || guided != null || place != Placement.None
    val vertexEditor = selectedPoint?.takeUnless { canvasActionsBlocked }
    val diagonalVertex = drawingDiagonalStart(base, vertexEditor, blocked = false)
    val panelOpen = inlinePanelOpen || cutOpen || activeMeasure != null || vertexEditor != null

    fun closeMeasurements() {
        cancelDiagonal()
        selection = null
        vertex = null
        showInitial = false
    }

    fun toggleDiagonalFromVertex(index: Int) {
        if (choosingDiagonal) cancelDiagonal() else {
            diagonalStart = index
            choosingDiagonal = true
        }
        message = null
    }

    fun deleteVertex(index: Int) {
        val contour = base ?: return
        deleteDrawingElement("Вершина удалена") { removeDrawingVertex(doc, contour.copy(vertices = display), index) }
    }

    fun openObjectEditor(id: String) {
        if (dialog == ToolDialog.Object &&
            (editingObject?.id == id || objectOrigin != null && objectPreview.any { it.id == id })
        ) return
        val item = visibleObjects.firstOrNull { it.id == id } ?: return
        closeCurrentEditor()
        closeMeasurements()
        editingObject = item
        position = item.position
        dialog = ToolDialog.Object
    }

    fun selectSide(index: Int, allowOpenMeasure: Boolean = false) {
        edge = index
        vertex = null
        if (closed && index in curvedEdges && base != null) {
            selection = null
            curveEditor = base.materialEdgeStart(index)
            return
        }
        if ((closed || allowOpenMeasure) && index !in curvedEdges) {
            if (selection == null) showInitial = false
            selection = MeasureSelection(MeasureMode.Side, index)
            message = null
        }
    }

    fun selectCorner(index: Int, allowOpenMeasure: Boolean = false) {
        edge = null
        selection = if ((closed || allowOpenMeasure) && base?.isCorner(index) == true) {
            showInitial = false
            MeasureSelection(MeasureMode.Angle, index)
        } else null
        vertex = index.takeIf { selection == null }
        message = null
    }

    fun selectDiagonal(from: Int, to: Int) {
        val target = base?.let { drawingDiagonalTarget(it, from, to) } ?: return
        cancelDiagonal()
        cutOpen = false
        edge = null
        vertex = null
        selection = target
        showInitial = false
        message = null
    }

    fun openDimensionEditor(hit: SketchHit) {
        when (hit) {
            is SketchHit.Object -> openObjectEditor(hit.id)
            is SketchHit.Form -> openExistingForm(hit.id)
            is SketchHit.Curve -> {
                val form = findContourEditor(hit.anchor, 0.01, includeHistory = true)
                if (form != null) openExistingForm("contourLine", form, hitPoint = hit.anchor)
                else {
                    val side = curvedEdges.minByOrNull { i -> formHitDistance(hit.anchor, listOf(display[i], display[(i + 1) % display.size]), false) }
                    if (side != null) { closeCurrentEditor(); selectSide(side) }
                }
            }
            is SketchHit.Side -> {
                val a = display.getOrNull(hit.index)
                val b = if (display.isEmpty()) null else display[(hit.index + 1) % display.size]
                val form = if (a != null && b != null) findContourEditor((a + b) * 0.5, 0.01, includeHistory = true) else null
                if (form != null) openExistingForm("contourLine", form, hitPoint = (requireNotNull(a) + requireNotNull(b)) * 0.5) else {
                    closeCurrentEditor()
                    selectSide(hit.index, allowOpenMeasure = true)
                }
            }
            is SketchHit.Vertex -> { closeCurrentEditor(); selectCorner(hit.index, allowOpenMeasure = true) }
            is SketchHit.Diagonal -> { closeCurrentEditor(); selectDiagonal(hit.from, hit.to) }
            SketchHit.Blank -> Unit
        }
    }

    fun closeContour() {
        if (base == null) return
        saveContour(base.copy(closed = true))
        message = null
        showInitial = false
        selection = MeasureSelection(MeasureMode.Side)
    }

    val canEdit = guided == null
    val railTools = listOf(
        ToolItem(ToolKey.Shape, "Фигура", R.drawable.ic_shape, enabled = canEdit, selected = templatePanelOpen),
        ToolItem(ToolKey.Forms, "Формы", R.drawable.ic_layers, enabled = closed && count >= 3 && canEdit, selected = formPanelOpen),
        ToolItem(ToolKey.Seam, "Швы", R.drawable.ic_seam, enabled = closed && canEdit),
        ToolItem(ToolKey.Cut, "Раскрой", R.drawable.ic_tag, enabled = canEdit, selected = cutOpen),
        ToolItem(ToolKey.Object, "Объекты", R.drawable.ic_object, enabled = canEdit),
        ToolItem(ToolKey.Note, "Подсказка", R.drawable.ic_note, enabled = canEdit),
        ToolItem(ToolKey.Pdf, "PDF", R.drawable.ic_pdf, enabled = exportReady),
        ToolItem(ToolKey.More, "Ещё", R.drawable.ic_more),
    )
    val bottomTools = listOf(
        ToolItem(ToolKey.Shape, "Фигура", R.drawable.ic_shape, enabled = canEdit, selected = templatePanelOpen),
        ToolItem(ToolKey.Ruler, "Размеры", R.drawable.ic_ruler, enabled = canEdit, selected = activeMeasure != null),
        ToolItem(ToolKey.Forms, "Формы", R.drawable.ic_layers, enabled = closed && count >= 3 && canEdit, selected = formPanelOpen),
        ToolItem(ToolKey.Object, "Объекты", R.drawable.ic_object, enabled = canEdit),
        ToolItem(ToolKey.Cut, "Раскрой", R.drawable.ic_tag, enabled = canEdit, selected = cutOpen),
        ToolItem(ToolKey.More, "Ещё", R.drawable.ic_more),
    )

    fun onTool(key: String) {
        if (formPanelOpen) closeForm(cancel = formProblem != null)
        if (objectPanelOpen) closeObjectPanel()
        if (templatePanelOpen) closeTemplate()
        if (place == Placement.Object) { place = Placement.None; pendingCopy = null }
        if (key != ToolKey.Cut && !(key == ToolKey.Seam && cutSpec.fabric != null)) cutOpen = false
        when (key) {
            ToolKey.Shape -> if (!templatePanelOpen) {
                closeMeasurements()
                edge = null
                dialog = ToolDialog.Template
            }
            ToolKey.Ruler -> if (activeMeasure != null || vertexEditor != null) closeMeasurements() else {
                show(MeasureMode.Side)
                if (selection != null && edge == null && suggestion != null) selection = suggestion
            }
            ToolKey.Forms -> {
                objectSnackbar.currentSnackbarData?.dismiss()
                closeMeasurements()
                cancelDiagonal()
                pendingCopy = null
                place = Placement.None
                dialog = ToolDialog.Form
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
                cutOpen = !cutOpen
            }
            ToolKey.Object -> { closeMeasurements(); pendingCopy = null; place = Placement.None; dialog = ToolDialog.ObjectType }
            ToolKey.Note -> { closeMeasurements(); place = Placement.Note }
            ToolKey.Pdf -> if (exportReady) pdf.launch(DrawingPdfExport.suggestedFilename(doc))
            ToolKey.More -> moreOpen = true
        }
    }

    fun onMore(action: String) {
        moreOpen = false
        when (action) {
            "steps" -> show(MeasureMode.Steps)
            "layers" -> dialog = ToolDialog.Layers
            "fit" -> fit++
            "pdf" -> if (exportReady) pdf.launch(DrawingPdfExport.suggestedFilename(doc))
            "clear" -> dialog = ToolDialog.Clear
            "seam" -> onTool(ToolKey.Seam)
            "note" -> { selection = null; place = Placement.Note }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = orderCeilings.size > 1 || drawerState.isOpen,
        drawerContent = {
            CeilingDrawer(
                open = drawerState.isOpen,
                current = doc,
                currentMeasurements = measurements,
                ceilings = orderCeilings,
                dirty = dirty,
                onClose = { drawerScope.launch { drawerState.close() } },
                onMove = { destination, edited ->
                    onMoveToCeiling(destination, edited).also { moved -> if (moved) drafts.discard(doc.id) }
                },
                onRename = { title -> commit(history.document.copy(title = title)) },
            )
        },
    ) {
        val edit = formEditing
        val input = formInput
        val formAnchors = remember(edit, input?.kind, input?.index, input?.end, selectFormEnd, choosingFormAnchor, pendingFormAnchor) {
            if (!choosingFormAnchor || edit == null || input == null) null
            else if (input.kind in wallPositionedKinds) {
                SketchAnchors(edit.contour.vertices, walls = edit.contour.objectWalls().map { it.index }.toSet(),
                    selectedWall = pendingFormAnchor)
            } else when (input.kind.anchor) {
                FormAnchor.Wall -> SketchAnchors(edit.contour.vertices, walls = edit.anchors(input.kind).toSet(),
                    selectedWall = pendingFormAnchor)
                FormAnchor.Corner -> {
                    val level = input.kind == FormKind.Level
                    SketchAnchors(edit.contour.vertices, vertexNames = edit.names,
                        selectedVertex = pendingFormAnchor,
                        otherVertex = if (!level) null else if (selectFormEnd) input.index else input.end)
                }
                else -> null
            }
        }
        val placeFormOnPlan = input != null && (input.kind.anchor == FormAnchor.Centre ||
            (input.kind.anchor == FormAnchor.Source && input.sourceId != null))
        val arcDimensions = remember(base, displayContour, doc.contours, doc.formHistory) {
            val main = displayContour?.let { curveDimensions(it, base ?: it, doc.formHistory) }.orEmpty()
            main.map { it.copy(hit = SketchHit.Curve(it.anchor)) } + doc.contours.flatMap { contour ->
                curveDimensions(contour).map { it.copy(hit = SketchHit.Form("contour:${contour.id}"), edgeStart = null) }
            }
        }
        val highlightedFormLine = if (!formPanelOpen || choosingFormAnchor) emptyList() else when {
            selectedFormId == "contourLine" && edit != null && input != null && base != null -> {
                val original = edit.origin.document.base
                val indices = if (original != null && base.matchesRecordedShape(original)) edit.openedLine
                else edit.previewLine(input, base)
                indices.mapNotNull(display::getOrNull)
            }
            else -> {
                val id = selectedFormId
                val outline = doc.contours.firstOrNull { "contour:${it.id}" == id }
                val level = doc.levels.firstOrNull { "level:${it.id}" == id }
                val mark = profileMarks.firstOrNull { "kraab:${it.id}" == id }
                when {
                    outline != null -> formOutlineHighlight(outline, selectedOutlineEdge)
                    level != null -> listOf(level.start, level.end)
                    mark != null -> listOf(display[mark.from], display[mark.to])
                    else -> emptyList()
                }
            }
        }
        val planSelectable = canEdit && !choosingFormAnchor && !choosingPosition && place == Placement.None && guide == null
        val canvasContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.onGloballyPositioned { canvasBounds = it.boundsInRoot() }) {
            var footerHeightPx by remember { mutableIntStateOf(0) }
            val canvasControlsVisible = !formPanelOpen && !templatePanelOpen && (!objectPanelOpen || isTablet)
            val labelObstacles = canvasBounds?.takeIf { canvasControlsVisible }?.let { bounds ->
                listOfNotNull(historyControlBounds, canvasControlBounds).map { it.translate(-bounds.topLeft) }
            }.orEmpty()
            SketchCanvas(
                    vertices = guide?.points ?: if (selection != null && showInitial) points else display,
                    curvedEdges = curvedEdges,
                    vertexNames = if (formAnchors != null) emptyMap() else constructionNames,
                    anchors = formAnchors,
                    onAnchorPosition = { formAnchorPosition = it },
                    placementPoint = if (placeFormOnPlan && input != null) edit?.canvasPosition(input) else null,
                    closed = closed, modifier = Modifier.fillMaxSize(),
                    emptyHint = null,
                    sides = (0 until count).map { index ->
                        base?.takeIf { index !in it.unconfirmedSides }?.measuredSides?.get(index)
                    },
                    profileSides = points.indices.filter { doc.sideMaterial(it, "profiles") != null }.toSet(),
                    harpoonSides = points.indices.filter { doc.sideMaterial(it, "harpoons") != null }.toSet(),
                    angles = when {
                        selection != null && showInitial && closed -> SketchGeometry.interiorAnglesDeg(points)
                        curvedEdges.isNotEmpty() && displayContour != null -> displayContour.angles.map { it.computedDeg }
                        else -> solved?.interiorAnglesDeg
                    },
                    curveDimensions = arcDimensions,
                    formWallDimensions = displayContour?.let { contour ->
                        doc.contours.flatMap { formWallDimensions(contour, it) }
                    }.orEmpty(),
                    labelBottomInsetPx = if (inlinePanelOpen) 0f else footerHeightPx.toFloat(),
                    labelObstacles = labelObstacles,
                    showAngles = formAnchors == null && anglesVisible,
                    measuredAngles = if (formAnchors == null) base?.let { contour ->
                        contour.measuredAngles.filterKeys { it !in contour.unconfirmedAngles }
                    }.orEmpty() else emptyMap(),
                    diagonals = if (diagonalsVisible) base?.diagonals.orEmpty() else emptyList(),
                    objects = objectGraphics,
                    extraContours = doc.contours.map {
                        SketchCanvasPath(it.vertices, it.closed, if (it.isCutout) SketchCanvasPathStyle.Cutout else SketchCanvasPathStyle.Contour,
                            dimensionTarget = SketchHit.Form("contour:${it.id}"), curvedEdges = it.curvedEdges)
                    } + objectPaths + doc.levels.map { SketchCanvasPath(listOf(it.start, it.end)) } +
                        listOfNotNull(guide?.let { SketchCanvasPath(it.triangle, true, SketchCanvasPathStyle.Guide) }) + outputDocument.seams.map {
                        SketchCanvasPath(listOf(it.start, it.end), style = SketchCanvasPathStyle.Seam)
                    },
                    selectedVertex = if (choosingDiagonal) diagonalStart else selectedPoint,
                    selectedSide = selectedSegment,
                    highlightedFormLine = highlightedFormLine,
                    selectedDiagonal = selection?.takeIf { it.mode == MeasureMode.Diagonal }?.let { it.index to it.other },
                    fitKey = fit to panelOpen,
                    zoomRequest = zoomRequest,
                    selectGeometry = planSelectable, showDimensions = dimensionsVisible && formAnchors == null,
                    selectLabels = planSelectable && !choosingDiagonal,
                    onLabelTap = ::openDimensionEditor,
                    onNonVertexInteraction = { if (choosingDiagonal) cancelDiagonal() },
                    onBlankTap = { point, tolerance ->
                        val curveHit = if (closed && base != null && display.size == points.size && place == Placement.None) {
                            curvedEdges.minByOrNull { i -> formHitDistance(point, listOf(display[i], display[(i + 1) % display.size]), false) }
                                ?.takeIf { i -> formHitDistance(point, listOf(display[i], display[(i + 1) % display.size]), false) <= tolerance }
                        } else null
                        when {
                            choosingFormAnchor || choosingDiagonal || guided != null -> Unit
                            choosingPosition && placeFormOnPlan && input != null && edit != null -> {
                                updateForm(edit.placeOnCanvas(input, point))
                                choosingPosition = false
                            }
                            choosingPosition && dialog == ToolDialog.Object -> {
                                canvasPick = point
                                choosingPosition = false
                            }
                            curveHit != null -> {
                                closeCurrentEditor()
                                closeMeasurements()
                                selectSide(curveHit)
                            }
                            inlinePanelOpen && (
                                formHitDistance(point, display, closed, includeInterior = false) <= tolerance ||
                                doc.contours.any { formHitDistance(point, it.vertices, it.closed) <= tolerance } ||
                                doc.levels.any { formHitDistance(point, listOf(it.start, it.end), false) <= tolerance } ||
                                visibleObjects.any { it.hitDistanceCm(point) <= tolerance }
                            ) -> Unit
                            shouldDismissEditorOnBlank(panelOpen, choosingFormAnchor || choosingDiagonal || guided != null || choosingPosition) -> {
                                closeCurrentEditor()
                                closeMeasurements()
                                edge = null
                            }
                            else -> tapBlank(point)
                        }
                    },
                    objectAt = { point, maxDistance ->
                        if (choosingDiagonal) null else {
                            val existingObject = visibleObjects.minByOrNull { it.hitDistanceCm(point) }
                                ?.takeIf { it.hitDistanceCm(point) <= maxDistance }?.id
                            existingObject
                        }
                    },
                    formAt = { point, maxDistance ->
                        if (!canEdit || choosingDiagonal) null else {
                            hitFormPoint = point
                            val contourLine = if (formHitDistance(point, display, closed, includeInterior = false) <= maxDistance)
                                findContourEditor(point, maxDistance, includeHistory = true) else null
                            hitContourLineEditor = contourLine
                            if (contourLine != null) "contourLine" else buildList {
                                doc.contours.forEach { contour ->
                                    val distance = formHitDistance(point, contour.vertices, contour.closed)
                                    if (distance <= maxDistance) add("contour:${contour.id}" to distance)
                                }
                                doc.levels.forEach { level ->
                                    val distance = formHitDistance(point, listOf(level.start, level.end), false)
                                    if (distance <= maxDistance) add("level:${level.id}" to distance)
                                }
                                doc.euroKraabMarks.forEach { mark ->
                                    val vertices = displayContour?.vertices.orEmpty()
                                    if (displayContour?.id == mark.contourId && mark.from in vertices.indices && mark.to in vertices.indices) {
                                        val distance = formHitDistance(point, listOf(vertices[mark.from], vertices[mark.to]), false)
                                        if (distance <= maxDistance) add("kraab:${mark.id}" to distance)
                                    }
                                }
                            }.minByOrNull { it.second }?.first
                        }
                    },
                    onFormTap = { openExistingForm(it, hitPoint = hitFormPoint) },
                    onObjectTap = ::openObjectEditor,
                    dragObjects = !inlinePanelOpen && selection == null,
                    onObjectDragEnd = { id, delta ->
                        val original = visibleObjects.firstOrNull { it.id == id }
                        if (original != null) {
                            val moved = original.moveObjectTo(original.position + delta, objectWalls)
                            commit(doc.copy(objects = doc.objects.map { if (it.id == id) moved else it }))
                        }
                    },
                    onVertexTap = { i ->
                        if (choosingFormAnchor && input?.kind?.anchor == FormAnchor.Corner) {
                            if (input.kind != FormKind.Level || !selectFormEnd || i != input.index) pendingFormAnchor = i
                        } else if (choosingDiagonal) {
                            val first = diagonalStart
                            val target = if (first != null && base != null) drawingDiagonalTarget(base, first, i) else null
                            if (target == null) {
                                message = "Выберите две несоседние вершины"
                            } else {
                                cancelDiagonal()
                                selection = target
                                vertex = null
                                edge = null
                                message = null
                                showInitial = false
                                if (base?.diagonals?.none { setOf(it.from, it.to) == setOf(target.index, target.other) } == true) {
                                    measureCommit(target, display[target.index].dist(display[target.other]), advance = false)
                                }
                            }
                        } else if (!closed && i == 0 && count >= 3 && base != null && !inlinePanelOpen) {
                            closeContour()
                        } else {
                            closeCurrentEditor()
                            selectCorner(i)
                        }
                    },
                    onVertexLongPress = { i ->
                        if (!closed && i == 0 && !choosingFormAnchor) {
                            closeCurrentEditor()
                            vertex = i
                            edge = null
                            selection = null
                            true
                        } else false
                    },
                    onSideTap = { i ->
                        if (choosingFormAnchor && (input?.kind?.anchor == FormAnchor.Wall || input?.kind in wallPositionedKinds)) {
                            val other = if (input?.kind in wallPositionedKinds) {
                                if (selectFormEnd) input?.index else input?.end
                            } else null
                            val sides = edit?.contour?.objectWalls().orEmpty()
                            val chosen = sides.firstOrNull { it.index == i }
                            val previous = sides.firstOrNull { it.index == other }
                            if (chosen != null && previous != null && !wallsHaveUsableAngle(chosen, previous)) {
                                pendingFormAnchor = null
                                message = "Угол между стенами должен быть не менее 10°"
                            } else {
                                message = null
                                pendingFormAnchor = i
                            }
                        } else {
                            closeCurrentEditor()
                            selectSide(i, allowOpenMeasure = inlinePanelOpen)
                        }
                    },
                    onDiagonalTap = { from, to -> closeCurrentEditor(); selectDiagonal(from, to) },
                    onVertexDragEnd = if (!inlinePanelOpen && base != null && curvedEdges.isEmpty() && place == Placement.None && selection == null) { i, p ->
                        saveContour(base.copy(vertices = display.mapIndexed { j, old -> if (i == j) p else old }, fixedGeometry = false))
                    } else null
            )
                val anchor = formAnchorPosition
                if (choosingFormAnchor && input != null && pendingFormAnchor != null && anchor != null) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val buttonPx = with(density) { 56.dp.toPx() }
                    val gapPx = with(density) { 12.dp.toPx() }
                    val widthPx = canvasBounds?.width ?: 0f
                    val heightPx = canvasBounds?.height ?: 0f
                    val buttonX = (anchor.x + gapPx).coerceIn(0f, (widthPx - buttonPx).coerceAtLeast(0f))
                    val preferredY = if (anchor.y >= buttonPx + gapPx) anchor.y - buttonPx - gapPx else anchor.y + gapPx
                    val buttonY = preferredY.coerceIn(0f, (heightPx - buttonPx).coerceAtLeast(0f))
                    Button(
                        onClick = {
                            val index = pendingFormAnchor ?: return@Button
                            val next = when {
                                input.kind in wallPositionedKinds -> edit!!.selectReferenceWall(input, index, selectFormEnd)
                                input.kind == FormKind.Level && selectFormEnd -> input.copy(end = index)
                                else -> input.withStartVertex(index)
                            }
                            choosingFormAnchor = false
                            pendingFormAnchor = null
                            updateForm(next)
                        },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(buttonX.toInt(), buttonY.toInt()) }
                            .size(56.dp).semantics { contentDescription = "Подтвердить выбор" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("✓", style = MaterialTheme.typography.headlineMedium) }
                }
                if (canvasControlsVisible) Column(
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
                            if (!canvasActionsBlocked && !choosingDiagonal && base != null && selectedSegment != null) {
                                IconButton(onClick = {
                                    val contour = base.copy(vertices = display)
                                    deleteDrawingElement("Отрезок удалён") {
                                        removeDrawingSegment(doc, contour, selectedSegment)
                                    }
                                }) {
                                    Icon(painterResource(R.drawable.ic_trash), contentDescription = "Удалить отрезок")
                                }
                            }
                            IconButton(onClick = { cancelDiagonal(); undo() }, enabled = history.canUndo) {
                                Icon(painterResource(R.drawable.ic_undo), contentDescription = "Отменить")
                            }
                            IconButton(onClick = { cancelDiagonal(); undo(true) }, enabled = history.canRedo) {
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
                        Column {
                            IconButton({ cancelDiagonal(); zoomRequest = ((zoomRequest?.first ?: 0) + 1) to 1.25f }) {
                                Text("+", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "Увеличить масштаб" })
                            }
                            IconButton({ cancelDiagonal(); zoomRequest = ((zoomRequest?.first ?: 0) + 1) to (1f / 1.25f) }) {
                                Text("−", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "Уменьшить масштаб" })
                            }
                            IconButton({ cancelDiagonal(); fit++ }) {
                                Icon(painterResource(R.drawable.ic_fit), contentDescription = "Вписать чертёж")
                            }
                        }
                    }
                }
                if (!inlinePanelOpen) Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .onSizeChanged { footerHeightPx = it.height }.padding(8.dp),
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

        fun chooseContourMaterial(side: Int, category: String) {
            perimeterOffer = null
            materialPicker = side to category
        }
        @Composable fun materialFields(side: Int) {
            ContourMaterialFields(doc, side, { chooseContourMaterial(side, it) }, {
                commitMaterial(doc.clearSideMaterial(side, it))
            })
        }
        val panelContent: @Composable (Modifier) -> Unit = { modifier ->
            val picker = materialPicker
            val target = picker?.let { (side, _) -> materialTargets(doc, base, false).firstOrNull { it.sideStart == side } }
            if (picker != null && target != null) {
                SideProfilePicker(modifier, doc, catalog, target, picker.second,
                    onConfirm = { updated ->
                        val product = updated.sideMaterial(picker.first, picker.second)
                        val offer = product != null && doc.shouldOfferPerimeterMaterial(picker.first, picker.second)
                        commitMaterial(updated)
                        materialPicker = null
                        perimeterOffer = if (offer && product != null) picker.first to product else null
                    },
                    onClose = { materialPicker = null })
            } else if (curveEditor != null) {
                val side = requireNotNull(curveEditor)
                Surface(modifier, color = PotolkiTheme.drawingPanels.panel) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        MeasurementHeader("Дуга", { curveEditor = null })
                        materialFields(side)
                    }
                }
            } else if (templatePanelOpen) {
                DrawingTemplatePanel(
                    modifier = modifier,
                    close = ::closeTemplate,
                    pendingReplacement = pendingTemplate != null,
                    cancelReplacement = { pendingTemplate = null },
                    confirmReplacement = { pendingTemplate?.let(::replaceDrawing) },
                    build = { outline ->
                        if (doc.hasDrawingContent) pendingTemplate = outline else replaceDrawing(outline)
                    },
                )
            } else if (dialog == ToolDialog.FormList) {
                Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    TextButton({ dialog = ToolDialog.Form }) { Text("‹ Формы") }
                    Text("История и элементы", style = MaterialTheme.typography.titleLarge)
                doc.contours.forEachIndexed { index, contour ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${contour.name} ${index + 1}", Modifier.weight(1f))
                        TextButton({ deleteExistingForm("contour:${contour.id}") }) { Text("Удалить") }
                    }
                }
                doc.levels.forEach { level ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Перепад ${fmt(level.heightCm)} см", Modifier.weight(1f))
                        TextButton({ deleteExistingForm("level:${level.id}") }) { Text("Удалить") }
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
                        TextButton({ deleteExistingForm("kraab:${mark.id}") }) { Text("Удалить") }
                    }
                }
                val formNames = FormKind.entries.map { it.title }.toSet()
                doc.formHistory.asReversed().filter { it.name in formNames }.forEach { change ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(change.name, Modifier.weight(1f))
                        TextButton({
                            deleteDrawingElement("Форма удалена") { removeDrawingForm(doc, requireNotNull(displayContour), change) }
                        }, enabled = displayContour != null) { Text("Удалить") }
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            } else if (formPanelOpen) {
                val existingId = selectedFormId
                if (existingId != null && (edit == null || input == null)) {
                    val title = doc.contours.firstOrNull { "contour:${it.id}" == existingId }?.name ?: "Форма"
                    Surface(modifier, color = PotolkiTheme.drawingPanels.panel) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                            MeasurementHeader(title) { closeForm() }
                            TextButton({ deleteExistingForm(existingId) }) {
                                Text("Удалить форму", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                } else if (edit == null || input == null) FormPicker(modifier, { closeForm() }, if (doc.formHistory.isNotEmpty() || doc.contours.isNotEmpty() || doc.levels.isNotEmpty() || doc.euroKraabMarks.isNotEmpty()) ({ dialog = ToolDialog.FormList }) else null, ::addForm)
                else DrawingFormPanel(modifier, edit, input, formProblem, message, ::updateForm,
                    chooseAnchor = { end ->
                        selectFormEnd = end
                        pendingFormAnchor = null
                        choosingFormAnchor = true
                    }, choosePosition = { choosingPosition = !choosingPosition }, choosingPosition = choosingPosition,
                    cancel = { closeForm(cancel = true) }, done = { closeForm() },
                    onDelete = existingId?.let { id -> { deleteExistingForm(id) } },
                    materialFields = selectedFormSide?.takeIf { existingId == "contourLine" && formProblem == null && it in points.indices }?.let { side ->
                        {
                            materialTargets(doc, base, false).firstOrNull { it.sideStart == side }?.let {
                                Text(it.title, style = MaterialTheme.typography.titleSmall)
                            }
                            materialFields(side)
                        }
                    })
            } else if (dialog == ToolDialog.ObjectType) {
                ObjectTypePanel(modifier, ::closeObjectPanel) { kind ->
                    objectOrigin = history
                    objectType = kind
                    editingObject = null
                    position = if (display.isEmpty()) Vec2(0.0, 0.0) else
                        Vec2(display.map { it.x }.average(), display.map { it.y }.average())
                    place = Placement.None
                    dialog = ToolDialog.Object
                }
            } else if (dialog == ToolDialog.Object) {
                val point = position
                val selected = editingObject
                if (point != null) {
                    DrawingObjectEditorPanel(
                        modifier = modifier,
                        position = point, contour = displayContour, existing = selected, objects = objectOrigin?.document?.objects ?: doc.objects, initialKind = objectType,
                        canvasPick = canvasPick,
                        onChoosePosition = { choosingPosition = !choosingPosition },
                        choosingPosition = choosingPosition,
                        onPreview = { preview ->
                            objectPreview = preview
                            objectOrigin?.let { origin ->
                                history = if (preview.isEmpty()) origin else origin.edit(origin.document.copy(objects = origin.document.objects + preview))
                            }
                        },
                        onDismiss = ::dismissObjectPanel,
                        onSave = { edited ->
                            val origin = objectOrigin
                            if (origin != null) history = origin.edit(origin.document.copy(objects = origin.document.objects + edited))
                            else commit(doc.copy(objects = doc.objects.map { if (it.id == edited.id) edited else it }))
                            closeObjectPanel()
                        },
                        onCopies = { commit(doc.copy(objects = doc.objects + it)); closeObjectPanel() },
                        onSaveAll = { objects ->
                            objectOrigin?.let { history = it.edit(it.document.copy(objects = it.document.objects + objects)) }
                            closeObjectPanel()
                        },
                        onDelete = selected?.let { removed -> {
                            commit(doc.copy(objects = doc.objects.filterNot { it.id == removed.id }))
                            val afterRemoval = history
                            closeObjectPanel()
                            drawerScope.launch {
                                val result = objectSnackbar.showSnackbar("Объект удалён", "Отменить", duration = SnackbarDuration.Long)
                                if (result == SnackbarResult.ActionPerformed && history === afterRemoval) undo()
                            }
                        } },
                        onPlaceCopy = { copy -> closeObjectPanel(); pendingCopy = copy; place = Placement.Object },
                    )
                }
            } else if (cutOpen) {
                CuttingPanel(
                    modifier, cutSpec, cutResult, exportReady, cutReady, installation, productionObjects,
                    doc.levels, display.firstOrNull(), catalog, doc,
                    onDocumentUpdate = { commit(it) },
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
                        recommendation?.let { commit(doc.copy(cutSpec = cutSpec.copy(fabric = it.fabric, manual = null))) }
                        recommendation != null
                    },
                    onClose = { cutOpen = false },
                )
            } else if (activeMeasure != null) {
                val item = activeMeasure
                val i = item.index
                fun savedValue(target: MeasureSelection): Double? = when (target.mode) {
                    MeasureMode.Side -> base?.takeIf { target.index !in it.unconfirmedSides }?.measuredSides?.get(target.index)
                    MeasureMode.Diagonal -> base?.diagonals?.firstOrNull {
                        minOf(it.from, it.to) == target.index && maxOf(it.from, it.to) == target.other
                    }?.lengthCm
                    else -> base?.takeIf { target.index !in it.unconfirmedAngles }?.measuredAngles?.get(target.index)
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
                        { closeMeasurements() }, showInitial, choosingDiagonal,
                        scrollState = panelScroll,
                        onDeleteSide = if (base != null && item.mode == MeasureMode.Side) {
                            {
                                deleteDrawingElement("Отрезок удалён") {
                                    removeDrawingSegment(doc, base.copy(vertices = display), item.index)
                                }
                            }
                        } else null,
                        onDeleteVertex = vertexEditor?.let { index -> { deleteVertex(index) } },
                        onToggleDiagonal = diagonalVertex?.let { index -> { toggleDiagonalFromVertex(index) } },
                        materialFields = item.index.takeIf { item.mode == MeasureMode.Side && base?.closed == true }?.let { side ->
                            { materialFields(side) }
                        },
                        vertexNames = constructionNames,
                        modifier = if (vertexEditor == null) modifier else modifier.onGloballyPositioned {
                            vertexEditorBounds = it.boundsInRoot()
                        },
                    )
                }
            } else if (vertexEditor != null) {
                VertexSheet(
                    name = constructionNames[vertexEditor] ?: vertexName(vertexEditor),
                    onClose = ::closeMeasurements,
                    onDelete = { deleteVertex(vertexEditor) },
                    choosingDiagonal = choosingDiagonal,
                    onToggleDiagonal = diagonalVertex?.let { index -> { toggleDiagonalFromVertex(index) } },
                    modifier = modifier.onGloballyPositioned { vertexEditorBounds = it.boundsInRoot() },
                )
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
                        val onVertexEditor = vertexEditorBounds?.contains(touchPosition) == true
                        val onControl = historyControlBounds?.contains(touchPosition) == true ||
                            canvasControlBounds?.contains(touchPosition) == true
                        if ((!onCanvas && !onVertexEditor) || onControl) cancelDiagonal()
                    }
                }
            }) {
            if (landscape) ToolRail(railTools, { onTool(it) }, separatorsAfter = setOf(6),
                showLabels = showToolLabels, onToggleLabels = { showToolLabels = !showToolLabels })
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Surface(color = PotolkiTheme.drawingPanels.header, contentColor = MaterialTheme.colorScheme.onSurface) {
                    Column(Modifier.fillMaxWidth()) {
                        Surface(color = PotolkiTheme.app.brand, contentColor = PotolkiTheme.app.onBrand) {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                            val titleButton: @Composable (Modifier) -> Unit = { modifier ->
                                TextButton(
                                    onClick = { drawerScope.launch { drawerState.open() } },
                                    modifier = modifier,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.textButtonColors(contentColor = PotolkiTheme.app.onBrand),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Spacer(Modifier.width(20.dp))
                                        Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(doc.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            measurements.readyLabel?.takeIf { formProblem == null }?.let { label ->
                                                Text(label, style = MaterialTheme.typography.bodySmall, color = PotolkiTheme.app.onBrand)
                                            }
                                        }
                                        Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = "Потолки заказа", modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            val backControl: @Composable (Modifier) -> Unit = { modifier ->
                                Box(modifier, contentAlignment = Alignment.CenterStart) {
                                    TextButton({ goBack() }, Modifier.semantics { contentDescription = "Вернуться в заказ" },
                                        colors = ButtonDefaults.textButtonColors(contentColor = PotolkiTheme.app.onBrand)) {
                                        Text("‹ Заказ", maxLines = 1)
                                    }
                                }
                            }
                            val saveControls: @Composable (Modifier) -> Unit = { modifier ->
                                Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (dirty) "Не сохранено" else "Сохранено", Modifier.weight(1f, fill = false),
                                        style = MaterialTheme.typography.bodySmall, color = PotolkiTheme.app.onBrand,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Button({ save() }, enabled = dirty && formProblem == null && (objectOrigin == null || objectPreview.isNotEmpty()),
                                        colors = ButtonDefaults.buttonColors(containerColor = PotolkiTheme.app.onBrand, contentColor = PotolkiTheme.app.brand)) {
                                        Text("Сохранить", maxLines = 1)
                                    }
                                }
                            }
                            if (maxWidth >= 560.dp) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    backControl(Modifier.weight(1f))
                                    titleButton(Modifier.weight(1f))
                                    saveControls(Modifier.weight(1f))
                                }
                            } else {
                                Column(Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        backControl(Modifier.widthIn(min = 88.dp))
                                        saveControls(Modifier.weight(1f))
                                    }
                                    titleButton(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    if (inlinePanelOpen) {
                        val beside = maxWidth >= 600.dp
                        val panelWidth = if (beside) (maxWidth * 0.42f).coerceIn(320.dp, 460.dp) else maxWidth
                        val panelHeight = when {
                            beside -> maxHeight
                            compactPanel -> 48.dp.coerceAtMost(maxHeight)
                            else -> (maxHeight * 0.72f).coerceAtMost(560.dp)
                        }
                        canvasContent(if (beside) Modifier.width(maxWidth - panelWidth).fillMaxHeight()
                            else Modifier.fillMaxWidth().height(maxHeight - panelHeight))
                        Column(Modifier.align(if (beside) Alignment.CenterEnd else Alignment.BottomCenter).size(panelWidth, panelHeight)) {
                            if (!beside) {
                                HorizontalDivider()
                                TextButton({ compactPanel = !compactPanel }, Modifier.fillMaxWidth().height(47.dp)) {
                                    Text(if (compactPanel) "Развернуть параметры" else "Свернуть параметры")
                                }
                            }
                            Box(Modifier.weight(1f).fillMaxWidth().then(Modifier.clipToBounds())) {
                                panelContent(Modifier.fillMaxSize())
                                if (beside) VerticalDivider()
                            }
                        }
                    } else if (isTablet && maxWidth >= 640.dp && panelOpen) {
                        val availablePanelHeight = maxHeight
                        val panelWidth = if (cutOpen) (maxWidth * .36f).coerceIn(300.dp, 380.dp)
                            else (maxWidth * .28f).coerceIn(260.dp, 300.dp)
                        Row(Modifier.fillMaxSize()) {
                            canvasContent(Modifier.weight(1f).fillMaxHeight())
                            VerticalDivider()
                            Box(Modifier.width(panelWidth).fillMaxHeight().background(PotolkiTheme.drawingPanels.panel)) {
                                panelContent(if (cutOpen) Modifier.fillMaxSize()
                                    else Modifier.fillMaxWidth().heightIn(max = availablePanelHeight))
                            }
                        }
                    } else {
                        val maxPanelHeight = maxHeight * 0.60f
                        Column(Modifier.fillMaxSize()) {
                            canvasContent(Modifier.weight(1f).fillMaxWidth())
                            if (panelOpen) {
                                HorizontalDivider()
                                panelContent(Modifier.fillMaxWidth().heightIn(max = maxPanelHeight))
                            }
                        }
                    }
                }
                if (recovered != null && doc == recovered) {
                    Text("Восстановлен незавершённый замер", Modifier.padding(horizontal = 12.dp))
                    Row {
                        TextButton({ recovered = null }) { Text("Продолжить") }
                        TextButton({ recovered = null; history = DrawingHistory(lastSaved); drafts.discard(doc.id) }) { Text("Отбросить черновик") }
                    }
                }
                if (place != Placement.Object && !formPanelOpen && status != null &&
                    (message != null || place == Placement.Note || conflict || closed && !measurements.confirmedReady)) {
                    Text(status, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
                }
                if (place == Placement.Object) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(status.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { place = Placement.None; pendingCopy = null }) { Text("Отмена") }
                        }
                    }
                }
                SnackbarHost(objectSnackbar)
                if (!landscape && !panelOpen) BottomToolBar(bottomTools, { onTool(it) })
            }
        }
    }

    perimeterOffer?.let { (side, product) ->
        val material = if (product.category == "profiles") "профиль" else "гарпун"
        AlertDialog(
            onDismissRequest = { perimeterOffer = null },
            title = { Text("Назначить $material на весь периметр?") },
            text = { Text(product.name) },
            confirmButton = {
                TextButton({
                    commitMaterial(history.document.assignMaterialToPerimeter(side, product, catalog))
                    perimeterOffer = null
                }) { Text("На весь периметр") }
            },
            dismissButton = {
                TextButton({ perimeterOffer = null }) { Text("Только на эту линию") }
            },
        )
    }

    if (moreOpen) {
        AlertDialog(
            onDismissRequest = { moreOpen = false },
            title = { Text("Ещё") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (!landscape) {
                        MoreAction("Шов", closed && canEdit) { onMore("seam") }
                        MoreAction("Подсказка", canEdit) { onMore("note") }
                    }
                    MoreAction("По шагам", canEdit) { onMore("steps") }
                    MoreAction("Слои отображения", true) { onMore("layers") }
                    MoreAction("Вписать чертёж", true) { onMore("fit") }
                    MoreAction("Сохранить PDF", exportReady) { onMore("pdf") }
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
                    drafts.discard(doc.id)
                    history = DrawingHistory(lastSaved)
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
        ToolDialog.Template -> Unit
        ToolDialog.Form -> Unit // Inline picker and editor in the canvas layout.
        ToolDialog.FormList -> Unit
        ToolDialog.Layers -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Слои чертежа") }, text = {
            Column {
                LayerToggle("Размеры", dimensionsVisible) { dimensionsVisible = it }
                LayerToggle("Углы", anglesVisible) { anglesVisible = it }
                LayerToggle("Диагонали", diagonalsVisible) { diagonalsVisible = it }
                LayerToggle("Объекты и подсказки", objectsVisible) { objectsVisible = it }
            }
        }, confirmButton = { TextButton({ dialog = null }) { Text("Готово") } })
        ToolDialog.Clear -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Очистить чертёж?") },
            text = {
                Text("Контур, объекты и заметки будут удалены. Отмена доступна в текущем сеансе редактирования. Чтобы сохранить копию, выгрузите архив заказов до очистки.")
            }, dismissButton = { TextButton({ dialog = null }) { Text("Отмена") } },
            confirmButton = { TextButton({ replaceDrawing(null) }) { Text("Очистить") } })
        ToolDialog.ObjectType, ToolDialog.Object -> Unit // Rendered inline in the canvas layout.
        ToolDialog.Note -> TextEntryDialog("Подсказка", "Текст", { dialog = null }) { text ->
            position?.let { commit(doc.copy(notes = doc.notes + DrawingNote(position = it, text = text))) }
            dialog = null; place = Placement.None
        }
        ToolDialog.Rangefinder -> RangefinderDialog(controller = rangefinder, onDismiss = { dialog = null })
        ToolDialog.Seam -> SeamSettingsDialog(display, doc.seamSettings, cutoutLoops, constructionNames, curvedEdges, netArea, { dialog = null }) {
            commit(doc.copy(seamSettings = it))
            dialog = null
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

internal fun objectIcon(kind: DrawingObjectKind): Int = when (kind) {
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

internal fun formIcon(type: String): Int = when (type) {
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
private fun ObjectTypePanel(modifier: Modifier, close: () -> Unit, onPick: (DrawingObjectKind) -> Unit) {
    val groups = listOf(
        "Свет" to listOf(DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER, DrawingObjectKind.LIGHT_LINE, DrawingObjectKind.TRACK, DrawingObjectKind.CONTOUR_LIGHT),
        "Инженерка" to listOf(DrawingObjectKind.VENT, DrawingObjectKind.PIPE, DrawingObjectKind.PROFILE),
        "Проёмы и карниз" to listOf(DrawingObjectKind.DOOR, DrawingObjectKind.WINDOW, DrawingObjectKind.CORNICE),
    )
    Surface(modifier, color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Добавить объект", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = close) { Icon(painterResource(R.drawable.ic_close), "Закрыть выбор объекта") }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val columns = (maxWidth / 104.dp).toInt().coerceIn(1, 4)
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { (group, kinds) ->
                        Text(group, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                        kinds.chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { kind ->
                                    ToolTile(kind.displayName, objectIcon(kind), onClick = { onPick(kind) }, modifier = Modifier.weight(1f))
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerToggle(name: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, change)
        Text(name)
    }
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
