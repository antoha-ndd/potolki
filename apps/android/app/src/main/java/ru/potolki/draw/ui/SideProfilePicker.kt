package ru.potolki.draw.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

@Composable
internal fun SideProfilePicker(
    modifier: Modifier,
    document: DrawingDocument,
    catalog: MaterialCatalog,
    target: MaterialTarget,
    category: String,
    onConfirm: (DrawingDocument) -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable(target.key, category) { mutableStateOf("") }
    var selectedId by rememberSaveable(target.key, category) { mutableStateOf<String?>(null) }
    val title = when (category) { "profiles" -> "Профиль"; "fabrics" -> "Полотно"; else -> "Гарпун" }
    val products = remember(catalog) { catalog.materialProducts() }
    val assignments = remember(document) { document.materialRows() }
    val matches = remember(products, assignments, query, category) {
        searchMaterialProducts(products, category, query, assignments)
    }

    Column(modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$title · ${target.title}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Закрыть выбор") }
        }
        ProductionField(when (category) { "profiles" -> "Поиск профиля"; "fabrics" -> "Поиск полотна"; else -> "Поиск гарпуна" }, query, { query = it }, numeric = false, clearable = true)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (matches.isEmpty()) item { Text(when (category) { "profiles" -> "Профили не найдены"; "fabrics" -> "Полотна не найдены"; else -> "Гарпуны не найдены" }) }
            items(matches, key = { it.id }) { profile ->
                val selected = selectedId == profile.id
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (selected) 72.dp else 48.dp)
                            .clickable(role = Role.Button) { selectedId = profile.id }
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(listOf(profile.article, profile.name).filter { it.isNotBlank() }.joinToString(" · "),
                                style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                            if (assignments.any { it.product.id == profile.id && it.product.category == category }) {
                                Text("Уже назначен", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (selected) {
                            TextButton(onClick = { onConfirm(document.assignMaterial(target, profile, catalog)) }) {
                                Text("ОК?")
                            }
                        }
                    }
                }
            }
        }
    }
}
