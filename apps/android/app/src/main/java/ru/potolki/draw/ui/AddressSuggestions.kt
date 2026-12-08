package ru.potolki.draw.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.potolki.draw.document.OrderNumberFormat
import ru.potolki.draw.R
import ru.potolki.draw.ui.theme.PotolkiTheme
import ru.potolki.draw.ui.theme.ThemeMode
import java.net.HttpURLConnection
import java.net.URL

private const val PREFS = "address_suggestions"
private const val TOKEN = "dadata_token"

internal fun shouldSuggestAddresses(focused: Boolean, edited: Boolean, value: String, token: String): Boolean =
    focused && edited && token.isNotBlank() && value.trim().length >= 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddressSettingsScreen(
    loadNumbering: () -> OrderNumberFormat,
    saveNumbering: (OrderNumberFormat) -> Boolean,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val drawingPrefs = remember { context.getSharedPreferences(DIMENSION_OFFSET_PREFS, Context.MODE_PRIVATE) }
    var dimensionOffset by remember {
        mutableFloatStateOf(drawingPrefs.getInt(DIMENSION_OFFSET_KEY, DEFAULT_DIMENSION_OFFSET).coerceIn(28, 160).toFloat())
    }
    var token by remember { mutableStateOf(prefs.getString(TOKEN, "").orEmpty()) }
    var saved by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val tabs = listOf("Нумерация", "Обновления", "Подсказки адресов", "Внешний вид")
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopLevelHeader("Настройки")
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp, containerColor = PotolkiTheme.drawingPanels.header) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { focus.clearFocus(); selectedTab = index },
                    text = { Text(title) },
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            SettingsTabContent(visible = selectedTab == 0) {
                OrderNumberingSettings(loadNumbering, saveNumbering)
            }
            SettingsTabContent(visible = selectedTab == 1) {
                AppUpdatesSettings()
            }
            SettingsTabContent(visible = selectedTab == 2) {
                Text("Подсказки адресов", style = MaterialTheme.typography.titleLarge)
                Text("Для подсказок ФИАС нужен API-ключ DaData. На бесплатном тарифе доступны до 10 000 запросов в сутки. Введённый адрес отправляется в DaData; без интернета или ключа адрес можно ввести вручную.")
                OutlinedTextField(token, { token = it.trim(); saved = false }, label = { Text("API-ключ DaData") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = aprioriTextFieldColors())
                Button({ prefs.edit().putString(TOKEN, token.trim()).apply(); saved = true }, colors = aprioriButtonColors()) { Text("Сохранить") }
                if (saved) Text("Настройки сохранены")
            }
            SettingsTabContent(visible = selectedTab == 3) {
                Text("Тема приложения", style = MaterialTheme.typography.titleLarge)
                Text("Выберите оформление приложения.", style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.fillMaxWidth().selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = themeMode == mode,
                                role = Role.RadioButton,
                                onClick = { onThemeChange(mode) },
                            ).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = themeMode == mode, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label)
                        }
                    }
                }
                HorizontalDivider()
                Text("Отступ размеров от стен", style = MaterialTheme.typography.titleLarge)
                Text("Больше отступ — подписи размеров дальше от контура.", style = MaterialTheme.typography.bodyMedium)
                Text(dimensionOffset.toInt().toString() + " dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = dimensionOffset,
                    onValueChange = { dimensionOffset = it },
                    onValueChangeFinished = {
                        drawingPrefs.edit().putInt(DIMENSION_OFFSET_KEY, dimensionOffset.toInt()).apply()
                    },
                    valueRange = 28f..160f,
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SettingsTabContent(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    // Keep each tab composed so unfinished edits and update checks survive switching tabs.
    val visibility = Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        if (visible) {
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        } else {
            layout(0, 0) {}
        }
    }
    Column(
        modifier = visibility
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics {})
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun AddressField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val token = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, "").orEmpty() }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var focused by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf(false) }
    val showSuggestions = shouldSuggestAddresses(focused, edited, value, token)
    LaunchedEffect(value, token, focused, edited) {
        suggestions = emptyList()
        if (showSuggestions) {
            delay(450)
            suggestions = withContext(Dispatchers.IO) { fetchAddresses(value.trim(), token) }
        }
    }
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value,
            { newValue ->
                if (newValue != value) {
                    edited = focused
                    suggestions = emptyList()
                }
                onValueChange(newValue)
            },
            label = { Text(label) },
            trailingIcon = if (value.isNotEmpty()) {
                {
                    IconButton(onClick = { edited = false; suggestions = emptyList(); onValueChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Очистить адрес")
                    }
                }
            } else null,
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) {
                    edited = false
                    suggestions = emptyList()
                }
            }, colors = aprioriTextFieldColors(),
        )
        if (showSuggestions) suggestions.forEach { suggestion ->
            TextButton(onClick = { edited = false; suggestions = emptyList(); onValueChange(suggestion) }, modifier = Modifier.fillMaxWidth()) { Text(suggestion) }
        }
    }
}

private fun fetchAddresses(query: String, token: String): List<String> = try {
    val conn = URL("https://suggestions.dadata.ru/suggestions/api/4_1/rs/suggest/address").openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 4000
        conn.readTimeout = 4000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Token $token")
        conn.outputStream.use { it.write(JSONObject().put("query", query).put("count", 5).toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode != 200) emptyList() else {
            val array = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }).optJSONArray("suggestions")
            if (array == null) emptyList() else (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("value")?.takeIf(String::isNotBlank) }
        }
    } finally { conn.disconnect() }
} catch (_: Exception) { emptyList() }
