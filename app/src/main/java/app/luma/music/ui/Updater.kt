package app.luma.music.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.luma.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates from the app's GitHub releases: reads the newest release, and if it's newer than this version,
 * downloads its .apk and hands it to Android's installer. Only works when every release is signed with
 * the same key (see the "Restore signing key" step in .github/workflows/build.yml).
 */
object Updater {
    const val REPO = "mbrose138-rgb/Shir-Player"

    data class Release(val version: String, val notes: String, val apkUrl: String, val pageUrl: String)

    /** What the update dialog shows: null = nothing; otherwise the release on offer. */
    var offered by mutableStateOf<Release?>(null)
    /** Download progress 0..1 while downloading, null otherwise. */
    var progress by mutableStateOf<Float?>(null)
    var error by mutableStateOf<String?>(null)

    /** The newest release on GitHub, or null if it can't be reached. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "ShirPlayer/${BuildConfig.VERSION_NAME}")
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            try {
                if (c.responseCode != 200) return@runCatching null
                val o = JSONObject(c.inputStream.bufferedReader().readText())
                val assets = o.optJSONArray("assets")
                var apk: String? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) { apk = a.optString("browser_download_url"); break }
                }
                apk?.let { Release(o.optString("tag_name").removePrefix("v"), o.optString("body"), it, o.optString("html_url")) }
            } finally { c.disconnect() }
        }.getOrNull()
    }

    /** True when [remote] (e.g. "0.5.1") is a higher version than [local]. */
    fun isNewer(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** Looks for an update. [manual] = the person tapped "Check for updates", so "up to date" is said too. */
    suspend fun check(ctx: Context, manual: Boolean, say: (String) -> Unit = {}) {
        val r = latest()
        when {
            r == null -> if (manual) say(tr("Couldn't reach GitHub. Check the internet connection"))
            isNewer(r.version) -> offered = r
            manual -> say(tr("Shir Player is up to date") + " (${BuildConfig.VERSION_NAME})")
        }
    }

    private suspend fun download(ctx: Context, url: String): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "shir-player-update.apk")
        var link = url
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(link).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "ShirPlayer/${BuildConfig.VERSION_NAME}")
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) { link = c.getHeaderField("Location") ?: break; c.disconnect(); hops++; continue }
            if (code != 200) throw java.io.IOException("Download failed ($code)")
            break
        }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
        c.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    output.write(buf, 0, n); done += n
                    if (total > 0) withContext(Dispatchers.Main) { progress = (done.toFloat() / total).coerceIn(0f, 1f) }
                }
            }
        }
        c.disconnect()
        out
    }

    private fun install(ctx: Context, file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            // Android asks once: allow Shir Player to install updates
            ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            error = tr("Allow Shir Player to install updates, then tap Update again")
            return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun downloadAndInstall(ctx: Context, r: Release) {
        error = null; progress = 0f
        try { val f = download(ctx, r.apkUrl); progress = null; install(ctx, f) }
        catch (e: Exception) { progress = null; error = tr("The download didn't finish. Try again in a moment") }
    }
}

/** "Update available" dialog: what's new, then Update downloads and installs it. */
@Composable
fun UpdateDialog() {
    val r = Updater.offered ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = Updater.progress != null
    AlertDialog(
        onDismissRequest = { if (!busy) { Updater.offered = null; Updater.error = null } },
        title = { Text(tr("Update available") + " · " + r.version) },
        text = {
            Column {
                Text(tr("You have") + " ${BuildConfig.VERSION_NAME}.", style = MaterialTheme.typography.bodyMedium)
                if (r.notes.isNotBlank()) Text(r.notes.replace("\r", "").replace("### ", "").replace("## ", "").replace("**", ""),
                    Modifier.padding(top = 8.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
                Updater.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) }
                Updater.error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton({ scope.launch { Updater.downloadAndInstall(ctx, r) } }, enabled = !busy) { Text(if (busy) tr("Downloading…") else tr("Update")) }
        },
        dismissButton = { TextButton({ Updater.offered = null; Updater.error = null }, enabled = !busy) { Text(tr("Later")) } },
    )
}
