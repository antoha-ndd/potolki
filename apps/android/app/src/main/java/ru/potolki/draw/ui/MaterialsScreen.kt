package ru.potolki.draw.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.production.CeilingProfile
import ru.potolki.draw.production.Fabric
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.production.CatalogItem
import ru.potolki.draw.production.validCatalogPrice
import ru.potolki.draw.production.validCatalogStock
import ru.potolki.draw.production.isFromCatalogExchange
import java.util.UUID
import java.time.Instant
import java.time.ZoneOffset
import java.time.LocalDate

internal fun String.productionNumber(): Double? =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

internal fun Double?.fieldValue(): String = this?.toString()?.removeSuffix(".0")?.replace('.', ',').orEmpty()

internal val Fabric.label: String get() = "$article · $finish · ${fmt(rollWidthCm)} см"

internal val catalogCategories = listOf(
    "fabrics" to "Полотна", "profiles" to "Профили", "fasteners" to "Крепёж",
    "platforms" to "Закладные", "rings" to "Кольца и рамки",
    "lighting" to "Светильники", "light_systems" to "Линии и треки", "curtains" to "Карнизы",
    "inserts" to "Вставки", "harpoons" to "Гарпун",
    "pipes" to "Обходы труб", "ventilation" to "Вентиляция",
    "consumables" to "Расходники", "other" to "Прочее",
)

internal val catalogCategoryIcons = mapOf(
    "fabrics" to R.drawable.ic_catalog_fabric, "profiles" to R.drawable.ic_catalog_profile,
    "fasteners" to R.drawable.ic_catalog_fastener, "platforms" to R.drawable.ic_catalog_platform,
    "rings" to R.drawable.ic_catalog_ring, "lighting" to R.drawable.ic_catalog_light,
    "light_systems" to R.drawable.ic_catalog_track, "curtains" to R.drawable.ic_catalog_curtain,
    "inserts" to R.drawable.ic_catalog_insert, "harpoons" to R.drawable.ic_catalog_harpoon,
    "pipes" to R.drawable.ic_catalog_pipe, "ventilation" to R.drawable.ic_catalog_vent,
    "consumables" to R.drawable.ic_catalog_consumable, "other" to R.drawable.ic_catalog_box,
)

@Composable
internal fun ProductionField(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = true, readOnly: Boolean = false, clearable: Boolean = false) {
    OutlinedTextField(
        value, { onChange(it.take(if (numeric) 18 else 80)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        readOnly = readOnly,
        trailingIcon = if (clearable && value.isNotEmpty()) ({ SearchClearButton { onChange("") } }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text), colors = aprioriTextFieldColors(),
    )
}

@Composable
internal fun SearchClearButton(onClear: () -> Unit) {
    IconButton(onClick = onClear) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Очистить поиск") }
}

@Composable
internal fun MaterialCatalogContent(
    catalog: MaterialCatalog,
    onSave: (MaterialCatalog) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    var category by rememberSaveable { mutableStateOf("fabrics") }
    var categoriesCollapsed by rememberSaveable { mutableStateOf(false) }
    val profiles = category == "profiles"
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var failure by remember { mutableStateOf(false) }
    val closeEditor = {
        focus.clearFocus()
        editing = null
        failure = false
    }
    BackHandler(enabled = editing != null, onBack = closeEditor)
    fun save(next: MaterialCatalog) {
        focus.clearFocus()
        failure = !onSave(next)
        if (!failure) editing = null
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val compact = maxWidth < 600.dp
        var phoneCategoriesExpanded by rememberSaveable { mutableStateOf(false) }
        val compactEditor = editing != null && compact
        val showCategoryLabels = !compactEditor && if (compact) phoneCategoriesExpanded else !categoriesCollapsed
        val navigationWidth = if (showCategoryLabels) (maxWidth * 0.4f).coerceIn(140.dp, 200.dp) else 56.dp
        Row(Modifier.fillMaxSize()) {
            if (!compactEditor) {
                Column(Modifier.width(navigationWidth).fillMaxHeight().padding(horizontal = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (showCategoryLabels) {
                            Text("Категории", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                        }
                        IconButton(onClick = {
                            if (compact) phoneCategoriesExpanded = !showCategoryLabels else categoriesCollapsed = !categoriesCollapsed
                        }) {
                            Icon(
                                painterResource(R.drawable.ic_chevron_right),
                                contentDescription = if (showCategoryLabels) "Свернуть категории" else "Развернуть категории",
                                modifier = Modifier.rotate(if (showCategoryLabels) 180f else 0f),
                            )
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        catalogCategories.forEach { (key, title) ->
                            val isCurrent = category == key
                            FilledTonalButton(
                                onClick = {
                                    category = key
                                    query = ""
                                    failure = false
                                    phoneCategoriesExpanded = false
                                    focus.clearFocus()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).semantics { selected = isCurrent },
                                enabled = editing == null || isCurrent,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                                    contentColor = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        painterResource(catalogCategoryIcons.getValue(key)),
                                        contentDescription = title.takeUnless { showCategoryLabels },
                                        modifier = Modifier.size(24.dp),
                                    )
                                    if (showCategoryLabels) {
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            title, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                VerticalDivider(Modifier.fillMaxHeight())
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val editId = editing
                if (failure) Text("Справочник не удалось сохранить", color = MaterialTheme.colorScheme.error)
                if (editId != null) {
                    val catalogItem = catalog.items.find { it.id == editId }
                    val fields = rememberSaveable(editId, category, saver = catalogDetailsSaver) {
                        mutableStateMapOf<String, String>().apply { putAll(catalog.details[editId].orEmpty()) }
                    }
                    val fromExchange = fields.isFromCatalogExchange()
                    val commercialFieldsValid = fromExchange || (
                        validCatalogPrice(fields["price"].orEmpty(), fields["price_date"].orEmpty()) &&
                            validCatalogStock(fields["stock"].orEmpty())
                    )
                    val detailsContent: @Composable () -> Unit = { CatalogDetails(fields, fromExchange) }
                    fun withDetails(id: String, next: MaterialCatalog) = next.copy(details = next.details + (id to fields.toMap()))
                    if (category != "fabrics" && !profiles) {
                        CatalogItemEditor(catalogItem, category, commercialFieldsValid, fromExchange, detailsContent, onCancel = closeEditor) { updated ->
                            save(withDetails(updated.id, catalog.copy(items = catalog.items.filterNot { it.id == updated.id } + updated)))
                        }
                    } else if (profiles) {
                        ProfileEditor(catalog.profiles.find { it.id == editId }, catalogItem, commercialFieldsValid, fromExchange, detailsContent, onCancel = closeEditor) { updated ->
                            val remaining = catalog.profiles.filterNot { it.id == updated.id }
                            save(withDetails(updated.id, catalog.copy(profiles = remaining + updated, items = catalog.items.filterNot { it.id == updated.id })))
                        }
                    } else {
                        FabricEditor(catalog.fabrics.find { it.id == editId }, catalogItem, commercialFieldsValid, fromExchange, detailsContent, onCancel = closeEditor) { updated ->
                            val remaining = catalog.fabrics.filterNot { it.id == updated.id }
                            save(withDetails(updated.id, catalog.copy(fabrics = remaining + updated, items = catalog.items.filterNot { it.id == updated.id })))
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(catalogCategories.first { it.first == category }.second, style = MaterialTheme.typography.titleMedium)
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val narrowSearch = maxWidth < 440.dp
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    query, { query = it.take(80) }, modifier = Modifier.weight(1f),
                                    label = { Text(if (narrowSearch) "Поиск" else "Поиск по названию или артикулу") },
                                    trailingIcon = if (query.isNotEmpty()) ({ SearchClearButton { query = "" } }) else null,
                                    singleLine = true, colors = aprioriTextFieldColors(),
                                )
                                Button(
                                    onClick = { editing = "" },
                                    colors = aprioriButtonColors(),
                                    contentPadding = if (narrowSearch) PaddingValues(horizontal = 8.dp) else ButtonDefaults.ContentPadding,
                                ) { Text("Добавить", maxLines = 1) }
                            }
                        }
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val items = catalog.items.filter {
                                it.category == category && (it.name.contains(query.trim(), ignoreCase = true) || it.article.contains(query.trim(), ignoreCase = true))
                            }.sortedBy { it.name }
                            if (profiles) {
                                if (catalog.profiles.isEmpty() && items.isEmpty()) Text("Профилей пока нет")
                                catalog.profiles.filter { it.name.contains(query.trim(), ignoreCase = true) }.sortedBy { it.name }.forEach { profile ->
                                    CatalogRow(profile.name, "Мин. опуск ${fmt(profile.minimumDropCm)} см", catalog.details[profile.id].orEmpty()) { editing = profile.id }
                                }
                            } else if (category == "fabrics") {
                                if (catalog.fabrics.isEmpty() && items.isEmpty()) Text("Полотен пока нет")
                                catalog.fabrics.filter { it.label.contains(query.trim(), ignoreCase = true) }.sortedBy { it.label }.forEach { fabric ->
                                    CatalogRow(
                                        fabric.label,
                                        "В растяжке ${fmt(fabric.stretchedWidthCm)} см · усадка ${fmt(fabric.shrinkAlongPercent)} / ${fmt(fabric.shrinkAcrossPercent)} %",
                                        catalog.details[fabric.id].orEmpty(),
                                    ) {
                                        editing = fabric.id
                                    }
                                }
                            } else if (items.isEmpty()) {
                                Text("Материалов пока нет")
                            }
                            items.forEach { item ->
                                val details = catalog.details[item.id].orEmpty()
                                if (profiles || category == "fabrics") {
                                    val title = listOf(item.article, item.name).filter { it.isNotBlank() }.joinToString(" · ")
                                    CatalogRow(title, "Заполните параметры для расчёта", details) { editing = item.id }
                                } else {
                                    val description = listOf(item.article, item.unit, item.description).filter { it.isNotBlank() }.joinToString(" · ")
                                    CatalogRow(item.name, description, details) { editing = item.id }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val catalogDetailsSaver = Saver<androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>, HashMap<String, String>>(
    save = { HashMap(it) },
    restore = { saved -> mutableStateMapOf<String, String>().apply { putAll(saved) } },
)

@Composable
private fun CatalogItemEditor(existing: CatalogItem?, category: String, commercialFieldsValid: Boolean, fromExchange: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (CatalogItem) -> Unit) {
    val id = rememberSaveable(existing) { existing?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable(id) { mutableStateOf(existing?.name.orEmpty()) }
    var article by rememberSaveable(id) { mutableStateOf(existing?.article.orEmpty()) }
    var unit by rememberSaveable(id) { mutableStateOf(existing?.unit ?: "шт.") }
    var description by rememberSaveable(id) { mutableStateOf(existing?.description.orEmpty()) }
    CatalogEditor(
        title = if (existing == null) "Новый материал" else "Параметры материала",
        canSave = name.isNotBlank() && unit.isNotBlank() && commercialFieldsValid,
        fromExchange = fromExchange,
        onBack = onCancel,
        onSave = { onSave(CatalogItem(id, category, name.trim(), article.trim(), unit.trim(), description.trim())) },
    ) {
        ProductionField("Наименование", name, { name = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Артикул", article, { article = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Единица измерения", unit, { unit = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Описание и характеристики", description, { description = it }, numeric = false, readOnly = fromExchange)
        details()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogDetails(fields: MutableMap<String, String>, fromExchange: Boolean) {
    var calendarOpen by remember { mutableStateOf(false) }
    fun value(key: String) = fields[key].orEmpty()
    ProductionField("Остаток", value("stock"), { fields["stock"] = it }, readOnly = fromExchange)
    if (!fromExchange && !validCatalogStock(value("stock"))) {
        Text("Укажите неотрицательный остаток.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    Text("Цена", style = MaterialTheme.typography.titleMedium)
    ProductionField("Цена за единицу", value("price"), { fields["price"] = it }, readOnly = fromExchange)
    run {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { calendarOpen = !calendarOpen }, enabled = !fromExchange) {
                Text(if (value("price_date").isBlank()) "Выбрать дату цены" else "Дата: ${value("price_date")}")
            }
            if (!fromExchange && value("price_date").isNotBlank()) TextButton(onClick = { fields["price_date"] = "" }) { Text("Очистить") }
        }
        if (calendarOpen) {
            val initial = remember { runCatching { LocalDate.parse(value("price_date")).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }
            val state = rememberDatePickerState(initialSelectedDateMillis = initial)
            DatePicker(state = state, title = null, headline = null, showModeToggle = false, modifier = Modifier.widthIn(max = 360.dp))
            TextButton(onClick = {
                state.selectedDateMillis?.let { fields["price_date"] = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                calendarOpen = false
            }, enabled = state.selectedDateMillis != null) { Text("Выбрать дату") }
        }
        if (!fromExchange && !validCatalogPrice(value("price"), value("price_date"))) {
            Text("Укажите неотрицательную цену и дату её актуальности либо оставьте оба поля пустыми.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
    CatalogImageField(value("image_uri"), readOnly = fromExchange) { uri ->
        if (uri.isEmpty()) fields.remove("image_uri") else fields["image_uri"] = uri
    }
}

@Composable
private fun CatalogRow(title: String, detail: String, fields: Map<String, String>, onClick: () -> Unit) {
    val price = fields["price"].orEmpty().ifBlank { "—" }
    val stock = fields["stock"].orEmpty().ifBlank { "—" }
    OutlinedCard(onClick, Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (fields.isFromCatalogExchange()) {
                    Icon(painterResource(R.drawable.ic_sync), contentDescription = "Получено через обмен", modifier = Modifier.size(16.dp))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Цена: $price", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                    Text("Остаток: $stock", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun CatalogExchangeBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_sync), null, Modifier.size(12.dp))
            Text("Из обмена", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun FabricEditor(existing: Fabric?, starter: CatalogItem?, commercialFieldsValid: Boolean, fromExchange: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (Fabric) -> Unit) {
    val id = rememberSaveable(existing, starter) { existing?.id ?: starter?.id ?: UUID.randomUUID().toString() }
    var article by rememberSaveable(id) { mutableStateOf(existing?.article ?: starter?.article.orEmpty()) }
    var finish by rememberSaveable(id) { mutableStateOf(existing?.finish ?: starter?.name.orEmpty()) }
    var roll by rememberSaveable(id) { mutableStateOf(existing?.rollWidthCm.fieldValue()) }
    var stretched by rememberSaveable(id) { mutableStateOf(existing?.stretchedWidthCm.fieldValue()) }
    var along by rememberSaveable(id) { mutableStateOf(existing?.shrinkAlongPercent.fieldValue()) }
    var across by rememberSaveable(id) { mutableStateOf(existing?.shrinkAcrossPercent.fieldValue()) }
    val fabric = Fabric(id, article.trim(), finish.trim(), roll.productionNumber() ?: Double.NaN,
        stretched.productionNumber() ?: Double.NaN, along.productionNumber() ?: Double.NaN,
        across.productionNumber() ?: Double.NaN)
    CatalogEditor(
        title = if (existing == null && starter == null) "Новое полотно" else "Параметры полотна",
        canSave = fabric.valid && commercialFieldsValid,
        fromExchange = fromExchange,
        onBack = onCancel,
        onSave = { onSave(fabric) },
    ) {
        ProductionField("Артикул", article, { article = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Фактура", finish, { finish = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Ширина рулона, см", roll, { roll = it }, readOnly = fromExchange)
        ProductionField("Допустимая ширина в растяжке, см", stretched, { stretched = it }, readOnly = fromExchange)
        ProductionField("Усадка вдоль рулона (X), %", along, { along = it }, readOnly = fromExchange)
        ProductionField("Усадка поперёк рулона (Y), %", across, { across = it }, readOnly = fromExchange)
        if (!fromExchange && !fabric.valid) Text("Ширины должны быть больше нуля, а усадка — от 0 до 100 % (без 100 %).", style = MaterialTheme.typography.bodySmall)
        details()
    }
}

@Composable
private fun ProfileEditor(existing: CeilingProfile?, starter: CatalogItem?, commercialFieldsValid: Boolean, fromExchange: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (CeilingProfile) -> Unit) {
    val id = rememberSaveable(existing, starter) { existing?.id ?: starter?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable(id) { mutableStateOf(existing?.name ?: starter?.name.orEmpty()) }
    var drop by rememberSaveable(id) { mutableStateOf(existing?.minimumDropCm.fieldValue()) }
    var minGap by rememberSaveable(id) { mutableStateOf(existing?.minimumGapCm.fieldValue()) }
    var maxGap by rememberSaveable(id) { mutableStateOf(existing?.maximumGapCm.fieldValue()) }
    val profile = CeilingProfile(id, name.trim(), drop.productionNumber() ?: Double.NaN, minGap.productionNumber(), maxGap.productionNumber())
    val valid = profile.valid && (minGap.isBlank() || profile.minimumGapCm != null) && (maxGap.isBlank() || profile.maximumGapCm != null)
    CatalogEditor(
        title = if (existing == null && starter == null) "Новый профиль" else "Параметры профиля",
        canSave = valid && commercialFieldsValid,
        fromExchange = fromExchange,
        onBack = onCancel,
        onSave = { onSave(profile) },
    ) {
        ProductionField("Название профиля", name, { name = it }, numeric = false, readOnly = fromExchange)
        ProductionField("Минимальный опуск, см", drop, { drop = it }, readOnly = fromExchange)
        ProductionField("Минимальный зазор, см", minGap, { minGap = it }, readOnly = fromExchange)
        ProductionField("Максимальный зазор, см", maxGap, { maxGap = it }, readOnly = fromExchange)
        Text("Укажите обе границы зазора, если у профиля есть допуск.", style = MaterialTheme.typography.bodySmall)
        details()
    }
}

@Composable
private fun CatalogEditor(
    title: String,
    canSave: Boolean,
    fromExchange: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onBack, modifier = Modifier.heightIn(min = 52.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { Text("Назад", style = MaterialTheme.typography.titleSmall) }
        Button(
            onSave, modifier = Modifier.heightIn(min = 52.dp), enabled = canSave && !fromExchange, colors = aprioriButtonColors(),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) { Text("Сохранить", style = MaterialTheme.typography.titleSmall) }
    }
    HorizontalDivider()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (fromExchange) {
            CatalogExchangeBadge()
            Text("Товар получен через обмен. Редактирование недоступно.", style = MaterialTheme.typography.bodySmall)
        }
        content()
    }
}
