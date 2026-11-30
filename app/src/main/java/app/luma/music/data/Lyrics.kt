package app.luma.music.data

import app.luma.music.data.db.LumaDatabase
import app.luma.music.data.db.LyricsEntity
import app.luma.music.data.db.TrackEntity
import app.luma.music.data.db.TrackExtrasEntity

data class LrcLine(val timeMs: Long?, val text: String)

enum class LyricsSource(val label: String) { AUTO("Automatic"), SAVED("Saved in Shir Player"), LRC_FILE(".lrc file"), EMBEDDED("Embedded in song"), NONE("No lyrics") }

data class LyricsResult(val lines: List<LrcLine>, val synced: Boolean, val source: LyricsSource, val chosen: LyricsSource,
                        val available: Set<LyricsSource>, val raw: String)

object Lrc {
    private val tag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val offset = Regex("\\[offset:\\s*([+-]?\\d+)]", RegexOption.IGNORE_CASE)

    /** Parses LRC (multiple time tags per line, [offset:]); text without tags becomes unsynced lines. */
    fun parse(text: String): Pair<List<LrcLine>, Boolean> {
        val off = offset.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = ArrayList<LrcLine>(); var synced = false
        text.lines().forEach { raw ->
            val times = tag.findAll(raw).toList()
            if (times.isEmpty()) {
                if (!raw.trim().matches(Regex("\\[[a-zA-Z]+:.*]"))) out += LrcLine(null, raw.trimEnd())
            } else {
                synced = true
                val body = raw.substring(times.last().range.last + 1).trim()
                times.forEach { m ->
                    val (mm, ss, frac) = m.destructured
                    val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                    out += LrcLine((mm.toLong() * 60_000 + ss.toLong() * 1000 + ms - off).coerceAtLeast(0), body)
                }
            }
        }
        return if (synced) out.filter { it.timeMs != null }.sortedBy { it.timeMs } to true
        else out.dropWhile { it.text.isBlank() }.dropLastWhile { it.text.isBlank() } to false
    }

    fun stamp(ms: Long): String = "[%02d:%02d.%02d]".format(ms / 60_000, (ms / 1000) % 60, (ms % 1000) / 10)

    fun toText(lines: List<LrcLine>): String = lines.joinToString("\n") { (it.timeMs?.let(::stamp) ?: "") + it.text }

    /** Index of the line being sung at [pos]. */
    fun currentIndex(lines: List<LrcLine>, pos: Long): Int {
        var idx = -1
        for (i in lines.indices) { val t = lines[i].timeMs ?: continue; if (t <= pos) idx = i else break }
        return idx
    }
}

class LyricsRepository(private val db: LumaDatabase) {

    suspend fun load(t: TrackEntity): LyricsResult {
        val chosen = db.extras().extras(t.key)?.lyricsSource?.let { runCatching { LyricsSource.valueOf(it) }.getOrNull() } ?: LyricsSource.AUTO
        val saved = db.extras().lyrics(t.key)?.text?.takeIf { it.isNotBlank() }
        val file = AudioFiles.readSidecarLrc(t.path)
        val embedded = AudioFiles.readEmbeddedLyrics(t.path)
        val available = buildSet {
            if (saved != null) add(LyricsSource.SAVED); if (file != null) add(LyricsSource.LRC_FILE); if (embedded != null) add(LyricsSource.EMBEDDED)
        }
        val (src, text) = when (chosen) {
            LyricsSource.NONE -> LyricsSource.NONE to null
            LyricsSource.SAVED -> LyricsSource.SAVED to saved
            LyricsSource.LRC_FILE -> LyricsSource.LRC_FILE to file
            LyricsSource.EMBEDDED -> LyricsSource.EMBEDDED to embedded
            LyricsSource.AUTO -> when {
                saved != null -> LyricsSource.SAVED to saved
                file != null -> LyricsSource.LRC_FILE to file
                embedded != null -> LyricsSource.EMBEDDED to embedded
                else -> LyricsSource.NONE to null
            }
        }
        val (lines, synced) = text?.let { Lrc.parse(it) } ?: (emptyList<LrcLine>() to false)
        return LyricsResult(lines, synced, src, chosen, available, text.orEmpty())
    }

    suspend fun choose(key: String, src: LyricsSource) {
        val e = db.extras().extras(key) ?: TrackExtrasEntity(key)
        db.extras().upsertExtras(e.copy(lyricsSource = src.name))
    }

    suspend fun save(key: String, text: String) {
        if (text.isBlank()) db.extras().deleteLyrics(key) else db.extras().upsertLyrics(LyricsEntity(key, text))
    }
}
