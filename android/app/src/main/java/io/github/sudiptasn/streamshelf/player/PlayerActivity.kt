package io.github.sudiptasn.streamshelf.player

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.core.animate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clip
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStarted
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import io.github.sudiptasn.streamshelf.R
import io.github.sudiptasn.streamshelf.bridge.CoreException
import io.github.sudiptasn.streamshelf.bridge.PlayableStream
import io.github.sudiptasn.streamshelf.bridge.PlaybackEvent
import io.github.sudiptasn.streamshelf.bridge.ProgressReport
import io.github.sudiptasn.streamshelf.bridge.StreamItem
import io.github.sudiptasn.streamshelf.bridge.SubtitleTrack
import io.github.sudiptasn.streamshelf.bridge.TorrentStatus
import io.github.sudiptasn.streamshelf.core.CoreProvider
import io.github.sudiptasn.streamshelf.core.userMessage
import io.github.sudiptasn.streamshelf.data.AppStartup
import io.github.sudiptasn.streamshelf.data.Connectivity
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.live.LiveSigns
import io.github.sudiptasn.streamshelf.live.LiveTitles
import io.github.sudiptasn.streamshelf.live.continuesAsSound
import io.github.sudiptasn.streamshelf.platform.HomeNetwork
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.platform.tvScreen
import io.github.sudiptasn.streamshelf.platform.SharedPrefsStore
import io.github.sudiptasn.streamshelf.platform.fileAddress
import io.github.sudiptasn.streamshelf.platform.isDownloadedFile
import io.github.sudiptasn.streamshelf.platform.isFileThere
import io.github.sudiptasn.streamshelf.torrents.StartProgress
import io.github.sudiptasn.streamshelf.torrents.Torrents
import io.github.sudiptasn.streamshelf.torrents.askTorrentStatus
import io.github.sudiptasn.streamshelf.torrents.isTorrentAddress
import io.github.sudiptasn.streamshelf.torrents.releaseTorrent
import io.github.sudiptasn.streamshelf.torrents.torrentErrorMessage
import io.github.sudiptasn.streamshelf.torrents.torrentStatusText
import io.github.sudiptasn.streamshelf.ui.common.onTv
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The way of the progress reports to the core: one after the other, in the order the players
 * made them. Sent each on its own they could overtake each other (PAUSED, then STOPPED on Back;
 * the 10 s PROGRESS just before ENDED), and the older position would be the one that is kept.
 * One queue for the whole process: with "Try again" a new player starts while the old one
 * sends its last report. Not an activity's scope: that report is sent while the activity goes away.
 */
internal object ProgressReports {
    private val queue = Channel<ProgressReport>(Channel.UNLIMITED)
    private val sending = AtomicBoolean(false)

    fun send(app: Context, report: ProgressReport) {
        if (io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled()) return
        if (sending.compareAndSet(false, true)) {
            AppStartup.appScope.launch {
                for (next in queue) {
                    try {
                        CoreProvider.await().reportProgress(next)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        // The next ones are still sent.
                        Log.w("StreamShelf", "player: progress report failed (${t.javaClass.simpleName})")
                    }
                }
            }
        }
        queue.trySend(report)
    }
}

/** What the screen around the video shows. Only written on the main thread. */
internal class PlayerUiState {
    var title by mutableStateOf("")
    var subtitle by mutableStateOf<String?>(null)

    /**
     * Nothing to see yet: the saved position or a fresh link is fetched, or the player opens the
     * video and fills its buffer. A spinner and the title bar (with Back) are shown; the
     * controller is not, it would show "Pause" and a length of 00:00 meanwhile.
     */
    var waiting by mutableStateOf(true)

    /** The video has stopped to load more, for long enough that the view shows its own spinner. */
    var buffering by mutableStateOf(false)

    /** Under either spinner: "Connected to 12 people, 2.4 MB/s". */
    var loadingText by mutableStateOf<String?>(null)

    /** The bar with it while [waiting]: how near the first picture is. Null: no bar. */
    var loadingProgress by mutableStateOf<Float?>(null)

    /**
     * The player's own controls are on screen. False until the video is ready: the controller
     * is not used before that (the title bar shows alone, with [waiting]).
     */
    var controlsVisible by mutableStateOf(false)

    /**
     * How opaque the controller is right now, 0..1, read every frame from its scrim while it
     * fades in or out: the title bar takes the same value, so the two show and hide as one.
     */
    var controlsAlpha by mutableFloatStateOf(0f)
    var subtitleStyle by mutableStateOf(SubtitleStyle())
    var subtitlesActive by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    /** With [error]: "Try again" and "Other streams" make sense (a stream, not a downloaded file). */
    var canRetry by mutableStateOf(false)

    /** "Open in another app", if that is offered for what plays. */
    var otherPlayer by mutableStateOf<String?>(null)
    var inPip by mutableStateOf(false)

    /** The player's own subtitle or settings menu, if one is open, and what it lists. */
    var menu by mutableStateOf<PlayerMenu?>(null)
    var menuContent by mutableStateOf(PlayerMenuContent())

    /** What a finger that slides over the video changes right now. */
    var swipe by mutableStateOf<Swipe?>(null)

    /** Screen lock (hides controls & ignores accidental touches until unlocked). */
    var locked by mutableStateOf(false)
    var unlockHintVisible by mutableStateOf(false)

    /** Temporary hold-to-2x speed active. */
    var holding2x by mutableStateOf(false)

    /** Transient floating pill label (resize mode / double-tap seek). */
    var statusPill by mutableStateOf<String?>(null)

    /** Phone/tablet Stremio-Enhanced Season Overview drawer open state. */
    var episodesDrawerOpen by mutableStateOf(false)

    /** Dynamic fallback status while checking local / stream #1 → #2 → #3. */
    var autoStatus by mutableStateOf<String?>(null)

    /** Show animated wave visualizer when checking local files & trying fallback sources. */
    var showSourceVisualizer by mutableStateOf(true)

    /** Active in-player Source Chooser drawer target (never kicks the user back to the episode screen). */
    var sourceTarget by mutableStateOf<SourceTarget?>(null)
    var resolvingStreamId by mutableStateOf<String?>(null)
    var resolveError by mutableStateOf<String?>(null)
    var currentStream by mutableStateOf<StreamItem?>(null)
    var currentUrl by mutableStateOf<String?>(null)
    var currentVideoId by mutableStateOf<String?>(null)

    /** Per-video subtitle sync offset in ms (negative = earlier, positive = later). */
    var subtitleDelayMs by mutableStateOf(0L)

    /** Per-video audio sync offset in ms (negative = earlier, positive = later). */
    var audioDelayMs by mutableStateOf(0L)

    /** Prefer FFmpeg software decoders (reloads at current position when toggled). */
    var preferSoftware by mutableStateOf(false)

    /** Quick-toggle mirrors of [PlayerPrefs.autoplayNext], [subtitlesOffByDefault], & [seekStepSecs]. */
    var autoplayNext by mutableStateOf(true)
    var subtitlesOffByDefault by mutableStateOf(true)
    var seekStepSecs by mutableIntStateOf(10)

    /** Live playback snapshot backing the custom Stremio Android mobile controls. */
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var bufferedMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var playbackSpeed by mutableFloatStateOf(1f)
    var seekable by mutableStateOf(false)

    /** It is live ([LiveKeeper]); [behindLive]: far enough from the broadcast for "Go live". */
    var live by mutableStateOf(false)
    var behindLive by mutableStateOf(false)

    /** There is no seek bar: a broadcast that cannot be wound back. */
    var unseekable by mutableStateOf(false)

    /** A live stream broke off and is opened anew. */
    var reconnecting by mutableStateOf(false)

    /** What the controls on a television show. */
    val film = TvFilm()
}

/**
 * The full-screen player: AndroidX Media3's ExoPlayer, shown with Media3's own [PlayerView] and
 * its controller (seek bar, play/pause, 10 s back/forward, subtitle menu, and a settings menu
 * with audio track and playback speed). Started through [PlayerLauncher.play].
 *
 * Reports progress to the core as the contract asks: STARTED when playback begins, PROGRESS
 * about every 10 s while playing, PAUSED on pause, STOPPED when it is closed (or left) before
 * the end, ENDED at the end.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private val ui = PlayerUiState()
    private val main = Handler(Looper.getMainLooper())

    private var request: PlayRequest? = null
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var session: MediaSession? = null
    private var sessionPlayer: SessionPlayer? = null
    private var prefs: PlayerPrefs? = null

    /** The next episode: which one, when and from what. This activity only does what it says ([nextUpPlayer]). */
    private val nextUp by lazy { NextUp(lifecycleScope, CoreNextUpSource, nextUpPlayer, autoplay = { prefs?.autoplayNext != false }) }
    private val skipIntro = SkipIntro()
    private var dynamicFallbackQueue: ArrayDeque<StreamItem> = ArrayDeque()
    private var dynamicAttempt = 0
    private var dynamicTotal = 0

    /** What was chosen here or in the episode before. */
    private var choices = PlayerChoices()
    private var choicesMade = false   // [choices] were made in the tracks of this video
    private var loading: Job? = null  // the video is being opened
    private var pickingSourceJob: Job? = null

    /** The addresses of the subtitle files that were added to the video (read by loader threads). */
    private val subtitleLinks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Failed external subtitle URLs for the current video (prevents retry loops on fallback). */
    private val failedSubtitleUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val displayRate by lazy {
        DisplayRateMatcher(
            this,
            enabled = { prefs?.matchFrameRate == true },
            rateOf = { metaId -> prefs?.rateOf(metaId) },
            keepRate = { metaId, fps -> prefs?.keepRate(metaId, fps) },
        )
    }

    /** Decode non-PCM audio in software when true (user setting or AVR/TV passthrough fallback). */
    @Volatile private var decodesSound = false

    /** Guards against repeating 8K -> 4K fallback for the same playback request. */
    private var tried8KFallback = false

    /** The subtitle files saved with the download that is played. */
    private var savedSubtitles: List<SubtitleTrack> = emptyList()

    /** The subtitle files the video was opened with. */
    private var subtitleFiles: List<MediaItem.SubtitleConfiguration> = emptyList()

    /**
     * Subtitle files the addons sent after the video was opened. Media3 takes subtitle files
     * only with the video: they are in the subtitle menu, and the video is opened again with
     * them when one is chosen, or at once if they bring what the user wants ([takeLateSubtitles]).
     */
    private var lateSubtitles: List<MediaItem.SubtitleConfiguration> = emptyList()

    /** What to choose once the video is open again with [lateSubtitles]; null: nothing. */
    private var afterReopening: Reopened? = null

    /**
     * The device decoders that started on this video and then failed (read by the player's
     * threads). They are not offered to it again: see [retryWithAnotherDecoder].
     */
    private val failedDecoders: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Left out for this video, and the video has not played with another decoder yet. */
    private val blamedDecoders = ArrayList<String>()
    private var decoderRetries = 0
    private var openedAtMs = 0L       // when the player was told to open the video
    private var resumedAtMs = 0L      // the saved position the video was opened at
    private var resumeChecked = false // [resumedAtMs] was compared with the length of the video

    private var foreground = false    // between onStart and onStop: the only time anything may play or load
    private var pendingPrepare = false // the video is to be opened as soon as the player is seen again
    private var loaded = false        // the video was ready to play at least once
    private var started = false       // STARTED was reported
    private var ended = false         // ENDED was reported
    private var failed = false        // an error message is shown in place of the video
    private var retrying = false      // "Try again" is getting a fresh link
    private var remembered = false    // the stream was noted as this video's last one
    private var live: LiveKeeper? = null // of [player]: knows whether it is live, and keeps it going
    private var reopening: Reopening? = null // the address was a playlist that did not look like one
    private var staysPaused = false   // the user had paused it when the system ended the app: it opens paused
    private var looks = 0             // how often that was looked at for this video
    private var localFile = false     // playing a downloaded file, not a stream
    private var torrent = false       // playing a torrent the app fetches itself, while it arrives
    private var givenBack = false     // the core was told that this player is done with it
    private var restored = false      // made again by the system: the address of a torrent can be from before the app was closed
    private var following: Job? = null // [followTorrent] of the video that plays
    private var status: TorrentStatus? = null // what [followTorrent] was told last
    private var startProgress = StartProgress()
    private var linking: Job? = null  // the link of the stream is being got ([getLink])
    private var stoppedReported = false
    private var pausedByStop = false
    private var lastPositionMs = 0L
    private var lastDurationMs = 0L

    // ------------------------------------------------------------------------------------
    // Life cycle
    // ------------------------------------------------------------------------------------

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        tvScreen(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again by the system: with the episode that played last, not the one it was opened with.
        savedInstanceState?.let { BundleCompat.getParcelable(it, STATE_INTENT, Intent::class.java) }?.let { intent = it }
        staysPaused = savedInstanceState?.getBoolean(STATE_PAUSED) == true || intent?.getBooleanExtra(STATE_PAUSED, false) == true
        intent?.removeExtra(STATE_PAUSED) // said once
        restored = savedInstanceState != null
        // "Try again" said where to start, but it was watched further since: the saved position knows.
        if (restored) intent?.removeExtra(PlayerIntents.EXTRA_START_MS)
        val request = playRequestFromBundle(intent?.getBundleExtra(PlayerIntents.EXTRA_REQUEST), PlayerIntents.streamOf(intent))
        // It was over, and a question about the next episode waited: played again it would take the
        // place of the next one in "continue watching".
        if (request == null || savedInstanceState?.getBoolean(STATE_OVER) == true) {
            finish()
            return
        }
        this.request = request
        current = WeakReference(this)
        ui.currentStream = request.stream
        ui.currentUrl = request.url
        ui.currentVideoId = request.videoId
        ui.title = request.title
        ui.subtitle = request.subtitle
        ui.film.shows(request)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        // As it was chosen before "Try again", or before the system closed the player for a while.
        (savedInstanceState?.getFloat(STATE_BRIGHTNESS, -1f) ?: intent?.getFloatExtra(STATE_BRIGHTNESS, -1f))?.takeIf { it >= 0 }?.let { screenAndSound.brightness = it }

        val prefs = PlayerPrefs(SharedPrefsStore(this, "player")).also { this.prefs = it }
        decodesSound = prefs.decodeSound
        ui.subtitleStyle = prefs.subtitleStyle
        displayRate.begin(request.metaId)
        ui.preferSoftware = prefs.preferSoftwareDecoder
        ui.autoplayNext = prefs.autoplayNext
        ui.subtitlesOffByDefault = prefs.subtitlesOffByDefault
        ui.seekStepSecs = prefs.seekStepSecs
        ui.film.seekStepSecs = prefs.seekStepSecs
        ui.showSourceVisualizer = prefs.showSourceVisualizer
        ui.film.fit = PictureFit.entries.getOrElse(prefs.resizeModeOrdinal) { PictureFit.Whole }
        localFile = isDownloadedFile(request.url)
        torrent = isTorrentAddress(request.url) || (request.unresolved && request.stream?.let(Torrents.gate::fetches) == true)
        ui.otherPlayer = OtherPlayer.labelFor(request)
        choices = CarriedChoices.of(request.metaId, request.videoId)

        val view = try {
            createView().also { if (!request.unresolved) putPlayer(request, prefs) }
        } catch (t: Throwable) {
            Log.e(TAG, "player: the player did not start (${t.javaClass.simpleName})")
            release()
            failed = true
            ui.error = NO_PLAYER_MESSAGE
            null
        }

        setContent {
            PlayerScreen(
                state = ui,
                videoView = view,
                onBack = { finish() },
                onHideControls = ::hideControls,
                onRetry = ::retry,
                onOtherStreams = ::otherStreams,
                hasOthers = request.stream != null && !localFile,
                onSubtitleStyle = ::setSubtitleStyle,
                onSubtitleChoice = ::chooseSubtitle,
                onAudioChoice = ::chooseAudio,
                onSpeedChoice = ::chooseSpeed,
                onCloseMenu = ::closeMenu,
                nextUp = nextUp,
                skipIntro = skipIntro,
                onSeekTo = { pos ->
                    player?.seekTo(pos)
                    ui.positionMs = pos.coerceAtLeast(0L)
                    syncPlaybackSnapshot()
                    bumpPhoneControlsTimeout()
                },
                onGoLive = { live?.goLive() },
                otherPlayer = ui.otherPlayer,
                onOtherPlayer = ::openElsewhere,
                tv = if (onTv) tvDoes else null,
                playingId = { this.request?.videoId.orEmpty() },
                season = { this.request?.season },
                onToggleLock = ::toggleLock,
                onCycleResize = ::cycleResizeWithToast,
                onSubtitleDelay = ::setSubtitleDelay,
                onAudioDelay = ::setAudioDelay,
                onToggleSoftware = ::toggleSoftwareDecoder,
                onToggleAutoplay = ::toggleAutoplayNext,
                onToggleSubtitlesOffDefault = ::toggleSubtitlesOffDefault,
                onOpenSubtitlesTab = { openMenu(PlayerMenu.SUBTITLES) },
                onTogglePlay = ::togglePlayPause,
                onSeekBack = { player?.seekBack(); syncPlaybackSnapshot(); bumpPhoneControlsTimeout() },
                onSeekForward = { player?.seekForward(); syncPlaybackSnapshot(); bumpPhoneControlsTimeout() },
                onScrubbingChanged = ::onScrubbingChanged,
                onBumpTimeout = ::bumpPhoneControlsTimeout,
                onOpenMenu = ::openMenu,
                canPip = hasPip && !onTv,
                onEnterPip = ::enterPip,
                onOpenEpisodes = {
                    if (!failed && !ui.inPip && !ui.live) {
                        ui.menu = null
                        ui.episodesDrawerOpen = true
                        hideControls()
                    }
                },
                onCloseEpisodes = { ui.episodesDrawerOpen = false },
                onChooseSource = ::chooseSourceNow,
                onUnlockDragChanged = { dragging ->
                    if (dragging) main.removeCallbacks(hideUnlockHintRunnable)
                    else if (ui.locked && ui.unlockHintVisible) showUnlockHintTemporarily()
                },
                onPickLocalSource = ::pickLocalInPlayer,
                onPickStreamSource = ::pickStreamInPlayer,
                onCloseSources = ::closeSourceChooser,
                currentStream = ui.currentStream,
                currentUrl = ui.currentUrl,
                currentVideoId = ui.currentVideoId,
                onHold2xStart = ::startHold2x,
                onHold2xEnd = ::endHold2x,
                showTitle = this.request?.title.orEmpty(),
                metaId = this.request?.metaId.orEmpty(),
                showPicture = this.request?.poster,
            )
        }

        if (view != null) {
            followTorrent(request)
            if (request.unresolved) {
                getLink(request)
            } else {
                load(request)
                nextUp.start(request)
            }
            watchProgress()
            if (!localFile) lifecycleScope.launch { askWhenWifiIsGone() }
        }
    }

    /**
     * The player opened before there was a link ([opensAtOnce]): it is got here, and the video
     * opened with it. Leaving the player ends that, and with it the search for people.
     */
    private fun getLink(request: PlayRequest) {
        val stream = request.stream ?: return
        linking = lifecycleScope.launch {
            val playable = try {
                linkOf(stream)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "player: no link for the stream (${t.javaClass.simpleName})")
                if (!isFinishing) fail(t.userMessage())
                return@launch
            }
            val prefs = prefs
            if (isFinishing || failed || prefs == null) {
                releaseTorrent(playable.url)
                return@launch
            }
            val ready = request.copy(url = playable.url, headers = playable.headers)
            this@PlayerActivity.request = ready
            // Made again by the system, it opens this link.
            intent = PlayerIntents.intent(this@PlayerActivity, ready)
            torrent = isTorrentAddress(ready.url)
            ui.otherPlayer = OtherPlayer.labelFor(ready)
            if (prefs.alwaysExternalPlayer && !Kinds.isOnAir(ready.kind) && OtherPlayer.labelFor(ready) != null) {
                val startMs = intent?.getLongExtra(PlayerIntents.EXTRA_START_MS, -1L)?.takeIf { it >= 0L }
                val problem = try {
                    OtherPlayer.open(ready, startMs)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    t.userMessage()
                }
                if (problem == null) {
                    finish()
                    return@launch
                }
                flashPill(problem, ms = 3_200L)
            }
            try {
                putPlayer(ready, prefs)
            } catch (t: Throwable) {
                Log.e(TAG, "player: the player did not start (${t.javaClass.simpleName})")
                showError(NO_PLAYER_MESSAGE, canRetry = false)
                return@launch
            }
            nextUp.start(ready)
            load(ready)
        }
    }

    /**
     * The link of [stream], got while somebody looks: what failed behind another app is tried
     * once more when the player is seen again. (Android takes the network from an app that is away for a while.)
     */
    private suspend fun linkOf(stream: StreamItem): PlayableStream {
        while (true) {
            try {
                lifecycle.withStarted { }
                return CoreProvider.await().openStream(stream)
            } catch (t: CoreException) {
                if (foreground || isFinishing) throw t
            }
        }
    }

    /** The player for [request]'s video, not opened yet. */
    private fun newPlayer(request: PlayRequest, prefs: PlayerPrefs): ExoPlayer {
        // Addon-supplied headers: names checked, line breaks and control characters removed.
        val headers = if (localFile) emptyList() else sanitizeHeaders(request.headers)
        failedDecoders += decoderBans.leftOutFor(videoKey(request))
        // (A torrent's own file is no placeholder clip, however small: its addon may have named the size of the whole torrent.)
        val stream = if (localFile) null else OpenedStream(Uri.parse(request.url), request.stream?.sizeBytes.takeIf { !torrent })
        // A downloaded file is read again in no time.
        val keepMs = if (localFile) 0 else backBufferMs(
            request.stream?.sizeBytes, movie = request.season == null && request.episode == null,
            text = listOfNotNull(request.stream?.name, request.stream?.description, request.stream?.filename).joinToString(" "),
        )
        val initialSubLang = if (prefs.subtitlesOffByDefault) "" else prefs.subtitleLanguage
        val player = buildPlayer(
            this, headers, initialSubLang, subtitleLinks, failedDecoders, stream, keepMs,
            preferSoftware = prefs.preferSoftwareDecoder,
            localFile = localFile,
            subtitleDelayMs = { ui.subtitleDelayMs },
            audioDelayMs = { ui.audioDelayMs },
            preferredAudioLanguage = prefs.preferredAudioLanguage,
            seekStepMs = prefs.seekStepSecs * 1_000L,
            tunnelingEnabled = prefs.tunnelingEnabled,
            decodesSound = { decodesSound },
            onSubtitleFailed = { failedUrl -> main.post { handleSubtitleFailed(failedUrl) } },
        )
        this.player = player
        live?.release()
        live = LiveKeeper(player, request.kind, LIVE_RETRY_MS, liveOwner).also(player::addListener)
        player.addListener(listener)
        player.addAnalyticsListener(decoderLog)
        val initialSpeed = if (choices.speed != 1f) choices.speed else prefs.defaultSpeed
        if (initialSpeed != 1f) player.setPlaybackSpeed(initialSpeed)
        return player
    }

    /** The player for [request], in the view that is there. */
    private fun putPlayer(request: PlayRequest, prefs: PlayerPrefs) {
        val player = newPlayer(request, prefs)
        playerView?.player = forControls(player)
        openSession(player)
    }

    private fun forControls(player: ExoPlayer): Player = if (torrent) LoadedPlayer(player) { status } else player

    private fun createView(): PlayerView {
        val tv = Platform.current.isTv
        val view = if (tv) layoutInflater.inflate(R.layout.player_tv, FrameLayout(this), false) as PlayerView else PlayerView(this)
        if (tv) quietForTv(view)
        playerView = view
        view.setBackgroundColor(Color.BLACK)
        view.resizeMode = when (ui.film.fit) {
            PictureFit.Whole -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            PictureFit.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            PictureFit.Stretch -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        // Reparent exo_subtitles out of exo_content_frame (AspectRatioFrameLayout) directly onto
        // the full-screen PlayerView so subtitle position, bottom offset, sizing, and lift always
        // anchor to the player viewport instead of shifting/clipping inside Fit/Crop/letterboxed video.
        view.subtitleView?.let { sub ->
            val parent = sub.parent as? android.view.ViewGroup
            if (parent != null && parent !== view) {
                parent.removeView(sub)
                val adIdx = view.findViewById<View>(androidx.media3.ui.R.id.exo_ad_overlay)?.let(view::indexOfChild) ?: -1
                val lp = FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                if (adIdx >= 0) view.addView(sub, adIdx, lp) else view.addView(sub, lp)
            }
        }
        // Until the video is ready the screen shows its own spinner ([PlayerUiState.waiting]) and no
        // controller; after that the view's spinner shows a longer buffering ([updateSpinner]).
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        view.useController = false
        if (tv) {
            view.setShowSubtitleButton(true)
            view.setShowPreviousButton(false)
            view.setShowNextButton(false)
            view.controllerShowTimeoutMs = TV_CONTROLS_HIDE_MS
            view.setControllerVisibilityListener(
                PlayerView.ControllerVisibilityListener { visibility ->
                    if (visibility == View.VISIBLE && !ui.controlsVisible) ui.film.goTo(TvKey.Play)
                    ui.controlsVisible = visibility == View.VISIBLE
                    placeSubtitles()
                },
            )
            val controller = view.findViewById<View>(androidx.media3.ui.R.id.exo_controller)
            val scrim = view.findViewById<View>(androidx.media3.ui.R.id.exo_controls_background)
            val subtitleButton = view.findViewById<View>(androidx.media3.ui.R.id.exo_subtitle)
            view.viewTreeObserver.addOnPreDrawListener {
                if (lateSubtitles.isNotEmpty() && subtitleButton?.isEnabled == false) {
                    subtitleButton.isEnabled = true
                    subtitleButton.alpha = 1f
                }
                val alpha = if (view.useController && controller?.visibility == View.VISIBLE) (scrim?.alpha ?: 1f).coerceIn(0f, 1f) else 0f
                if (ui.controlsAlpha != alpha) ui.controlsAlpha = alpha
                true
            }
            view.findViewById<View>(androidx.media3.ui.R.id.exo_subtitle)?.setOnClickListener { openMenu(PlayerMenu.SUBTITLES) }
            view.findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.setOnClickListener { openMenu(PlayerMenu.SETTINGS) }
            val step = prefs?.seekStepSecs ?: (SEEK_STEP_MS / 1000).toInt()
            speakAs(view.findViewById(androidx.media3.ui.R.id.exo_rew_with_amount), "Rewind $step seconds")
            speakAs(view.findViewById(androidx.media3.ui.R.id.exo_ffwd_with_amount), "Forward $step seconds")
            speakAs(view.findViewById(androidx.media3.ui.R.id.exo_subtitle), "Subtitles")
            speakAs(view.findViewById(androidx.media3.ui.R.id.exo_settings), "Audio and speed")
        }
        installTapGestures(view)
        applySubtitleStyle(ui.subtitleStyle)
        return view
    }

    /**
     * Headset, Bluetooth and other media buttons, and the buttons of the picture-in-picture
     * window. Its id is unique: on "Try again" a new player starts while this one is still
     * closing.
     */
    private fun openSession(player: ExoPlayer) {
        val forSession = SessionPlayer(player, hasNext = nextUp.state.value.next != null) { main.post { if (!isFinishing) nextUp.next() } }
        sessionPlayer = forSession
        val open = session
        if (open != null) {
            open.player = forSession
            return
        }
        session = runCatching {
            MediaSession.Builder(this, forSession).setId("streamshelf-player-${System.identityHashCode(this)}")
                .setCallback(
                    object : MediaSession.Callback {
                        override fun onPlayerInteractionFinished(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, playerCommands: Player.Commands) =
                            nextUp.touched()
                    },
                ).build()
        }.getOrNull()
    }

    /**
     * [button] is named [label] for accessibility, not by the text it shows. The controller sets
     * its own description again on every update; this delegate has the last word.
     */
    private fun speakAs(button: View?, label: String) {
        button ?: return
        ViewCompat.setAccessibilityDelegate(
            button,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.text = null
                    info.contentDescription = label
                }
            },
        )
    }

    /**
     * One tap shows or hides the controls (as [PlayerView] does by itself), a double tap on the
     * left or right part seeks 10 s back or forward, in the middle it pauses or resumes. A finger
     * that slides changes the time, the brightness or the volume ([PlayerSwipe]). Touches on the controls themselves never get here.
     */
    private val clearPillRunnable = Runnable { ui.statusPill = null }
    private val hideUnlockHintRunnable = Runnable { ui.unlockHintVisible = false }
    private val hidePhoneControlsRunnable = Runnable {
        if (!onTv && !isScrubbing && ui.menu == null && player?.playWhenReady == true) {
            ui.controlsVisible = false
            placeSubtitles()
        }
    }
    private val snapshotTickerRunnable = object : Runnable {
        override fun run() {
            if (!onTv && ui.controlsVisible && !isFinishing) {
                syncPlaybackSnapshot()
                main.postDelayed(this, 250L)
            }
        }
    }
    private var isScrubbing = false
    private var preHoldSpeed: Float = 1f
    private var hold2xRunnable: Runnable? = null

    private fun syncPlaybackSnapshot() {
        val raw = player ?: return
        val wrapped = playerView?.player ?: raw
        ui.isPlaying = raw.playWhenReady
        ui.positionMs = raw.currentPosition.coerceAtLeast(0L)
        ui.durationMs = raw.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        ui.bufferedMs = wrapped.bufferedPosition.coerceAtLeast(0L)
        ui.playbackSpeed = raw.playbackParameters.speed
        ui.seekable = raw.isCurrentMediaItemSeekable
    }

    private fun startSnapshotTicker() {
        main.removeCallbacks(snapshotTickerRunnable)
        if (!onTv && ui.controlsVisible) {
            syncPlaybackSnapshot()
            main.postDelayed(snapshotTickerRunnable, 250L)
        }
    }

    private fun bumpPhoneControlsTimeout() {
        if (onTv) return
        main.removeCallbacks(hidePhoneControlsRunnable)
        if (ui.controlsVisible && !isScrubbing && ui.menu == null && player?.playWhenReady == true) {
            main.postDelayed(hidePhoneControlsRunnable, CONTROLS_HIDE_MS.toLong())
        }
    }

    private fun showPhoneControls() {
        if (onTv || ui.locked || ui.inPip || failed || ended) return
        ui.controlsVisible = true
        placeSubtitles()
        startSnapshotTicker()
        bumpPhoneControlsTimeout()
    }

    private fun togglePhoneControls() {
        if (ui.controlsVisible) hideControls() else showPhoneControls()
    }

    private fun onScrubbingChanged(active: Boolean) {
        isScrubbing = active
        if (active) main.removeCallbacks(hidePhoneControlsRunnable) else bumpPhoneControlsTimeout()
    }

    private fun togglePlayPause() {
        val p = player ?: return
        if (p.playWhenReady) p.pause() else p.play()
        syncPlaybackSnapshot()
        bumpPhoneControlsTimeout()
    }

    private fun flashPill(text: String, ms: Long = 900L) {
        main.removeCallbacks(clearPillRunnable)
        ui.statusPill = text
        main.postDelayed(clearPillRunnable, ms)
    }

    private fun showUnlockHintTemporarily() {
        main.removeCallbacks(hideUnlockHintRunnable)
        ui.unlockHintVisible = true
        main.postDelayed(hideUnlockHintRunnable, 3_000L)
    }

    private fun toggleLock() {
        val next = !ui.locked
        ui.locked = next
        if (next) {
            endHold2x()
            closePanels()
            hideControls()
            showUnlockHintTemporarily()
        } else {
            main.removeCallbacks(hideUnlockHintRunnable)
            ui.unlockHintVisible = false
            if (onTv) playerView?.showController() else showPhoneControls()
        }
    }

    private fun cycleResizeWithToast() {
        nextFit()
        prefs?.resizeModeOrdinal = ui.film.fit.ordinal
        flashPill(fitShortLabel(ui.film.fit))
    }

    private fun setSubtitleDelay(delayMs: Long) {
        ui.subtitleDelayMs = delayMs.coerceIn(-10_000L, 10_000L)
    }

    private fun setAudioDelay(delayMs: Long) {
        ui.audioDelayMs = clampAudioDelayMs(delayMs)
    }

    private fun handleSubtitleFailed(failedUrl: String) {
        val player = player ?: return
        if (failed || ended || isFinishing) return
        if (!failedSubtitleUrls.add(failedUrl)) return

        val failedCfg = subtitleFiles.firstOrNull { it.uri.toString() == failedUrl } ?: return
        val failedId = failedCfg.id ?: return
        val active = menuTracks(player.currentTracks, C.TRACK_TYPE_TEXT, includeForced = true)
            .firstOrNull { (group, i) -> group.isTrackSelected(i) } ?: return
        val activeId = active.first.getTrackFormat(active.second).id ?: return
        if (!activeId.endsWith(failedId)) return

        val loadedTracks = menuTracks(player.currentTracks, C.TRACK_TYPE_TEXT, includeForced = true)
        val loadedCandidates = loadedTracks.map { (group, i) ->
            val fmt = group.getTrackFormat(i)
            val url = subtitleFiles.firstOrNull { cfg -> cfg.id != null && fmt.id?.endsWith(cfg.id!!) == true }?.uri?.toString()
            SubtitleCandidate(id = fmt.id, url = url, language = fmt.language?.let(Util::normalizeLanguageCode))
        }
        val lateCandidates = lateSubtitles.map { cfg ->
            SubtitleCandidate(id = cfg.id, url = cfg.uri.toString(), language = cfg.language?.let(Util::normalizeLanguageCode))
        }
        val pick = pickFallbackSubtitle(
            failedUrl = failedUrl,
            failedLanguage = failedCfg.language?.let(Util::normalizeLanguageCode),
            loaded = loadedCandidates,
            late = lateCandidates,
            alreadyFailed = failedSubtitleUrls,
        )
        if (pick == null) {
            flashPill("Subtitle file unavailable", 1_600L)
            return
        }
        val (isLate, candidate) = pick
        if (isLate) {
            reopenWithLateSubtitles(candidate.id)
        } else {
            val target = loadedTracks.firstOrNull { (group, i) -> group.getTrackFormat(i).id == candidate.id } ?: return
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().showSubtitle(target.first, target.second).build()
        }
        flashPill("Subtitle unavailable — switched to backup", 1_600L)
    }

    private fun toggleAutoplayNext() {
        val prefs = prefs ?: return
        val next = !prefs.autoplayNext
        prefs.autoplayNext = next
        ui.autoplayNext = next
        flashPill(if (next) "Autoplay next: On" else "Autoplay next: Off")
    }

    private fun toggleSubtitlesOffDefault() {
        val prefs = prefs ?: return
        val next = !prefs.subtitlesOffByDefault
        prefs.subtitlesOffByDefault = next
        ui.subtitlesOffByDefault = next
        flashPill(if (next) "Subtitles off by default" else "Remember subtitle choice")
    }

    private fun toggleSoftwareDecoder() {
        val prefs = prefs ?: return
        val next = !prefs.preferSoftwareDecoder
        prefs.preferSoftwareDecoder = next
        ui.preferSoftware = next
        closePanels()
        val req = request ?: return
        val old = player ?: return
        reopenCurrentPlayer(old, req, prefs)
        flashPill(if (next) "Software decoder (FFmpeg)" else "Auto decoder (HW + FFmpeg)", 1_400L)
    }

    /**
     * Releases [old] BEFORE creating and preparing the rebuilt player so MediaCodec instances
     * aren't double-allocated simultaneously, while preserving track overrides, playback speed,
     * and live-stream no-seek semantics.
     */
    private fun reopenCurrentPlayer(old: ExoPlayer, req: PlayRequest, prefs: PlayerPrefs) {
        val isLive = ui.live
        val pos = if (isLive) 0L else old.currentPosition.coerceAtLeast(0L)
        val wasPlaying = old.playWhenReady
        val savedSpeed = old.playbackParameters.speed
        val params = old.trackSelectionParameters
        val savedAudioIdx = menuTracks(old.currentTracks, C.TRACK_TYPE_AUDIO)
            .indexOfFirst { (g, i) -> params.overrides[g.mediaTrackGroup]?.trackIndices?.contains(i) == true }
            .takeIf { it >= 0 }
        val savedSubId = menuTracks(old.currentTracks, C.TRACK_TYPE_TEXT, includeForced = true)
            .firstOrNull { (g, i) -> params.overrides[g.mediaTrackGroup]?.trackIndices?.contains(i) == true }
            ?.let { (g, i) -> g.getTrackFormat(i).id }
        val savedSubsOff = savedSubId == null &&
            params.ignoredTextSelectionFlags == C.SELECTION_FLAG_FORCED.inv() &&
            params.overrides.values.none { it.type == C.TRACK_TYPE_TEXT }
        afterReopening = Reopened(savedSubId, savedAudioIdx, savedSubsOff)

        val item = mediaItem(req, subtitleFiles + lateSubtitles)
        playerView?.setKeepContentOnPlayerReset(true)
        old.removeListener(listener)
        old.removeAnalyticsListener(decoderLog)
        closeSession()
        runCatching { old.release() }

        val rebuilt = newPlayer(req, prefs)
        if (savedSpeed != 1f) rebuilt.setPlaybackSpeed(savedSpeed)
        playerView?.player = forControls(rebuilt)
        openSession(rebuilt)
        if (isLive) rebuilt.setMediaItem(item) else rebuilt.setMediaItem(item, pos)
        rebuilt.playWhenReady = wasPlaying
        if (foreground) rebuilt.prepare() else pendingPrepare = true
    }

    private fun startHold2x() {
        val p = player ?: return
        if (onTv || ui.locked || ui.live || !loaded || failed || ui.inPip || ui.holding2x) return
        preHoldSpeed = p.playbackParameters.speed
        p.setPlaybackSpeed(2f)
        ui.holding2x = true
        playerView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun endHold2x() {
        hold2xRunnable?.let(main::removeCallbacks)
        hold2xRunnable = null
        if (ui.holding2x) {
            ui.holding2x = false
            player?.setPlaybackSpeed(preHoldSpeed)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun installTapGestures(view: PlayerView) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop * 1.5f
        val detector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    swiping = null
                    swipeOver = false
                    return true
                }

                override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                    if (ui.holding2x) return true
                    if (ui.locked || e1 == null || swipeOver) return false
                    val drift = hypot(e2.x - e1.x, e2.y - e1.y)
                    if (drift <= touchSlop) return false
                    endHold2x()
                    if (e2.pointerCount > 1 || failed || ended || ui.inPip) {
                        endSwipe(view, seek = false)
                        return false
                    }
                    val swipe = swiping ?: PlayerSwipe(e1.x, e1.y, view.width.toFloat(), view.height.toFloat(), resources.displayMetrics.density, swipeStart()).also { swiping = it }
                    val now = swipe.move(e2.x - e1.x, e2.y - e1.y)
                    when (now) {
                        is Swipe.Brightness -> screenAndSound.brightness = now.level
                        is Swipe.Volume -> screenAndSound.setVolume(now.level)
                        is Swipe.Seek, null -> {}
                    }
                    ui.swipe = now
                    return true
                }

                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    when {
                        ui.locked -> showUnlockHintTemporarily()
                        !onTv && !ui.waiting && loaded && !failed && !ui.inPip -> togglePhoneControls()
                        else -> view.performClick()
                    }
                    return true
                }

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (ui.locked) return false
                    val player = player ?: return false
                    if (!loaded || failed || ui.inPip) return false
                    val seeks = live?.let { !it.live || it.window } != false
                    val stepSec = prefs?.seekStepSecs ?: (SEEK_STEP_MS / 1000).toInt()
                    when {
                        !seeks -> if (player.playWhenReady) player.pause() else player.play()
                        e.x < view.width * 0.4f -> {
                            player.seekBack()
                            flashPill("« ${stepSec}s", 700L)
                        }
                        e.x > view.width * 0.6f -> {
                            player.seekForward()
                            flashPill("${stepSec}s »", 700L)
                        }
                        player.playWhenReady -> player.pause()
                        else -> player.play()
                    }
                    return true
                }
            },
        )
        detector.setIsLongpressEnabled(false)
        var pinchRatio = 1f
        var pinchHandled = false
        val scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    pinchRatio = 1f
                    pinchHandled = false
                    return !ui.locked && !failed && !ended && !ui.inPip
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    if (ui.locked || failed || ended || ui.inPip || pinchHandled) return true
                    pinchRatio *= detector.scaleFactor
                    when {
                        pinchRatio > 1.12f -> {
                            applyFit(PictureFit.Fill)
                            pinchHandled = true
                        }
                        pinchRatio < 0.88f -> {
                            applyFit(PictureFit.Whole)
                            pinchHandled = true
                        }
                    }
                    return true
                }
            },
        )
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN && !onTv && !ui.locked && !ui.live && loaded && !failed && !ui.inPip) {
                endHold2x()
                val r = Runnable {
                    if (swiping == null && !ui.locked && !ui.live && !failed) {
                        startHold2x()
                    }
                }
                hold2xRunnable = r
                main.postDelayed(r, 300L)
            }
            if (!onTv) scaleDetector.onTouchEvent(event)
            if (event.pointerCount > 1) {
                endHold2x()
                endSwipe(view, seek = false)
                swipeOver = true
            } else if (!scaleDetector.isInProgress) {
                detector.onTouchEvent(event)
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    endHold2x()
                    endSwipe(view, seek = true)
                    pinchRatio = 1f
                    pinchHandled = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    endHold2x()
                    endSwipe(view, seek = false)
                    pinchRatio = 1f
                    pinchHandled = false
                }
            }
            true
        }
    }

    private val screenAndSound by lazy { ScreenAndSound(this) }
    private var swiping: PlayerSwipe? = null
    private var swipeOver = false   // nothing more comes of this touch

    private fun swipeStart(): SwipeStart {
        val player = player?.takeIf { loaded && !ui.live && it.isCurrentMediaItemSeekable }
        return SwipeStart(
            positionMs = player?.currentPosition ?: 0,
            durationMs = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0,
            brightness = screenAndSound.brightness,
            volume = screenAndSound.volume,
        )
    }

    private fun endSwipe(view: PlayerView, seek: Boolean) {
        val swipe = ui.swipe as? Swipe.Seek
        ui.swipe = null
        swiping = null
        swipeOver = true
        if (!seek || swipe == null || abs(swipe.byMs) < MIN_SEEK_MS || !loaded || failed || ended) return
        // (Through the view's player, as the seek bar does it.)
        (view.player ?: player)?.seekTo(swipe.toMs)
    }

    private fun load(request: PlayRequest) {
        if (localFile && !isFileThere(this, request.url)) {
            showError("This file is no longer on the device.", canRetry = false)
            return
        }
        // "Try again" after a failure in the middle: go on where it stopped, not at the saved position.
        val startMs = intent?.getLongExtra(PlayerIntents.EXTRA_START_MS, -1L) ?: -1L
        loading = lifecycleScope.launch {
            // Asked for while the saved position is read (most often it is there already: the
            // streams sheet and the title's page ask early).
            val fromAddons = AddonSubtitles.request(request.kind, request.videoId)
            val subtitlesJob = async { subtitlesAtStart(request, fromAddons) }
            val resumeMs = when {
                startMs >= 0 -> startMs
                io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled() -> 0L
                else -> runCatching {
                    withContext(Dispatchers.IO) { CoreProvider.get().resumePosition(request.metaId, request.videoId) }
                }.getOrDefault(0L)
            }
            startProgress.resumes = resumeMs > 0
            val player = player ?: return@launch
            if (failed) return@launch
            val subtitles = subtitlesJob.await()
            if (this@PlayerActivity.player !== player || failed) return@launch
            val item = mediaItem(request, subtitles)
            resumedAtMs = resumeMs.coerceAtLeast(0)
            if (resumeMs > 0) player.setMediaItem(item, resumeMs) else player.setMediaItem(item)
            // Left while it was still loading (Home during the spinner): nothing is opened and
            // nothing plays behind the scenes. onStart continues it. No audio focus (a phone
            // call): the player itself stays paused.
            if (!foreground && !staysPaused) pausedByStop = true
            player.playWhenReady = foreground && !staysPaused
            staysPaused = false
            if (foreground) openVideo(player) else pendingPrepare = true
            // Fetch Skip Intro / credits in parallel BEFORE awaiting late subtitles so slow
            // subtitle addons never delay intro markers past the opening sequence.
            val epNums = resolveEpisodeNumbers(request.videoId, request.season, request.episode)
            if (!ui.live && epNums != null) {
                val (segSeason, segEpisode) = epNums
                lifecycleScope.launch {
                    val seg = fetchEpisodeSegments(request.metaId, segSeason, segEpisode) ?: return@launch
                    Log.i(TAG, "player: segments loaded (intro=${seg.intro != null}, outro=${seg.outroStartMs != null})")
                    if (this@PlayerActivity.request !== request) return@launch
                    skipIntro.setExternalIntro(seg.intro)
                    nextUp.onCreditsAt(seg.outroStartMs)
                }
            }
            if (fromAddons != null) awaitLateSubtitles(request, fromAddons)
        }
    }

    private fun watchProgress() {
        // Where the video is, for "Skip intro" and the next episode's card.
        lifecycleScope.launch {
            while (isActive) {
                delay(NEXT_UP_TICK_MS)
                val player = player ?: continue
                if (!foreground || !loaded || ended || failed || ui.live) continue
                skipIntro.onPosition(player.currentPosition, player.duration)
                nextUp.onPosition(player.currentPosition, player.duration, player.playbackParameters.speed)
            }
        }
        // While it says how loading goes, the subtitle that stands still would be behind the text.
        lifecycleScope.launch {
            snapshotFlow { ui.buffering && ui.loadingText != null && !ui.inPip }.collect { said -> playerView?.subtitleView?.alpha = if (said) 0f else 1f }
        }
        lifecycleScope.launch { nextUp.state.collect { sessionPlayer?.hasNext = it.next != null && !ui.live } }
        // A live stream that broke off with the connection is opened again as soon as that is back.
        lifecycleScope.launch { Connectivity.observe(this@PlayerActivity).collect { online -> if (online) live?.onOnline() } }
        // PROGRESS about every 10 s while playing.
        lifecycleScope.launch {
            while (isActive) {
                delay(10_000)
                // Not after a failure either: STOPPED was its last report ("Try again" clears the message).
                if (started && !ended && !failed && player?.isPlaying == true) report(PlaybackEvent.PROGRESS)
            }
        }
    }

    /**
     * A torrent the app fetches itself: says how that goes while the video waits for it, and
     * how much is there while the seek bar is on screen.
     */
    private fun followTorrent(request: PlayRequest) {
        following?.cancel()
        ui.loadingText = null
        ui.loadingProgress = null
        startProgress = StartProgress()
        status = null
        val stream = request.stream.takeIf { torrent } ?: return
        following = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val waits = ui.waiting || ui.buffering
                    val asks = waits || ui.controlsVisible
                    if (asks) status = runCatching { CoreProvider.await() }.getOrNull()?.let { askTorrentStatus(it, stream) }
                    ui.loadingText = if (waits) torrentStatusText(status) else null
                    ui.loadingProgress = if (ui.waiting) startProgress.next(status) else null
                    // (Often while the seek bar is there: after a jump the last answer counts from the old place.)
                    delay(if (waits && !ui.controlsVisible) 1_000L else 250L)
                }
            }
        }
    }

    /**
     * This player is done with its torrent: the core stops fetching it. Not when the system
     * only closes the activity to save memory: it can come back to the same address, and the
     * core closes a torrent nobody reads from by itself.
     */
    private fun giveBackTorrent() {
        if (!torrent || givenBack) return
        givenBack = true
        request?.let { releaseTorrent(it.url, finished = ended) }
    }

    /**
     * Torrents use mobile data only if the user allows it. That was settled before this one was
     * opened; when the Wi-Fi goes while it plays it stops, and "Try again" goes on with mobile data.
     */
    private suspend fun askWhenWifiIsGone() {
        var wifi = false
        Connectivity.observeState(this).collectLatest { network ->
            if (!network.online) return@collectLatest
            if (!network.metered) wifi = true
            if (!network.metered || !wifi || Torrents.gate.prefs.value.mobileData) return@collectLatest
            delay(WIFI_GONE_MS) // it can be back in a moment
            wifi = false
            if (!torrent || failed || ended || isFinishing) return@collectLatest
            fail(MOBILE_DATA_MESSAGE)
            // What is ahead of the player is not loaded either, nor the next episode.
            giveBackTorrent()
            nextUp.stop()
        }
    }

    /** A live channel does not go on loading behind another app. */
    private val stopLoading = Runnable {
        if (!foreground && !failed && !ended && live?.rest() == true) pendingPrepare = true
    }

    /**
     * Tells the player to open the video it was given (the link is asked, decoders are taken).
     * Only while the player is on screen: see [pendingPrepare].
     */
    private fun openVideo(player: ExoPlayer) {
        pendingPrepare = false
        openedAtMs = SystemClock.elapsedRealtime()
        if (live?.wake() != true) player.prepare()
        // [ui.waiting] stays set until the video is ready ([onReady]): Back and the title stay
        // reachable meanwhile.
    }

    /** [request]'s video with [subtitles] as extra tracks. */
    private fun mediaItem(request: PlayRequest, subtitles: List<MediaItem.SubtitleConfiguration>): MediaItem {
        subtitleFiles = subtitles
        subtitles.forEach { subtitleLinks += it.uri.toString() }
        return MediaItem.Builder()
            .setUri(if (localFile) fileAddress(request.url) else reopening?.uri ?: Uri.parse(request.url))
            .setMimeType(reopening?.mimeType)
            // For the media session (a headset's display, the system's media controls): names only.
            .setMediaMetadata(MediaMetadata.Builder().setTitle(request.title).setSubtitle(request.subtitle).build())
            .setSubtitleConfigurations(subtitles)
            .build()
    }

    /**
     * The subtitle files to open the video with: those saved with a download, those that came with
     * the stream, and those the installed subtitle addons (e.g. OpenSubtitles) have for it
     * ([fromAddons]; null: they cannot be asked). Playback never waits for slow subtitle addons:
     * any already-completed result is attached immediately, and later results arrive in
     * [lateSubtitles] without blocking the first frame.
     */
    private suspend fun subtitlesAtStart(request: PlayRequest, fromAddons: Deferred<List<SubtitleTrack>>?): List<MediaItem.SubtitleConfiguration> {
        if (localFile) {
            try {
                savedSubtitles = withContext(Dispatchers.IO) { CoreProvider.get().savedSubtitles(request.metaId, request.videoId) }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "player: no saved subtitles (${t.javaClass.simpleName})")
            }
        }
        val preferred = preferredSubtitleLanguages()
        val ofStream = request.stream?.subtitles.orEmpty()
        val own = addonSubtitles(emptyList(), preferred, savedSubtitles, ofStream)
        val tracks = if (fromAddons != null && fromAddons.isCompleted && prefs?.subtitleLanguage != "") {
            fromAddons.await()
        } else {
            null
        }
        return if (tracks.isNullOrEmpty()) own else addonSubtitles(tracks, preferred, savedSubtitles, ofStream)
    }

    /** The video is being opened: whatever subtitle files the addons send now are [lateSubtitles]. */
    private suspend fun awaitLateSubtitles(request: PlayRequest, fromAddons: Deferred<List<SubtitleTrack>>) {
        val tracks = fromAddons.await()
        if (player == null || failed || ended || tracks.isEmpty()) return
        val known = subtitleFiles.map { it.uri }.toSet()
        lateSubtitles = addonSubtitles(tracks, preferredSubtitleLanguages(), savedSubtitles, request.stream?.subtitles.orEmpty()).filter { it.uri !in known }
        // Its subtitle button may have to be turned on (see [createView]), also when nothing moves.
        playerView?.invalidate()
        takeLateSubtitles()
    }

    /**
     * [lateSubtitles] are there and the video plays: it is opened again with them if they are in
     * a language the user prefers to what is shown now. Not when subtitles are off, and not when
     * a track was chosen by hand in this video.
     */
    private fun takeLateSubtitles() {
        val player = player ?: return
        if (lateSubtitles.isEmpty() || !started || failed || ended || prefs?.subtitleLanguage == "") return
        if (player.trackSelectionParameters.overrides.values.any { it.type == C.TRACK_TYPE_TEXT }) return
        val shown = menuTracks(player.currentTracks, C.TRACK_TYPE_TEXT).firstOrNull { (group, i) -> group.isTrackSelected(i) }
        // A track with no language counts as one that is not known, not as "none".
        val language = shown?.let { (group, i) -> group.getTrackFormat(i).language ?: C.LANGUAGE_UNDETERMINED }
        if (lateSubtitlesHelp(language, lateSubtitles.map { it.language }, preferredSubtitleLanguages())) reopenWithLateSubtitles(null)
    }

    /** What the user had chosen when the video was opened again, by place: its tracks are new ones then. */
    private class Reopened(val subtitleId: String?, val audio: Int?, val subtitlesOff: Boolean = false)

    /** Opens the video again where it is, now with [lateSubtitles] too, and shows the one with [subtitleId] (null: the best by language). */
    private fun reopenWithLateSubtitles(subtitleId: String?) {
        val player = player ?: return
        val request = request ?: return
        val parameters = player.trackSelectionParameters
        val audio = menuTracks(player.currentTracks, C.TRACK_TYPE_AUDIO)
            .indexOfFirst { (group, i) -> parameters.overrides[group.mediaTrackGroup]?.trackIndices?.contains(i) == true }
        afterReopening = Reopened(subtitleId, audio.takeIf { it >= 0 })
        val item = mediaItem(request, subtitleFiles + lateSubtitles)
        lateSubtitles = emptyList()
        // An open menu lists the tracks of before.
        closePanels()
        // The picture stays on screen until the next one is there, instead of turning black.
        playerView?.setKeepContentOnPlayerReset(true)
        // Playing goes on by itself once it is loaded; a paused video stays paused.
        player.setMediaItem(item, player.currentPosition.coerceAtLeast(0))
        if (player.playbackState == Player.STATE_IDLE) {
            if (foreground) player.prepare() else pendingPrepare = true
        }
    }

    /** The tracks of the video that was opened again are known: [afterReopening] is chosen in them. */
    private fun chooseAfterReopening(tracks: Tracks) {
        val wanted = afterReopening ?: return
        val player = player ?: return
        afterReopening = null
        val parameters = player.trackSelectionParameters.buildUpon()
        wanted.audio?.let { menuTracks(tracks, C.TRACK_TYPE_AUDIO).getOrNull(it) }?.let { (group, i) ->
            parameters.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
        }
        if (wanted.subtitlesOff) {
            parameters.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_FORCED.inv())
                .setPreferredTextLanguage(null)
                .setPreferredTextRoleFlags(0)
        } else {
            // Media3 puts the number of the source before the id it was given ("1:addon:...").
            wanted.subtitleId?.let { id -> menuTracks(tracks, C.TRACK_TYPE_TEXT, includeForced = true).firstOrNull { (group, i) -> group.getTrackFormat(i).id?.endsWith(id) == true } }
                ?.let { (group, i) -> parameters.showSubtitle(group, i) }
        }
        player.trackSelectionParameters = parameters.build()
    }

    private fun TrackSelectionParameters.Builder.showSubtitle(group: Tracks.Group, track: Int) =
        setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track))
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setIgnoredTextSelectionFlags(0)

    override fun onStart() {
        super.onStart()
        foreground = true
        displayRate.reapply()
        main.removeCallbacks(stopLoading)
        nextUp.setActive(true)
        // After a failure STOPPED was reported for good: nothing plays any more.
        if (!failed) stoppedReported = false
        if (pausedByStop) {
            pausedByStop = false
            // Never behind an error message: what failed stays paused.
            if (!failed) player?.playWhenReady = true
        }
        val player = player ?: return
        if (failed) return
        // Left before the video was open: it is opened now.
        if (pendingPrepare) openVideo(player)
        // It became ready while nobody saw it (onReady did nothing then).
        if (!started && player.playbackState == Player.STATE_READY) onReady()
    }

    override fun onStop() {
        // Left the player (also: picture-in-picture closed): stop playing and save the position
        // now; onDestroy may come late or never.
        endHold2x()
        displayRate.restore()
        foreground = false
        nextUp.setActive(false)
        val player = player
        if (player != null && !started && !ended && !failed && !isFinishing) {
            // Still loading: without this the file would start playing once it is open, with
            // sound, from an activity nobody sees.
            if (player.playWhenReady) pausedByStop = true
            player.playWhenReady = false
            // And it does not go on loading there: the link and the decoders are given back.
            // The player keeps the video and where to start it; onStart opens it again.
            if (player.playbackState != Player.STATE_IDLE) {
                player.stop()
                pendingPrepare = true
            }
        }
        if (player != null && started && !ended && !failed) {
            if (player.playWhenReady) {
                pausedByStop = !isFinishing && !ui.inPip
                stoppedReported = true // the pause below must not be reported as PAUSED
                player.playWhenReady = false
            }
            stoppedReported = true
            report(PlaybackEvent.STOPPED)
            if (ui.live && !isFinishing) main.postDelayed(stopLoading, LIVE_KEPT_MS)
        }
        if (ui.inPip && !isFinishing) finish()
        super.onStop()
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipReceiver) }
            pipReceiverRegistered = false
        }
        displayRate.restore()
        release()
        if (isFinishing) giveBackTorrent()
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    /** Frees the player. After this nothing touches it any more. */
    private fun release() {
        main.removeCallbacksAndMessages(null)
        live?.release()
        nextUp.stop()
        closeSession()
        val player = player ?: return
        notePosition()
        this.player = null
        playerView?.player = null
        runCatching { player.removeListener(listener) }
        runCatching { player.release() }
    }

    /** No media button reaches the player any more. */
    private fun closeSession() {
        val session = session ?: return
        this.session = null
        sessionPlayer = null
        runCatching { session.release() }
    }

    /** Used when another video is opened while this player is still alive. */
    private fun closeNow() {
        if (player != null && started && !ended && !failed && !stoppedReported) {
            stoppedReported = true
            report(PlaybackEvent.STOPPED)
        }
        release()
        giveBackTorrent()
        finish()
    }

    // ------------------------------------------------------------------------------------
    // Next episode
    // ------------------------------------------------------------------------------------

    private val nextUpPlayer = object : NextUpPlayer {
        override fun playNext(request: PlayRequest, finished: Boolean) {
            if (isFinishing) return
            if (prefs?.alwaysExternalPlayer == true && !Kinds.isOnAir(request.kind) && OtherPlayer.labelFor(request) != null) {
                endHold2x()
                if (finished) reportEnded() else if (started && !ended && !failed) report(PlaybackEvent.STOPPED)
                lifecycleScope.launch {
                    val problem = try {
                        OtherPlayer.open(request, 0L)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        t.userMessage()
                    }
                    if (problem == null) {
                        finish()
                    } else if (!isFinishing) {
                        flashPill(problem, ms = 3_200L)
                        switchTo(request, finished)
                    }
                }
                return
            }
            switchTo(request, finished)
        }

        override fun onFallbackCandidates(candidates: List<StreamItem>, attempt: Int, total: Int) {
            dynamicFallbackQueue = ArrayDeque(candidates)
            dynamicAttempt = attempt
            dynamicTotal = total
            ui.autoStatus = if (total > 1) "Trying stream $attempt of $total…" else null
        }

        override fun chooseNext(request: PlayRequest, finished: Boolean) {
            if (isFinishing) return
            dynamicFallbackQueue.clear()
            ui.autoStatus = null
            if (onTv) {
                if (finished) reportEnded()
                CarriedChoices.keepFor(request.metaId, request.videoId, choicesNow())
                PlayerLauncher.requestOtherStreams(request)
                finish()
                return
            }
            openSourceChooser(request, finished)
        }

        override fun closePlayer() = finish()
    }

    private fun openSourceChooser(target: PlayRequest, finished: Boolean) {
        if (isFinishing || ui.inPip) return
        ui.menu = null
        ui.episodesDrawerOpen = false
        ui.resolveError = null
        ui.resolvingStreamId = null
        ui.sourceTarget = SourceTarget(target, finished)
        hideControls()
    }

    private fun closeSourceChooser() {
        pickingSourceJob?.cancel()
        pickingSourceJob = null
        ui.resolvingStreamId = null
        ui.resolveError = null
        ui.sourceTarget = null
    }

    private fun pickLocalInPlayer(path: String) {
        val target = ui.sourceTarget ?: return
        closeSourceChooser()
        dynamicFallbackQueue.clear()
        ui.autoStatus = null
        switchTo(target.request.copy(url = path, headers = emptyMap(), stream = null), finished = target.finished)
    }

    private fun pickStreamInPlayer(stream: StreamItem) {
        val target = ui.sourceTarget ?: return
        pickingSourceJob?.cancel()
        ui.resolveError = null
        ui.resolvingStreamId = stream.id
        pickingSourceJob = lifecycleScope.launch {
            val link = try {
                CoreNextUpSource.resolve(stream)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ui.resolvingStreamId = null
                ui.resolveError = t.userMessage()
                return@launch
            }
            if (isFinishing) {
                releaseTorrent(link.url)
                return@launch
            }
            ui.sourceTarget = null
            ui.resolvingStreamId = null
            ui.resolveError = null
            dynamicFallbackQueue.clear()
            ui.autoStatus = null
            switchTo(target.request.copy(url = link.url, headers = link.headers, stream = stream), finished = target.finished)
        }
    }

    private fun chooseSourceNow() {
        val currentReq = request ?: return
        if (isFinishing) return
        dynamicFallbackQueue.clear()
        ui.autoStatus = null
        loading?.cancel()
        if (onTv) {
            giveBackTorrent()
            CarriedChoices.keepFor(currentReq.metaId, currentReq.videoId, choicesNow())
            PlayerLauncher.requestOtherStreams(currentReq)
            finish()
            return
        }
        openSourceChooser(currentReq, finished = false)
    }

    private fun tryNextFallbackStream(): Boolean {
        val currentReq = request ?: return false
        if (loaded || failed || ui.live || dynamicFallbackQueue.isEmpty()) return false
        val candidate = dynamicFallbackQueue.removeFirst()
        dynamicAttempt++
        val attempt = dynamicAttempt
        val total = dynamicTotal.coerceAtLeast(attempt)
        ui.autoStatus = "Trying stream $attempt of $total…"
        ui.waiting = true
        ui.error = null
        loading?.cancel()
        loading = lifecycleScope.launch {
            val link = runCatching { CoreNextUpSource.resolve(candidate) }.getOrNull()
            if (isFinishing || failed || this@PlayerActivity.request !== currentReq) return@launch
            if (link == null) {
                if (!tryNextFallbackStream()) {
                    ui.autoStatus = null
                    fail("All tried streams failed. Tap \"Other streams\" to choose manually.")
                }
                return@launch
            }
            switchTo(currentReq.copy(url = link.url, headers = link.headers, stream = candidate), finished = false)
        }
        return true
    }

    /**
     * Plays [next] in the place of what plays now: in the same activity, so that it also works
     * in the picture-in-picture window (an activity started from there would leave it). A new
     * player, as for every video; the view, the session and the user's choices stay.
     */
    private fun switchTo(next: PlayRequest, finished: Boolean) {
        val prefs = prefs ?: return
        val view = playerView ?: return
        endHold2x()
        val old = player
        choices = choicesNow()
        if (finished) reportEnded() else if (started && !ended && !failed) report(PlaybackEvent.STOPPED)
        giveBackTorrent()
        // Nothing of the old video is heard of any more.
        old?.removeListener(listener)
        linking?.cancel()
        loading?.cancel()
        main.removeCallbacks(showSpinner)

        // As in a new activity.
        subtitleLinks.clear()
        failedSubtitleUrls.clear()
        ui.audioDelayMs = 0L
        savedSubtitles = emptyList()
        subtitleFiles = emptyList()
        lateSubtitles = emptyList()
        afterReopening = null
        failedDecoders.clear()
        blamedDecoders.clear()
        decoderRetries = 0
        openedAtMs = 0
        resumedAtMs = 0
        resumeChecked = false
        pendingPrepare = false
        loaded = false
        started = false
        ended = false
        failed = false
        retrying = false
        remembered = false
        stoppedReported = false
        pausedByStop = false
        choicesMade = false
        lastPositionMs = 0
        lastDurationMs = 0
        reopening = null
        looks = 0
        ui.live = false
        ui.behindLive = false
        ui.reconnecting = false
        showLiveControls()
        localFile = isDownloadedFile(next.url)
        torrent = isTorrentAddress(next.url)
        ui.otherPlayer = OtherPlayer.labelFor(next)
        givenBack = false
        tried8KFallback = false
        ui.buffering = false
        request = next
        displayRate.begin(next.metaId)
        ui.currentStream = next.stream
        ui.currentUrl = next.url
        ui.currentVideoId = next.videoId
        intent = PlayerIntents.intent(this, next)
        ui.title = next.title
        ui.subtitle = next.subtitle
        ui.film.shows(next)
        closePanels()
        ui.error = null
        ui.waiting = true
        view.hideController()
        view.useController = false
        view.setKeepContentOnPlayerReset(false)
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        ui.controlsVisible = false
        placeSubtitles()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val player = try {
            newPlayer(next, prefs)
        } catch (t: Throwable) {
            Log.e(TAG, "player: the player did not start (${t.javaClass.simpleName})")
            null
        }
        view.player = player?.let(::forControls)
        if (player != null) openSession(player) else closeSession()
        // Last: the session and the view have let go of it.
        if (old != null) runCatching { old.release() }
        if (player == null) {
            this.player = null
            showError(NO_PLAYER_MESSAGE, canRetry = false)
            return
        }
        skipIntro.reset()
        nextUp.start(next)
        followTorrent(next)
        load(next)
    }

    private fun reportEnded() {
        if (!started || ended || failed) return
        ended = true
        report(PlaybackEvent.ENDED)
    }

    /** The video is over: the next episode comes, or a question about it, or the player closes. */
    private fun goOnOrClose() {
        endHold2x()
        ended = true
        report(PlaybackEvent.ENDED)
        // Nothing to control any more; the card has its own buttons.
        closePanels()
        playerView?.let { view ->
            view.hideController()
            view.useController = false
        }
        // Not from here: this is a call of the player that may be replaced now.
        main.post { if (!isFinishing && ended && !nextUp.onEnded()) finish() }
    }

    /** The speed and the tracks chosen by hand. What this video did not have is still wished for. */
    private fun choicesNow(): PlayerChoices {
        val player = player ?: return choices
        fun chosen(type: Int) = player.trackSelectionParameters.overrides.values
            .firstOrNull { it.type == type && it.trackIndices.isNotEmpty() }
            ?.let { trackChoice(it.mediaTrackGroup.getFormat(it.trackIndices[0])) }
        return PlayerChoices(
            speed = player.playbackParameters.speed,
            audio = chosen(C.TRACK_TYPE_AUDIO) ?: choices.audio,
            subtitle = chosen(C.TRACK_TYPE_TEXT) ?: choices.subtitle,
        )
    }

    private fun trackChoice(format: Format) = TrackChoice(format.language, format.label)

    /** The tracks of the video are known: the ones like those chosen in the episode before are chosen in it. */
    private fun chooseAsBefore(tracks: Tracks) {
        if (choicesMade) return
        val player = player ?: return
        choicesMade = true
        val parameters = player.trackSelectionParameters.buildUpon()
        choices.audio?.let { wanted ->
            val audio = menuTracks(tracks, C.TRACK_TYPE_AUDIO)
            similarTrack(wanted, audio.map { (group, i) -> trackChoice(group.getTrackFormat(i)) })?.let { audio[it] }
                ?.let { (group, i) -> parameters.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)) }
        }
        // Only the very same one: else the best by language is shown already.
        choices.subtitle?.takeIf { prefs?.subtitleLanguage != "" }?.let { wanted ->
            val subtitles = menuTracks(tracks, C.TRACK_TYPE_TEXT, includeForced = true)
            sameTrack(wanted, subtitles.map { (group, i) -> trackChoice(group.getTrackFormat(i)) })?.let { subtitles[it] }
                ?.let { (group, i) -> parameters.showSubtitle(group, i) }
        }
        val made = parameters.build()
        if (made != player.trackSelectionParameters) player.trackSelectionParameters = made
    }

    /** Anything that is touched or pressed says that somebody is watching. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        nextUp.touched()
    }

    /** What the keys of a television's controls do. */
    private val tvDoes by lazy {
        TvDoes(
            place = {
                val shown = playerView?.player
                TvPlace(shown?.currentPosition ?: 0, shown?.bufferedPosition ?: 0, shown?.duration?.takeIf { it != C.TIME_UNSET } ?: 0, shown?.playWhenReady == true, shown?.playbackParameters?.speed ?: 1f)
            },
            seekTo = { player?.seekTo(it) },
            playPause = { playerView?.player?.let { if (it.playWhenReady) it.pause() else it.play() } },
            step = { forward -> playerView?.player?.let { if (forward) it.seekForward() else it.seekBack() } },
            fit = ::nextFit,
            episodes = {
                if (!failed && !ui.inPip) {
                    ui.film.episodesOpen = true
                    hideControls()
                }
            },
            leaveEpisodes = {
                ui.film.episodesOpen = false
                placeSubtitles()
                showControls(TvKey.Episodes)
            },
            subtitles = { openMenu(PlayerMenu.SUBTITLES) },
            sound = {
                ui.film.forSpeed = false
                openMenu(PlayerMenu.SETTINGS)
            },
            speed = {
                ui.film.forSpeed = true
                openMenu(PlayerMenu.SETTINGS)
            },
            elsewhere = ::openElsewhere,
        )
    }

    private fun applyFit(fit: PictureFit, persist: Boolean = true, toast: Boolean = true) {
        ui.film.fit = fit
        playerView?.resizeMode = when (fit) {
            PictureFit.Whole -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            PictureFit.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            PictureFit.Stretch -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        if (persist) prefs?.resizeModeOrdinal = fit.ordinal
        if (toast) flashPill(fitShortLabel(fit))
    }

    private fun nextFit() {
        applyFit(PictureFit.entries[(ui.film.fit.ordinal + 1) % PictureFit.entries.size], persist = false, toast = false)
    }

    /** What lies beside the film goes, and the subtitles have its place again. */
    private fun closePanels() {
        ui.menu = null
        ui.episodesDrawerOpen = false
        closeSourceChooser()
        if (!onTv) return
        ui.film.episodesOpen = false
        placeSubtitles()
    }

    /** Closed without a choice: the remote is back on the key that opened it. */
    private fun closeMenu() {
        val menu = ui.menu
        ui.menu = null
        placeSubtitles()
        if (!onTv || menu == null) return
        showControls(if (menu == PlayerMenu.SUBTITLES) TvKey.Subtitles else if (ui.film.forSpeed || !ui.film.sounds) TvKey.Speed else TvKey.Sound)
    }

    private fun showControls(key: TvKey) {
        val view = playerView ?: return
        view.showController()
        ui.film.goTo(key)
    }

    /**
     * A remote's arrows and OK while no controls are shown: left and right go 10 s back and forward and on to the
     * line, the others show the controls with the focus on play/pause. OK skips the opening titles while that is offered.
     */
    private fun remoteWithoutControls(event: KeyEvent): Boolean {
        val view = playerView ?: return false
        if (!onTv || event.keyCode !in REMOTE_KEYS || !view.useController || ui.menu != null || ui.film.episodesOpen || ui.inPip || failed || !loaded || ended) return false
        if (ui.controlsVisible) return false
        // The card of the next episode has keys of its own.
        if (nextUp.state.value.card != null && (event.keyCode in OK_KEYS || event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (event.keyCode in OK_KEYS && skipIntro.fresh && skipIntro.offered) {
            skipIntro.skip()?.let { player?.seekTo(it) }
            return true
        }
        val player = view.player
        val seeks = player != null && player.isCurrentMediaItemSeekable && live?.let { !it.live || it.window } != false
        val back = seeks && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
        val forward = seeks && event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        if (back) player?.seekBack() else if (forward) player?.seekForward()
        showControls(if (back || forward) TvKey.Line else TvKey.Play)
        return true
    }

    /** Said at once, not at the end of the fade-out: a second Back in that moment leaves. */
    private fun hideControls() {
        main.removeCallbacks(hidePhoneControlsRunnable)
        main.removeCallbacks(snapshotTickerRunnable)
        if (onTv) playerView?.hideController()
        ui.controlsVisible = false
        placeSubtitles()
    }

    /** The "next" key of a headset or a keyboard: the controller would take it for a playlist, and there is none. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (remoteWithoutControls(event)) return true
        if (ui.locked && event.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) return true
        if (event.keyCode != KeyEvent.KEYCODE_MEDIA_NEXT || nextUp.state.value.next == null || failed || ui.live) {
            val taken = super.dispatchKeyEvent(event)
            // As long as keys are pressed the controls stay.
            if (onTv && ui.controlsVisible && event.keyCode in REMOTE_KEYS && ui.menu == null && !ui.film.episodesOpen) playerView?.showController()
            return taken
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) nextUp.next()
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable(STATE_INTENT, intent)
        val paused = loaded && !failed && !ended && !pausedByStop && player?.playWhenReady == false
        outState.putBoolean(STATE_PAUSED, paused || staysPaused)
        outState.putBoolean(STATE_OVER, ended)
        screenAndSound.chosen?.let { outState.putFloat(STATE_BRIGHTNESS, it) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** The screen stays on while something plays or loads, not while it is paused, over or failed. */
    private fun updateKeepScreenOn() {
        val player = player
        val on = player != null && !failed && player.playWhenReady &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // ------------------------------------------------------------------------------------
    // Picture-in-picture
    // ------------------------------------------------------------------------------------

    private val hasPip: Boolean by lazy {
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    private var pipReceiverRegistered = false

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val p = player ?: return
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> if (p.playWhenReady) p.pause() else p.play()
                ACTION_PIP_BACK -> p.seekBack()
                ACTION_PIP_NEXT -> nextUp.next()
            }
            updatePipParams()
        }
    }

    private fun ensurePipReceiver() {
        if (!hasPip || pipReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_BACK)
            addAction(ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        pipReceiverRegistered = true
    }

    private fun pipAction(action: String, iconRes: Int, title: String, requestCode: Int): RemoteAction {
        val intent = Intent(action).setPackage(packageName)
        val pending = PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(Icon.createWithResource(this, iconRes), title, title, pending)
    }

    private fun pipParams(): PictureInPictureParams {
        val player = player
        val size = player?.videoSize
        val w = if (size != null) size.width * size.pixelWidthHeightRatio else 0f
        val h = size?.height?.toFloat() ?: 0f
        // The system accepts ratios between 1:2.39 and 2.39:1.
        val ratio = if (w > 0f && h > 0f) (w / h).coerceIn(0.42f, 2.38f) else 16f / 9f
        val isPlaying = player?.playWhenReady == true && loaded && !failed && !ended
        val stepSecs = prefs?.seekStepSecs ?: 10
        val actions = buildList {
            if (!ui.live) add(pipAction(ACTION_PIP_BACK, android.R.drawable.ic_media_rew, "Back ${stepSecs}s", 101))
            add(
                pipAction(
                    ACTION_PIP_PLAY_PAUSE,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    102,
                ),
            )
            if (nextUp.state.value.next != null && !ui.live) {
                add(pipAction(ACTION_PIP_NEXT, android.R.drawable.ic_media_next, "Next", 103))
            }
        }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .setActions(actions)
        playerView?.let { view ->
            val rect = Rect()
            if (view.getGlobalVisibleRect(rect) && !rect.isEmpty) {
                builder.setSourceRectHint(rect)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isPlaying)
        }
        return builder.build()
    }

    private fun updatePipParams() {
        if (!hasPip) return
        ensurePipReceiver()
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (!hasPip || !loaded || failed || ended) return
        ensurePipReceiver()
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val player = player ?: return
        if (!hasPip || !loaded || failed || ended || !player.playWhenReady) return
        ensurePipReceiver()
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        ui.inPip = isInPictureInPictureMode
        screenAndSound.small(isInPictureInPictureMode)
        nextUp.small = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            displayRate.restore()
            ui.menu = null
            ui.film.episodesOpen = false
        } else {
            displayRate.reapply()
        }
        // The small window shows the video only; its play/pause button is the system's.
        playerView?.let { view ->
            if (onTv) view.useController = !isInPictureInPictureMode && !failed && loaded && !ended
            if (isInPictureInPictureMode) hideControls()
        }
        placeSubtitles()
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    // ------------------------------------------------------------------------------------
    // Subtitles
    // ------------------------------------------------------------------------------------

    /** The subtitle settings dialog changed something: shown at once and kept for the next video. */
    private fun setSubtitleStyle(style: SubtitleStyle) {
        ui.subtitleStyle = style
        prefs?.subtitleStyle = style
        applySubtitleStyle(style)
    }

    private fun applySubtitleStyle(style: SubtitleStyle) {
        val subtitles = playerView?.subtitleView ?: return
        val bg = when (style.bgStyle) {
            SubtitleBgStyle.OUTLINE -> Color.TRANSPARENT
            SubtitleBgStyle.SHADOW_BOX -> SUBTITLE_BOX_COLOR
            SubtitleBgStyle.SOLID_BOX -> Color.BLACK
        }
        val edge = if (style.bgStyle == SubtitleBgStyle.OUTLINE) {
            CaptionStyleCompat.EDGE_TYPE_OUTLINE
        } else {
            CaptionStyleCompat.EDGE_TYPE_NONE
        }
        subtitles.setStyle(
            CaptionStyleCompat(
                style.color.argb.toInt(),
                bg,
                Color.TRANSPARENT,
                edge,
                Color.BLACK,
                if (style.bold) android.graphics.Typeface.DEFAULT_BOLD else null,
            ),
        )
        // The exact sp font size chosen here counts, not the one a subtitle file asks for.
        subtitles.setApplyEmbeddedFontSizes(false)
        subtitles.setFixedTextSize(
            android.util.TypedValue.COMPLEX_UNIT_SP,
            style.fontSizeSp.coerceIn(
                io.github.sudiptasn.streamshelf.player.SubtitleStyle.MIN_FONT_SP,
                io.github.sudiptasn.streamshelf.player.SubtitleStyle.MAX_FONT_SP,
            ).toFloat(),
        )
        subtitles.setBottomPaddingFraction(style.bottomOffsetPct / 100f)
    }

    /**
     * While the controls are shown the subtitles sit above the seek bar, not under it. The whole
     * subtitle layer is moved, so this also works for subtitles that carry their own position.
     */
    private fun placeSubtitles() {
        val subtitles = playerView?.subtitleView ?: return
        val raised = ui.controlsVisible && !ui.inPip && !failed
        val target = if (raised) -(if (onTv) TV_SUBTITLE_LIFT_DP else SUBTITLE_LIFT_DP) * resources.displayMetrics.density else 0f
        if (onTv) playerView?.let { besidePanel(it, panel = ui.menu != null || ui.film.episodesOpen) }
        if (subtitles.translationY != target) subtitles.animate().translationY(target).setDuration(150).start()
    }

    /**
     * Remembers what the user chose in the subtitle menu, for the next video: a track's language,
     * or "off". The choice itself is made by the controller, through the player's track
     * selection parameters.
     */
    private fun noteSubtitleChoice(parameters: TrackSelectionParameters) {
        val prefs = prefs ?: return
        // Respect global "Subtitles off by default" — per-video subtitle picks apply only to this session.
        if (prefs.subtitlesOffByDefault) return
        val chosen = parameters.overrides.values.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.trackIndices.isNotEmpty() }
        if (chosen != null) {
            val language = chosen.mediaTrackGroup.getFormat(chosen.trackIndices[0]).language
                ?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
            // A track with no language says nothing about the next video, except "subtitles on".
            if (language != null) {
                prefs.subtitleLanguage = language
            } else if (prefs.subtitleLanguage == "") {
                prefs.subtitleLanguage = null
            }
        } else if (parameters.ignoredTextSelectionFlags and C.SELECTION_FLAG_DEFAULT != 0) {
            // "None" in the menu.
            prefs.subtitleLanguage = ""
        }
    }

    // ------------------------------------------------------------------------------------
    // Menus: subtitles, audio track, speed
    // ------------------------------------------------------------------------------------

    /** The subtitle tracks the open menu lists, by [MenuChoice.id]: (track group, track index). */
    private var menuSubtitles: List<Pair<Tracks.Group, Int>> = emptyList()

    /** The [lateSubtitles] it lists after them: their ids go on from there. */
    private var menuLateSubtitles: List<MediaItem.SubtitleConfiguration> = emptyList()
    private var menuAudio: List<Pair<Tracks.Group, Int>> = emptyList()
    private val trackNames by lazy { DefaultTrackNameProvider(resources) }

    private fun openMenu(menu: PlayerMenu) {
        val player = player ?: return
        if (failed || ui.inPip) return
        ui.menuContent = menuContent(player)
        ui.menu = menu
        hideControls()
    }

    /** The tracks of [type] a menu can offer: supported tracks, optionally including forced tracks. */
    private fun menuTracks(tracks: Tracks, type: Int, includeForced: Boolean = false): List<Pair<Tracks.Group, Int>> {
        val out = ArrayList<Pair<Tracks.Group, Int>>()
        for (group in tracks.groups) {
            if (group.type != type) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                if (!includeForced && group.getTrackFormat(i).selectionFlags and C.SELECTION_FLAG_FORCED != 0) continue
                out += group to i
            }
        }
        return out
    }

    private fun menuContent(player: ExoPlayer): PlayerMenuContent {
        val tracks = player.currentTracks
        val parameters = player.trackSelectionParameters

        val subtitles = menuTracks(tracks, C.TRACK_TYPE_TEXT, includeForced = true)
        menuSubtitles = subtitles
        val subtitleOn = subtitles.any { (group, i) -> group.isTrackSelected(i) }
        // Each line by its language and where it comes from (the controller would call every
        // addon file "<Language>, Supplementary"), the preferred languages first.
        // After them the files that came too late to be opened with the video ([chooseSubtitle]).
        val late = lateSubtitles
        menuLateSubtitles = late
        val infos = subtitles.map { (group, i) -> subtitleInfo(group.getTrackFormat(i)) } + late.map { subtitleInfo(it) }
        val subtitleChoices = listOf(MenuChoice(-1, "Off", null, !subtitleOn)) +
            subtitleMenu(infos, preferredSubtitleLanguages()).map { line ->
                val selected = subtitles.getOrNull(line.index)?.let { (group, i) -> group.isTrackSelected(i) } ?: false
                MenuChoice(line.index, line.title, line.detail, selected)
            }

        val audio = menuTracks(tracks, C.TRACK_TYPE_AUDIO)
        menuAudio = audio
        val chosenAudio = audio.any { (group, _) -> parameters.overrides.containsKey(group.mediaTrackGroup) }
        val playing = audio.firstOrNull { (group, i) -> group.isTrackSelected(i) }?.let { (group, i) -> trackNames.getTrackName(group.getTrackFormat(i)) }
        val audioChoices = if (audio.size < 2) {
            emptyList()
        } else {
            // Tracks that read the same ("English, Stereo" twice: a dub and the original, or a
            // commentary without its flag) are told apart by their place.
            val names = audio.map { (group, i) -> trackNames.getTrackName(group.getTrackFormat(i)) }
            val counts = names.groupingBy { it }.eachCount()
            val seen = HashMap<String, Int>()
            listOf(MenuChoice(-1, "Auto", playing, !chosenAudio)) +
                audio.mapIndexed { id, (group, i) ->
                    val name = names[id]
                    val total = counts[name] ?: 1
                    val n = (seen[name] ?: 0) + 1
                    seen[name] = n
                    MenuChoice(id, name, if (total > 1) "Track $n of $total" else null, chosenAudio && group.isTrackSelected(i))
                }
        }
        return PlayerMenuContent(subtitles = subtitleChoices, audio = audioChoices, speeds = if (ui.live) emptyList() else SPEEDS, speed = player.playbackParameters.speed)
    }

    /** The languages the subtitle menu lists first: the one chosen last, then the device's, then English. */
    private fun preferredSubtitleLanguages(): List<String> =
        (listOfNotNull(prefs?.subtitleLanguage?.takeIf { it.isNotEmpty() }) + deviceLanguages(this)).map(Util::normalizeLanguageCode)

    /**
     * What the subtitle menu says about a track. A subtitle addon's file ([addonSubtitles]: its
     * id starts with "addon:", its label is the addon's name) is told from a track inside the
     * video by that.
     */
    private fun subtitleFormatTag(mime: String?): String? = when (mime) {
        androidx.media3.common.MimeTypes.APPLICATION_SUBRIP -> "SRT"
        androidx.media3.common.MimeTypes.TEXT_SSA -> "ASS"
        androidx.media3.common.MimeTypes.TEXT_VTT -> "VTT"
        androidx.media3.common.MimeTypes.APPLICATION_PGS -> "PGS"
        androidx.media3.common.MimeTypes.APPLICATION_TX3G -> "TX3G"
        androidx.media3.common.MimeTypes.APPLICATION_TTML -> "TTML"
        androidx.media3.common.MimeTypes.APPLICATION_DVBSUBS -> "DVB"
        androidx.media3.common.MimeTypes.APPLICATION_CEA608,
        androidx.media3.common.MimeTypes.APPLICATION_CEA708,
        -> "CC"
        else -> null
    }

    private fun subtitleInfo(format: Format): SubtitleTrackInfo {
        val fromAddon = format.id?.contains("addon:") == true || format.roleFlags and C.ROLE_FLAG_SUPPLEMENTARY != 0
        val enrichedLabel = if (fromAddon) {
            format.label
        } else {
            val parts = buildList {
                format.label?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                if (format.selectionFlags and C.SELECTION_FLAG_FORCED != 0) add("Forced")
                subtitleFormatTag(format.sampleMimeType)?.let(::add)
            }
            parts.joinToString(" · ").ifEmpty { null }
        }
        return subtitleInfo(format.language, enrichedLabel, fromAddon = fromAddon)
    }

    private fun subtitleInfo(file: MediaItem.SubtitleConfiguration): SubtitleTrackInfo = subtitleInfo(file.language, file.label, fromAddon = true)

    private fun subtitleInfo(language: String?, label: String?, fromAddon: Boolean): SubtitleTrackInfo {
        val code = language?.trim()?.takeIf { it.isNotEmpty() && it != C.LANGUAGE_UNDETERMINED }
        val normalized = code?.let(Util::normalizeLanguageCode)
        val name = normalized?.let { lang ->
            val display = Locale.forLanguageTag(lang).getDisplayName(Locale.getDefault())
            (display.takeIf { it.isNotBlank() && !it.equals(lang, ignoreCase = true) } ?: code)
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
        return SubtitleTrackInfo(
            language = normalized,
            languageName = name,
            label = if (fromAddon) null else label,
            addon = if (fromAddon) label?.takeIf { it.isNotBlank() } ?: "Subtitle addon" else null,
        )
    }

    /** A line of the subtitle menu: -1 is "Off" (only forced subtitles are shown). */
    private fun chooseSubtitle(id: Int) {
        ui.menu = null
        placeSubtitles()
        val player = player ?: return
        menuLateSubtitles.getOrNull(id - menuSubtitles.size)?.let { file ->
            // Remembered as any other choice ([noteSubtitleChoice] sees it when it is made below).
            if (file in lateSubtitles) reopenWithLateSubtitles(file.id)
            return
        }
        val parameters = player.trackSelectionParameters.buildUpon()
        val track = menuSubtitles.getOrNull(id)
        if (track == null) {
            choices = choices.copy(subtitle = null)
            ui.subtitlesActive = false
            // What the controller's own "None" sets: [noteSubtitleChoice] knows it by this.
            parameters.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_FORCED.inv())
                .setPreferredTextLanguage(null)
                .setPreferredTextRoleFlags(0)
        } else {
            ui.subtitlesActive = true
            parameters.showSubtitle(track.first, track.second)
        }
        player.trackSelectionParameters = parameters.build()
    }

    /** A line of the audio menu: -1 is "Auto" (the device's languages first). */
    private fun chooseAudio(id: Int) {
        ui.menu = null
        placeSubtitles()
        val player = player ?: return
        val parameters = player.trackSelectionParameters.buildUpon()
        val track = menuAudio.getOrNull(id)
        if (track == null) {
            choices = choices.copy(audio = null)
            parameters.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        } else {
            parameters.setOverrideForType(TrackSelectionOverride(track.first.mediaTrackGroup, track.second))
        }
        player.trackSelectionParameters = parameters.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false).build()
    }

    private fun chooseSpeed(speed: Float) {
        ui.menu = null
        placeSubtitles()
        player?.setPlaybackSpeed(speed)
    }

    // ------------------------------------------------------------------------------------
    // Error screen
    // ------------------------------------------------------------------------------------

    /**
     * "Try again" on the error screen. A stream's link is asked for anew (the old one can have
     * expired), then a fresh player takes over, starting where this one stopped.
     */
    /** [paused]: it stays paused then. */
    private fun retry(paused: Boolean = false) {
        val request = request ?: return
        if (!failed || retrying || localFile || isFinishing) return
        retrying = true
        val message = ui.error
        ui.error = null
        ui.waiting = true
        // Where it stopped, if it had played; else the saved position, as at the first start.
        val startMs = lastPositionMs.takeIf { started && it > 0 && !ui.live }
        val app = applicationContext
        lifecycleScope.launch {
            val fresh = try {
                // (The app was closed in between: the address of a torrent is gone with it, a link can have
                // expired since. The stream is still known, if it had played.)
                val stream = request.stream ?: withContext(Dispatchers.IO) { CoreProvider.get().lastStream(request.metaId, request.videoId) }
                    // (Not a torrent in the place of a link: that is asked about first on mobile data.)
                    ?.takeIf { torrent || !Torrents.gate.fetches(it) }
                if (stream == null) {
                    request
                } else {
                    val now = withContext(Dispatchers.IO) { CoreProvider.get().freshStream(stream) }
                    val playable = linkOf(now)
                    request.copy(url = playable.url, headers = playable.headers, stream = now)
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "player: no fresh link for the retry (${t.javaClass.simpleName})")
                retrying = false
                ui.waiting = false
                ui.error = when {
                    !Connectivity.isOnline(app) -> OFFLINE_MESSAGE
                    t is CoreException -> t.userMessage()
                    else -> message
                }
                return@launch
            }
            // Left meanwhile: no player may open from the background. The message comes back.
            if (isFinishing || !foreground) {
                if (fresh.url != request.url) releaseTorrent(fresh.url)
                retrying = false
                ui.waiting = false
                ui.error = message
                return@launch
            }
            CarriedChoices.keepFor(fresh.metaId, fresh.videoId, choicesNow())
            release() // one player at a time
            giveBackTorrent()
            startActivity(PlayerIntents.intent(this@PlayerActivity, fresh, startMs).apply {
                if (paused) putExtra(STATE_PAUSED, true)
                screenAndSound.chosen?.let { putExtra(STATE_BRIGHTNESS, it) }
            })
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /** "Other streams" opens the in-player chooser on phone/tablet (never kicking back to the episode screen). */
    private fun otherStreams() {
        val currentReq = request ?: return
        if (onTv) {
            PlayerLauncher.requestOtherStreams(currentReq)
            finish()
            return
        }
        openSourceChooser(currentReq, finished = false)
    }

    /** "Open in another app": it goes on where this player is, which closes. */
    private fun openElsewhere() {
        val request = request ?: return
        notePosition()
        val startMs = if (ui.live) 0 else lastPositionMs.takeIf { started }
        player?.pause()
        closePanels()
        lifecycleScope.launch {
            val problem = try {
                OtherPlayer.open(request, startMs)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                t.userMessage()
            }
            if (problem != null) flashPill(problem, ms = 3_200L)
        }
    }

    // ------------------------------------------------------------------------------------
    // Player events (main thread)
    // ------------------------------------------------------------------------------------

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> onReady()
                Player.STATE_ENDED -> onEnded()
            }
            updateSpinner()
            updateKeepScreenOn()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            ui.film.playing = playWhenReady
            ui.isPlaying = playWhenReady
            if (!onTv) {
                if (!playWhenReady && loaded && !failed && !ended && !ui.locked && !ui.inPip) {
                    showPhoneControls()
                } else {
                    bumpPhoneControlsTimeout()
                }
            }
            val player = player ?: return
            if (playWhenReady && (failed || !foreground)) {
                // A media button while nobody sees the player: nothing plays behind the scenes.
                player.playWhenReady = false
                return
            }
            updateKeepScreenOn()
            updatePipParams()
            if (playWhenReady || !started || ended || failed || stoppedReported) return
            // At the end the player stops on the last frame: that is ENDED, not PAUSED.
            if (player.playbackState == Player.STATE_ENDED) return
            report(PlaybackEvent.PAUSED)
        }

        /** After a seek finishes or playback parameters change, mirror speed/position instantly. */
        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            ui.playbackSpeed = playbackParameters.speed
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (loaded && !failed && !ended) updatePipParams()
        }

        override fun onPlayerError(error: PlaybackException) = onError(error)

        override fun onTracksChanged(tracks: Tracks) {
            if (failed || ended || tracks.isEmpty) return
            chooseAfterReopening(tracks)
            chooseAsBefore(tracks)
            val chapters = chaptersOf(tracks)
            nextUp.onChapters(chapters)
            skipIntro.onChapters(chapters)
            ui.subtitlesActive = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            showLiveControls()
            // What the track selector made of it: a track above the device's stated limits is still tried.
            val playing = tracks.isTypeSelected(C.TRACK_TYPE_VIDEO) || tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)
            val hasPictureOrSound = tracks.containsType(C.TRACK_TYPE_VIDEO) || tracks.containsType(C.TRACK_TYPE_AUDIO)
            if (hasPictureOrSound && !playing) {
                // Neither the picture nor the sound can be decoded: the player would "play" nothing.
                Log.w(TAG, "player: no track of this video can be decoded on this device")
                val tooLarge = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 && it.getTrackFormat(0).let { fmt -> !fitsTheProcessor(this@PlayerActivity, fmt.width, fmt.height) } }
                val message = if (tooLarge) tooLargeMessage(onTv) else "This device cannot play this format."
                if (!tooLarge || !try4KFallback(message)) fail(message)
            }
        }

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) = noteSubtitleChoice(parameters)
    }

    /** Not while the video is being opened: the screen shows its own spinner then ([PlayerUiState.waiting]). */
    private val showSpinner = Runnable {
        if (!ui.waiting) {
            if (onTv) playerView?.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            ui.buffering = true
        }
    }

    /**
     * The view's spinner is for a buffering that lasts: a jump back to what is still in memory
     * takes a moment too (decoding from the key frame), and the spinner would only flash.
     */
    private fun updateSpinner() {
        main.removeCallbacks(showSpinner)
        if (player?.playbackState == Player.STATE_BUFFERING) {
            main.postDelayed(showSpinner, SPINNER_DELAY_MS)
        } else {
            playerView?.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            ui.buffering = false
        }
    }

    /** The video is ready to play (also again after each buffering or seek). */
    private fun onReady() {
        if (player == null || failed) return
        // Not seen yet and the user is away: nothing has started. STARTED and the remembered
        // stream are for a video that is shown; onStart comes back here.
        if (!foreground && !started) return
        if (restartIfResumedAtTheEnd()) return
        if (goesOnAsSound()) return
        if (ended) {
            // Played again after its end (a headset's play button) while a question was on screen.
            ended = false
            if (onTv) playerView?.useController = !ui.inPip
            nextUp.onReplay()
        }
        loaded = true
        ui.autoStatus = null
        dynamicFallbackQueue.clear()
        updatePipParams()
        if (ui.waiting) {
            // The first picture is there: the controls take over from the spinner.
            ui.waiting = false
            if (onTv) {
                playerView?.let { view ->
                    view.useController = !ui.inPip
                    ui.controlsVisible = view.isControllerFullyVisible
                    placeSubtitles()
                }
            } else {
                showPhoneControls()
            }
        }
        notePosition()
        if (!started) {
            started = true
            report(PlaybackEvent.STARTED)
        }
        rememberStream()
        takeLateSubtitles()
        if (blamedDecoders.isNotEmpty()) {
            // The video plays with another decoder: it was the decoder, not the video, or the two
            // together. It is not tried on this video again; on other videos it is left out once
            // that happened with two videos ([DecoderBans]).
            request?.let { request -> blamedDecoders.forEach { decoderBans.blame(it, videoKey(request)) } }
            blamedDecoders.clear()
        }
    }

    /**
     * Notes the stream as this video's last one (what Resume starts with). Only now that it is
     * ready to play: a link that does not load must not replace a good one. Of what is live only
     * a channel on a TV is noted: there "Watch" starts it at once, in the format it was left in.
     */
    private fun rememberStream() {
        if (remembered || io.github.sudiptasn.streamshelf.platform.IncognitoState.isEnabled()) return
        val request = request ?: return
        if (ui.live && !(Platform.current.isTv && Kinds.isOnAir(request.kind))) return
        val stream = request.stream ?: return
        remembered = true
        val app = applicationContext
        AppStartup.appScope.launch(Dispatchers.IO) {
            try {
                CoreProvider.get().rememberStream(stream)
            } catch (t: Throwable) {
                Log.w(TAG, "player: the stream was not remembered (${t.javaClass.simpleName})")
            }
        }
    }

    /**
     * The player has nothing more to play. That is the end of the video only if it got there: a
     * link that gave a few bytes or a file that stops half way also end like this, and those
     * must show a message instead of closing the player as if the film was over.
     */
    private fun onEnded() {
        if (ended || failed) return
        val player = player ?: return
        if (live?.onEnded() == true) return
        if (restartIfResumedAtTheEnd()) return
        if (!started) {
            // It ended before it was ever ready (nothing playable in it).
            Log.w(TAG, "player: the stream ended before it was ready")
            fail("This stream could not be played.")
            return
        }
        notePosition()
        val durationMs = lastDurationMs
        val positionMs = player.currentPosition.coerceAtLeast(0)
        val reachedEnd = if (durationMs > 0) {
            // Close to the end, measured by the length: a 20 s clip that stops at 0 s has not ended.
            val tolerance = endTolerance(durationMs)
            positionMs > 0 && positionMs >= durationMs - tolerance
        } else {
            // No known length (a live stream): an end after a while is an end.
            positionMs >= UNKNOWN_LENGTH_MIN_PLAYED_MS
        }
        if (reachedEnd) {
            goOnOrClose()
            return
        }
        Log.w(TAG, "player: the stream ended early (lengthKnown=${durationMs > 0}, playedSecs=${positionMs / 1000})")
        fail(
            if (durationMs > 0 && positionMs > 0) {
                "Playback stopped before the end."
            } else {
                "This stream could not be played."
            },
        )
    }

    /**
     * The saved position belongs to the video, not to this file: another stream of the same
     * film can be shorter (another cut, or a sample the addon picked). Opened at or past its
     * end, the player would be "at the end" at once, and that must not count as having watched
     * the film: it starts at the beginning instead. Checked once, when the length is known.
     * True if the player was sent back to the start.
     */
    private fun restartIfResumedAtTheEnd(): Boolean {
        val player = player ?: return false
        if (resumeChecked) return false
        val durationMs = player.duration
        if (durationMs == C.TIME_UNSET || durationMs <= 0) return false
        resumeChecked = true
        if (resumedAtMs <= 0 || resumedAtMs < durationMs - endTolerance(durationMs)) return false
        Log.w(TAG, "player: the saved position is past the end of this video, starting at the beginning")
        player.seekTo(0)
        return true
    }

    private fun onError(error: PlaybackException) {
        if (player == null || ended || failed || isFinishing) return
        notePosition()
        // The code's name only ("ERROR_CODE_IO_BAD_HTTP_STATUS"): the exception's own text can hold the link.
        Log.w(TAG, "player: playback failed (${error.errorCodeName}, started=$started)")
        if (error.isPlaceholderClip()) {
            // An addon's placeholder clip ("your file is being downloaded") in the place of
            // the video. It is a real video: played, its end would be reported as the end of the
            // film and the saved position would be lost. Nothing of it was read; a message is
            // shown instead, and nothing is reported or remembered.
            Log.w(TAG, "player: the addon sent a placeholder clip, not the video")
            fail(PLACEHOLDER_MESSAGE)
            return
        }
        if (live?.onError(error) == true || lookInside(error)) return
        if (started && !ui.live && failedAtTheEnd(lastPositionMs, lastDurationMs)) {
            // A fault in the last seconds: the video is over.
            goOnOrClose()
            return
        }
        if (retryDecoded(error) || retryWithAnotherDecoder(error)) return
        val tooLarge = isTooLarge(error)
        if (tooLarge && try4KFallback(tooLargeMessage(onTv))) return
        if (!tooLarge && tryNextFallbackStream()) return
        // The codes of a network error say "server" and "link": a torrent has neither.
        val notSent = torrent && error.errorCode in PlaybackException.ERROR_CODE_IO_UNSPECIFIED until PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        val paused = player?.playWhenReady == false && !pausedByStop
        // A live stream was opened again and again before this.
        val lost = ui.live && started && error.errorCode < PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        fail(if (notSent) torrentErrorMessage(started) else if (lost) LIVE_LOST_MESSAGE else if (tooLarge) tooLargeMessage(onTv) else streamErrorMessage(error.errorCode, started))
        // The system had closed the app in the background, and the torrent's address went with it:
        // a new one is asked for, once. On mobile data only as "Try again", by hand.
        val addressGone = torrent && restored && !started && error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        if (addressGone && (Torrents.gate.prefs.value.mobileData || !Connectivity.isMetered(this))) {
            restored = false
            retry(paused)
        }
    }

    /**
     * Not a video by its first bytes: it can be a playlist whose address and content type do not
     * say so. Looked at once more, and opened as what it is. True: that is under way.
     */
    private fun lookInside(error: PlaybackException): Boolean {
        val request = request ?: return false
        if (error.errorCode != PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || started || localFile || torrent || looks >= MAX_LOOKS) return false
        looks++
        val player = player
        val uri = reopening?.uri ?: Uri.parse(request.url)
        loading = lifecycleScope.launch {
            val found = lookInside(uri, sanitizeHeaders(request.headers), OpenedStream(Uri.parse(request.url), null))
            if (player == null || this@PlayerActivity.player !== player || failed) return@launch
            if (found == null) {
                fail(streamErrorMessage(error.errorCode, started = false))
                return@launch
            }
            reopening = found
            player.setMediaItem(mediaItem(request, subtitleFiles), /* resetPosition = */ false)
            if (foreground) openVideo(player) else pendingPrepare = true
        }
        return true
    }

    // ------------------------------------------------------------------------------------
    // Live
    // ------------------------------------------------------------------------------------

    private val liveOwner = object : LiveKeeper.Owner {
        override fun onLive(signs: LiveSigns) {
            ui.live = true
            // Nothing of a film applies: no place to resume at, nothing to follow, no end.
            nextUp.stop()
            sessionPlayer?.hasNext = false
            lastPositionMs = 0
            lastDurationMs = 0
            if (resumedAtMs > 0) player?.seekToDefaultPosition()
            resumedAtMs = 0
            resumeChecked = true
            if (choices.speed != 1f) player?.setPlaybackSpeed(1f)
            playerView?.let { view ->
                // While it is opened anew the last picture stays, and the controls do not come up.
                view.setKeepContentOnPlayerReset(true)
                view.controllerAutoShow = false
            }
            onLiveChanged()
        }

        override fun onLiveChanged() {
            val live = live ?: return
            ui.behindLive = live.behind
            ui.reconnecting = live.reconnecting
            showLiveControls()
        }

        override fun onLiveLost(over: Boolean) = fail(if (over) "This broadcast is over." else LIVE_LOST_MESSAGE)
    }

    /** The seek bar and the 10 s buttons: not for a live stream, unless it can be wound back. Its times say nothing. */
    private fun showLiveControls() {
        val view = playerView ?: return
        val seeks = !ui.live || live?.window == true
        view.setShowRewindButton(seeks)
        view.setShowFastForwardButton(seeks)
        view.findViewById<View>(androidx.media3.ui.R.id.exo_progress)?.visibility = if (seeks) View.VISIBLE else View.INVISIBLE
        view.findViewById<View>(androidx.media3.ui.R.id.exo_time)?.visibility = if (ui.live) View.GONE else View.VISIBLE
        if (onTv) {
            ui.unseekable = !seeks
            player?.currentTracks?.let(::noteTracks)
        }
        // Its menu has the speed, the sound tracks and "Open in another app": it can have none of them.
        val settings = !ui.live || request?.let(OtherPlayer::labelFor) != null || player?.let { menuTracks(it.currentTracks, C.TRACK_TYPE_AUDIO).size > 1 } == true
        view.findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = if (settings) View.VISIBLE else View.GONE
    }

    private fun noteTracks(tracks: Tracks) {
        ui.film.sounds = menuTracks(tracks, C.TRACK_TYPE_AUDIO).size > 1
        ui.film.subtitlesOn = menuTracks(tracks, C.TRACK_TYPE_TEXT).any { (group, i) -> group.isTrackSelected(i) }
    }

    /** There is no picture: it goes on as sound, also when the app is left. True: this player closes. */
    private fun goesOnAsSound(): Boolean {
        val player = player ?: return false
        val request = request ?: return false
        if (started) return false
        val sound = player.currentTracks.let { it.containsType(C.TRACK_TYPE_AUDIO) && !it.containsType(C.TRACK_TYPE_VIDEO) }
        LiveTitles.shared.saw(request.metaId, live = ui.live, sound = sound)
        val listening = Platform.current.listening ?: return false
        if (!sound || !continuesAsSound(request, ui.live)) return false
        player.playWhenReady = false
        listening.play(request)
        finish()
        return true
    }

    /**
     * A device decoder took the video (or the sound) and then failed on it. That says little
     * about the video: hardware decoders refuse streams that a software decoder plays (seen with
     * the emulator's H.264 decoder, which fails on the first buffer of some files). So the
     * decoder is left out for the rest of this video and the player opens it again where it
     * was: the device's next decoder takes it, or FFmpeg. True if that was done.
     *
     * A decoder that fails to start is not this case: the player itself goes on to the next one.
     */
    private fun retryDecoded(error: PlaybackException): Boolean {
        val sound = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
        val player = player ?: return false
        if (!sound || decodesSound) return false
        val req = request ?: return false
        val prefs = prefs ?: return false
        decodesSound = true
        Log.w(TAG, "player: audio output rejected passthrough (${error.errorCodeName}), falling back to in-app PCM decoding")
        reopenCurrentPlayer(player, req, prefs)
        return true
    }

    private fun isTooLarge(error: PlaybackException): Boolean {
        val format = (error as? ExoPlaybackException)
            ?.takeIf { it.type == ExoPlaybackException.TYPE_RENDERER }
            ?.rendererFormat ?: return false
        return MimeTypes.isVideo(format.sampleMimeType) && !fitsTheProcessor(this, format.width, format.height)
    }

    private fun isOver4KStream(stream: StreamItem): Boolean {
        val text = listOfNotNull(stream.name, stream.description, stream.filename).joinToString(" ")
        return Regex("\\b(8k|4320p|7680x4320)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun try4KFallback(errorMessage: String): Boolean {
        val currentReq = request ?: return false
        if (started || localFile || ui.live || tried8KFallback) return false
        tried8KFallback = true
        val candidates = dynamicFallbackQueue.filterTo(ArrayDeque()) { !isOver4KStream(it) }
        dynamicFallbackQueue = candidates
        loading?.cancel()
        ui.waiting = true
        ui.error = null
        ui.autoStatus = "8K unsupported — looking for 4K…"
        loading = lifecycleScope.launch {
            val pool = if (candidates.isNotEmpty()) {
                candidates.toList()
            } else {
                runCatching { CoreNextUpSource.allStreams(currentReq.kind, currentReq.metaId, currentReq.videoId) }
                    .getOrDefault(emptyList())
                    .filter { it.playable && !isOver4KStream(it) && it.id != currentReq.stream?.id }
            }
            for (candidate in pool.take(3)) {
                val link = runCatching { CoreNextUpSource.resolve(candidate) }.getOrNull() ?: continue
                if (isFinishing || failed || this@PlayerActivity.request !== currentReq) {
                    releaseTorrent(link.url)
                    return@launch
                }
                ui.autoStatus = null
                switchTo(currentReq.copy(url = link.url, headers = link.headers, stream = candidate), finished = false)
                flashPill("8K unsupported — switched to 4K", 2_000L)
                return@launch
            }
            ui.autoStatus = null
            if (!isFinishing && this@PlayerActivity.request === currentReq) fail(errorMessage)
        }
        return true
    }

    private fun retryWithAnotherDecoder(error: PlaybackException): Boolean {
        val player = player ?: return false
        var cause: Throwable? = error.cause
        var name: String? = null
        var depth = 0
        while (cause != null && name == null && depth++ < 6) {
            name = when (cause) {
                is MediaCodecDecoderException -> cause.codecInfo?.name
                is MediaCodecRenderer.DecoderInitializationException -> cause.codecInfo?.name
                else -> null
            }
            cause = cause.cause
        }
        // The system took the decoder away for another app: nothing is wrong with it.
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED) return false
        if (name == null || isTooLarge(error) || decoderRetries >= MAX_FAILED_DECODERS || !failedDecoders.add(name)) return false
        decoderRetries++
        // Only a decoder that never showed a picture of this video is a candidate for being left
        // out of later videos: one that fails in the middle may have met a damaged piece.
        if (!started) blamedDecoders += name
        Log.w(TAG, "player: the decoder $name failed on this video, opening it with another one")
        if (foreground) player.prepare() else pendingPrepare = true
        return true
    }

    /**
     * Which decoders play the video, and how long it took to show its first picture. Decoder
     * names only ("c2.android.avc.decoder", "ffmpegaudio"): nothing of the stream is in them.
     */
    private val decoderLog = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Log.i(TAG, "player: video decoder $decoderName")
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Log.i(TAG, "player: audio decoder $decoderName")
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: androidx.media3.common.Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
        ) {
            Log.i(TAG, "player: video format ${format.sampleMimeType} ${format.width}x${format.height} @${format.frameRate}fps (local=$localFile)")
            if (format.frameRate > 1f) main.post { displayRate.onVideoFrameRate(format.frameRate) }
        }

        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (droppedFrames >= 5) {
                Log.w(TAG, "player: dropped $droppedFrames video frames in ${elapsedMs}ms (local=$localFile)")
            }
        }

        override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
            if (openedAtMs <= 0) return
            Log.i(TAG, "player: first picture ${SystemClock.elapsedRealtime() - openedAtMs} ms after the video was opened")
            openedAtMs = 0
        }
    }

    /**
     * Shows a message in place of the video and keeps the saved position. A stream gets "Try
     * again" and "Other streams" next to Close; with no connection the message says so.
     * `message` is the text for a stream; a downloaded file gets its own.
     */
    private fun fail(message: String) {
        if (failed) return
        showError(
            when {
                localFile -> "This file could not be played. Download it again."
                !Connectivity.isOnline(this) -> OFFLINE_MESSAGE
                else -> message
            },
            canRetry = !localFile,
        )
    }

    private fun showError(message: String, canRetry: Boolean) {
        if (failed) return
        notePosition()
        failed = true
        linking?.cancel()
        // STOPPED once, with the position it reached; nothing is reported after it.
        if (started && !stoppedReported) {
            stoppedReported = true
            report(PlaybackEvent.STOPPED)
        }
        // Nothing may go on (or start) behind the message: no loading, no sound, no media button.
        pausedByStop = false
        closeSession()
        player?.let { player ->
            runCatching {
                player.playWhenReady = false
                player.stop()
            }
        }
        playerView?.let { view ->
            view.hideController()
            view.useController = false
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ui.waiting = false
        ui.buffering = false
        ui.controlsVisible = false
        closePanels()
        ui.error = request?.let { HomeNetwork.explained(message, it.url) } ?: message
        ui.canRetry = canRetry
    }

    // ------------------------------------------------------------------------------------
    // Progress reports
    // ------------------------------------------------------------------------------------

    /** Keeps the position and the length for the time the player can no longer tell them. */
    private fun notePosition() {
        val player = player ?: return
        runCatching {
            val duration = player.duration
            if (duration != C.TIME_UNSET && duration > 0) lastDurationMs = duration
            lastPositionMs = player.currentPosition.coerceAtLeast(0)
        }
    }

    private fun report(event: PlaybackEvent) {
        val request = request ?: return
        if (ui.live) return // no place to come back to
        // The exact position if the player can still tell, else the last one seen.
        notePosition()
        val positionMs = lastPositionMs
        val durationMs = lastDurationMs
        if (durationMs <= 0) return // nothing known yet: do not overwrite a saved position with 0
        val report = ProgressReport(
            kind = request.kind,
            metaId = request.metaId,
            videoId = request.videoId,
            name = request.title,
            poster = request.poster,
            season = request.season,
            episode = request.episode,
            positionMs = if (event == PlaybackEvent.ENDED) durationMs else positionMs.coerceIn(0, durationMs),
            durationMs = durationMs,
            event = event,
        )
        ProgressReports.send(applicationContext, report)
    }

    companion object {
        private const val TAG = "StreamShelf"

        /** Saved with the activity: the intent of the episode that plays ([switchTo]). */
        private const val STATE_INTENT = "io.github.sudiptasn.streamshelf.player.INTENT"

        /** Saved as well: the user had paused it. */
        private const val STATE_PAUSED = "io.github.sudiptasn.streamshelf.player.PAUSED"
        private const val STATE_BRIGHTNESS = "io.github.sudiptasn.streamshelf.player.BRIGHTNESS"

        /** Saved as well: the video had been played to its end. */
        private const val STATE_OVER = "io.github.sudiptasn.streamshelf.player.OVER"

        /** How often [nextUp] hears where the video is. */
        private const val NEXT_UP_TICK_MS = 500L

        /** The speeds of the settings menu (the controller's own list). */
        private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

        /** A buffering shorter than this shows no spinner. */
        private const val SPINNER_DELAY_MS = 500L

        /** The controls go away after this long without a touch. */
        private const val CONTROLS_HIDE_MS = 5_000
        private const val TV_CONTROLS_HIDE_MS = 4_000

        private val OK_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

        private val REMOTE_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        )

        /** The two-row Stremio bottom scrubber + action bar, which the subtitles must clear. */
        private const val SUBTITLE_LIFT_DP = 112

        /** Above the name of the film. */
        private const val TV_SUBTITLE_LIFT_DP = 200

        /** The dark box behind subtitles, if the user wants one. */
        private const val SUBTITLE_BOX_COLOR = 0xB3000000.toInt()

        /** How long a live stream that broke off is opened anew by itself. */
        private const val LIVE_RETRY_MS = 90_000L

        /** A playlist can name another one, no more. */
        private const val MAX_LOOKS = 2

        /** After this many decoders failed on one video, the next failure is shown. */
        private const val MAX_FAILED_DECODERS = 4

        private const val PLACEHOLDER_MESSAGE =
            "The video is not ready yet. Try again in a few minutes."

        /** A torrent plays on without Wi-Fi for this long before it is asked about. */
        private const val WIFI_GONE_MS = 10_000L

        /** A live channel that was left goes on loading for this long. */
        private const val LIVE_KEPT_MS = 20_000L

        private const val MOBILE_DATA_MESSAGE =
            "The Wi-Fi is gone. \"Try again\" uses mobile data."

        private const val LIVE_LOST_MESSAGE = "The live stream broke off."

        private const val NO_PLAYER_MESSAGE = "The video player could not be started on this device."

        private const val ACTION_PIP_PLAY_PAUSE = "io.github.sudiptasn.streamshelf.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_BACK = "io.github.sudiptasn.streamshelf.PIP_BACK"
        private const val ACTION_PIP_NEXT = "io.github.sudiptasn.streamshelf.PIP_NEXT"

        private const val OFFLINE_MESSAGE = "You are offline."

        /** With no known length, an end before this much was played is a failed stream. */
        private const val UNKNOWN_LENGTH_MIN_PLAYED_MS = 60_000L

        /**
         * Device decoders that failed on a video which then played with another decoder, and
         * the videos it happened with. Until the process ends.
         */
        private val decoderBans = DecoderBans()

        /** What [decoderBans] knows a video by. It can be a link: never logged. */
        private fun videoKey(request: PlayRequest): String =
            if (request.metaId.isNotBlank() || request.videoId.isNotBlank()) "${request.metaId}|${request.videoId}" else request.url

        @Volatile
        private var current: WeakReference<PlayerActivity>? = null

        /** Closes a player that is still alive (main thread). */
        internal fun closeCurrent() {
            val activity = current?.get() ?: return
            current = null
            if (Looper.myLooper() == Looper.getMainLooper()) activity.closeNow() else activity.main.post { activity.closeNow() }
        }
    }
}
