package app.luma.music.work

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.luma.music.LumaApp
import app.luma.music.data.Periods
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Musicolet 6.13: at the end of each week, month and year, write that period's most played
 * songs and artists as CSV files into the folder the user picked. Runs once a day.
 */
class AutoExportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as LumaApp).container
        val s = c.settings.flow.first()
        if (!s.autoExportCsv || s.autoExportFolderUri.isEmpty()) return Result.success()
        val tree = Uri.parse(s.autoExportFolderUri)
        val zone = ZoneId.systemDefault()
        val yesterday = LocalDate.now(zone).minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val today = System.currentTimeMillis()
        val stats = c.db.stats().all()
        val tracks = c.db.tracks().allPresent().associateBy { it.key }
        var s2 = s
        // A period has ended when "yesterday" belongs to a different period than today.
        val periods = listOf(
            Triple("week", Periods.weekId(yesterday), Periods.weekId(today)),
            Triple("month", Periods.monthId(yesterday), Periods.monthId(today)),
            Triple("year", Periods.yearId(yesterday), Periods.yearId(today)),
        )
        for ((kind, ended, now) in periods) {
            if (ended == now) continue
            val last = when (kind) { "week" -> s.lastAutoExportWeek; "month" -> s.lastAutoExportMonth; else -> s.lastAutoExportYear }
            if (last == ended) continue
            val rows = stats.mapNotNull { st ->
                val n = when (kind) { "week" -> if (st.weekId == ended) st.playsWeek else 0; "month" -> if (st.monthId == ended) st.playsMonth else 0; else -> if (st.yearId == ended) st.playsYear else 0 }
                if (n <= 0) null else Triple(tracks[st.key]?.title ?: st.metaTitle.ifEmpty { st.key }, tracks[st.key]?.artist ?: st.metaArtist, n)
            }.sortedByDescending { it.third }
            if (rows.isEmpty()) continue
            fun q(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
            val songsCsv = "title,artist,plays\n" + rows.joinToString("\n") { "${q(it.first)},${q(it.second)},${it.third}" }
            val total = rows.sumOf { it.third }.coerceAtLeast(1)
            val artists = rows.groupBy { it.second }.map { (a, l) -> a to l.sumOf { it.third } }.sortedByDescending { it.second }
            val artistsCsv = "artist,plays,share_percent\n" + artists.joinToString("\n") { "${q(it.first)},${it.second},${"%.2f".format(it.second * 100f / total)}" }
            write(tree, "most-played-songs-$kind-$ended.csv", songsCsv)
            write(tree, "most-played-artists-$kind-$ended.csv", artistsCsv)
            s2 = when (kind) { "week" -> s2.copy(lastAutoExportWeek = ended); "month" -> s2.copy(lastAutoExportMonth = ended); else -> s2.copy(lastAutoExportYear = ended) }
        }
        if (s2 != s) c.settings.update { it.copy(lastAutoExportWeek = s2.lastAutoExportWeek, lastAutoExportMonth = s2.lastAutoExportMonth, lastAutoExportYear = s2.lastAutoExportYear) }
        return Result.success()
    }

    private fun write(tree: Uri, name: String, text: String) {
        val r = applicationContext.contentResolver
        val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(r, dir, "text/csv", name) ?: return
        r.openOutputStream(doc)?.use { it.write(text.toByteArray()) }
    }

    companion object {
        fun schedule(ctx: Context, on: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!on) { wm.cancelUniqueWork("auto_csv"); return }
            wm.enqueueUniquePeriodicWork("auto_csv", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AutoExportWorker>(1, TimeUnit.DAYS).build())
        }
    }
}
