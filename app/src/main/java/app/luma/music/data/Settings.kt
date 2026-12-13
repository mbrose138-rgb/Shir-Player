package app.luma.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.luma.music.policy.PlayCountPolicy
import app.luma.music.policy.ResumePolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK, BY_TIME }
enum class ColorTheme { PIXEL, SAND, ROSE, OCEAN, LAVENDER, MINT, EMBER, MONO, DYNAMIC }
enum class QueueNameConflict { ASK, REPLACE, MERGE, NEW_QUEUE }
enum class NextPrevMode { SKIP, SEEK_FROM_MEDIA_BUTTONS, SEEK_ALWAYS }
enum class FfRwButtons { NEVER, ALWAYS, LONG_AUDIO_ONLY }
enum class PlayerBackground { ARTWORK_COLOUR, BLURRED_ARTWORK, PLAIN }
enum class ControlsUi { SIMPLE, ADVANCED }
enum class ReplayGainMode { OFF, TRACK, ALBUM }
enum class ShuffleMode { SONGS, ALBUMS, ARTISTS, FOLDERS }
enum class EqEngine { SYSTEM, LUMA }
enum class AutoBackup { OFF, DAILY, WEEKLY }
enum class WidgetTheme { SYSTEM, LIGHT, DARK, ARTWORK_COLOUR }
enum class RepeatSetting { OFF, QUEUE, ONE }
enum class FadeCurve { SMOOTH, LINEAR }
enum class TapAction { PLAY_ALL_FROM_HERE, PLAY_ONLY_THIS, PLAY_NEXT, ADD_TO_QUEUE }
enum class HeadsetAction { NONE, PLAY_PAUSE, NEXT, PREVIOUS, FORWARD, REWIND }
enum class StartTab { HOME, PLAYING, LIBRARY, LAST_USED }
enum class ArtShape { ROUNDED, SQUARE, CIRCLE }
enum class SongSort { TITLE, ARTIST, ALBUM, DATE_ADDED, DATE_MODIFIED, DURATION, MOST_PLAYED, LEAST_PLAYED, LAST_PLAYED, FILE_NAME, FOLDER_PATH, YEAR }
/** Time span for "Most played". */
@kotlinx.serialization.Serializable
enum class PlayPeriod { WEEK, MONTH, YEAR, ALL }
enum class AlbumSort { NAME, ARTIST, ALBUM_ARTIST, COMPOSER, YEAR, SONGS, PLAYS, DATE_ADDED }
enum class ArtistSort { NAME, SONGS, ALBUMS, PLAYS }
enum class GroupSort { NAME, SONGS, PLAYS }

/**
 * Every user setting, stored as one JSON document (backup/restore is trivial; missing fields
 * take their defaults). Every field is wired to behaviour; see docs/PARITY.md.
 */
@Serializable
data class AppSettings(
    // Resume position + play count (user-required)
    /** Remembering each song's position is off unless switched on in developer mode. */
    val resume: ResumePolicy = ResumePolicy(enabled = false),
    val playCount: PlayCountPolicy = PlayCountPolicy(),

    // Library
    val minScanDurationSec: Int = 10,
    val includeNonMusicAudio: Boolean = true,
    val excludedFolders: Set<String> = emptySet(),
    val rescanOnLaunch: Boolean = true,
    /** Separators that split one artist tag into several artists, '|'-separated. */
    val artistSeparators: String = ";|/| feat. | ft. | & ",
    val groupAlbumsByAlbumArtist: Boolean = true,
    val ignoreArticlesInSort: Boolean = true,
    val titleFromFileName: Boolean = false,
    val hiddenLibraryTabs: Set<String> = setOf("Album artists"),
    /** Set once the Album artists tab has been hidden for settings saved by older versions. */
    val albumArtistTabDefaultApplied: Boolean = false,
    /** Set once the 0.6 defaults (developer mode off, plays at 50%, Android speed) have been applied to older settings. */
    val v06DefaultsApplied: Boolean = false,
    /** Set once "Queues to keep" has been put on 10 for settings from older versions (0.6.4). */
    val queues10Applied: Boolean = false,
    /** Strip website names and similar clutter from tags when scanning (Musicolet 4.0.2). */
    val hideTagClutter: Boolean = false,
    val recentlyAddedDays: Int = 30,
    val recentlyPlayedDays: Int = 30,
    val albumGridColumns: Int = 2,

    // Sorting (remembered per list)
    val songSort: SongSort = SongSort.TITLE, val songSortReverse: Boolean = false,
    val albumSort: AlbumSort = AlbumSort.NAME, val albumSortReverse: Boolean = false,
    val artistSort: ArtistSort = ArtistSort.NAME, val artistSortReverse: Boolean = false,
    val genreSort: GroupSort = GroupSort.NAME, val genreSortReverse: Boolean = false,
    val folderSort: GroupSort = GroupSort.NAME, val folderSortReverse: Boolean = false,

    // Tapping songs and queues
    val tapAction: TapAction = TapAction.PLAY_ALL_FROM_HERE,
    val newQueuePerSource: Boolean = true,
    val maxQueues: Int = 10,
    val allowDuplicatesInQueue: Boolean = true,
    val skipDuplicatesInPlaylists: Boolean = true,
    /** What happens when you play a list whose name matches an existing queue (Musicolet 6.14). */
    val queueNameConflict: QueueNameConflict = QueueNameConflict.REPLACE,
    /** Switching to the next/previous queue continues it from its last song and position (Musicolet 4.3). */
    val resumeQueueFromLastPosition: Boolean = true,
    /** Reshuffle a shuffled queue when it reaches the end (Musicolet 4.3). */
    val reshuffleOnQueueEnd: Boolean = false,

    // Playback
    val repeat: RepeatSetting = RepeatSetting.QUEUE,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val skipSilence: Boolean = false,
    val previousRestartsAfterMs: Long = 5_000,
    val seekForwardMs: Long = 10_000,
    val seekBackMs: Long = 10_000,
    val pauseOnNoisy: Boolean = true,
    val resumeOnHeadsetConnect: Boolean = false,
    /** Resume after a device connects: only if it was our own pause-on-disconnect that stopped the music. */
    val resumeOnlyIfPausedByDisconnect: Boolean = true,
    val resumeOnBluetoothConnect: Boolean = false,
    /** Wired headphones, 3.5 mm aux and USB audio. */
    val resumeOnAuxConnect: Boolean = false,
    /** Songs that skip silence even when the global switch is off ("this audio file only"). */
    val skipSilenceFiles: Set<String> = emptySet(),
    val handleAudioFocus: Boolean = true,
    val playOnLaunch: Boolean = false,
    val stopOnTaskRemoved: Boolean = false,
    /** Short fade on play/pause (Musicolet 3.4.2 lets you turn it off). */
    val fadeOnPlayPause: Boolean = true,
    /** "Load next song and pause" repeat option (Musicolet 5.1). */
    val pauseAfterEachSong: Boolean = false,
    val shuffleMode: ShuffleMode = ShuffleMode.SONGS,
    /** Shuffle only the songs after the current one (Musicolet 4.0.2). */
    val shuffleOnlyBelowCurrent: Boolean = false,
    // Volume (Musicolet 5.1)
    val pauseWhenMuted: Boolean = false,
    val resumeWhenUnmuted: Boolean = false,
    val preventPlayAtZeroVolume: Boolean = false,
    // Notification / lock screen (Musicolet 3.1.4, 3.1.6, 4.0.2)
    val notifFavouriteButton: Boolean = true,
    val notifSeekButtons: Boolean = false,
    val shareArtworkWithSystem: Boolean = true,
    /** 0 match system, 1 album art colour, 2 light, 3 dark. Android 12+ may ignore this for its own media style. */
    val notifBackground: Int = 0,
    val notifCloseButton: Boolean = false,
    /** Button slots: 0 none, 1 favourite, 2 rewind, 3 fast-forward, 4 loop (cycles repeat-all / repeat-one / shuffle), 5 next, 6 shuffle, 7 repeat. */
    val notifSlot1: Int = 1,
    val notifSlot2: Int = 0,
    val notifSlot3: Int = 0,
    // Navigation (Musicolet 4.0.2)
    val backReturnsToPreviousTab: Boolean = true,
    val confirmExit: Boolean = false,
    /** Library tab bar: true = icons (default), false = words (the selected tab also shows its name). */
    /** Show Shir Player's own lock screen over the keyguard when the screen turns off during playback. */
    val shirLockScreen: Boolean = false,
    val mostPlayedPeriod: PlayPeriod = PlayPeriod.ALL,
    /** A small play-count badge next to the song menu button in every song list. */
    val showPlayCounts: Boolean = true,
    /** Each song in its own rounded card (Pixel Player look); off = flat rows. */
    val songCards: Boolean = true,
    /** Shir Player as the phone's home screen: clock on Home, app dock, Home button returns to Your Mix. */
    val useAsLauncher: Boolean = false,
    /** Home sections in order (ids from HOME_SECTIONS) and the ones switched off. */
    val homeOrder: List<String> = emptyList(),
    val homeHidden: Set<String> = setOf("pinned", "recent", "never"),
    /** Library tiles on Home removed by holding them (0.6). */
    val homeHiddenTiles: Set<String> = emptySet(),
    /** Set once the default hidden Home sections have been applied to settings saved by older versions. */
    val homeDefaultsApplied: Boolean = false,
    /** One-time switch: every song remembers its position (before, only songs over 10 minutes did). */
    val resumeAllApplied: Boolean = false,
    /** One-time switch (0.5): remembering positions turned off, now a developer option. */
    val resumeOffApplied: Boolean = false,
    /** Several queues (off = one queue only: playing a list replaces it). */
    val multipleQueues: Boolean = true,
    /** Look for a newer version on GitHub about once a day. */
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
    /** Library tabs in the order chosen in Settings → Library tabs. */
    val libraryTabOrder: List<String> = emptyList(),
    /** "Hide from library" in song menus (off by default). */
    val showHideInMenu: Boolean = false,
    /** Shows every setting (Settings → General → Developer mode). Off = the basic settings only. */
    val developerMode: Boolean = false,
    /** App language: "" = the phone's, or en / he / yi / fr / es. */
    val language: String = "",
    /** Holding previous / next in the player rewinds / fast-forwards. */
    val holdToSeek: Boolean = true,
    /** "Save queue as playlist" in the Now Playing menu (developer option, off by default). */
    val saveQueueInMenu: Boolean = false,
    /** Songs that failed to play (shown with a warning in lists until they play again). */
    val brokenKeys: Set<String> = emptySet(),
    /** The welcome screen has been finished (or skipped). */
    val onboardingDone: Boolean = false,
    /** One-time tips already shown (ids). */
    val tipsSeen: Set<String> = emptySet(),
    /** Time of the last automatic backup (ms), shown in Settings. */
    val lastAutoBackupAt: Long = 0,
    /** Crossfade: the next song starts while this one fades out (overlap), instead of fade out then fade in. */
    val crossfade: Boolean = false,
    /** When the last song of a queue ends (Repeat off): 0 stop, 1 open the next queue paused, 2 play the next queue, 3 start this queue again. */
    val queueEndAction: Int = 0,
    /** Equaliser screen shows the draggable curve (true) or the band sliders (false). */
    val eqCurveView: Boolean = true,
    /** Volume button steps: 15 = the phone's own; 30, 45 or 60 = finer steps. */
    val volumeSteps: Int = 15,
    /** Speed changes that keep the pitch use the music-quality stretcher (off = Android's standard, made for speech). */
    val hqSpeed: Boolean = false,
    /** How speed changes are made: 0 music-quality (Signalsmith), 1 Android's built-in (the phone's own audio system), 2 standard (Media3 Sonic). */
    val speedEngine: Int = 1,
    /** Music-quality speed sound: 0 Fuller, 1 Balanced, 2 Sharper. */
    val speedSound: Int = 0,
    /** Tapping the player artwork: 0 nothing, 1 play/pause, 2 show it full size, 3 change the artwork. */
    val artTapAction: Int = 1,
    /** Albums, artists, playlists, folders and genres pinned to Home: "KIND|id|title". */
    val pinned: List<String> = emptyList(),
    val shelfSize: Int = 10,
    /** Album of the day: 0 = not played lately, 1 = favourites, 2 = anything. */
    val albumOfDaySource: Int = 0,
    /** "Forgotten favourites" = played 3+ times but not for this many months. */
    val forgottenMonths: Int = 6,
    /** No long-press editing or pinning on Home. */
    val homeLayoutLocked: Boolean = false,
    /** Night Home: dim black Home with big clock between these times (minutes after midnight). */
    val nightHome: Boolean = false,
    val nightStart: Int = 23 * 60,
    val nightEnd: Int = 7 * 60,
    /** Pick-up mode: Continue listening moves to the top while headphones or a speaker are connected. */
    val pickupMode: Boolean = false,
    /** Battery saver Home: no slide animations or blurred player background below this battery level. */
    val batterySaverHome: Boolean = false,
    val batterySaverPercent: Int = 15,
    /** Playlist that starts when the phone boots (launcher mode only). 0 = off. */
    val startupPlaylistId: Long = 0,
    /** Screen animations: 0 = off, 1 = quick (default), 2 = normal. */
    val animationSpeed: Int = 1,
    /** Leave out folders that contain a .nomedia file when scanning. */
    val skipNomedia: Boolean = true,
    /** Use cover.jpg / folder.jpg from the song's folder when it has no embedded art. */
    val folderArtwork: Boolean = true,
    /** Audiobook mode: files longer than this many minutes stay out of shuffle and mixes and always resume. 0 = off. */
    val audiobookMinutes: Int = 0,
    /** Hide the status and navigation bars on Home (launcher mode). */
    val hideSystemBarsOnHome: Boolean = false,
    /** Bigger buttons on the Shir Player lock screen. */
    val lockScreenLargeButtons: Boolean = false,
    /** Bluetooth/headphone device name to playlist id that starts when it connects. */
    val devicePlaylists: Map<String, Long> = emptyMap(),
    /** Widget slot on Home (launcher mode). 0 = none. */
    val homeWidgetId: Int = 0,
    /** Launcher clock: song title under the time, battery level, tap to open the alarm app. */
    val clockShowSong: Boolean = true,
    val clockShowBattery: Boolean = true,
    val clockTapOpensAlarm: Boolean = true,
    /** Player gestures and layout (Pixel Player style). */
    val swipeDownClosesPlayer: Boolean = true,
    val swipeArtChangesSong: Boolean = true,
    val playerSecondaryBar: Boolean = true,
    /** Small vibrations on play, skip and long press. */
    val hapticFeedback: Boolean = true,
    val tabsAsIcons: Boolean = true,
    /** Next/Previous behave like fast-forward/rewind (Musicolet 6.14): useful for headphones and car controls. */
    val nextPrevMode: NextPrevMode = NextPrevMode.SKIP,
    /** Extra ⏪/⏩ buttons in the player (Musicolet 6.9). */
    val ffRwButtons: FfRwButtons = FfRwButtons.LONG_AUDIO_ONLY,
    val longAudioMinutes: Int = 20,
    /** Progress bar in the player: only dragging moves through the song; tapping the bar does nothing. */
    val seekDragOnly: Boolean = false,
    val repeatUi: ControlsUi = ControlsUi.SIMPLE,
    val speedUi: ControlsUi = ControlsUi.SIMPLE,
    // ReplayGain (Musicolet 6.3)
    val replayGain: ReplayGainMode = ReplayGainMode.OFF,
    val replayGainPreampDb: Float = 0f,
    val replayGainPreventClipping: Boolean = true,

    // Transitions (fade out, then fade in; no overlap)
    val fadeEnabled: Boolean = false,
    val fadeMs: Long = 2_000,
    val fadeCurve: FadeCurve = FadeCurve.SMOOTH,

    // Headset / Bluetooth buttons
    val headsetDoubleClick: HeadsetAction = HeadsetAction.NEXT,
    val headsetTripleClick: HeadsetAction = HeadsetAction.PREVIOUS,
    val headsetClickWindowMs: Long = 400,

    // Sleep timer
    val sleepFadeOut: Boolean = true,
    val sleepFinishLastSong: Boolean = false,
    val sleepLastMinutes: Int = 30,
    /** Recently used timers for one-tap reuse (Musicolet 6.11). */
    val recentSleepMinutes: List<Int> = listOf(15, 30, 60),

    // Equaliser
    val eqPerDevice: Boolean = true,
    /** Luma's own equaliser (works with any band count) or the phone's system equaliser. */
    val eqEngine: EqEngine = EqEngine.LUMA,
    val eqBands: Int = 10,
    /** Left/right balance, -1..1 (Musicolet 4.1). */
    val balance: Float = 0f,

    // Appearance
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.PIXEL,
    val artworkTintedPlayer: Boolean = true,
    val wavySeekBar: Boolean = true,
    val keepScreenOnInPlayer: Boolean = false,
    /** Now Playing background (Musicolet 6.11 "customise blur background"). */
    val playerBackground: PlayerBackground = PlayerBackground.ARTWORK_COLOUR,
    val playerBlurDp: Int = 40,
    val playerBlurDim: Float = 0.45f,
    val showArtworkInLists: Boolean = true,
    val compactRows: Boolean = false,
    val playerArtShape: ArtShape = ArtShape.ROUNDED,
    val startTab: StartTab = StartTab.HOME,
    val artistsAsGrid: Boolean = false,
    val albumsAsGrid: Boolean = true,
    val artistAlbumsAsGrid: Boolean = true,
    val foldersAsTree: Boolean = true,
    val showHomeStats: Boolean = true,
    val showHomeSmartMix: Boolean = true,
    val showHomeTransitions: Boolean = true,

    // Lyrics
    val lyricsTextSizeSp: Int = 18,
    val lyricsAutoScroll: Boolean = true,

    // Statistics export (Musicolet 6.13): CSV into a folder at the end of each week/month/year
    val autoExportCsv: Boolean = false,
    val autoExportFolderUri: String = "",
    val lastAutoExportWeek: Int = 0,
    val lastAutoExportMonth: Int = 0,
    val lastAutoExportYear: Int = 0,

    // Song menu (Musicolet "customise menu"): ids of hidden items
    val hiddenSongMenuItems: Set<String> = emptySet(),
    /** Song-menu options in the user's order (ids from SONG_MENU_ITEMS). */
    val songMenuOrder: List<String> = emptyList(),

    // Automatic backups (Musicolet 4.1)
    val autoBackup: AutoBackup = AutoBackup.OFF,
    val autoBackupFolderUri: String = "",
    // Home-screen widgets (Musicolet 5.4 / 6.0)
    val widgetTheme: WidgetTheme = WidgetTheme.SYSTEM,
    val widgetOpacity: Int = 100,
    val widgetShowArtwork: Boolean = true,
    val nowPlayingVolumeSlider: Boolean = false,

    // State
    val activeQueueId: Long = 0,
    val lastTab: StartTab = StartTab.HOME,
)

val SettingsJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

private val Context.store by preferencesDataStore("settings")
private val KEY = stringPreferencesKey("settings_json")

class SettingsRepository(private val context: Context) {
    private fun decode(s: String?): AppSettings =
        s?.let { runCatching { SettingsJson.decodeFromString(AppSettings.serializer(), it) }.getOrNull() } ?: AppSettings()

    val flow: Flow<AppSettings> = context.store.data.map { decode(it[KEY]) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.store.edit { p -> p[KEY] = SettingsJson.encodeToString(AppSettings.serializer(), sanitize(transform(decode(p[KEY])))) }
    }

    suspend fun exportJson(): String = SettingsJson.encodeToString(AppSettings.serializer(), decode(context.store.data.first()[KEY]))

    /** Restores settings from a backup, keeping this device's active-queue pointer. */
    suspend fun importJson(json: String) = update { cur -> decode(json).copy(activeQueueId = cur.activeQueueId) }

    private fun sanitize(s: AppSettings) = s.copy(
        maxQueues = s.maxQueues.coerceIn(1, 50),
        fadeMs = s.fadeMs.coerceIn(200, 12_000),
        playCount = s.playCount.copy(percent = s.playCount.percent.coerceIn(1, 100)),
        lyricsTextSizeSp = s.lyricsTextSizeSp.coerceIn(12, 32),
        recentSleepMinutes = s.recentSleepMinutes.distinct().take(3),
        replayGainPreampDb = s.replayGainPreampDb.coerceIn(-15f, 15f),
        longAudioMinutes = s.longAudioMinutes.coerceIn(1, 180),
    )
}
