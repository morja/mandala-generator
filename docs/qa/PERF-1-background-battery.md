# Mandala Generator

Session: PERF-1 background battery · 1 December 2026

## PERF-1: Background battery use of the Android app

Report: on a Samsung S23 (release build 1.9.0, `one.tearoom.mandala`), Samsung's battery page showed for 1 December: 13 min in the background, 0 min with the screen on, 4 min wake lock and 26 min CPU, without the app being opened. One "Mandala of the day" widget is placed (Nova launcher, widget id 182). The other three builds on the phone have no widget and no pending jobs.

### Measured on the phone (before)

`dumpsys batterystats --checkin`, uid 10720, since the reset at 07:06 (10 h 12 min on battery, 8 h 21 min of it with the screen off):

- `WidgetRenderJob` ran 16 times, 409 s in total, about 25 s per run.

- `DailyWallpaperJob` (the morning job) ran 16 times; 10 of the runs ended as "canceled".

- App CPU: 906 s user and 32 s system time; wake locks held by the widget job: 129 s.

- No network, no alarms of our own, no GPS.

`dumpsys jobscheduler` showed the morning job planned with a minimum latency of 15 min, a deadline of 1 h and no charging requirement, which is the retry, not the morning plan (4 to 8 o'clock, while charging). Its run history over the last 33 hours had a run about every 65 to 75 minutes, day and night.

### Cause

The morning job ends by planning the next morning with `JobScheduler.schedule()` under its own job id. Scheduling an id that is still running makes Android stop that run as "cancelled by app". `onStopJob` took this for an interruption (charger pulled) and planned a retry in 15 minutes without the charging requirement. That retry ran the full morning job again, and so on:

- every run moved the daily turn on and drew the widget again (one 512 px render on all cores, about 25 s and 57 s of CPU time on the S23);

- with the daily wallpaper on, every run also rendered and set a full-screen wallpaper pair, which is heavier still;

- the "Mandala of the day" changed about every hour instead of once a morning.

The loop has existed since the daily wallpaper was added (ADR-0014) and became visible on the widget once the widget joined the same job (ADR-0020). `updatePeriodMillis` is 0, and the widget job itself does not loop: it only ran because the morning job kept running.

### Fix

`android/app/src/main/kotlin/com/mathis/mandala/app/DailyWallpaper.kt`, behaviour as described in ADR-0014 and ADR-0020 (once a morning), so no ADR change:

- the run sets a flag and calls `jobFinished` before it plans the next morning, and `onStopJob` plans no retry for that stop (on Android 12 and later also not for any stop with reason `STOP_REASON_CANCELLED_BY_APP`);

- the job remembers the morning it ran (a day starts at 4:00); a retry or any other start on the same morning only plans the next morning, without moving the turn, rendering or redrawing widgets;

- a real interruption (charger pulled during the run) still plans the retry in 15 minutes, as before.

Unit test: `DailyWallpaperTest.aMorningRunsFromFourUntilFourTheNextDay` (the morning a moment belongs to).

### Verified on the emulator (MandalaApi34, fast build, daily wallpaper on, battery unplugged)

Old code (1.9.0, `fb56ecc`), morning job forced with `cmd jobscheduler run -f`:

- the run was stopped as "canceled" 10 s after it started;

- the job planned afterwards: minimum latency 15 min, deadline 1 h, no charging, which is the loop.

New code, installed over it (the old pending retry survived the update):

- first forced run: 12 s, ends with "app called jobFinished"; next plan: tomorrow from 4:00, deadline 8:00, while charging;

- second forced run on the same morning: 4 ms, no render, the same morning plan;

- idle afterwards, screen off, batterystats reset: see "Idle after the fix".

### Idle after the fix

25 minutes on battery with the screen off, right after the two forced runs (`dumpsys batterystats`, uid 10195):

- `DailyWallpaperJob` and `WidgetRenderJob`: no runs; the morning job stays planned for tomorrow from 4:00, while charging.

- CPU time with the screen off: about 0.25 s; the app process itself 0.12 s user and 0.10 s system time. The uid's total of 51 s was all booked outside the screen-off state; it is the forced run's render from just before the reset, picked up by the first batched CPU read.

- Wake locks: 0.9 s, one run of Google's `datatransport` job (part of a library, not our code), nothing of ours.

Before the fix, the same setup would have started the full morning job again 15 to 60 minutes after the run; on the phone it ran 16 times in 10 hours.

### Not changed

- The widget's own render cost (about 25 s on all cores for one 512 px picture on the S23) stays; it now happens about once a day plus when the widget is placed, resized or what it shows changes.

- Phones on 1.9.0 keep the loop until the update. Force-stopping the app drops its jobs and so stops the loop for a while; the next widget redraw or app start plans the morning job again, and the morning run after that starts the loop again.
