package app.luma.music

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Keeps the details of the last crash in a small file, so the next time the app opens it can offer to
 * share them (nothing is sent anywhere unless you choose to share it).
 */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "last_crash.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val text = buildString {
                    append("Shir Player ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
                    append("Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append("), ")
                    append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                    append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date())).append(" · thread ").append(thread.name).append("\n\n")
                    append(e.stackTraceToString().take(12_000))
                }
                file(app).writeText(text)
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun read(ctx: Context): String? = runCatching { file(ctx).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(ctx: Context) { runCatching { file(ctx).delete() } }
}
