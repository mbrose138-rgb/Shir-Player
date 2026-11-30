package app.luma.music.data

import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.IsoFields

object TrackKeys {
    private val storagePrefix = Regex("^/?(storage/(emulated/\\d+|[^/]+)|sdcard|mnt/[^/]+)/", RegexOption.IGNORE_CASE)

    /**
     * "file:///storage/external_sd/1%20MUZIK/a.mp3" and "/storage/1A2B-3C4D/1 MUZIK/a.mp3"
     * both become "1 muzik/a.mp3". Also accepts Musicolet COL_LOGPATH form "Storage/external_sd/...".
     */
    fun fromPath(raw: String): String {
        var p = raw.trim()
        if (p.startsWith("file://", ignoreCase = true)) {
            p = p.substring(7)
            p = try { URLDecoder.decode(p.replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { p }
        }
        p = p.replace('\\', '/')
        p = storagePrefix.replaceFirst(p, "")
        return p.trimStart('/').lowercase()
    }

    fun fileName(key: String) = key.substringAfterLast('/')
    fun folderOf(path: String) = path.replace('\\', '/').substringBeforeLast('/', "")
}

/** Calendar period identifiers used to roll weekly/monthly/yearly counters. */
object Periods {
    fun weekId(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val d = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        return d.get(IsoFields.WEEK_BASED_YEAR) * 100 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    }
    fun monthId(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val d = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        return d.year * 100 + d.monthValue
    }
    fun yearId(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        Instant.ofEpochMilli(epochMs).atZone(zone).year
}
