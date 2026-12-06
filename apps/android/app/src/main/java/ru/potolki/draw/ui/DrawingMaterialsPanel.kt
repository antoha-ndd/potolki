package ru.potolki.draw.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.production.*
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val MaterialTarget.label get() = kind?.let { "${it.displayName} $title" } ?: title
private val MaterialProduct.label get() = listOf(article, name).filter(String::isNotBlank).joinToString(" · ")
private fun Double.amount() = DecimalFormat("0.###", DecimalFormatSymbols(Locale.forLanguageTag("ru"))).format(this)

@Composable
internal fun DrawingMaterialsPanel(
    modifier: Modifier, doc: DrawingDocument, catalog: MaterialCatalog, targets: List<MaterialTarget>,
    selectedKey: String, onSelect: (String) -> Unit, onChange: (DrawingDocument) -> Unit, onClose: () -> Unit,
    initialCategory: String? = null,
) {
    val target = targets.find { it.key == selectedKey } ?: targets.first()
    val products = remember(catalog) { catalog.materialProducts().sortedBy { it.label } }
    val rows = remember(doc) { doc.materialRows() }
    val byKey = remember(targets) { targets.associateBy { it.key } }
    val current = rows.filter { it.target == target.key }
    var bill by rememberSaveable(target.key) { mutableStateOf(false) }
    var category by rememberSaveable(target.key, initialCategory) { mutableStateOf(initialCategory?.takeIf { it in target.categories } ?: target.categories.first()) }
    var query by rememberSaveable(target.key) { mutableStateOf("") }
    var targetMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var editing by rememberSaveable(target.key) { mutableStateOf<String?>(null) }
    val selectTarget: (String) -> Unit = { key -> bill = false; targetMenu = false; categoryMenu = false; onSelect(key) }
    val categoryTitles = remember { catalogCategories.toMap() }
    val matches = remember(category, query, products, rows) {
        searchMaterialProducts(products, category, query, rows)
    }
    Column(modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (bill) "Ведомость" else "Материалы", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ bill = !bill; targetMenu = false; categoryMenu = false }) { Text(if (bill) "Назначение" else "Ведомость") }
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Закрыть материалы") }
        }
        HorizontalDivider()
        if (bill) {
            val groups = rows.filter { it.target in byKey }.groupBy { it.product.id to it.product.unit }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (groups.isEmpty()) item { Text("В этом потолке пока нет назначенных материалов.") }
                groups.values.sortedBy { it.first().product.label }.forEach { entries ->
                    val product = entries.first().product
                    val amounts = entries.map { materialQuantity(it, byKey.getValue(it.target), targets, rows, doc.cutSpec?.clearedMaterials.orEmpty()) }
                    val missing = amounts.count { it == null }
                    item {
                        Text(product.label, style = MaterialTheme.typography.titleSmall)
                        val known = amounts.filterNotNull()
                        val total = if (known.isEmpty()) "" else "${known.sum().amount()} ${product.unit}"
                        Text(listOf(total, if (missing > 0) "Уточнить количество · $missing" else "").filter(String::isNotEmpty).joinToString(" · "))
                    }
                    items(entries) { row ->
                        val element = byKey.getValue(row.target)
                        TextButton({ selectTarget(row.target); category = row.product.category }) {
                            Text("${element.label} · ${materialQuantity(row, element, targets, rows, doc.cutSpec?.clearedMaterials.orEmpty())?.amount() ?: "—"} ${product.unit}")
                        }
                    }
                    item { HorizontalDivider(Modifier.padding(vertical = 6.dp)) }
                }
            }
        } else {
            Box {
                OutlinedButton({ targetMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(target.label, Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_chevron_down), "Выбрать элемент", Modifier.size(18.dp))
                }
                DropdownMenu(targetMenu, { targetMenu = false }) {
                    targets.forEach { element ->
                        val count = rows.count { it.target == element.key }
                        DropdownMenuItem(text = { Text(element.label + if (count > 0) " · $count" else "") }, onClick = { selectTarget(element.key) })
                    }
                }
            }
            key(target.key, category) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)) {
                    if (current.isNotEmpty()) item { Text("Назначено", style = MaterialTheme.typography.titleSmall) }
                    items(current, key = { "assigned:" + it.product.id }) { row ->
                        val qty = materialQuantity(row, target, targets, rows, doc.cutSpec?.clearedMaterials.orEmpty())
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                Text(row.product.label, style = MaterialTheme.typography.titleSmall)
                                if (row.product.category == "fabrics" && target.key == "canvas" && doc.cutSpec?.fabric == null)
                                    Text("Для раскроя нужно полотно с шириной рулона и усадкой.", style = MaterialTheme.typography.bodySmall)
                                if (row.product.category == "profiles" && target.key == "perimeter" && doc.cutSpec?.profile == null)
                                    Text("Для проверки опуска нужен профиль с монтажными параметрами.", style = MaterialTheme.typography.bodySmall)
                                val amount = qty?.let { "${it.amount()} ${row.product.unit} · " + if (row.quantity == null) "по чертежу" else "вручную" }
                                    ?: "Указать количество · ${row.product.unit}"
                                if (editing == row.product.id) {
                                    var entry by remember(row) { mutableStateOf(row.quantity?.fieldValue().orEmpty()) }
                                    ProductionField("Количество, ${row.product.unit}", entry, { entry = it })
                                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                                        TextButton({
                                            onChange(doc.withMaterialQuantity(row, entry.productionNumber()))
                                            editing = null
                                        }, enabled = entry.isBlank() || entry.productionNumber()?.let { validMaterialQuantity(row.product.unit, it) } == true) { Text("Применить") }
                                        TextButton({ editing = null }) { Text("Отмена") }
                                    }
                                    if (row.quantity != null) TextButton({ onChange(doc.withMaterialQuantity(row, null)); editing = null }) { Text("Сбросить количество") }
                                } else Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton({ editing = row.product.id }, Modifier.weight(1f)) { Text(amount) }
                                    IconButton({ onChange(doc.removeMaterial(row)) }) {
                                        Icon(painterResource(R.drawable.ic_close), "Снять · ${row.product.label}", Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    val similar = targets.count { target.kind != null && target.kind == it.kind && it.key != target.key }
                    if (current.isNotEmpty() && similar > 0) item {
                        OutlinedButton({ onChange(doc.repeatMaterialKit(target, targets)) }) {
                            Text("Повторить комплект на однотипных объектах ($similar)")
                        }
                    }
                    item {
                        Text("Из справочника", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                        Box {
                            TextButton({ categoryMenu = true }) {
                                Icon(painterResource(catalogCategoryIcons.getValue(category)), null, Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(categoryTitles.getValue(category))
                                Icon(painterResource(R.drawable.ic_chevron_down), "Выбрать тип материала", Modifier.size(18.dp))
                            }
                            DropdownMenu(categoryMenu, { categoryMenu = false }) {
                                target.categories.forEach { key ->
                                    DropdownMenuItem(text = { Text(categoryTitles.getValue(key)) }, onClick = {
                                        category = key; query = ""; categoryMenu = false
                                    })
                                }
                            }
                        }
                        ProductionField("Название или артикул", query, { query = it }, numeric = false, clearable = true)
                    }
                    if (matches.isEmpty()) item { Text("Подходящих позиций не найдено") }
                    items(matches, key = { "product:" + it.id }) { product ->
                        val selected = current.any { it.product.id == product.id }
                        Row(Modifier.fillMaxWidth().clickable(enabled = !selected, role = Role.Button) {
                            onChange(doc.assignMaterial(target, product, catalog)); editing = null
                        }.heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(product.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(if (selected) "Назначено" else "+", color = MaterialTheme.colorScheme.primary,
                                style = if (selected) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleLarge)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
