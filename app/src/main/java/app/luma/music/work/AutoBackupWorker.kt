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
import app.luma.music.data.AutoBackup
import app.luma.music.ui.writeBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Musicolet 4.1 automatic backups: once a day (or week) a full Shir Player backup is written into the
 * folder the user picked. The newest 5 automatic backups are kept; older ones are deleted.
 */
class AutoBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as LumaApp).container
        val s = c.settings.flow.first()
        val now = inputData.getBoolean("now", false)
        if ((s.autoBackup == AutoBackup.OFF && !now) || s.autoBackupFolderUri.isEmpty()) return Result.success()
        val tree = Uri.parse(s.autoBackupFolderUri)
        val r = applicationContext.contentResolver
        return runCatching {
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(r, dir, "application/zip", "ShirPlayer-auto-${LocalDate.now()}.zip") ?: return Result.retry()
            writeBackup(applicationContext, c, doc)
            prune(tree)
            c.settings.update { it.copy(lastAutoBackupAt = System.currentTimeMillis()) }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    private fun prune(tree: Uri) {
        val r = applicationContext.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = mutableListOf<Pair<String, String>>()
        r.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cur ->
            while (cur.moveToNext()) { val name = cur.getString(1) ?: continue; if (name.startsWith("ShirPlayer-auto-")) found += cur.getString(0) to name }
        }
        found.sortedByDescending { it.second }.drop(KEEP).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }

    companion object {
        private const val KEEP = 5
        private const val NAME = "auto_backup"

        fun schedule(ctx: Context, mode: AutoBackup) {
            val wm = WorkManager.getInstance(ctx)
            if (mode == AutoBackup.OFF) { wm.cancelUniqueWork(NAME); return }
            val days = if (mode == AutoBackup.DAILY) 1L else 7L
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<AutoBackupWorker>(days, TimeUnit.DAYS).build())
        }

        /** "Back up to the folder now": one automatic backup straight away. */
        fun runNow(ctx: Context) {
            WorkManager.getInstance(ctx).enqueue(androidx.work.OneTimeWorkRequestBuilder<AutoBackupWorker>().setInputData(androidx.work.workDataOf("now" to true)).build())
        }

        /** On launch: make sure the schedule matches the setting (e.g. after a restore). */
        fun ensureScheduled(ctx: Context) {
            val app = ctx.applicationContext as LumaApp
            CoroutineScope(Dispatchers.Default).launch { schedule(app, app.container.settings.flow.first().autoBackup) }
        }
    }
}
