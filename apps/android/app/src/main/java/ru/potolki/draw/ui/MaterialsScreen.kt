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
import java.util.UUID

internal fun String.productionNumber(): Double? =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

internal fun Double?.fieldValue(): String = this?.toString()?.removeSuffix(".0")?.replace('.', ',').orEmpty()

internal val Fabric.label: String get() = "$article · $finish · ${fmt(rollWidthCm)} см"

@Composable
internal fun ProductionField(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = true) {
    OutlinedTextField(
        value, { onChange(it.take(if (numeric) 18 else 80)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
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
    var profiles by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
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
            if (profiles) {
                ProfileEditor(catalog.profiles.find { it.id == editId }, onCancel = { editing = null; failure = false }) { updated ->
                    val remaining = catalog.profiles.filterNot { it.id == updated.id }
                    save(catalog.copy(profiles = remaining + updated))
                }
            } else {
                FabricEditor(catalog.fabrics.find { it.id == editId }, onCancel = { editing = null; failure = false }) { updated ->
                    val remaining = catalog.fabrics.filterNot { it.id == updated.id }
                    save(catalog.copy(fabrics = remaining + updated))
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!profiles, { profiles = false }, { Text("Полотна") })
                FilterChip(profiles, { profiles = true }, { Text("Профили") })
            }
            Button({ editing = "" }, colors = aprioriButtonColors()) { Text(if (profiles) "Добавить профиль" else "Добавить полотно") }
            if (profiles) {
                if (catalog.profiles.isEmpty()) Text("Профилей пока нет")
                catalog.profiles.sortedBy { it.name }.forEach { profile ->
                    CatalogRow(profile.name, "Мин. опуск ${fmt(profile.minimumDropCm)} см") { editing = profile.id }
                }
            } else {
                if (catalog.fabrics.isEmpty()) Text("Полотен пока нет")
                catalog.fabrics.sortedBy { it.label }.forEach { fabric ->
                    CatalogRow(fabric.label, "В растяжке ${fmt(fabric.stretchedWidthCm)} см · усадка ${fmt(fabric.shrinkAlongPercent)} / ${fmt(fabric.shrinkAcrossPercent)} %") {
                        editing = fabric.id
                    }
                }
            }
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
private fun FabricEditor(existing: Fabric?, onCancel: () -> Unit, onSave: (Fabric) -> Unit) {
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onSave(fabric) }, enabled = fabric.valid, colors = aprioriButtonColors()) { Text("Сохранить полотно") }
        TextButton(onCancel) { Text("Отмена") }
    }
}

@Composable
private fun ProfileEditor(existing: CeilingProfile?, onCancel: () -> Unit, onSave: (CeilingProfile) -> Unit) {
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onSave(profile) }, enabled = valid, colors = aprioriButtonColors()) { Text("Сохранить профиль") }
        TextButton(onCancel) { Text("Отмена") }
    }
}
