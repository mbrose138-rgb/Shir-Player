package app.luma.music

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.luma.music.playback.PlaybackService
import app.luma.music.ui.LumaRoot
import app.luma.music.ui.MainViewModel
import app.luma.music.ui.theme.LumaTheme
import com.google.common.util.concurrent.ListenableFuture

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var controller: ListenableFuture<MediaController>? = null

    private val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[audioPermission] == true) { vm.musicAccess = true; vm.rescan(show = false) }
        else if (audioPermission in granted) vm.message = "Allow music access to see your songs"
    }

    /** Music access, plus notifications and pictures (for folder artwork) on Android 13+. */
    private fun musicPermissions(): Array<String> =
        buildList { add(audioPermission); if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.READ_MEDIA_IMAGES) } }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            // Language: everything redraws when it changes; Hebrew and Yiddish read right to left
            val lang = app.luma.music.ui.I18n.resolve(settings.language)
            app.luma.music.ui.I18n.lang = lang
            androidx.compose.runtime.key(lang) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides
                    if (app.luma.music.ui.I18n.rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    LumaTheme(settings.theme, settings.colorTheme) { LumaRoot(vm); app.luma.music.ui.CrashReportDialog(); app.luma.music.ui.UpdateDialog() }
                }
            }
        }
        val granted = ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
        vm.musicAccess = granted
        vm.askMusicAccess = { askPermissions.launch(musicPermissions()) }
        lifecycleScope.launch {
            val container = (application as LumaApp).container
            val s0 = container.settings.flow.first()
            if (!s0.onboardingDone) {
                // Already using the app (songs in the library): no welcome screens, just mark them done
                if (granted && container.db.tracks().countPresent() > 0) container.settings.update { it.copy(onboardingDone = true) }
                else vm.showWelcome = true
            } else if (!granted) askPermissions.launch(musicPermissions())
        }
        if (savedInstanceState == null) lifecycleScope.launch {
            val s = (application as LumaApp).container.settings.flow.first()
            // As the launcher, the phone always starts on Home
            val start = if (s.useAsLauncher) app.luma.music.data.StartTab.HOME else if (s.startTab == app.luma.music.data.StartTab.LAST_USED) s.lastTab else s.startTab
            // Left and came back while the app was still running: reopen the page you were on
            val back = app.luma.music.ui.MainViewModel.lastNav
            if (back != null && !s.useAsLauncher) vm.restore(back)
            else vm.selectTab(when (start) { app.luma.music.data.StartTab.PLAYING -> app.luma.music.ui.Tab.PLAYING; app.luma.music.data.StartTab.LIBRARY -> app.luma.music.ui.Tab.LIBRARY; else -> app.luma.music.ui.Tab.HOME })
            // Show the saved library first; scan for new/removed files a moment later so startup stays quick
            vm.playStartupPlaylistIfDue(s)
            // About once a day: is there a newer Shir Player on GitHub?
            if (s.autoCheckUpdates && System.currentTimeMillis() - s.lastUpdateCheck > 20 * 3_600_000L) launch {
                kotlinx.coroutines.delay(4000)
                (application as LumaApp).container.settings.update { it.copy(lastUpdateCheck = System.currentTimeMillis()) }
                app.luma.music.ui.Updater.check(this@MainActivity, manual = false)
            }
            if (granted && s.rescanOnLaunch) { kotlinx.coroutines.delay(2500); vm.rescan(show = false) }
        }
        if (granted && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
            // Already set up before folder artwork existed: ask for pictures access once, for cover.jpg / folder.jpg
            askPermissions.launch(arrayOf(Manifest.permission.READ_MEDIA_IMAGES))
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        // Home button while Shir Player is the launcher
        if (i != null && i.action == Intent.ACTION_MAIN && i.hasCategory(Intent.CATEGORY_HOME)) { vm.goHome(); return }
        when (i?.action) {
            ACTION_PLAY_KEY -> i.getStringExtra("key")?.let { vm.playKey(it) }
            ACTION_OPEN -> i.getStringExtra("kind")?.let { kind -> vm.openShortcut(kind, i.getStringExtra("id").orEmpty()) }
            Intent.ACTION_VIEW -> i.data?.let { vm.openExternal(it) }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                (i.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM))?.let { vm.openExternal(it) }
            }
        }
        // Consumed: don't replay on rotation
        if (i != null && i.action != Intent.ACTION_MAIN) setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
    }

    override fun onStart() {
        super.onStart()
        // Binding a controller keeps the media service (notification, lock screen) connected to the player.
        controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
    }

    override fun onStop() {
        app.luma.music.ui.MainViewModel.lastNav = vm.snapshot()
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
        (application as LumaApp).container.engine.saveProgressNow()
        super.onStop()
    }

    companion object {
        const val ACTION_PLAY_KEY = "app.luma.music.PLAY_KEY"
        /** Pinned shortcut to an album / artist / playlist / folder: extras kind + id. */
        const val ACTION_OPEN = "app.luma.music.OPEN"
    }
}
