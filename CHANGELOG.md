# Changelog

All notable changes to MAlarm are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.2.0] - 2026-12-31

### Added
- Routine profiles: named profiles (Work, Study, Travel, Ramadan…) in Settings; only the active
  profile's alarms are scheduled, with inactive-profile alarms badged on their cards and excluded
  from the widget/home "next alarm". Schema v3 migration with a safe default profile.
- Date exceptions per alarm: skip specific dates or add extra ring dates (e.g. an exam day),
  honoured by the scheduler, receiver, widget and home countdown.
- Advanced snooze: per-alarm maximum snoozes (unlimited by default), optional escalating snooze
  duration (base × snooze number, capped at 60 min), and a snooze counter reset on each new ring.

## [1.1.0] - 2026-12-31

### Added
- Follows the Android system font scale by default (new installs), with an in-app switch to the
  custom font-size slider; primary controls now use ≥48dp touch targets.
- Instrumented tests (`app/src/androidTest`): home rendering, rotation survival, corrupt-import
  rejection, widget/policy API safety — verified on a real device (API 29).
- GitHub Actions: Android CI (unit tests + lint + debug build on every push/PR) and a tag-triggered
  signed-release workflow that refuses to build without signing secrets.

### Changed
- Compiled against SDK 36 (build-tools 36); `targetSdk` stays 35 pending the Android 16 behaviour pass.
- Battery-optimization row now opens the system settings list instead of the direct exemption
  request, the permission is no longer declared, and a Do Not Disturb policy-access row explains
  that DND bypass depends on the user's system grant.

## [1.0.4] - 2026-12-31

### Fixed
- Timer alerts now have a single owner: while the app is visible the in-app dialog alerts and
  the system receiver stays silent; while backgrounded the system notification/vibration alerts
  and the in-app tick no longer cancels it. The in-app countdown now uses the same wall clock as
  `RTC_WAKEUP`, so clock shifts and reboot restore behave consistently.
- Alarm identity now reaches the ringing screen: `RingActivity` matches both the numeric id and
  the stable `Alarm.uid`, stop commands are bound to their ringing session, and a missing alarm
  offers a safe exit instead of trapping the user. Broadcasts without a verifiable uid are rejected.
- Disabling a repeating alarm while it rings is respected after dismissal/snooze (no automatic
  re-enable), and a refused snooze-service start for a one-time alarm disables it with a missed-ring
  notice instead of leaving it enabled with nothing scheduled.
- Widget and home "next alarm" now include pending snooze times, with widget refresh on snooze,
  skip-next and dismissal; snoozes are re-armed after reboot.
- Editor draft, challenge progress and solve timing survive rotation via `configChanges`.
- Stroop generation picks the most legible ink/background pair by WCAG contrast (≥2.5 in tests).
- Backup import is capped at 2 MB and corrupt settings/history documents are normalised or
  dropped cleanly instead of risking UI crashes.
- `SCHEDULE_EXACT_ALARM` is limited to API ≤ 32 (`USE_EXACT_ALARM` is the core permission) and
  `ACCESS_NOTIFICATION_POLICY` is declared; DND bypass still depends on system policy access.

## [1.0.3] - 2026-12-30

### Added
- Portrait and landscape support on phones and tablets: removed orientation locks, responsive
  two-column alarm list and two-column landscape ringing screen, width caps for tablets, and
  application-scoped timer/stopwatch/editor state so rotation never loses progress.
- "No challenge" (`NO_CHALLENGE`) option for regular alarms: ringing screen shows a Stop alarm
  button instead of a challenge, with snooze preserved; statistics still count 14 active challenge
  types.
- "Preview alarm" in the editor: plays the configured tone, vibration and gradual wake for preview
  only, without enabling or scheduling the alarm.
- Live "rings in" countdown on every alarm card and a creation toast stating when the alarm will
  ring (new alarm, quick alarm, duplicate and template creation).

### Changed
- Upgraded the Stroop colour challenge to three attributes per card: background colour, ink colour
  and word meaning, with a prompt asking for one of the three; every round uses three distinct
  colours and every mistake rotates to a fresh card and prompt.

## [1.0.2] - 2026-12-29

### Fixed
- Ring sessions now bind to a stable, never-reused `Alarm.uid` (schema v2 migration + normalisation
  on load and import) instead of the recyclable numeric id. A stale queued session and a stale
  alarm PendingIntent can no longer ring a newer alarm that reused its id; disabled or unverifiable
  sessions are skipped before ringing.
- Persisted FIFO queue always takes priority after service/process restoration: `PROMOTE` handles
  both fresh and duplicate incoming requests when there is no in-memory active session, so no
  request can jump ahead of an older queued alarm.
- System timer broadcasts carry a monotonic generation extra and are accepted only when the
  generation matches and the end time has arrived, preventing a stale broadcast from cancelling a
  newly armed timer after cancel/reschedule.
- Unit test suite expanded to 124 tests covering uid recycling, disabled alarms, FIFO promotion,
  and timer fire generation/due-time guards.

## [1.0.1] - 2026-12-29

### Fixed
- System timer finish is now a terminal transition: the armed alarm is cancelled, schedule keys
  are cleared, the finish event is consumed exactly once, and a reboot while it is pending can
  never re-arm the timer or replay the notification.
- If the system refuses `startForegroundService`, a missed-ring notice is persisted before a
  one-time alarm is disabled, so the failure is always explained to the user.
- Simultaneous alarms no longer replace the first ringing session: a FIFO queue (persisted
  across process death) starts the next alarm after the current one is solved or snoozed.
- Website: language switching updates every matching element (including the mobile navigation
  drawer), and the demo alarm list renders localized, XSS-safe controls.
- README release-signing section now states explicitly that release builds fail without the
  personal signing configuration and never fall back to the debug key.

## [1.0.0] - 2026-12-27

First public release.

### Added — App
- Arabic-default RTL smart alarm with a full English UI
- 14 challenge types × 3 difficulties (hold, math, type-phrase, sort numbers, odd one out,
  draw pattern, walking, shake, riddle, colour clash, memory code, reverse word, tap count,
  guess the number)
- Exact alarms with a foreground ring service, snooze, gradual wake, smart vibration,
  custom/system/default ringtones with graceful fallback
- Points, 10 levels, 14 achievements, daily statistics with a weekly chart
- Tools: stopwatch with laps, system-backed countdown timer (AlarmManager notification),
  and a sleep-cycle planner
- Schedule templates (workdays, early daily, weekend sleep-in, evening study, Fajr)
- Alarm history (ring / solve / snooze events)
- Detailed statistics insights (best day, active days, average solve time)

### Added — Reliability & data (Phases 1–2)
- Persisted ring sessions with process-death recovery and failure notices
- Last-good backups for stored state with corruption recovery
- Schema versioning with migrations and tolerant parsing of legacy data
- Manual export/import of a JSON backup via the system file picker (cloud backup of the
  local store is excluded by design; ringtone grants are device-bound)
- Hard-failing release signing (no silent debug-key fallback)

### Added — Project
- Official site in `site/`, deployed to GitHub Pages by GitHub Actions
- Unit test suite (107 tests)

[1.2.0]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.2.0
[1.1.0]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.1.0
[1.0.4]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.4
[1.0.3]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.3
[1.0.2]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.2
[1.0.1]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.1
[1.0.0]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.0
