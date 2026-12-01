package ru.potolki.draw.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import ru.potolki.draw.R
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientDirectory
import ru.potolki.draw.document.ClientKind
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingStore
import ru.potolki.draw.document.Order
import ru.potolki.draw.document.OrderQuery
import ru.potolki.draw.document.OrderSort
import ru.potolki.draw.document.OrderStatus
import ru.potolki.draw.document.Project
import ru.potolki.draw.document.RoomNames
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.production.MaterialStore
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.ui.components.DataRow
import ru.potolki.draw.ui.components.StatusPill
import ru.potolki.draw.ui.components.StatusPlaceholder
import ru.potolki.draw.ui.theme.NumericText
import ru.potolki.draw.ui.theme.PotolkiTheme
import ru.potolki.draw.ui.theme.ORDER_DETAILS_MIN_WIDTH_DP
import ru.potolki.draw.ui.theme.ORDER_TABLE_MIN_WIDTH_DP
import ru.potolki.draw.ui.theme.Sizes

/** Русское склонение: 1 угол, 2–4 угла, 5+ углов (spec: числа читаются, а не «пляшут»). */
internal fun pluralForm(n: Int, one: String, few: String, many: String): String {
    val m = n % 100
    val m10 = n % 10
    return when {
        m10 == 1 && m != 11 -> one
        m10 in 2..4 && m !in 12..14 -> few
        else -> many
    }
}

/** Где находится пользователь: раздел верхнего уровня, заказ или чертёж потолка. */
internal sealed interface Route {
    data class Orders(val clientFilterId: String? = null) : Route
    data object Clients : Route
    data object Materials : Route
    data object Exchange : Route
    data object Settings : Route
    data class OrderRoute(val orderId: String) : Route
    data class CeilingRoute(val orderId: String, val ceilingId: String) : Route
}

/** The app shell: it owns the project and routes between the sections and screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PotolkiApp() {
    val context = LocalContext.current
    val store = remember { DrawingStore(context.applicationContext) }
    var project by remember { mutableStateOf(store.loadProject()) }
    val materialStore = remember { MaterialStore(context.applicationContext) }
    val loadedCatalog = remember { runCatching { materialStore.load() } }
    var catalog by remember { mutableStateOf(loadedCatalog.getOrElse { MaterialCatalog() }) }
    var warning by remember { mutableStateOf(store.lastProjectLoad?.warning) }
    var warningAcknowledged by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<Route>(Route.Orders()) }

    val blocked = store.lastProjectLoad?.preservedRejectedCopy == true && !warningAcknowledged
    fun persist(next: Project) {
        if (blocked) return
        store.saveProject(next)
        project = next
    }
    fun saveCatalog(next: MaterialCatalog): Boolean {
        if (loadedCatalog.isFailure || runCatching { materialStore.save(next) }.isFailure) return false
        catalog = next
        return true
    }
    fun navigateToCeiling(orderId: String, destination: CeilingDestination, edited: DrawingDocument?): Boolean {
        val order = project.orders.firstOrNull { it.id == orderId } ?: return false
        val updated = moveToCeiling(order, destination, edited) ?: return false
        if (blocked && (edited != null || destination is CeilingDestination.New)) return false
        if (!blocked && updated != order && runCatching { persist(project.save(updated)) }.isFailure) return false
        route = Route.CeilingRoute(orderId, updated.activeCeilingId)
        return true
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun navigate(target: Route) {
        route = target
        scope.launch { drawerState.close() }
    }
    fun openDrawer() { scope.launch { drawerState.open() } }

    when (val current = route) {
        is Route.Orders, is Route.Clients, is Route.Materials, is Route.Exchange, is Route.Settings -> {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = { AppDrawer(current = current, onNavigate = ::navigate) },
            ) {
                when (current) {
                    is Route.Orders -> OrdersScreen(
                        project = project,
                        warning = warning,
                        onAcknowledgeWarning = { warning = null; warningAcknowledged = true },
                        onOpenOrder = { route = Route.OrderRoute(it) },
                        onCreateOrder = {
                            // Номер и дата заполняются сами; первый потолок заводится сразу, и
                            // замерщик оказывается на пустом холсте, а не на форме.
                            val created = Order(number = project.nextNumber)
                            persist(project.save(created).renumbered())
                            route = Route.CeilingRoute(created.id, created.ceilings.first().id)
                        },
                        onDeleteOrder = { id -> persist(project.remove(id).renumbered()) },
                        onRestoreOrder = { order -> persist(project.save(order).renumbered()) },
                        onArchiveOrder = { id -> persist(project.setArchived(id, archived = true)) },
                        onUnarchiveOrder = { id -> persist(project.setArchived(id, archived = false)) },
                        canRestore = store.hasProjectBackup(),
                        onRestore = {
                            store.restoreProjectBackup()?.let {
                                project = it
                                warningAcknowledged = true
                            }
                        },
                        onOpenMenu = ::openDrawer,
                        clientFilterId = current.clientFilterId,
                    )
                    is Route.Clients -> ClientsScreen(
                        directory = project.clients,
                        onSaveClient = { client -> persist(project.saveClient(client)) },
                        onDeleteClient = { id -> persist(project.removeClient(id)) },
                        onOpenMenu = ::openDrawer,
                        onOpenClientOrders = { id -> navigate(Route.Orders(clientFilterId = id)) },
                    )
                    is Route.Materials -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                        TopLevelHeader("Материалы", { openDrawer() })
                        if (loadedCatalog.isFailure) {
                            Text("Справочник не удалось открыть", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
                        } else {
                            MaterialCatalogContent(catalog, { saveCatalog(it) }, Modifier.fillMaxSize())
                        }
                    }
                    is Route.Exchange -> PlaceholderScreen(
                        title = "Обмен данными",
                        description = "Раздел появится в следующих версиях: выгрузка DXF/SVG и спецификации в цех.",
                        onOpenMenu = ::openDrawer,
                    )
                    is Route.Settings -> PlaceholderScreen(
                        title = "Настройки",
                        description = "Настройки приложения появятся в следующих версиях.",
                        onOpenMenu = ::openDrawer,
                    )
                    else -> Unit
                }
            }
        }
        is Route.OrderRoute -> {
            val order = project.orders.firstOrNull { it.id == current.orderId }
            if (order == null) {
                LaunchedEffect(Unit) { route = Route.Orders() }
            } else {
                OrderScreen(
                    order = order,
                    client = project.clientOf(order),
                    directory = project.clients,
                    onBack = { route = Route.Orders() },
                    onOrderChange = { persist(project.save(it)) },
                    onOpenCeiling = { ceilingId -> route = Route.CeilingRoute(order.id, ceilingId) },
                    onClientSelected = { id -> persist(project.save(order.copy(clientId = id))) },
                    onClientSaved = { saved -> persist(project.save(order.copy(clientId = saved.id)).saveClient(saved)) },
                    onOpenClientOrders = { id -> navigate(Route.Orders(clientFilterId = id)) },
                )
            }
        }
        is Route.CeilingRoute -> {
            val order = project.orders.firstOrNull { it.id == current.orderId }
            val ceiling = order?.ceilings?.firstOrNull { it.id == current.ceilingId }
            if (order == null || ceiling == null) {
                LaunchedEffect(Unit) { route = Route.Orders() }
            } else {
                SketchEditor(
                    document = ceiling,
                    orderCeilings = order.ceilings,
                    catalog = catalog,
                    onCatalogSave = { saveCatalog(it) },
                    onDocumentChange = { updated -> persist(project.save(order.save(updated))) },
                    onMoveToCeiling = { destination, edited -> navigateToCeiling(order.id, destination, edited) },
                    onBack = { route = Route.OrderRoute(order.id) },
                )
            }
        }
    }
}

/** Содержимое бокового меню (spec: скрываемое меню главной страницы). */
@Composable
private fun AppDrawer(current: Route, onNavigate: (Route) -> Unit) {
    ModalDrawerSheet {
        Column(Modifier.padding(16.dp).statusBarsPadding()) {
            Text("Априори", style = MaterialTheme.typography.headlineSmall)
            Text("Замер потолков", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        DrawerEntry("Заказы", R.drawable.ic_orders, current is Route.Orders) { onNavigate(Route.Orders()) }
        DrawerEntry("Клиенты", R.drawable.ic_person, current is Route.Clients) { onNavigate(Route.Clients) }
        DrawerEntry("Материалы", R.drawable.ic_tag, current is Route.Materials) { onNavigate(Route.Materials) }
        DrawerEntry("Обмен данными", R.drawable.ic_sync, current is Route.Exchange) { onNavigate(Route.Exchange) }
        DrawerEntry("Настройки", R.drawable.ic_settings, current is Route.Settings) { onNavigate(Route.Settings) }
    }
}

@Composable
private fun DrawerEntry(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) },
        icon = { Icon(painterResource(icon), contentDescription = null) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    )
}

/** Шапка раздела верхнего уровня: кнопка меню слева, заголовок и необязательный хвост. */
@Composable
private fun TopLevelHeader(
    title: String,
    onOpenMenu: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onOpenMenu) {
            Icon(painterResource(R.drawable.ic_menu), contentDescription = "Меню", tint = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) trailing()
    }
}

/** Справочник клиентов как отдельный раздел: поиск, список, добавление и удаление. */
@Composable
private fun ClientsScreen(
    directory: ClientDirectory,
    onSaveClient: (Client) -> Unit,
    onDeleteClient: (String) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenClientOrders: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Client?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val found = remember(directory, query) { directory.search(query) }

    // Стабильный черновик нового клиента: id не меняется при каждой рекомпозиции.
    val newDraft = remember(adding) { if (adding) Client() else null }
    val draft = editing ?: newDraft

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Шапка: меню, «Клиенты» и поиск в одной строке.
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onOpenMenu) {
                    Icon(painterResource(R.drawable.ic_menu), contentDescription = "Меню", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text("Клиенты", style = MaterialTheme.typography.headlineLarge)
                if (draft == null) {
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        query,
                        { query = it.take(60) },
                        Modifier.weight(1f),
                        placeholder = { Text("Имя, ИНН, телефон…") },
                        singleLine = true,
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            if (draft != null) {
                ClientEditorPanel(
                    client = draft,
                    directory = directory,
                    isNew = editing == null,
                    onSave = { saved -> editing = null; adding = false; onSaveClient(saved) },
                    onCancel = { editing = null; adding = false },
                    onOpenOrders = editing?.let { { onOpenClientOrders(it.id) } },
                    modifier = Modifier.weight(1f, fill = false).imePadding()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                if (found.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                        Text(
                            if (directory.clients.isEmpty()) "Справочник пуст" else "Ничего не найдено",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(found, key = { it.id }) { item ->
                            Row(
                                Modifier.fillMaxWidth().clickable { editing = item }.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOf(item.kind.label, item.phone, item.email).filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton({ deleting = item.id }) {
                                    Icon(painterResource(R.drawable.ic_trash), contentDescription = "Удалить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                        item { Spacer(Modifier.height(88.dp)) }
                    }
                }
            }
        }
        if (draft == null) {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("Новый клиент") },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            )
        }
    }

    deleting?.let { id ->
        val target = directory.find(id)
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить клиента?") },
            text = { Text("${target?.fullName.orEmpty()} будет убран из справочника. У заказов, где он выбран, клиент станет пустым.") },
            dismissButton = { TextButton({ deleting = null }) { Text("Отмена") } },
            confirmButton = { TextButton({ deleting = null; onDeleteClient(id) }) { Text("Удалить") } },
        )
    }
}

/** Пустой раздел-заглушка для будущих возможностей. */
@Composable
private fun PlaceholderScreen(title: String, description: String, onOpenMenu: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopLevelHeader(title = title, onOpenMenu = onOpenMenu)
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** The order list: a dense table, always-visible search, filter chips and one big action (spec §4.1). */
@Composable
private fun OrdersScreen(
    project: Project,
    warning: String?,
    onAcknowledgeWarning: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onCreateOrder: () -> Unit,
    onDeleteOrder: (String) -> Unit,
    onRestoreOrder: (Order) -> Unit,
    onArchiveOrder: (String) -> Unit,
    onUnarchiveOrder: (String) -> Unit,
    canRestore: Boolean,
    onRestore: () -> Unit,
    onOpenMenu: () -> Unit,
    clientFilterId: String? = null,
) {
    var query by remember(clientFilterId) { mutableStateOf(OrderQuery(clientId = clientFilterId)) }
    var menuOpen by remember { mutableStateOf(false) }
    var clientFilterOpen by remember { mutableStateOf(false) }
    var periodOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    BackHandler(enabled = periodOpen || clientFilterOpen) {
        focus.clearFocus()
        periodOpen = false
        clientFilterOpen = false
    }

    fun resetFilters() {
        focus.clearFocus()
        periodOpen = false
        clientFilterOpen = false
        query = OrderQuery(sort = query.sort)
    }

    fun deleteWithUndo(order: Order) {
        if (project.orders.size <= 1) return
        onDeleteOrder(order.id)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Заказ №${order.number} удалён",
                actionLabel = "Отменить",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onRestoreOrder(order)
        }
    }

    /** Свайп вправо: помещает заказ в архив (или возвращает из него) с окном отмены 3 секунды. */
    fun toggleArchive(order: Order) {
        val toArchive = !order.archived
        if (toArchive) onArchiveOrder(order.id) else onUnarchiveOrder(order.id)
        scope.launch {
            val answer = withTimeoutOrNull(3000) {
                snackbarHostState.showSnackbar(
                    message = if (toArchive) "Заказ №${order.number} в архиве" else "Заказ №${order.number} возвращён из архива",
                    actionLabel = "Отменить",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (answer == SnackbarResult.ActionPerformed) {
                if (toArchive) onUnarchiveOrder(order.id) else onArchiveOrder(order.id)
            }
        }
    }

    val measurements = remember(project.orders) {
        project.orders.associate { order -> order.id to OrderMeasurements(order.ceilings) }
    }
    val visible = remember(project.orders, query, project.clients) {
        if (query.sort == OrderSort.AreaDesc) {
            query.copy(sort = OrderSort.CreatedDesc).apply(project.orders, project.clients)
                .sortedByDescending { measurements.getValue(it.id).areaM2 }
        } else {
            query.apply(project.orders, project.clients)
        }
    }
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= ORDER_TABLE_MIN_WIDTH_DP * configuration.fontScale.coerceAtLeast(1f)
    val filterClient = project.clients.find(query.clientId)
    val statusOptions = remember(project.orders) { (OrderStatus.values + OrderQuery().availableStatuses(project.orders)).distinct() }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 1240.dp).fillMaxSize().imePadding()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                val search: @Composable (Modifier) -> Unit = { modifier ->
                    OutlinedTextField(
                        value = query.text,
                        onValueChange = { query = query.copy(text = it) },
                        label = { Text("Поиск по заказам") },
                        placeholder = { Text("Номер, адрес или клиент", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = modifier,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        trailingIcon = if (query.text.isNotEmpty()) {
                            {
                                IconButton({ query = query.copy(text = "") }) {
                                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Очистить поиск")
                                }
                            }
                        } else null,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onOpenMenu) {
                        Icon(painterResource(R.drawable.ic_menu), contentDescription = "Меню", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("Заказы", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.weight(1f))
                    if (wide) search(Modifier.width(360.dp))
                    if (canRestore) Box {
                        IconButton({ menuOpen = true }) {
                            Icon(painterResource(R.drawable.ic_more), contentDescription = "Действия", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Восстановить предыдущую версию") },
                                onClick = { menuOpen = false; onRestore() },
                            )
                        }
                    }
                }
                if (!wide) search(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val period = listOfNotNull(
                        query.dateFrom?.let { "с ${isoToShort(it)}" },
                        query.dateTo?.let { "по ${isoToShort(it)}" },
                    ).joinToString(" ")
                    OutlinedButton(
                        onClick = { focus.clearFocus(); clientFilterOpen = false; periodOpen = !periodOpen },
                        colors = filterFieldColors(period.isNotEmpty() || periodOpen, false),
                    ) {
                        Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (period.isEmpty()) "Период" else "Период · $period")
                    }
                    OutlinedButton(
                        onClick = { query = query.copy(archived = !query.archived) },
                        colors = filterFieldColors(query.archived, false),
                    ) {
                        Icon(painterResource(R.drawable.ic_archive), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Архив", maxLines = 1)
                    }
                    Box {
                        var sortOpen by remember { mutableStateOf(false) }
                        OutlinedButton({ sortOpen = true }) { Text("Сортировка: ${query.sort.label}") }
                        DropdownMenu(sortOpen, { sortOpen = false }) {
                            OrderSort.entries.forEach { option ->
                                DropdownMenuItem({ Text(option.label) }, {
                                    sortOpen = false
                                    query = query.copy(sort = option)
                                })
                            }
                        }
                    }
                    val clientActive = query.clientId != null && query.clientEnabled
                    val clientDisabled = query.clientId != null && !query.clientEnabled
                    Box {
                        OutlinedButton(
                            onClick = { periodOpen = false; clientFilterOpen = !clientFilterOpen },
                            colors = filterFieldColors(clientActive, clientDisabled),
                        ) {
                            Icon(painterResource(R.drawable.ic_person), contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (filterClient != null) filterClient.shortName else "Клиент: все", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (query.clientId != null) Spacer(Modifier.width(28.dp))
                        }
                        if (query.clientId != null) {
                            ClearCross("Сбросить клиента", filterContentColor(clientActive, clientDisabled)) {
                                query = query.copy(clientId = null, clientEnabled = true)
                            }
                        }
                    }
                    val statusActive = query.status != null && query.statusEnabled
                    val statusDisabled = query.status != null && !query.statusEnabled
                    Box {
                        var statusOpen by remember { mutableStateOf(false) }
                        OutlinedButton(
                            onClick = { statusOpen = true },
                            colors = filterFieldColors(statusActive, statusDisabled),
                        ) {
                            Text(if (query.status == null) "Статус: все" else query.status.orEmpty(), maxLines = 1)
                            if (query.status != null) Spacer(Modifier.width(28.dp))
                        }
                        DropdownMenu(statusOpen, { statusOpen = false }) {
                            DropdownMenuItem({ Text("Все статусы") }, { statusOpen = false; query = query.copy(status = null, statusEnabled = true) })
                            statusOptions.forEach { stage ->
                                DropdownMenuItem({ Text(stage) }, { statusOpen = false; query = query.copy(status = stage, statusEnabled = true) })
                            }
                        }
                        if (query.status != null) {
                            ClearCross("Сбросить статус", filterContentColor(statusActive, statusDisabled)) {
                                query = query.copy(status = null, statusEnabled = true)
                            }
                        }
                    }
                    if (query.hasSelection) {
                        TextButton({ resetFilters() }) { Text("Сбросить") }
                    }
                }
                if (periodOpen) {
                    PeriodFilterPanel(
                        from = query.dateFrom,
                        to = query.dateTo,
                        onClose = { periodOpen = false },
                        onApply = { from, to ->
                            query = query.copy(dateFrom = from, dateTo = to, dateFromEnabled = true, dateToEnabled = true)
                            periodOpen = false
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 520.dp),
                    )
                }
                if (clientFilterOpen) {
                    ClientSelectionPanel(
                        directory = project.clients,
                        selectedId = query.clientId,
                        showAll = true,
                        onClose = { clientFilterOpen = false },
                        onPick = { id -> query = query.copy(clientId = id, clientEnabled = true); clientFilterOpen = false },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 520.dp),
                    )
                }
                warning?.let {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(it, Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.bodySmall)
                            TextButton({ onAcknowledgeWarning() }) { Text("Понятно") }
                        }
                    }
                }

                if (visible.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            when {
                                project.orders.isEmpty() -> "Заказов пока нет"
                                !query.isActive -> "Нет активных заказов"
                                query.archived && project.orders.none { it.archived } -> "Архив пуст"
                                else -> "Ни один заказ не подходит под фильтр"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (query.isActive) {
                            TextButton({ resetFilters() }) { Text("Сбросить фильтры") }
                        } else if (project.orders.any { it.archived }) {
                            TextButton({ query = query.copy(archived = true) }) { Text("Открыть архив") }
                        }
                    }
                } else if (wide) {
                    OrderTable(
                        orders = visible,
                        clients = project.clients,
                        measurements = measurements,
                        onOpen = onOpenOrder,
                        onArchive = { toggleArchive(it) },
                        onDelete = { deleteWithUndo(it) },
                        canDelete = project.orders.size > 1,
                    )
                } else {
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                        items(visible, key = { it.id }) { order ->
                            OrderCard(
                                order = order,
                                client = project.clients.find(order.clientId),
                                measurements = measurements.getValue(order.id),
                                onOpen = onOpenOrder,
                                onArchive = { toggleArchive(order) },
                                onDelete = { deleteWithUndo(order) },
                                canDelete = project.orders.size > 1,
                            )
                        }
                        item { Spacer(Modifier.height(88.dp)) }
                    }
                }
            }

            SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp))

            if (!periodOpen && !clientFilterOpen) {
                ExtendedFloatingActionButton(
                    onClick = onCreateOrder,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text("Новый заказ") },
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
                )
            }
        }
        }
}

/** Шапка остаётся на месте, пока прокручиваются заказы. */
@Composable
private fun OrderTable(
    orders: List<Order>,
    clients: ClientDirectory,
    measurements: Map<String, OrderMeasurements>,
    onOpen: (String) -> Unit,
    onArchive: (Order) -> Unit,
    onDelete: (Order) -> Unit,
    canDelete: Boolean,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
            OrderTableRow(
                modifier = Modifier.heightIn(min = 40.dp),
                identity = { OrderColumnLabel("Заказ / дата") },
                client = { OrderColumnLabel("Клиент / адрес") },
                stage = { OrderColumnLabel("Статус") },
                metrics = { OrderColumnLabel("Площадь / монтаж", TextAlign.End) },
                actions = {},
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(orders, key = { _, it -> it.id }) { index, order ->
                val client = clients.find(order.clientId)
                val zebra = if (index % 2 == 0) MaterialTheme.colorScheme.surface else PotolkiTheme.zebra
                SwipeToArchiveRow(onAction = { onArchive(order) }) {
                    OrderTableRow(
                        modifier = Modifier.background(zebra).clickable { onOpen(order.id) }.padding(vertical = 8.dp),
                        identity = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("№${order.number}", style = MaterialTheme.typography.titleMedium)
                                OrderSecondaryText(order.date.takeIf { it.isNotBlank() }?.let(::isoToShort) ?: "—")
                            }
                        },
                        client = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(client?.fullName ?: "Клиент не указан", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                OrderSecondaryText(order.address.ifBlank { "Адрес не указан" })
                            }
                        },
                        stage = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OrderStage(order)
                                if (order.archived) ArchiveBadge()
                            }
                        },
                        metrics = {
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                OrderArea(measurements.getValue(order.id))
                                order.installDate.takeIf { it.isNotBlank() }?.let { OrderSecondaryText(isoToShort(it)) }
                            }
                        },
                        actions = { OrderActions(order, canDelete, { onArchive(order) }, { onDelete(order) }) },
                    )
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

@Composable
private fun OrderTableRow(
    modifier: Modifier,
    identity: @Composable () -> Unit,
    client: @Composable () -> Unit,
    stage: @Composable () -> Unit,
    metrics: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().then(modifier).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1.05f)) { identity() }
        Box(Modifier.weight(2.8f)) { client() }
        Box(Modifier.weight(1.4f)) { stage() }
        Box(Modifier.weight(1.25f), contentAlignment = Alignment.CenterEnd) { metrics() }
        Box(Modifier.width(48.dp)) { actions() }
    }
}

@Composable
private fun OrderColumnLabel(label: String, align: TextAlign = TextAlign.Start) {
    Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = align)
}

@Composable
private fun OrderSecondaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun OrderStage(order: Order) {
    if (order.status.isBlank()) StatusPlaceholder() else StatusPill(order.status)
}

@Composable
private fun OrderArea(measurements: OrderMeasurements) {
    val area = measurements.areaM2
    if (area != null) {
        Text("${fmt(area)} м²", style = NumericText.medium)
        if (!measurements.allReady) OrderSecondaryText("Только готовые")
    } else {
        OrderSecondaryText("Черновик")
    }
}

/** Небольшая метка «Архив» у строки заказа, помещённого в архив. */
@Composable
private fun ArchiveBadge() {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
        Text(
            "Архив",
            Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * Строка со свайпом вправо: жест помещает заказ в архив (или возвращает из него).
 * Строка всегда возвращается на место — это действие, а не «удаление», поэтому состояние
 * свайпа не залипает и не требует сброса вручную.
 */
@Composable
private fun SwipeToArchiveRow(
    onAction: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 96.dp.toPx() }
    val maxOffset = with(density) { 240.dp.toPx() }
    var offset by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxWidth()) {
        // Только цветовая подложка при сдвиге — без иконки и подписи.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer))
        Box(
            Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta -> offset = (offset + delta).coerceIn(0f, maxOffset) },
                    onDragStopped = {
                        if (offset >= threshold) onAction()
                        offset = 0f
                    },
                ),
        ) {
            content()
        }
    }
}

/** Узкий экран: карточка заказа теми же двумя уровнями. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderCard(
    order: Order,
    client: Client?,
    measurements: OrderMeasurements,
    onOpen: (String) -> Unit,
    onArchive: (Order) -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
) {
    SwipeToArchiveRow(
        onAction = { onArchive(order) },
    ) {
        Card(
            onClick = { onOpen(order.id) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OrderSecondaryText(listOfNotNull("№${order.number}", order.date.takeIf { it.isNotBlank() }?.let(::isoToShort)).joinToString(" · "))
                    Text(order.address.ifBlank { "Адрес не указан" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    OrderSecondaryText(client?.fullName ?: "Клиент не указан")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { OrderStage(order) }
                        Column(horizontalAlignment = Alignment.End) { OrderArea(measurements) }
                    }
                    if (order.archived) ArchiveBadge()
                    order.installDate.takeIf { it.isNotBlank() }?.let { OrderSecondaryText("Монтаж · ${isoToShort(it)}") }
                }
                OrderActions(order, canDelete, { onArchive(order) }, onDelete)
            }
        }
    }
}

@Composable
private fun OrderActions(order: Order, canDelete: Boolean, onArchive: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(R.drawable.ic_more), contentDescription = "Действия заказа №${order.number}")
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(if (order.archived) "Вернуть из архива" else "В архив") },
                onClick = {
                    open = false
                    onArchive()
                },
            )
            DropdownMenuItem(
                text = { Text("Удалить") },
                enabled = canDelete,
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/** Экран заказа: потолки и данные (spec §4.2). Планшет — две панели, телефон — вкладки. */
@Composable
private fun OrderScreen(
    order: Order,
    client: Client?,
    directory: ClientDirectory,
    onBack: () -> Unit,
    onOrderChange: (Order) -> Unit,
    onOpenCeiling: (String) -> Unit,
    onClientSelected: (String?) -> Unit,
    onClientSaved: (Client) -> Unit,
    onOpenClientOrders: (String) -> Unit,
) {
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= ORDER_DETAILS_MIN_WIDTH_DP * configuration.fontScale.coerceAtLeast(1f)
    var tab by remember(order.id) { mutableIntStateOf(0) }
    val measurements = remember(order.ceilings) { OrderMeasurements(order.ceilings) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1240.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onBack, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("‹ Заказы") }
                        Text(order.displayName, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(order.address.ifBlank { "Адрес не указан" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            OrderStage(order)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val area = measurements.areaM2
                            Text(area?.let { "${fmt(it)} м²" } ?: "—", style = NumericText.large)
                            OrderSecondaryText(
                                when {
                                    area == null -> "Площадь"
                                    !measurements.allReady -> "Готовые потолки"
                                    else -> "Общая площадь"
                                }
                            )
                        }
                    }
                }
            }

            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CeilingsPanel(
                        order = order,
                        measurements = measurements,
                        onOrderChange = onOrderChange,
                        onOpenCeiling = onOpenCeiling,
                        modifier = Modifier.weight(1.7f).fillMaxHeight(),
                    )
                    DataPanel(
                        order = order,
                        client = client,
                        directory = directory,
                        onOrderChange = onOrderChange,
                        onClientSelected = onClientSelected,
                        onClientSaved = onClientSaved,
                        onOpenClientOrders = onOpenClientOrders,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                TabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("Потолки") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("Данные") })
                }
                if (tab == 0) {
                    CeilingsPanel(order, measurements, onOrderChange, onOpenCeiling, Modifier.weight(1f))
                } else {
                    DataPanel(order, client, directory, onOrderChange, onClientSelected, onClientSaved, onOpenClientOrders, Modifier.weight(1f).padding(horizontal = 12.dp))
                }
            }
        }
    }
}

/** Плитки потолков с миниатюрами (левая панель / первая вкладка). */
@Composable
private fun CeilingsPanel(
    order: Order,
    measurements: OrderMeasurements,
    onOrderChange: (Order) -> Unit,
    onOpenCeiling: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuFor by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Потолки · ${order.ceilings.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            FilledTonalButton({ adding = true }) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Добавить")
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(order.ceilings, key = { it.id }) { ceiling ->
                val corners = ceiling.base?.let { base -> base.vertices.indices.count { base.isCorner(it) } } ?: 0
                val measured = measurements[ceiling]
                Card(onClick = { onOpenCeiling(ceiling.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CeilingThumbnail(ceiling, measured, Modifier.width(Sizes.thumbnailWidth).height(Sizes.thumbnailHeight))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(ceiling.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val details = measured.areaLabel?.let { area ->
                                "Замер готов · $area · ${fmt(measured.perimeterCm / 100.0)} м"
                            } ?: measured.statusLabel
                            Text(details, style = MaterialTheme.typography.bodySmall, color = if (measured.conflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (measured.ready) {
                                OrderSecondaryText("$corners ${pluralForm(corners, "угол", "угла", "углов")} · ${ceiling.objects.size} ${pluralForm(ceiling.objects.size, "объект", "объекта", "объектов")}")
                            }
                            Text(
                                if (measured.ready) "Открыть чертёж" else if (ceiling.base == null) "Начать замер" else "Продолжить замер",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Box {
                            IconButton({ menuFor = ceiling.id }) {
                                Icon(painterResource(R.drawable.ic_more), contentDescription = "Ещё", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(menuFor == ceiling.id, { menuFor = null }) {
                                DropdownMenuItem({ Text("Чертить") }, { menuFor = null; onOpenCeiling(ceiling.id) })
                                DropdownMenuItem({ Text("Переименовать") }, { menuFor = null; renaming = ceiling.id })
                                DropdownMenuItem({ Text("Удалить") }, { menuFor = null; deleting = ceiling.id }, enabled = order.ceilings.size > 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        AddCeilingDialog({ adding = false }) { title -> adding = false; onOrderChange(order.addCeiling(title)) }
    }
    renaming?.let { id ->
        val ceiling = order.ceilings.firstOrNull { it.id == id }
        TextEntryDialog("Название потолка", "Например, Гостиная", { renaming = null }, initial = ceiling?.title.orEmpty()) { title ->
            renaming = null
            onOrderChange(order.renameCeiling(id, title))
        }
    }
    deleting?.let { id ->
        val ceiling = order.ceilings.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить потолок?") },
            text = { Text("«${ceiling?.title.orEmpty()}» будет удалён вместе с замерами и объектами. Отменить это нельзя.") },
            dismissButton = { TextButton({ deleting = null }) { Text("Отмена") } },
            confirmButton = { TextButton({ deleting = null; onOrderChange(order.removeCeiling(id)) }) { Text("Удалить") } },
        )
    }
}

/** Поля заказа: автосохранение, календарь для дат, пилюля статуса (spec §4.2). */
@Composable
private fun DataPanel(
    order: Order,
    client: Client?,
    directory: ClientDirectory,
    onOrderChange: (Order) -> Unit,
    onClientSelected: (String?) -> Unit,
    onClientSaved: (Client) -> Unit,
    onOpenClientOrders: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingClient by remember { mutableStateOf(false) }
    var editingClient by remember { mutableStateOf<Client?>(null) }
    var editingField by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = pickingClient || editingClient != null) {
        pickingClient = false
        editingClient = null
    }

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("Данные заказа", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)

                // Адрес — текст на месте.
                DataRow("Адрес", order.address, onClick = { editingField = "address" }) {
                    if (order.address.isBlank()) Icon(painterResource(R.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (editingField == "address") {
                    AddressEditor(order.address, { onOrderChange(order.copy(address = it)) }, { editingField = null })
                }

                // Даты — календарь.
                DateRow("Дата", order.date) { iso -> onOrderChange(order.copy(date = iso)) }
                DateRow("Замер", order.surveyDate) { iso -> onOrderChange(order.copy(surveyDate = iso)) }
                DateRow("Монтаж", order.installDate) { iso -> onOrderChange(order.copy(installDate = iso)) }

                // Статус — пилюля, тап открывает меню этапов.
                var statusMenu by remember { mutableStateOf(false) }
                DataRow(
                    "Статус",
                    "",
                    onClick = { statusMenu = true },
                    placeholder = "",
                ) {
                    if (order.status.isBlank()) StatusPlaceholder() else StatusPill(order.status)
                    Box {
                        DropdownMenu(statusMenu, { statusMenu = false }) {
                            DropdownMenuItem({ Text(OrderStatus.unset) }, { statusMenu = false; onOrderChange(order.copy(status = "")) })
                            OrderStatus.values.forEach { stage ->
                                DropdownMenuItem({ Text(stage) }, { statusMenu = false; onOrderChange(order.copy(status = stage)) })
                            }
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_person), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Клиент", style = MaterialTheme.typography.titleLarge)
                }
                Text(client?.fullName ?: "Клиент не выбран", style = MaterialTheme.typography.titleMedium)
                client?.let {
                    if (it.phone.isNotBlank()) Text(it.phone, style = NumericText.medium)
                    if (it.email.isNotBlank()) {
                        Text(it.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val draft = editingClient
                when {
                    pickingClient -> ClientSelectionPanel(
                        directory = directory,
                        selectedId = client?.id,
                        onClose = { pickingClient = false },
                        onCreate = { pickingClient = false; editingClient = Client() },
                        onPick = { id -> pickingClient = false; onClientSelected(id) },
                    )
                    draft != null -> ClientEditorPanel(
                        client = draft,
                        directory = directory,
                        isNew = client?.id != draft.id,
                        onSave = { saved -> editingClient = null; onClientSaved(saved) },
                        onCancel = { editingClient = null },
                        onOpenOrders = if (client?.id == draft.id) ({ onOpenClientOrders(draft.id) }) else null,
                    )
                    client == null -> FilledTonalButton({ pickingClient = true }) { Text("Выбрать клиента") }
                    else -> Column {
                        FilledTonalButton({ editingClient = client }) { Text("Редактировать данные") }
                        TextButton({ pickingClient = true }) { Text("Сменить клиента") }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
            OutlinedTextField(
                order.comment,
                { onOrderChange(order.copy(comment = it.take(2000))) },
                Modifier.fillMaxWidth().padding(14.dp),
                label = { Text("Комментарий") },
                placeholder = { Text("Замечания, трубы, карнизы…") },
                minLines = 2,
                maxLines = 8,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AddressEditor(current: String, onSave: (String) -> Unit, onDone: () -> Unit) {
    var value by remember { mutableStateOf(current) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value,
            { value = it.take(160) },
            Modifier.fillMaxWidth(),
            placeholder = { Text("Адрес объекта") },
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ onSave(value.trim()); onDone() }) { Text("Готово") }
            TextButton(onDone) { Text("Отмена") }
        }
    }
}

/** Поле-дата: показывает дату в формате дд.мм.гггг, по касанию открывает календарь, хранит ISO. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(label: String, iso: String, onSave: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shown = iso.ifBlank { "" }
    DataRow(label, if (shown.isBlank()) "не задано" else isoToShort(shown), onClick = { open = true })
    if (open) {
        val initial = parseIso(shown)
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onSave(formatIso(it)) }
                    open = false
                }) { Text("ОК") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Отмена") } },
        ) {
            DatePicker(state = state)
        }
    }
}

private fun parseIso(iso: String): Long? = runCatching {
    LocalDate.parse(iso).toEpochDay() * 86_400_000L
}.getOrNull()

private fun formatIso(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

private fun isoToShort(iso: String): String = runCatching {
    val d = LocalDate.parse(iso)
    "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year)
}.getOrDefault(iso)

/** Цвета кнопки фильтра: активный подсвечен, отключённый приглушён, пустой обычный. */
@Composable
private fun filterFieldColors(active: Boolean, disabled: Boolean): ButtonColors = when {
    active -> ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    disabled -> ButtonDefaults.outlinedButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    else -> ButtonDefaults.outlinedButtonColors()
}

/** Цвет содержимого (иконки/крестика) кнопки фильтра — повторяет цвет текста кнопки. */
@Composable
private fun filterContentColor(active: Boolean, disabled: Boolean): Color = when {
    active -> MaterialTheme.colorScheme.onPrimaryContainer
    disabled -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.primary
}

/** Крестик сброса фильтра с отдельной зоной нажатия. */
@Composable
private fun BoxScope.ClearCross(contentDescription: String, tint: Color, onClear: () -> Unit) {
    Box(
        modifier = Modifier.align(Alignment.CenterEnd).size(Sizes.touch).clickable(onClick = onClear),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodFilterPanel(
    from: String?,
    to: String?,
    onClose: () -> Unit,
    onApply: (String?, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var start by remember(from) { mutableStateOf(from) }
    var end by remember(to) { mutableStateOf(to) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val invalid = start != null && end != null && start.orEmpty() > end.orEmpty()
    BackHandler(enabled = pickingStart != null) { pickingStart = null }
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Период", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                TextButton(onClose) { Text("Отмена") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pickingStart = if (pickingStart == true) null else true }, Modifier.weight(1f)) {
                    Text(start?.let { "С ${isoToShort(it)}" } ?: "Дата начала")
                }
                OutlinedButton({ pickingStart = if (pickingStart == false) null else false }, Modifier.weight(1f)) {
                    Text(end?.let { "По ${isoToShort(it)}" } ?: "Дата окончания")
                }
            }
            pickingStart?.let { first ->
                key(first) {
                    val current = if (first) start else end
                    val state = rememberDatePickerState(initialSelectedDateMillis = current?.let(::parseIso))
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = minOf(420.dp, screenHeight * .52f)).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        DatePicker(state, title = null, headline = null, showModeToggle = false, modifier = Modifier.widthIn(max = 360.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({
                            if (first) start = null else end = null
                            pickingStart = null
                        }, enabled = current != null) { Text("Без даты") }
                        TextButton({
                            state.selectedDateMillis?.let { if (first) start = formatIso(it) else end = formatIso(it) }
                            pickingStart = null
                        }, enabled = state.selectedDateMillis != null) { Text("Выбрать дату") }
                    }
                }
            }
            if (invalid) {
                Text("Дата окончания раньше даты начала", Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (pickingStart == null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({ onApply(null, null) }, enabled = from != null || to != null || start != null || end != null) { Text("Сбросить период") }
                    Button({ onApply(start, end) }, enabled = !invalid) { Text("Применить") }
                }
            }
        }
    }
}

@Composable
private fun ClientSelectionPanel(
    directory: ClientDirectory,
    selectedId: String?,
    onClose: () -> Unit,
    onPick: (String?) -> Unit,
    modifier: Modifier = Modifier,
    showAll: Boolean = false,
    onCreate: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val found = remember(directory, query) { directory.search(query) }
    val focus = LocalFocusManager.current
    val maxListHeight = minOf(260.dp, LocalConfiguration.current.screenHeightDp.dp * .36f)
    Surface(
        modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Клиенты справочника", Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleMedium)
                IconButton({ focus.clearFocus(); onClose() }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Закрыть выбор клиента")
                }
            }
            OutlinedTextField(
                query, { query = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Имя, ИНН или телефон", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            if (onCreate != null) TextButton({ focus.clearFocus(); onCreate() }) { Text("Новый клиент") }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxListHeight)) {
                if (showAll) item(key = "all") {
                    ClientChoice("Все клиенты", "", selectedId == null) { focus.clearFocus(); onPick(null) }
                }
                if (found.isEmpty()) item(key = "empty") {
                    Text(
                        if (directory.clients.isEmpty()) "Справочник пуст" else "Ничего не найдено",
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                items(found, key = { it.id }) { client ->
                    ClientChoice(client.fullName, client.phone.ifBlank { client.email }, client.id == selectedId) {
                        focus.clearFocus()
                        onPick(client.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientChoice(name: String, contact: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            if (contact.isNotBlank()) OrderSecondaryText(contact)
        }
        if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Немодальная форма клиента: рисуется inline, ничего не перекрывает и не затемняет.
 * Контролирует дубли по совпадению заполненных полей и даёт переход к заказам клиента.
 */
@Composable
private fun ClientEditorPanel(
    client: Client,
    directory: ClientDirectory,
    isNew: Boolean,
    onSave: (Client) -> Unit,
    onCancel: () -> Unit,
    onOpenOrders: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var kind by remember(client.id) { mutableStateOf(client.kind) }
    var lastName by remember(client.id) { mutableStateOf(client.lastName) }
    var firstName by remember(client.id) { mutableStateOf(client.firstName) }
    var middleName by remember(client.id) { mutableStateOf(client.middleName) }
    var organizationName by remember(client.id) { mutableStateOf(client.organizationName) }
    var inn by remember(client.id) { mutableStateOf(client.inn) }
    var kpp by remember(client.id) { mutableStateOf(client.kpp) }
    var legalAddress by remember(client.id) { mutableStateOf(client.legalAddress) }
    var contactPerson by remember(client.id) { mutableStateOf(client.contactPerson) }
    var phone by remember(client.id) { mutableStateOf(client.phone) }
    var email by remember(client.id) { mutableStateOf(client.email) }

    fun edited() = client.copy(
        kind = kind, lastName = lastName.trim(), firstName = firstName.trim(), middleName = middleName.trim(),
        organizationName = organizationName.trim(), inn = inn.trim(), kpp = kpp.trim(),
        legalAddress = legalAddress.trim(), contactPerson = contactPerson.trim(),
        phone = phone.trim(), email = email.trim(),
    )
    val draft = edited()
    val duplicate = directory.findDuplicate(draft)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isNew) "Новый клиент" else "Данные клиента", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onCancel) { Text("Отмена") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(kind == ClientKind.Person, { kind = ClientKind.Person }, { Text(ClientKind.Person.label) })
                FilterChip(kind == ClientKind.Organization, { kind = ClientKind.Organization }, { Text(ClientKind.Organization.label) })
            }
            if (kind == ClientKind.Person) {
                OutlinedTextField(lastName, { lastName = it.take(60) }, label = { Text("Фамилия") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(firstName, { firstName = it.take(60) }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(middleName, { middleName = it.take(60) }, label = { Text("Отчество") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            } else {
                OutlinedTextField(organizationName, { organizationName = it.take(120) }, label = { Text("Название организации") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(inn, { inn = it.take(12) }, label = { Text("ИНН") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(kpp, { kpp = it.take(9) }, label = { Text("КПП") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(legalAddress, { legalAddress = it.take(200) }, label = { Text("Юридический адрес") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(contactPerson, { contactPerson = it.take(80) }, label = { Text("Контактное лицо") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(phone, { phone = it.take(40) }, label = { Text("Телефон") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(email, { email = it.take(80) }, label = { Text("Почта") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            if (duplicate != null) {
                Surface(
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        "Такой клиент уже есть: ${duplicate.fullName}. Сохранение заблокировано.",
                        Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Button({ onSave(draft) }, enabled = draft.isComplete && duplicate == null) { Text("Сохранить") }
                Spacer(Modifier.weight(1f))
                if (onOpenOrders != null) {
                    TextButton(onOpenOrders) { Text("Заказы клиента →") }
                }
            }
        }
    }
}

/** Миниатюра контура: та же геометрия, но без подписей и размеров. */
@Composable
internal fun CeilingThumbnail(ceiling: DrawingDocument, measured: DrawingMeasurements, modifier: Modifier = Modifier) {
    val base = ceiling.base
    val cutouts = ceiling.contours.filter { it.isCutout }
    val seamLines = ceiling.seams
    val baseVertices = measured.contour?.vertices.orEmpty()
    val cutoutVertices = cutouts.map { it.vertices }
    val line = MaterialTheme.colorScheme.primary
    val hole = MaterialTheme.colorScheme.onSurfaceVariant
    val background = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    Canvas(modifier) {
        drawRect(background)
        if (base == null || baseVertices.size < 3) return@Canvas
        val all = baseVertices + cutoutVertices.flatten()
        val minX = all.minOf { it.x }; val maxX = all.maxOf { it.x }
        val minY = all.minOf { it.y }; val maxY = all.maxOf { it.y }
        val width = (maxX - minX).coerceAtLeast(1.0); val height = (maxY - minY).coerceAtLeast(1.0)
        val pad = 12f
        val scale = minOf((size.width - 2 * pad) / width.toFloat(), (size.height - 2 * pad) / height.toFloat())
        val offsetX = (size.width - width.toFloat() * scale) / 2f
        val offsetY = (size.height - height.toFloat() * scale) / 2f
        fun project(point: Vec2) = Offset(offsetX + ((point.x - minX) * scale).toFloat(), offsetY + ((maxY - point.y) * scale).toFloat())
        fun pathOf(points: List<Vec2>, close: Boolean): Path = Path().also { path ->
            val first = project(points.first())
            path.moveTo(first.x, first.y)
            points.drop(1).forEach { path.lineTo(project(it).x, project(it).y) }
            if (close) path.close()
        }
        val outline = pathOf(baseVertices, true)
        drawPath(outline, color = line.copy(alpha = 0.10f))
        drawPath(outline, color = line, style = Stroke(width = 2f))
        cutoutVertices.forEach { points ->
            if (points.size >= 3) {
                val holePath = pathOf(points, true)
                drawPath(holePath, color = Color.White)
                drawPath(holePath, color = hole, style = Stroke(width = 1.5f))
            }
        }
        seamLines.forEach { seam -> drawLine(color = hole, start = project(seam.start), end = project(seam.end), strokeWidth = 1f) }
        baseVertices.forEach { vertex -> drawCircle(color = line, radius = 2.5f, center = project(vertex)) }
    }
}

/** Добавление потолка с готовым названием комнаты. */
@Composable
private fun AddCeilingDialog(close: () -> Unit, create: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var commercial by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val names = RoomNames.matching(query, commercial)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Новый потолок") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it.take(80) }, label = { Text("Название") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!commercial, { commercial = false }, { Text("Частное") })
                    FilterChip(commercial, { commercial = true }, { Text("Коммерческое") })
                }
                OutlinedTextField(query, { query = it.take(40) }, label = { Text("Поиск названия") }, singleLine = true)
                if (names.isEmpty()) {
                    Text("Нет подходящего названия", style = MaterialTheme.typography.bodySmall)
                } else {
                    names.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { name ->
                                OutlinedButton({ title = name }, Modifier.weight(1f)) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(close) { Text("Отмена") } },
        confirmButton = { Button({ create(title.trim()) }) { Text("Добавить") } },
    )
}

@Composable
private fun TextEntryDialog(title: String, label: String, close: () -> Unit, initial: String = "", save: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { OutlinedTextField(value, { value = it.take(80) }, label = { Text(label) }, singleLine = true) },
        dismissButton = { TextButton(close) { Text("Отмена") } },
        confirmButton = { Button({ save(value.trim()) }, enabled = value.isNotBlank()) { Text("Сохранить") } },
    )
}
