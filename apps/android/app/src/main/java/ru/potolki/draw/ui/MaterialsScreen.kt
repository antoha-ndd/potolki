package ru.potolki.draw.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.production.CeilingProfile
import ru.potolki.draw.production.Fabric
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.production.CatalogItem
import ru.potolki.draw.production.catalogFields
import ru.potolki.draw.production.validCatalogPrice
import ru.potolki.draw.R
import androidx.compose.ui.res.painterResource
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
    "platforms" to "Закладные и платформы", "rings" to "Термокольца и рамки",
    "lighting" to "Светильники и люстры", "light_systems" to "Световые и трековые системы", "curtains" to "Карнизы и комплектующие",
    "inserts" to "Вставки и рассеиватели", "harpoons" to "Гарпун",
    "pipes" to "Обходы труб", "ventilation" to "Вентиляция",
    "consumables" to "Расходные материалы", "other" to "Прочее",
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
internal fun ProductionField(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = true, clearable: Boolean = false) {
    OutlinedTextField(
        value, { onChange(it.take(if (numeric) 18 else 80)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        trailingIcon = if (clearable && value.isNotEmpty()) ({ IconButton({ onChange("") }) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = "Очистить поиск")
        } }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text), colors = aprioriTextFieldColors(),
    )
}

@Composable
internal fun MaterialCatalogContent(
    catalog: MaterialCatalog,
    onSave: (MaterialCatalog) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    var category by remember { mutableStateOf("fabrics") }
    val profiles = category == "profiles"
    var editing by remember { mutableStateOf<String?>(null) }
    var categoryMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf(false) }
    fun save(next: MaterialCatalog) {
        focus.clearFocus()
        failure = !onSave(next)
        if (!failure) editing = null
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val editId = editing
        if (failure) Text("Справочник не удалось сохранить", color = MaterialTheme.colorScheme.error)
        if (editId != null) {
            val fields = remember(editId, category) { mutableStateMapOf<String, String>().apply { putAll(catalog.details[editId].orEmpty()) } }
            val priceValid = validCatalogPrice(fields["price"].orEmpty(), fields["price_date"].orEmpty())
            val detailsContent: @Composable () -> Unit = { CatalogDetails(category, fields) }
            fun withDetails(id: String, next: MaterialCatalog) = next.copy(details = next.details + (id to fields.toMap()))
            if (category != "fabrics" && !profiles) {
                CatalogItemEditor(catalog.items.find { it.id == editId }, category, priceValid, detailsContent, onCancel = { editing = null; failure = false }) { updated ->
                    save(withDetails(updated.id, catalog.copy(items = catalog.items.filterNot { it.id == updated.id } + updated)))
                }
            } else if (profiles) {
                ProfileEditor(catalog.profiles.find { it.id == editId }, priceValid, detailsContent, onCancel = { editing = null; failure = false }) { updated ->
                    val remaining = catalog.profiles.filterNot { it.id == updated.id }
                    save(withDetails(updated.id, catalog.copy(profiles = remaining + updated)))
                }
            } else {
                FabricEditor(catalog.fabrics.find { it.id == editId }, priceValid, detailsContent, onCancel = { editing = null; failure = false }) { updated ->
                    val remaining = catalog.fabrics.filterNot { it.id == updated.id }
                    save(withDetails(updated.id, catalog.copy(fabrics = remaining + updated)))
                }
            }
        } else {
            Box {
                OutlinedButton(onClick = { categoryMenu = true }) {
                    Text("Раздел: ${catalogCategories.firstOrNull { it.first == category }?.second.orEmpty()} ▾")
                }
                DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                    catalogCategories.forEach { (key, title) ->
                        DropdownMenuItem(text = { Text(title) }, onClick = { category = key; categoryMenu = false; query = "" })
                    }
                }
            }
            ProductionField("Поиск по названию или артикулу", query, { query = it }, numeric = false)
            Button({ editing = "" }, colors = aprioriButtonColors()) { Text(if (profiles) "Добавить профиль" else if (category == "fabrics") "Добавить полотно" else "Добавить материал") }
            if (profiles) {
                if (catalog.profiles.isEmpty()) Text("Профилей пока нет")
                catalog.profiles.filter { it.name.contains(query.trim(), ignoreCase = true) }.sortedBy { it.name }.forEach { profile ->
                    CatalogRow(profile.name, "Мин. опуск ${fmt(profile.minimumDropCm)} см") { editing = profile.id }
                }
            } else if (category == "fabrics") {
                if (catalog.fabrics.isEmpty()) Text("Полотен пока нет")
                catalog.fabrics.filter { it.label.contains(query.trim(), ignoreCase = true) }.sortedBy { it.label }.forEach { fabric ->
                    CatalogRow(fabric.label, "В растяжке ${fmt(fabric.stretchedWidthCm)} см · усадка ${fmt(fabric.shrinkAlongPercent)} / ${fmt(fabric.shrinkAcrossPercent)} %") {
                        editing = fabric.id
                    }
                }
            } else {
                val items = catalog.items.filter { it.category == category && (it.name.contains(query.trim(), ignoreCase = true) || it.article.contains(query.trim(), ignoreCase = true)) }.sortedBy { it.name }
                if (items.isEmpty()) Text("Материалов пока нет")
                items.forEach { item ->
                    val details = catalog.details[item.id].orEmpty()
                    val price = details["price"]?.takeIf { it.isNotBlank() }?.let { "$it ${details["currency"].orEmpty()} от ${details["price_date"].orEmpty()}" }.orEmpty()
                    CatalogRow(item.name, listOf(item.article, item.unit, price, item.description).filter { it.isNotBlank() }.joinToString(" · ")) { editing = item.id }
                }
            }
        }
    }
}

@Composable
private fun CatalogItemEditor(existing: CatalogItem?, category: String, priceValid: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (CatalogItem) -> Unit) {
    val id = remember(existing) { existing?.id ?: UUID.randomUUID().toString() }
    var name by remember(id) { mutableStateOf(existing?.name.orEmpty()) }
    var article by remember(id) { mutableStateOf(existing?.article.orEmpty()) }
    var unit by remember(id) { mutableStateOf(existing?.unit ?: "шт.") }
    var description by remember(id) { mutableStateOf(existing?.description.orEmpty()) }
    Text(if (existing == null) "Новый материал" else "Параметры материала", style = MaterialTheme.typography.titleMedium)
    ProductionField("Наименование", name, { name = it }, numeric = false)
    ProductionField("Артикул", article, { article = it }, numeric = false)
    ProductionField("Единица измерения", unit, { unit = it }, numeric = false)
    ProductionField("Описание и характеристики", description, { description = it }, numeric = false)
    details()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onSave(CatalogItem(id, category, name.trim(), article.trim(), unit.trim(), description.trim())) }, enabled = name.isNotBlank() && unit.isNotBlank() && priceValid, colors = aprioriButtonColors()) { Text("Сохранить") }
        TextButton(onCancel) { Text("Отмена") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogDetails(category: String, fields: MutableMap<String, String>) {
    var expanded by remember { mutableStateOf(false) }
    var calendarOpen by remember { mutableStateOf(false) }
    fun value(key: String) = fields[key].orEmpty()
    Text("Цена", style = MaterialTheme.typography.titleMedium)
    ProductionField("Цена за единицу", value("price"), { fields["price"] = it })
    ProductionField("Валюта", value("currency"), { fields["currency"] = it }, numeric = false)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { calendarOpen = !calendarOpen }) {
            Text(if (value("price_date").isBlank()) "Выбрать дату цены" else "Дата: ${value("price_date")}")
        }
        if (value("price_date").isNotBlank()) TextButton(onClick = { fields["price_date"] = "" }) { Text("Очистить") }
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
    if (!validCatalogPrice(value("price"), value("price_date"))) {
        Text("Укажите неотрицательную цену и дату её актуальности либо оставьте оба поля пустыми.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Скрыть дополнительные характеристики" else "Дополнительные характеристики") }
    if (expanded) {
        val common = listOf("Производитель", "Внешний идентификатор", "Примечание")
        (common + catalogFields[category].orEmpty()).forEach { label ->
            ProductionField(label, value(label), { fields[label] = it }, numeric = false)
        }
    }
}

@Composable
private fun CatalogRow(title: String, detail: String, onClick: () -> Unit) {
    OutlinedCard(onClick, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun FabricEditor(existing: Fabric?, priceValid: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (Fabric) -> Unit) {
    val id = remember(existing) { existing?.id ?: UUID.randomUUID().toString() }
    var article by remember(id) { mutableStateOf(existing?.article.orEmpty()) }
    var finish by remember(id) { mutableStateOf(existing?.finish.orEmpty()) }
    var roll by remember(id) { mutableStateOf(existing?.rollWidthCm.fieldValue()) }
    var stretched by remember(id) { mutableStateOf(existing?.stretchedWidthCm.fieldValue()) }
    var along by remember(id) { mutableStateOf(existing?.shrinkAlongPercent.fieldValue()) }
    var across by remember(id) { mutableStateOf(existing?.shrinkAcrossPercent.fieldValue()) }
    val fabric = Fabric(id, article.trim(), finish.trim(), roll.productionNumber() ?: Double.NaN,
        stretched.productionNumber() ?: Double.NaN, along.productionNumber() ?: Double.NaN,
        across.productionNumber() ?: Double.NaN)
    Text(if (existing == null) "Новое полотно" else "Параметры полотна", style = MaterialTheme.typography.titleMedium)
    ProductionField("Артикул", article, { article = it }, numeric = false)
    ProductionField("Фактура", finish, { finish = it }, numeric = false)
    ProductionField("Ширина рулона, см", roll, { roll = it })
    ProductionField("Допустимая ширина в растяжке, см", stretched, { stretched = it })
    ProductionField("Усадка вдоль рулона (X), %", along, { along = it })
    ProductionField("Усадка поперёк рулона (Y), %", across, { across = it })
    if (!fabric.valid) Text("Ширины должны быть больше нуля, а усадка — от 0 до 100 % (без 100 %).", style = MaterialTheme.typography.bodySmall)
    details()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onSave(fabric) }, enabled = fabric.valid && priceValid, colors = aprioriButtonColors()) { Text("Сохранить полотно") }
        TextButton(onCancel) { Text("Отмена") }
    }
}

@Composable
private fun ProfileEditor(existing: CeilingProfile?, priceValid: Boolean, details: @Composable () -> Unit, onCancel: () -> Unit, onSave: (CeilingProfile) -> Unit) {
    val id = remember(existing) { existing?.id ?: UUID.randomUUID().toString() }
    var name by remember(id) { mutableStateOf(existing?.name.orEmpty()) }
    var drop by remember(id) { mutableStateOf(existing?.minimumDropCm.fieldValue()) }
    var minGap by remember(id) { mutableStateOf(existing?.minimumGapCm.fieldValue()) }
    var maxGap by remember(id) { mutableStateOf(existing?.maximumGapCm.fieldValue()) }
    val profile = CeilingProfile(id, name.trim(), drop.productionNumber() ?: Double.NaN, minGap.productionNumber(), maxGap.productionNumber())
    val valid = profile.valid && (minGap.isBlank() || profile.minimumGapCm != null) && (maxGap.isBlank() || profile.maximumGapCm != null)
    Text(if (existing == null) "Новый профиль" else "Параметры профиля", style = MaterialTheme.typography.titleMedium)
    ProductionField("Название профиля", name, { name = it }, numeric = false)
    ProductionField("Минимальный опуск, см", drop, { drop = it })
    ProductionField("Минимальный зазор, см", minGap, { minGap = it })
    ProductionField("Максимальный зазор, см", maxGap, { maxGap = it })
    Text("Укажите обе границы зазора, если у профиля есть допуск.", style = MaterialTheme.typography.bodySmall)
    details()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onSave(profile) }, enabled = valid && priceValid, colors = aprioriButtonColors()) { Text("Сохранить профиль") }
        TextButton(onCancel) { Text("Отмена") }
    }
}
