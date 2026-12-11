package app.luma.music.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One launchable app. [id] is "package/activity". */
data class AppEntry(val label: String, val id: String) {
    val pkg get() = id.substringBefore('/')
    val component get() = ComponentName(pkg, id.substringAfter('/'))
}

object Launcher {
    /** The manifest alias that makes Shir Player a home app; off until the user turns the launcher on. */
    private fun alias(ctx: Context) = ComponentName(ctx, "app.luma.music.HomeAlias")

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.packageManager.setComponentEnabledSetting(alias(ctx),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP)
        if (on) openHomeSettings(ctx)
    }

    /** Android's "Default home app" picker, so the user can choose Shir Player. */
    fun openHomeSettings(ctx: Context) {
        val i = Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    suspend fun loadApps(ctx: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName + "/" + it.activityInfo.name) }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(ctx: Context, a: AppEntry) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(a.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        } catch (_: Exception) {
            android.widget.Toast.makeText(ctx, "Can't open ${a.label}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun appInfo(ctx: Context, a: AppEntry) {
        try { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    private val iconCache = HashMap<String, ImageBitmap>()
    suspend fun icon(ctx: Context, a: AppEntry): ImageBitmap? = iconCache[a.id] ?: withContext(Dispatchers.IO) {
        try {
            ctx.packageManager.getActivityIcon(a.component).toBitmap(128, 128).asImageBitmap().also { iconCache[a.id] = it }
        } catch (_: Exception) { null }
    }
}

@Composable
fun AppIcon(a: AppEntry, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val ctx = LocalContext.current
    var img by remember(a.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(a.id) { img = Launcher.icon(ctx, a) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val b = img
        if (b != null) Image(b, a.label, Modifier.size(size))
        else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(size)) {}
    }
}

/** Clock, date and battery at the top of Home in launcher mode. Ticks once a minute. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherClock(vm: MainViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val st by vm.settings.collectAsStateWithLifecycle()
    val brief by vm.nowBrief.collectAsStateWithLifecycle()
    val rows by vm.library.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = java.time.LocalDateTime.now(); delay(60_000L - now.second * 1000L) } }
    val battery = remember(now) {
        ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { b ->
            val l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0 && s > 0) l * 100 / s else null
        }
    }
    val song = remember(brief.key, rows) { brief.key?.let { k -> rows.firstOrNull { it.track.key == k }?.track?.title } }
    val cs = MaterialTheme.colorScheme
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val tap = if (st.clockTapOpensAlarm) Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = {
        try { ctx.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }) else Modifier
    Column(modifier.then(tap)) {
        Text(now.format(java.time.format.DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm")),
            style = MaterialTheme.typography.displaySmall, color = cs.onSurface)
        Text(now.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")) + (battery?.takeIf { st.clockShowBattery }?.let { " · $it%" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        if (st.clockShowSong && song != null) Text("♪ $song", style = MaterialTheme.typography.labelMedium, color = cs.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockItem(label: String, icon: @Composable () -> Unit, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(Modifier.width(68.dp).clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        icon()
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    }
}

/** All installed apps, A to Z, with search. Long-press for App info. */
@Composable
fun AppsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(Unit) { apps = Launcher.loadApps(ctx) }
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val shown = remember(apps, query) { apps.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), true) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.back() }
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text("Search apps") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = cs.surfaceContainer, unfocusedContainerColor = cs.surfaceContainer))
        }
        if (apps == null) { PixelLoading(caption = "Loading apps…"); return@Column }
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp, 8.dp, 8.dp, 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shown, key = { it.id }) { a ->
                Box {
                    DockItem(a.label, { AppIcon(a, 44.dp) }, onLongClick = { menuFor = a }) { Launcher.launch(ctx, a); vm.back() }
                    DropdownMenu(menuFor == a, { menuFor = null }) {
                        DropdownMenuItem(text = { Text("App info") }, onClick = { menuFor = null; Launcher.appInfo(ctx, a) })
                    }
                }
            }
        }
    }
}


/** Widget slot on Home (launcher mode): pick any app's widget, e.g. weather or calendar. */
@Composable
fun WidgetSlot(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val st by vm.settings.collectAsStateWithLifecycle()
    val host = remember { android.appwidget.AppWidgetHost(ctx.applicationContext, 4917) }
    val mgr = remember { android.appwidget.AppWidgetManager.getInstance(ctx) }
    androidx.compose.runtime.DisposableEffect(host) {
        try { host.startListening() } catch (_: Exception) {}
        onDispose { try { host.stopListening() } catch (_: Exception) {} }
    }
    var pendingId by remember { mutableStateOf(0) }
    val configure = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) { val id = pendingId; vm.updateSettings { it.copy(homeWidgetId = id) } }
        else host.deleteAppWidgetId(pendingId)
    }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val id = r.data?.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId) ?: pendingId
        if (r.resultCode != android.app.Activity.RESULT_OK) { host.deleteAppWidgetId(id); return@rememberLauncherForActivityResult }
        val info = mgr.getAppWidgetInfo(id)
        if (info?.configure != null) {
            pendingId = id
            configure.launch(Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(info.configure)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        } else vm.updateSettings { it.copy(homeWidgetId = id) }
    }
    fun choose() {
        val id = host.allocateAppWidgetId(); pendingId = id
        pick.launch(Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id))
    }
    fun remove() { if (st.homeWidgetId != 0) host.deleteAppWidgetId(st.homeWidgetId); vm.updateSettings { it.copy(homeWidgetId = 0) } }
    val info = st.homeWidgetId.takeIf { it != 0 }?.let { mgr.getAppWidgetInfo(it) }
    if (info == null) {
        Surface(onClick = { choose() }, shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Text("Tap to add a widget (weather, calendar…)", Modifier.padding(16.dp), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp))) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> host.createView(c, st.homeWidgetId, info).apply { setAppWidget(st.homeWidgetId, info) } },
            modifier = Modifier.fillMaxWidth().height((info.minHeight / ctx.resources.displayMetrics.density).coerceIn(60f, 260f).dp))
        androidx.compose.material3.IconButton({ menu = true }, Modifier.align(Alignment.TopEnd).size(32.dp)) {
            Icon(androidx.compose.material.icons.Icons.Rounded.MoreVert, "Widget options", tint = cs.onSurfaceVariant)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Change widget") }, onClick = { menu = false; remove(); choose() })
            DropdownMenuItem(text = { Text("Remove widget") }, onClick = { menu = false; remove() })
        }
    }
}

/** Reorder and hide Home sections. */
@Composable
fun EditHomeScreen(vm: MainViewModel) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val order = st.homeSectionOrder()
    // Reads the newest saved order each time, so several quick moves in one drag add up correctly
    fun moveTo(from: Int, to: Int) = vm.updateSettings { s ->
        val l = s.homeSectionOrder().toMutableList()
        if (from in l.indices && to in l.indices) { val x = l.removeAt(from); l.add(to, x) }
        s.copy(homeOrder = l)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Done") { vm.back() }
            Text(tr("Edit Home"), Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
            androidx.compose.material3.TextButton({ vm.updateSettings { it.copy(homeOrder = emptyList(), homeHidden = app.luma.music.data.AppSettings().homeHidden, homeHiddenTiles = emptySet()) } }) { Text(tr("Reset")) }
        }
        Text("Hold the grip on the right and slide to move a section. Switch off to hide it.", Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        val reorder = rememberReorderState()
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 120.dp)) {
            itemsIndexed(order, key = { _, id -> id }) { i: Int, id: String ->
                Row(Modifier.reorderItem(this, reorder, id).fillMaxWidth().background(cs.surface).padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(id !in st.homeHidden, { on ->
                        vm.updateSettings { it.copy(homeHidden = if (on) it.homeHidden - id else it.homeHidden + id) }
                    })
                    Text(homeSectionName(id), Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
                    DragHandle(listState, i, order.lastIndex, { from, to -> moveTo(from, to) }, state = reorder, key = id)
                }
            }
        }
    }
}
