package ru.potolki.draw.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import ru.potolki.draw.document.DrawingLevel
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.depthCm
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.isWallOpening
import ru.potolki.draw.geometry.widthCm
import ru.potolki.draw.geometry.withDimensions
import ru.potolki.draw.production.*
import ru.potolki.draw.ui.theme.PotolkiTheme

private enum class CutSection(val title: String) {
    Settings("Параметры потолка"), Drop("Опуск потолка"), Seams("Направление и швы"),
}

@Composable
internal fun CuttingPanel(
    modifier: Modifier,
    spec: CutSpec,
    result: CutResult,
    surveyReady: Boolean,
    cutReady: Boolean,
    issues: List<InstallationIssue>,
    objects: List<DrawingObject>,
    levels: List<DrawingLevel>,
    origin: Vec2?,
    catalog: MaterialCatalog,
    document: DrawingDocument,
    onDocumentUpdate: (DrawingDocument) -> Unit,
    onUpdate: (CutSpec) -> Unit,
    onObjectUpdate: (DrawingObject) -> Unit,
    onSurvey: () -> Unit,
    onRecommend: () -> Boolean,
    onClose: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var choosingFabric by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf<CutSection?>(null) }
    var selectedObject by remember { mutableStateOf<String?>(null) }
    var recommendFailed by remember { mutableStateOf(false) }
    var objectsExpanded by remember { mutableStateOf(false) }
    fun back() {
        focus.clearFocus()
        when {
            choosingFabric -> choosingFabric = false
            selectedObject != null -> selectedObject = null
            section != null -> section = null
            else -> onClose()
        }
    }

    BackHandler(enabled = choosingFabric || selectedObject != null || section != null) { back() }
    if (choosingFabric) {
        SideProfilePicker(modifier, document, catalog, MaterialTarget("canvas", "Полотно потолка", listOf("fabrics")), "fabrics",
            onConfirm = { updated -> onDocumentUpdate(updated); choosingFabric = false; recommendFailed = false },
            onClose = { choosingFabric = false })
        return
    }
    Surface(modifier, color = PotolkiTheme.drawingPanels.panel, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column {
            val item = objects.firstOrNull { it.id == selectedObject }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val title = when {
                    item != null -> item.kind.displayName
                    else -> section?.title ?: "Раскрой"
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ back() }) { Text(if (item != null || section != null) "Назад" else "Свернуть") }
            }
            run {
                val scroll = key(section, item?.id) { rememberScrollState() }
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item != null) {
                        key(item.id) {
                            InstallationObjectFields(item, origin, catalog.profiles) {
                                focus.clearFocus()
                                onObjectUpdate(it)
                                selectedObject = null
                            }
                        }
                    } else if (section == CutSection.Settings) {
                        CutSettingsFields(spec, catalog.profiles, onUpdate)
                    } else if (section == CutSection.Drop) {
                        CeilingDropFields(spec, onUpdate) { section = null }
                    } else if (section == CutSection.Seams) {
                        result.problem?.let { Text(it.label(), color = MaterialTheme.colorScheme.error) }
                        result.plan?.let { PlanReadout(it) }
                        ManualSeamFields(spec, result.plan, onUpdate)
                    } else {
                        Text(
                            when {
                                cutReady -> "Раскрой рассчитан"
                                surveyReady -> "Замер готов"
                                else -> "Завершите замер"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (!surveyReady) OutlinedButton(onSurvey) { Text("К промерам") }
                        Text("1. Выберите полотно", style = MaterialTheme.typography.titleSmall)
                        FilledTonalButton({ choosingFabric = true }, modifier = Modifier.fillMaxWidth()) { Text("Выбрать полотно") }
                        val assignedFabric = document.materialRows().firstOrNull { it.target == "canvas" && it.product.category == "fabrics" }?.product
                        (assignedFabric?.let { listOf(it.article, it.name).filter(String::isNotBlank).joinToString(" · ") } ?: spec.fabric?.label)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("2. Настройте раскрой", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton({ section = CutSection.Drop }, modifier = Modifier.fillMaxWidth()) { Text("Опуск потолка") }
                        Text(spec.dropCm?.let { "${fmt(it)} см" } ?: "Не указан", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton({ section = CutSection.Settings }, modifier = Modifier.fillMaxWidth()) { Text("Параметры и припуски") }
                        OutlinedButton({ section = CutSection.Seams }, modifier = Modifier.fillMaxWidth()) { Text("Направление и швы") }
                        if (catalog.fabrics.isNotEmpty() && surveyReady) {
                            OutlinedButton({ recommendFailed = !onRecommend() }) {
                                Text(if (spec.fabric == null) "Подобрать рулон" else "Подобрать по фактуре")
                            }
                            if (recommendFailed) Text("Для этих параметров рулон не найден", color = MaterialTheme.colorScheme.error)
                        }
                        if (surveyReady) {
                            Text("3. Результат", style = MaterialTheme.typography.titleSmall)
                            result.problem?.let {
                                Text(if (it == CutProblem.Fabric && assignedFabric != null) "У выбранного полотна не заполнены ширина и усадка в справочнике." else it.label(), color = MaterialTheme.colorScheme.error)
                                if (it == CutProblem.SeamZone || it == CutProblem.Offset || it == CutProblem.RollWidth) {
                                    TextButton({ section = CutSection.Seams }) { Text("К настройкам швов") }
                                }
                            }
                            result.plan?.let { plan -> PlanReadout(plan) }
                        }

                        val visibleIssues = issues.filterNot { it.objectId == null && !it.contour && it.message == "Укажите общий опуск потолка" }
                        if (visibleIssues.isNotEmpty() || result.objectId != null) {
                            Text("Проверки", style = MaterialTheme.typography.titleSmall)
                            visibleIssues.forEach { issue ->
                                val related = objects.firstOrNull { it.id == issue.objectId }
                                if (issue.contour) {
                                    TextButton(onClose) { Text(issue.message) }
                                } else if (related == null) {
                                    TextButton({ section = CutSection.Settings }) { Text(issue.message) }
                                } else {
                                    val index = objects.indexOf(related) + 1
                                    TextButton({ selectedObject = related.id }) {
                                        Text("№$index ${related.kind.displayName} · ${issue.message}")
                                    }
                                }
                            }
                            result.objectId?.let { id ->
                                val related = objects.firstOrNull { it.id == id }
                                if (related != null) {
                                    TextButton({ selectedObject = id }) { Text("Проверить объект: ${related.kind.displayName}") }
                                }
                            }
                        }
                        if (objects.isNotEmpty() || levels.isNotEmpty()) {
                            TextButton({ objectsExpanded = !objectsExpanded }) {
                                Text(if (objectsExpanded) "Скрыть узлы и объекты" else "Узлы и объекты (${objects.size + levels.size})")
                            }
                            if (objectsExpanded) {
                                levels.forEachIndexed { index, level -> Text("Перепад ${index + 1} · ${fmt(level.heightCm)} см") }
                                objects.forEachIndexed { index, node ->
                                    TextButton({ selectedObject = node.id }) {
                                        Text("№${index + 1} ${node.kind.displayName}" + (origin?.let { " · ${coordinates(node, it)}" } ?: ""))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanReadout(plan: CutPlan) {
    val seams = plan.offsetsCm.size
    Text("Полотен: ${plan.strips.size} · Швов: $seams")
    Text("Направление раскатки ${fmt(plan.directionDeg)}° · Ширина контура поперёк ${fmt(plan.acrossSpanCm)} см", style = MaterialTheme.typography.bodySmall)
    Text("Расход рулона ${fmt(plan.rollLengthCm / 100)} пог. м · ${fmt(plan.rollAreaCm2 / 10_000)} м²", style = MaterialTheme.typography.titleSmall)
    plan.strips.forEachIndexed { index, strip ->
        Text("Полотно ${index + 1} · ${fmt(strip.widthCm)} × ${fmt(strip.lengthCm)} см", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun <T> CataloguePicker(
    current: String?, placeholder: String, options: List<T>, label: (T) -> String, onPick: (T?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton({ expanded = true }, enabled = options.isNotEmpty() || current != null) {
            Text(current ?: placeholder)
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem({ Text(label(option)) }, {
                    expanded = false
                    onPick(option)
                })
            }
            if (current != null) DropdownMenuItem({ Text("Снять выбор") }, {
                expanded = false
                onPick(null)
            })
        }
    }
}

@Composable
private fun CutSettingsFields(spec: CutSpec, profiles: List<CeilingProfile>, onUpdate: (CutSpec) -> Unit) {
    var length by remember(spec.alongAllowanceCm) { mutableStateOf(spec.alongAllowanceCm.fieldValue()) }
    var width by remember(spec.acrossAllowanceCm) { mutableStateOf(spec.acrossAllowanceCm.fieldValue()) }
    var gap by remember(spec.gapCm) { mutableStateOf(spec.gapCm.fieldValue()) }
    val focus = LocalFocusManager.current
    CataloguePicker(spec.profile?.name, "Профиль потолка", profiles.sortedBy { it.name }, { it.name }) {
        onUpdate(spec.copy(profile = it))
    }
    spec.profile?.let { profile ->
        val gapLabel = profile.minimumGapCm?.let { " · Зазор ${fmt(it)}–${fmt(requireNotNull(profile.maximumGapCm))} см" }.orEmpty()
        Text("Минимальный опуск ${fmt(profile.minimumDropCm)} см$gapLabel", style = MaterialTheme.typography.bodySmall)
    }
    ProductionField("Зазор профиля, см", gap, { gap = it })
    ProductionField("Припуск на каждом торце, см", length, { length = it })
    ProductionField("Припуск на каждой кромке, см", width, { width = it })
    val along = length.productionNumber()
    val across = width.productionNumber()
    val optionalValid = gap.isBlank() || (gap.productionNumber()?.let { it >= 0 } == true)
    Button({
        focus.clearFocus()
        onUpdate(spec.copy(
            alongAllowanceCm = requireNotNull(along), acrossAllowanceCm = requireNotNull(across),
            gapCm = gap.productionNumber(),
        ))
    }, enabled = along != null && along >= 0 && across != null && across >= 0 && optionalValid, colors = aprioriButtonColors()) {
        Text("Применить параметры")
    }
}

@Composable
private fun CeilingDropFields(spec: CutSpec, onUpdate: (CutSpec) -> Unit, onDone: () -> Unit) {
    var drop by remember(spec.dropCm) { mutableStateOf(spec.dropCm.fieldValue()) }
    val value = drop.productionNumber()
    val focus = LocalFocusManager.current
    ProductionField("Опуск от перекрытия, см", drop, { drop = it })
    Button({
        focus.clearFocus()
        onUpdate(spec.copy(dropCm = value))
        onDone()
    }, enabled = drop.isBlank() || (value != null && value >= 0), colors = aprioriButtonColors()) {
        Text("Применить")
    }
}

@Composable
private fun ManualSeamFields(spec: CutSpec, plan: CutPlan?, onUpdate: (CutSpec) -> Unit) {
    val saved = spec.manual
    var angle by remember(saved, plan?.directionDeg) { mutableStateOf((saved?.directionDeg ?: plan?.directionDeg ?: 0.0).fieldValue()) }
    var offsets by remember(saved, plan?.offsetsCm) {
        mutableStateOf((saved?.offsetsCm ?: plan?.offsetsCm.orEmpty()).joinToString(" ") { fmt(it) })
    }
    val focus = LocalFocusManager.current
    Text("Угол от оси X. Отступы поперёк рулона от крайней точки контура. Разделяйте отступы пробелами.", style = MaterialTheme.typography.bodySmall)
    ProductionField("Направление, °", angle, { angle = it })
    ProductionField("Отступы швов, см", offsets, { offsets = it }, numeric = false)
    val numbers = if (offsets.isBlank()) emptyList() else offsets.trim().split(Regex("\\s+")).map { it.productionNumber() }
    val value = angle.productionNumber()
    Button({
        focus.clearFocus()
        onUpdate(spec.copy(manual = ManualSeams(requireNotNull(value), numbers.filterNotNull())))
    }, enabled = value != null && numbers.all { it != null && it > 0 }, colors = aprioriButtonColors()) { Text("Применить швы") }
    if (saved != null) TextButton({
        focus.clearFocus()
        onUpdate(spec.copy(manual = null))
    }) { Text("Автоматический раскрой") }
}

private fun coordinates(item: DrawingObject, origin: Vec2): String =
    "X ${fmt(item.position.x - origin.x)} см, Y ${fmt(item.position.y - origin.y)} см"

@Composable
private fun InstallationObjectFields(item: DrawingObject, origin: Vec2?, profiles: List<CeilingProfile>, onApply: (DrawingObject) -> Unit) {
    var drop by remember { mutableStateOf(item.installationNumber(MountDrop).fieldValue()) }
    var clearance by remember { mutableStateOf(item.installationNumber(OpeningClearance).fieldValue()) }
    var depth by remember { mutableStateOf(item.installationNumber(NicheRequiredDepth).fieldValue()) }
    var actualDepth by remember { mutableStateOf(item.depthCm.fieldValue()) }
    var backing by remember { mutableStateOf(item.attributes[BackingConfirmed] == "true") }
    var profile by remember { mutableStateOf(item.installationProfile()) }
    var gap by remember { mutableStateOf(item.installationNumber(GapAtNode).fieldValue()) }
    val opening = item.kind.isWallOpening
    val cornice = item.kind == DrawingObjectKind.CORNICE
    origin?.let { Text("От точки A · ${coordinates(item, it)}") }
    ProductionField("Опуск у объекта, см", drop, { drop = it })
    if (opening) ProductionField("От перекрытия до верха проёма, см", clearance, { clearance = it })
    if (cornice) {
        ProductionField("Глубина ниши на плане, см", actualDepth, { actualDepth = it })
        ProductionField("Требуемая глубина ниши, см", depth, { depth = it })
    }
    if (item.kind.acceptsProfile) {
        CataloguePicker(profile?.name, "Профиль узла", profiles.sortedBy { it.name }, { it.name }) { profile = it }
        if (profile != null) ProductionField("Зазор профиля узла, см", gap, { gap = it })
    }
    if (item.kind.requiresBacking) Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(backing, { backing = it })
        Text("Закладная предусмотрена")
    }
    val numbers = buildMap {
        put(MountDrop, drop)
        if (opening) put(OpeningClearance, clearance)
        if (cornice) put(NicheRequiredDepth, depth)
        if (profile != null) put(GapAtNode, gap)
    }
    val valid = numbers.values.all { it.isBlank() || (it.productionNumber()?.let { value -> value >= 0 } == true) }
    Button({
        val updated = (item.attributes - numbers.keys - ProfileAtNode - GapAtNode).toMutableMap()
        numbers.forEach { (key, text) -> text.productionNumber()?.let { updated[key] = it.toString() } }
        if (item.kind.requiresBacking) updated[BackingConfirmed] = backing.toString()
        profile?.let { updated[ProfileAtNode] = it.toJson().toString() }
        val node = item.copy(attributes = updated)
        onApply(if (cornice) node.withDimensions(node.widthCm, requireNotNull(actualDepth.productionNumber())) else node)
    }, enabled = valid && (!cornice || actualDepth.productionNumber()?.let { it > 0 } == true), colors = aprioriButtonColors()) {
        Text("Применить к объекту")
    }
}

private fun CutProblem.label(): String = when (this) {
    CutProblem.Fabric -> "Выберите полотно из справочника"
    CutProblem.Geometry -> "Проверьте контур и вырезы"
    CutProblem.Allowance -> "Проверьте значения припусков"
    CutProblem.Offset -> "Швы должны иметь разные отступы внутри контура"
    CutProblem.RollWidth -> "Полотно с припусками не помещается в рулон. Измените рулон, направление или швы."
    CutProblem.SeamZone -> "Шов проходит через световую линию или трек. Сместите шов либо смените направление."
}
