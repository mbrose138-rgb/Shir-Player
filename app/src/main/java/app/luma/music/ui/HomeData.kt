package app.luma.music.ui

import app.luma.music.data.AppSettings
import app.luma.music.data.db.TrackRow
import java.time.LocalDate
import java.time.ZoneId

/** Home sections: id to name. The default order is this list's order. */
val HOME_SECTIONS: List<Pair<String, String>> = listOf(
    "stats_line" to "Stats line",
    "mix" to "Your Mix",
    "continue" to "Continue listening",
    "tiles" to "Library tiles",
    "pinned" to "Pinned",
    "jump" to "Jump back in",
    "moods" to "Moods",
    "album_day" to "Album of the day",
    "recent" to "Recently added",
    "on_this_day" to "On this day",
    "forgotten" to "Forgotten favourites",
    "never" to "Never played",
    "unfinished" to "Finish these albums",
    "folders" to "Folders",
    "top_songs" to "Top songs",
    "top_artists" to "Top artists",
    "stats" to "Listening stats",
    "widget" to "Widget",
)
fun homeSectionName(id: String) = tr(HOME_SECTIONS.firstOrNull { it.first == id }?.second ?: id)

/** Saved order plus any sections added in later versions, at the end. */
fun AppSettings.homeSectionOrder(): List<String> {
    val known = HOME_SECTIONS.map { it.first }
    val saved = homeOrder.filter { it in known }
    return saved + known.filter { it !in saved }
}

/** A pinned item on Home. */
data class Pin(val kind: ListKind, val id: String, val title: String) {
    fun encode() = "${kind.name}|$id|$title"
    companion object {
        fun decode(s: String): Pin? {
            val p = s.split('|', limit = 3)
            if (p.size < 3) return null
            val k = runCatching { ListKind.valueOf(p[0]) }.getOrNull() ?: return null
            return Pin(k, p[1], p[2])
        }
    }
}

data class AlbumProgress(val album: AlbumInfo, val played: Int)
data class LibCounts(val songs: Int = 0, val albums: Int = 0, val artists: Int = 0, val folders: Int = 0, val favourites: Int = 0, val genres: Int = 0)

/** Everything Home shows, worked out once per library change on a background thread. */
data class HomeData(
    val mix: List<TrackRow> = emptyList(),
    val topArtists: List<ArtistInfo> = emptyList(),
    val recentAlbums: List<AlbumInfo> = emptyList(),
    val never: List<TrackRow> = emptyList(),
    val albumOfDay: AlbumInfo? = null,
    val onThisDay: List<TrackRow> = emptyList(),
    val onThisDayLabel: String = "",
    val forgotten: List<TrackRow> = emptyList(),
    val decades: List<Pair<Int, Int>> = emptyList(),
    val unfinished: List<AlbumProgress> = emptyList(),
    val moods: List<Pair<String, Int>> = emptyList(),
    val folders: List<Pair<String, Int>> = emptyList(),
    val counts: LibCounts = LibCounts(),
    val artistArt: Map<String, Any?> = emptyMap(),
    val albumArt: Map<String, Any?> = emptyMap(),
)

fun buildHomeData(rows: List<TrackRow>, s: AppSettings): HomeData {
    if (rows.isEmpty()) return HomeData()
    val n = s.shelfSize.coerceIn(4, 30)
    // Audiobook mode: long files stay out of the mix
    val music = if (s.audiobookMinutes > 0) rows.filter { it.track.durationMs < s.audiobookMinutes * 60_000L } else rows
    // Your Mix: a different blend each time. A few favourites from your most played (picked at random, not
    // always the same top 40), some favourites, some you haven't heard for a while, and plenty from the rest.
    // Songs played in the last day are left out when there are enough others.
    val dayAgo = System.currentTimeMillis() - 86_400_000L
    val fresh = music.filter { (it.lastPlayedAt ?: 0L) < dayAgo }.let { if (it.size >= 60) it else music }
    val played = fresh.filter { (it.playsTotal ?: 0) > 0 }
    val fromTop = played.sortedByDescending { it.playsTotal }.take(150).shuffled().take(12)
    val favs = fresh.filter { it.favourite == true }.shuffled().take(8)
    val rediscover = played.sortedBy { it.lastPlayedAt ?: 0L }.take(100).shuffled().take(10)
    val mix = (fromTop + favs + rediscover + fresh.shuffled().take(50)).distinctBy { it.track.key }.take(50).shuffled()
    val artists = artistsOf(rows)
    val albums = albumsOf(rows)
    val topArtists = artists.filter { it.plays > 0 && it.name.isNotEmpty() }.sortedByDescending { it.plays }.take(n)
    val recent = rows.sortedByDescending { it.track.dateAdded }.take(200)
    val byAlbum = albums.associateBy { it.key }
    val recentAlbums = recent.map { MainViewModel.albumKey(it.track) }.distinct().mapNotNull { byAlbum[it] }.take(n)
    val never = rows.filter { (it.playsTotal ?: 0) == 0 }.shuffled().take(n)

    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    // Album of the day: same pick all day (seeded by the date)
    val seed = today.toEpochDay()
    val rowsByAlbum = rows.groupBy { MainViewModel.albumKey(it.track) }
    val pool = when (s.albumOfDaySource) {
        1 -> albums.filter { a -> rowsByAlbum[a.key].orEmpty().any { it.favourite == true } }
        2 -> albums
        else -> albums.filter { a -> rowsByAlbum[a.key].orEmpty().maxOfOrNull { it.lastPlayedAt ?: 0L }?.let { it < now - 30L * 86_400_000 } ?: true }
    }.filter { it.count >= 3 }.ifEmpty { albums }
    val albumOfDay = pool.sortedBy { it.key }.let { if (it.isEmpty()) null else it[(seed % it.size).toInt().let { i -> if (i < 0) -i else i }] }

    // On this day: songs added on this date (±3 days) in earlier years
    val md = today.dayOfYear
    val onThisDay = rows.filter { r ->
        val d = java.time.Instant.ofEpochMilli(r.track.dateAdded).atZone(zone).toLocalDate()
        d.year < today.year && kotlin.math.abs(d.dayOfYear - md) <= 3
    }.sortedByDescending { it.playsTotal ?: 0 }.take(n)
    val label = onThisDay.firstOrNull()?.let { java.time.Instant.ofEpochMilli(it.track.dateAdded).atZone(zone).toLocalDate() }
        ?.let { "Added around now in ${it.year}" } ?: ""

    val cutoff = now - s.forgottenMonths.coerceAtLeast(1) * 30L * 86_400_000
    val forgotten = rows.filter { (it.playsTotal ?: 0) >= 3 && (it.lastPlayedAt ?: 0L) in 1L until cutoff }
        .sortedByDescending { it.playsTotal }.take(n)
    val decades = rows.filter { it.track.year in 1900..2100 }.groupingBy { it.track.year / 10 * 10 }.eachCount()
        .entries.sortedBy { it.key }.map { it.key to it.value }
    val unfinished = albums.filter { it.count >= 4 }.mapNotNull { a ->
        val l = rowsByAlbum[a.key].orEmpty(); val played = l.count { (it.playsTotal ?: 0) > 0 }
        if (played in 1 until l.size) AlbumProgress(a, played) else null
    }.sortedByDescending { it.played.toFloat() / it.album.count }.take(n)
    val moods = rows.filter { it.track.genre.isNotBlank() }.groupingBy { it.track.genre.trim() }.eachCount()
        .entries.sortedByDescending { it.value }.take(12).map { it.key to it.value }
    val folders = rows.groupingBy { it.track.folder }.eachCount().entries.sortedByDescending { it.value }.take(10).map { it.key to it.value }
    val counts = LibCounts(rows.size, albums.size, artists.size, rows.map { it.track.folder }.distinct().size,
        rows.count { it.favourite == true }, rows.map { it.track.genre }.filter { it.isNotBlank() }.distinct().size)
    return HomeData(mix, topArtists, recentAlbums, never, albumOfDay, onThisDay, label, forgotten, decades, unfinished, moods, folders, counts,
        artists.associate { it.name to it.art }, albums.associate { it.key to it.art })
}
