package com.mathis.mandala.app

import com.mathis.mandala.editing.DailyTurn
import com.mathis.mandala.editing.Editing
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.mathis.mandala.core.Favorite
import com.mathis.mandala.core.Finish
import com.mathis.mandala.core.Framing
import com.mathis.mandala.core.MandalaParameters
import com.mathis.mandala.core.MandalaRenderer
import com.mathis.mandala.core.RenderOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min

/**
 * A new wallpaper every morning (ADR-0014, Pro): the favourites in turn, filled to the screen and
 * set as the pair, lock screen with the save sheet's finish, home screen darker. The same morning
 * run moves the home screen widget on to the next favourite (ADR-0020), also while the daily
 * wallpaper itself is off.
 */
object DailyWallpaper {
    private const val JOB_ID = 2014

    /** The job may start from this hour on, preferably while charging, and at the latest at [LATEST]. */
    private val EARLIEST: LocalTime = LocalTime.of(4, 0)
    private val LATEST: LocalTime = LocalTime.of(8, 0)

    fun isOn(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, false)

    /**
     * The favourites that take turns, by id; null means all of them. A favourite added later joins
     * only when chosen (UX-1, 13).
     */
    fun chosen(context: Context): Set<String>? = prefs(context).getStringSet(KEY_CHOSEN, null)?.toSet()

    fun setChosen(context: Context, ids: Set<String>?) {
        prefs(context).edit().apply { if (ids == null) remove(KEY_CHOSEN) else putStringSet(KEY_CHOSEN, ids) }.apply()
    }

    /** Name of the favourite set last, for the menu. */
    fun lastName(context: Context): String? = prefs(context).getString(KEY_LAST_NAME, null)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
        if (on) schedule(context) else cancelIfIdle(context)
    }

    /** The morning run is needed while the daily wallpaper is on or a widget is on the home screen, with Pro. */
    private fun needed(context: Context): Boolean =
        Pro.isUnlocked(context) && (isOn(context) || MandalaWidget.isPlaced(context))

    /**
     * Plans the run again when it is needed but none is waiting: Android drops planned jobs when the
     * app is force-stopped or reinstalled, and a backup brings the switch back without its job.
     */
    fun ensureScheduled(context: Context) {
        if (needed(context) && context.getSystemService(JobScheduler::class.java).getPendingJob(JOB_ID) == null) schedule(context)
    }

    /** Stops the morning run once neither the daily wallpaper nor a widget needs it. */
    fun cancelIfIdle(context: Context) {
        if (!needed(context)) context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
    }

    /**
     * Today's favourite, for the widget: the one whose turn it was last, or the first of the chosen
     * ones before the first run. Without Pro it stays the first one (ADR-0020).
     */
    fun today(context: Context, favorites: List<Favorite> = FavoritesStore(File(context.filesDir, "favorites.json")).load()): Favorite? {
        val last = prefs(context).getString(KEY_LAST_ID, null)
        if (Pro.isUnlocked(context)) favorites.firstOrNull { it.id == last }?.let { return it }
        return DailyTurn.turn(favorites, chosen(context), 0)?.first
    }

    /** Moves the turn on to the next favourite and remembers it; null when there is none. */
    fun advance(context: Context): Favorite? {
        val (favourite, nextTurn) = upcoming(context) ?: return null
        commit(context, favourite, nextTurn)
        return favourite
    }

    /** The favourite whose turn it is and the turn after it, without moving on; null when there is none. */
    private fun upcoming(context: Context): Pair<Favorite, Int>? {
        val favorites = FavoritesStore(File(context.filesDir, "favorites.json")).load()
        return DailyTurn.turn(favorites, chosen(context), prefs(context).getInt(KEY_NEXT, 0))
    }

    /** Remembers [favourite] as the one set, for the menu and the widget, and moves the turn on. */
    private fun commit(context: Context, favourite: Favorite, nextTurn: Int) {
        prefs(context).edit().putInt(KEY_NEXT, nextTurn).putString(KEY_LAST_NAME, DailyTurn.displayName(favourite))
            .putString(KEY_LAST_ID, favourite.id).apply()
    }

    /** Plans the next run for tomorrow morning (or this morning, before 4 o'clock). */
    fun schedule(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val (earliest, latest) = nextWindow(now).let { (a, b) -> a.toMillis() to b.toMillis() }
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, DailyWallpaperJob::class.java))
            .setMinimumLatency(earliest)
            .setOverrideDeadline(latest)
            .setRequiresCharging(true)
            .setPersisted(true)
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    /** From now: how long until the next morning's window opens, and until it closes. */
    internal fun nextWindow(now: LocalDateTime): Pair<Duration, Duration> {
        val day = if (now.toLocalTime().isBefore(EARLIEST)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return Duration.between(now, LocalDateTime.of(day, EARLIEST)) to Duration.between(now, LocalDateTime.of(day, LATEST))
    }

    /**
     * The morning a moment belongs to, as a day number: a day starts at [EARLIEST], so a run at
     * 2 o'clock still counts for the day before. The turn moves on at most once per morning.
     */
    internal fun morning(now: LocalDateTime): Long = now.minusHours(EARLIEST.hour.toLong()).minusMinutes(EARLIEST.minute.toLong()).toLocalDate().toEpochDay()

    /** Whether this morning's run already finished; a retry or a stray start then only plans the next one. */
    fun ranThisMorning(context: Context, now: LocalDateTime = LocalDateTime.now()): Boolean =
        prefs(context).getLong(KEY_DONE_MORNING, Long.MIN_VALUE) == morning(now)

    fun markRan(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        prefs(context).edit().putLong(KEY_DONE_MORNING, morning(now)).apply()
    }

    /** After Android stopped a run, tries again in a quarter of an hour, charging or not. */
    fun retrySoon(context: Context) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, DailyWallpaperJob::class.java))
            .setMinimumLatency(RETRY_MS)
            .setOverrideDeadline(RETRY_MS * 4)
            .setPersisted(true)
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    /**
     * Renders the next favourite and sets it as the pair; returns its name, or null when there is
     * nothing to set (no favourites, no Pro). Takes 10 to 20 seconds on a phone.
     *
     * The menu and the widget learn the new favourite only once it is set (REV-6, Codex 2). When it
     * fails (out of memory, a storage error) the error goes on to the caller, the menu keeps the one
     * still on the screen, and only the turn counter moves past it, so a favourite that never fits in
     * memory does not keep the wallpaper on the same picture for good.
     */
    fun setNext(context: Context, threads: Int = Runtime.getRuntime().availableProcessors()): String? {
        if (!Pro.isUnlocked(context)) return null
        val (favourite, nextTurn) = upcoming(context) ?: return null
        try {
            setFavourite(context, favourite, threads)
        } catch (e: Throwable) {
            prefs(context).edit().putInt(KEY_NEXT, nextTurn).apply()
            throw e
        }
        commit(context, favourite, nextTurn)
        return DailyTurn.displayName(favourite)
    }

    private fun setFavourite(context: Context, favourite: Favorite, threads: Int) {
        val params: MandalaParameters = favourite.parameters
        if (LiveWallpaper.isActive(context)) {
            // The live wallpaper fades over to the next favourite itself; a still image would replace it.
            LiveWallpaper.setMandala(context, params)
            return
        }
        val choice = SaveChoiceStore(context).load()
        val (short, long) = screenSize(context)
        val aspect = if (short <= 0) 1.0 else long.toDouble() / short
        val (w, h) = Editing.exportSize(Editing.SaveFormat.SCREEN, aspect, large = true)
        val zoom = MandalaRenderer.fillZoom(params, Editing.aspect(Editing.SaveFormat.SCREEN, aspect), threads)
        val lock = MandalaRenderer.render(
            params,
            RenderOptions(
                width = w, height = h, framing = Framing(zoom = zoom), supersample = false, threads = threads,
                textRenderer = AndroidTextRenderer(), imageLoader = AndroidImageLoader(), finish = choice.finish,
            ),
        ).image
        val home = Finish(brightness = choice.homeBrightness).apply(lock, threads)
        Wallpapers.setPair(context, lock, home)
    }

    /**
     * One morning's work in the job: the step (set the wallpaper or move the widget on), then the widgets.
     * Only a step that succeeded marks the morning as done; a failed one leaves it open, so a restart of
     * the job the same morning tries again, and otherwise tomorrow's run does. No retry is planned here:
     * a failure is not worth a loop on the battery (PERF-1). Returns whether the step succeeded.
     */
    internal fun runMorning(step: () -> Unit, markRan: () -> Unit, refreshWidgets: () -> Unit): Boolean {
        val ok = runCatching(step).isSuccess
        if (ok) markRan()
        // The widgets are drawn in a job of their own, each on its own.
        runCatching(refreshWidgets)
        return ok
    }

    private fun screenSize(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            @Suppress("DEPRECATION")
            DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        }
        return min(w, h) to max(w, h)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("daily", Context.MODE_PRIVATE)

    private const val KEY_ON = "on"
    private const val KEY_NEXT = "next"
    private const val KEY_LAST_NAME = "last_name"
    private const val KEY_CHOSEN = "chosen"
    private const val KEY_LAST_ID = "last_id"
    private const val KEY_DONE_MORNING = "done_morning"
    private const val RETRY_MS = 15 * 60 * 1000L
}

/**
 * Runs [DailyWallpaper.setNext] (or only moves the turn on, for the widget) in the morning and plans the next day.
 *
 * Planning the next day reuses this job's id, and scheduling an id that is running makes Android stop
 * the run with "cancelled by app". That stop must not count as an interruption: until 1.9.0 it planned
 * a retry in a quarter of an hour, which ran the whole morning job again and again all day (PERF-1).
 */
class DailyWallpaperJob : JobService() {
    private var scope: CoroutineScope? = null

    /** Set right before this run plans the next day itself; the stop that follows is expected. */
    @Volatile
    private var replanning = false

    override fun onStartJob(params: JobParameters): Boolean {
        val wallpaper = DailyWallpaper.isOn(this) && Pro.isUnlocked(this)
        val widget = MandalaWidget.isPlaced(this) && Pro.isUnlocked(this)
        if (!wallpaper && !widget) return false
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope = it }
        s.launch {
            val app = applicationContext
            // A retry after this morning's run already finished only plans tomorrow.
            if (!DailyWallpaper.ranThisMorning(app)) {
                DailyWallpaper.runMorning(
                    step = { if (wallpaper) DailyWallpaper.setNext(app) else DailyWallpaper.advance(app) },
                    markRan = { DailyWallpaper.markRan(app) },
                    refreshWidgets = { MandalaWidget.refresh(app) },
                )
            }
            // Stopped meanwhile: the retry onStopJob planned stays, and it only plans tomorrow.
            if (!isActive) return@launch
            replanning = true
            jobFinished(params, false)
            DailyWallpaper.schedule(app)
        }
        return true
    }

    /** Android stopped the job (charger pulled, for example); it runs again soon, unless the stop came from planning tomorrow. */
    override fun onStopJob(params: JobParameters): Boolean {
        scope?.cancel()
        if (!replanning && !expectedStop(params)) DailyWallpaper.retrySoon(applicationContext)
        return false
    }

    /** From Android 12 on the reason is known: a stop caused by this app's own scheduling is never retried. */
    private fun expectedStop(params: JobParameters): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && params.stopReason == JobParameters.STOP_REASON_CANCELLED_BY_APP
}
