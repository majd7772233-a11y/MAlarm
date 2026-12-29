# Changelog

All notable changes to MAlarm are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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

[1.0.1]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.1
[1.0.0]: https://github.com/majd7772233-a11y/MAlarm/releases/tag/v1.0.0
