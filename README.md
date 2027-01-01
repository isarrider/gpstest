# <img src="/icons/ic_launcher-playstore.png" width="50"/> GPSTest 
[![Build Status](https://github.com/barbeau/gpstest/actions/workflows/android.yml/badge.svg)](https://github.com/barbeau/gpstest/actions/workflows/android.yml) 
[![GitHub issues](https://img.shields.io/github/issues/barbeau/gpstest?color=red)](https://github.com/barbeau/gpstest/issues)
[![Twitter Follow](https://img.shields.io/twitter/follow/sjbarbeau.svg?style=social&label=Follow)](https://twitter.com/sjbarbeau)
[![GitHub](https://img.shields.io/github/license/barbeau/gpstest)](/LICENSE)

## About this fork

This is [isarrider/gpstest](https://github.com/isarrider/gpstest), a fork of [barbeau/gpstest](https://github.com/barbeau/gpstest). It follows upstream `master` and adds the changes below, which are not in upstream yet (see [what was offered upstream](#pull-requests-to-upstream)). The branch [`all-features`](https://github.com/isarrider/gpstest/tree/all-features) contains all of them and upstream `master`; the fork's `master` follows upstream, with only a short version of this section in its README. Each change also lives on its own branch, from which it is (or could be) proposed upstream. Once upstream merges a change, its row is removed here; the [pull request table](#pull-requests-to-upstream) keeps it as merged.

**Getting the app:** every push to `all-features` is built by the [Android CI Build](https://github.com/isarrider/gpstest/actions/workflows/android.yml?query=branch%3Aall-features) workflow and published as a pre-release on the [Releases page](https://github.com/isarrider/gpstest/releases), with the APK (`gpstest-osmdroid-build-<number>.apk`, the debug build with OpenStreetMap maps; builds up to 278 also had one with Google Maps) and what's new: the highlights from [`.github/release-highlights.md`](.github/release-highlights.md), if they changed since the previous build, and the commit titles. It needs Android 15 or newer. It has the same app ID as GPSTest from F-Droid but a different signing key, so uninstall that one first (its settings and data are lost); GPSTest from Google Play can stay installed next to it. After that, the app offers new builds itself (see [Updates](#updates)).

### Pull requests to upstream

What was offered to [barbeau/gpstest](https://github.com/barbeau/gpstest/pulls?q=is%3Apr+author%3Aisarrider), and what wasn't. 🟢 merged: in upstream `master`, in a release where one is named, otherwise in the next one after 3.11.0. 🟡 open: offered, not merged yet. 🟠 open, changes requested: not done yet. ⚫ closed without a merge. 🔵 ready: the branch is finished, the PR isn't opened yet. ⚪ could be offered. 🚫 the review of a PR decided against it. 🔒 only useful in this fork, so it won't be offered.

When a feature that was already offered changes in this fork, its PR is updated, or gets a new PR if it's merged.

**Offered: 12 merged, 10 open, 1 closed**

All 10 open ones were approved on 1 January 2027 and wait for the merge; #935 is to be merged after #936. #926 and #933 got a small update after that, as they conflicted with #940.

| Status | PR | What | Lines of code | Lines of tests | Merged | In this fork | Branch |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 🟡 open, approved | [#936](https://github.com/barbeau/gpstest/pull/936) | OSNMA: satellites stay verified when tags for their previous orbit data arrive; 15 % more time verified in the Pixel 10 Pro XL log | 🟢 50 | 40 | – | already in | [`feature/osnma-data-versions-pr`](https://github.com/isarrider/gpstest/tree/feature/osnma-data-versions-pr) |
| 🟡 open, approved | [#935](https://github.com/barbeau/gpstest/pull/935) | OSNMA: tags also checked against orbit data received before their cut-off point; a match verifies satellites whose newest pages were lost (E07 in the Pixel 10 Pro XL log), a mismatch isn't counted as a failure | 🟢 20 | 90 | – | already in | [`feature/osnma-older-data-pr`](https://github.com/isarrider/gpstest/tree/feature/osnma-older-data-pr) |
| 🟡 open, approved | [#933](https://github.com/barbeau/gpstest/pull/933) | Themes: light, dark, black (for OLED screens), night (red on black) or like the phone, and a dark street map ([#277](https://github.com/barbeau/gpstest/issues/277)); goes further than [#881](https://github.com/barbeau/gpstest/pull/881) | 🟢 650 | 120 | – | already in; whoever had the dark theme on gets black instead of dark | [`feature/themes-pr`](https://github.com/isarrider/gpstest/tree/feature/themes-pr) |
| 🟡 open, approved | [#929](https://github.com/barbeau/gpstest/pull/929) | GNSS keeps running while the app is only paused, e.g. in split screen or after a tap on its notification ([#913](https://github.com/barbeau/gpstest/issues/913)) | 🟢 11 | 95 | – | already in | [`fix/stop-gnss-in-onstop`](https://github.com/isarrider/gpstest/tree/fix/stop-gnss-in-onstop) |
| 🟡 open, approved | [#930](https://github.com/barbeau/gpstest/pull/930) | Coming back to the app starts nothing twice: no repeated message, progress bar or observers ([#914](https://github.com/barbeau/gpstest/issues/914)) | 🟢 35 | 75 | – | already in | [`fix/duplicate-observers`](https://github.com/isarrider/gpstest/tree/fix/duplicate-observers) |
| 🟡 open, approved | [#931](https://github.com/barbeau/gpstest/pull/931) | The map stays where you moved it when GNSS restarts ([#915](https://github.com/barbeau/gpstest/issues/915)) | 🟢 90 | 65 | – | already in | [`fix/map-keep-camera`](https://github.com/isarrider/gpstest/tree/fix/map-keep-camera) |
| 🟡 open, approved | [#926](https://github.com/barbeau/gpstest/pull/926) | GPX track recording and the Track screen with its values and charts | 🔴 4,400 | 930 | – | already in | [`feature/gpx-track-pr`](https://github.com/isarrider/gpstest/tree/feature/gpx-track-pr) |
| 🟡 open, approved | [#927](https://github.com/barbeau/gpstest/pull/927) | Constellation order: drag the constellations of the "By satellite" layout into your own order | 🟢 370 | 50 | – | already in, also for the Signals screen | [`feature/gnss-order-pr`](https://github.com/isarrider/gpstest/tree/feature/gnss-order-pr) |
| 🟡 open, approved | [#923](https://github.com/barbeau/gpstest/pull/923) | Location turned off: no "have a fix" after a rotation (suggested in the review of #892) | 🟢 3 | 120 | – | already in | [`fix/location-off-fix-state`](https://github.com/isarrider/gpstest/tree/fix/location-off-fix-state) |
| 🟡 open, approved | [#924](https://github.com/barbeau/gpstest/pull/924) | Status: average C/N0 in the satellite details, fix card with its second column at the right edge | 🟢 85 | 10 | – | already in | [`feature/status-cn0-average-and-fix-card`](https://github.com/isarrider/gpstest/tree/feature/status-cn0-average-and-fix-card) |
| 🟢 merged | [#921](https://github.com/barbeau/gpstest/pull/921) | Known Android issues: four more bugs, of GPS, BeiDou and GLONASS messages (addition to #894) | 🟢 330 | 150 | 2027-01-01 | same | [`feature/known-issues-gps-beidou-glonass`](https://github.com/isarrider/gpstest/tree/feature/known-issues-gps-beidou-glonass) |
| 🟢 merged | [#922](https://github.com/barbeau/gpstest/pull/922) | SBAS systems by the current PRN list (e.g. 121 is EGNOS, 139 is MSAS; KASS, Pak-SBAS, ANGA, A-SBAS and UK SBAS are new), and their bands | 🟢 60 | 60 | 2027-01-01 | same | [`fix/sbas-prn-assignments`](https://github.com/isarrider/gpstest/tree/fix/sbas-prn-assignments) |
| 🟢 merged | [#893](https://github.com/barbeau/gpstest/pull/893) | Target Android 17 (API 37) | 🟢 3 | – | 2027-01-01 | same | [`feature/target-sdk-37`](https://github.com/isarrider/gpstest/tree/feature/target-sdk-37) |
| 🟢 merged | [#899](https://github.com/barbeau/gpstest/pull/899) | GNSS capabilities screen (declared vs. seen) | 🟡 1,370 | 320 | 2026-12-29 | in the side menu instead of the Help list | [`feature/gnss-capabilities-pr`](https://github.com/isarrider/gpstest/tree/feature/gnss-capabilities-pr) |
| 🟢 merged | [#892](https://github.com/barbeau/gpstest/pull/892) | Time since first fix (TSFF) next to the TTFF | 🟢 160 | 100 | 2026-12-29 | same | [`feature/tsff-pr`](https://github.com/isarrider/gpstest/tree/feature/tsff-pr) |
| 🟢 merged | [#900](https://github.com/barbeau/gpstest/pull/900) | Settings: no empty space above the first category | 🟢 4 | – | 2026-12-29 | same | [`fix/settings-top-gap-pr`](https://github.com/isarrider/gpstest/tree/fix/settings-top-gap-pr) |
| 🟢 merged | [#894](https://github.com/barbeau/gpstest/pull/894) | Known Android issues screen (Galileo bugs per phone and build) | 🟡 1,590 | 290 | 2026-12-29 | in the side menu instead of the Help list | [`feature/known-android-issues`](https://github.com/isarrider/gpstest/tree/feature/known-android-issues) |
| 🟢 merged | [#890](https://github.com/barbeau/gpstest/pull/890) | Status screen: "By satellite" layout | 🟡 1,830 | 530 | 2026-12-29 | shown by default (upstream: "All signals"); plus size of the constellation, average C/N0, names of SBAS satellites | [`feature/status-layout-toggle`](https://github.com/isarrider/gpstest/tree/feature/status-layout-toggle) |
| 🟢 merged | [#897](https://github.com/barbeau/gpstest/pull/897) | Opening the app from the notification keeps its state | 🟢 40 | – | 2026-12-29 | same | [`fix/notification-keep-state`](https://github.com/isarrider/gpstest/tree/fix/notification-keep-state) |
| 🟢 merged | [#891](https://github.com/barbeau/gpstest/pull/891) | Gradle 9.9, Android Gradle Plugin 9.5, KSP instead of kapt | 🟢 90 | – | 2026-12-21 | same | [`feature/gradle-9`](https://github.com/isarrider/gpstest/tree/feature/gradle-9) |
| 🟢 merged | [#864](https://github.com/barbeau/gpstest/pull/864) | Galileo OSNMA (authentication of the navigation messages), see [OSNMA.md](OSNMA.md) | 🔴 6,540 | 1,780 | 2026-11-27, in 3.11.0 | part of the Signal check instead of a card of its own | [`feature/galileo-osnma`](https://github.com/isarrider/gpstest/tree/feature/galileo-osnma) |
| 🟢 merged | [#871](https://github.com/barbeau/gpstest/pull/871) | GPS times more than 5 days in the future are invalid | 🟢 10 | 10 | 2026-11-04, in 3.11.0 | same | – |
| ⚫ closed | [#932](https://github.com/barbeau/gpstest/pull/932) | Same size for all flags on every screen ([#919](https://github.com/barbeau/gpstest/issues/919)); not needed, as Sean Barbeau redrew all flags in [#938](https://github.com/barbeau/gpstest/pull/938) | 🟢 55 | – | – | upstream's flags | [`fix/flag-icon-size`](https://github.com/isarrider/gpstest/tree/fix/flag-icon-size) |

**Offered by someone else, already in this fork: 2 open**

| Status | PR | What | Lines of code | Lines of tests | Author |
| --- | --- | --- | --- | --- | --- |
| 🟡 open | [#907](https://github.com/barbeau/gpstest/pull/907) | Repair of missing orbit data words with the Reed-Solomon error correction | 🟢 600 | 1,270 | [Harvester57](https://github.com/Harvester57) |
| 🟡 open | [#906](https://github.com/barbeau/gpstest/pull/906) | Repair of missing root key and TESLA key parts | 🟡 1,210 | 3,990 | [Harvester57](https://github.com/Harvester57) |

This fork has both as they are now (1 January 2027), including the changes to #906 after Sean Barbeau's review. #906 was approved that day; #907 comes after it.

**Not offered: 6 could be, 3 decided against in a review, 4 only useful here**

| | Change | What | Lines of code | Lines of tests | Can be offered |
| --- | --- | --- | --- | --- | --- |
| ⚪ | Background switch | GNSS keeps running after closing the app only if you want | 🟢 75 | – | changes what the toolbar switch does, so ask first |
| ⚪ | Signals screen | C/N0 of every signal as bars, table and history | 🟡 1,500 | 360 | alone |
| ⚪ | SBAS screen (EGNOS and others) | whether SBAS is used, where its satellites stand, time used, corrections | 🔴 3,100 | 970 | can be offered now that the SBAS systems (#922) are merged; the EDAS login would be left out |
| ⚪ | Signal check | OSNMA, position and time (with seals on the Status screen), GPS and BeiDou, a cross-check with the phone's sensors and network, SBAS, warnings and page reception in one answer | 🔴 6,800 | 2,400 | asked in [#918](https://github.com/barbeau/gpstest/issues/918) with a split into seven PRs (the cross-check came later). Sean Barbeau is thinking about it: it fits his idea in [#231](https://github.com/barbeau/gpstest/issues/231), but shouldn't repeat what Google's GnssLogger does. The views of the repairs after #906 and #907 |
| ⚪ | File output explained in Settings | sorted by file, each switch names its lines and size; GnssStatus and orientation logs no longer end in the background | 🟢 150 | – | alone; the part about tracks after #926 |
| ⚪ | Incomplete check codes | OSNMA: the received bits of tags with lost pages count, too | 🟢 90 | 100 | after #935 and #906; brings little |
| 🚫 | Size of the constellation | "8/12 in view of 31" | 🟢 25 | – | the numbers change too often for an app release (#890) |
| 🚫 | "By satellite" as the default, OSNMA card open at the start | – | 🟢 2 | – | the classic list stays the default (#890) |
| 🚫 | Known Android issues and GNSS capabilities in the side menu | – | 🟢 20 | – | they belong in the Help list (#894) |
| 🔒 | Android 15 or newer | Upstream supports Android 7 and newer | 🟢 230 new, 710 removed | included | – |
| 🔒 | Updates | The app offers new builds of this fork | 🟢 610 | 130 | – |
| 🔒 | CI and Upstream reviews workflow | Builds of `all-features`, and a log of the upstream reviews | 🟢 360 | – | – |
| 🔒 | Acknowledgment | This fork in the About screen | 🟢 12 | – | – |

Checked against the whole difference to upstream `master` on 30 December 2026, and the state of the PRs on 1 January 2027. In all these tables, the lines are those added, rounded, with texts and layouts, without documentation and recorded test data. 🟢 small, 🟡 medium, 🔴 large. This fork needs Android 15, upstream runs from Android 7 on, so each change has to be adapted and tested for older versions first.

Details of each change are in [What the changes do](#what-the-changes-do). The [Upstream reviews workflow](https://github.com/isarrider/gpstest/actions/workflows/upstream-reviews.yml) shows the current checks and review threads of the PRs. UI changes need before/after screenshots in light and dark theme (upstream AGENTS.md, #901).

### Changed by the upstream reviews

Taken over from the reviews, so different from earlier builds of this fork:

| Changed | Before | Now |
| --- | --- | --- |
| TTFF and TSFF | "12 sec / 13 min 45 sec" | "12s / 13m 45s", as it fits in portrait; a TTFF of 0 shows as "0s" instead of a dash |
| TSFF, Location turned off or assistance data deleted | kept counting | starts again with the next fix |
| TSFF with an update interval of 10 s or more | started again with every fix | counts from the first fix |
| C/N0 charts after deleting the assistance data or closing the app | kept the last hour | start empty |
| "Many pages missing" (Known Android issues) | a session with poor reception marked the phone for good | a session with good reception clears it |
| "Clear what was seen" (GNSS capabilities) | cleared right away | asks first |
| L1C of GPS and QZSS on Android 17 ([#917](https://github.com/barbeau/gpstest/pull/917)) | shown as a second L1 | a signal of its own, "L1C" |
| Map moved by hand, then the phone rotated | jumped back to your position | stays (#931) |
| Own update interval or minimum distance, then the phone rotated | "GNSS running…" appeared each time | appears only at the start (#930) |
| Fix card after choosing other units or rotating | could keep empty space at the right | fits again (#924) |
| Track screen while recording | updated every second, also with the display off or another tab open; every chart drawn again each time | nothing runs while it isn't seen, charts are only drawn for new points (#926) |
| "By satellite" with SBAS first and no GNSS satellites | "GNSS not available" stood above SBAS | stands below it (#927) |
| Flags | the fork's own fix of their size | drawn anew by Sean Barbeau, also for the five newer SBAS systems (#938, #939) |

### What the changes do

| Change | Main files | Branches |
| --- | --- | --- |
| **Status screen: details beyond "By satellite".** The layout itself (one row per satellite, grouped by constellation, C/N0 history on tap) is in upstream since [#890](https://github.com/barbeau/gpstest/pull/890). The fork shows it by default, adds the size of the constellation ("8/12 in view of 31"), the average C/N0 of a signal over the last hour, and SBAS satellites by name; the fix card uses the full width. | `GPSTest/…/ui/status/GroupedStatusList.kt`, `SatelliteGrouping.kt`, `LocationCard.kt` | [`feature/status-redesign`](https://github.com/isarrider/gpstest/tree/feature/status-redesign), [`feature/sats-in-view`](https://github.com/isarrider/gpstest/tree/feature/sats-in-view) |
| **SBAS screen (EGNOS and others).** A screen of the Signal check with a plain answer (used, received but not used, not received), where each SBAS satellite stands in the sky, also those not received, and how much of the last 30 minutes SBAS was used: all of that on every phone. Below, technical details with explanations: which navigation messages the phone delivers ("From phone"); and SBAS data (corrections, integrity, ionosphere) decoded from the phone's own SBAS messages where it delivers them, so without a login (with a cache of the masks, so corrections show right after an app start), or for EGNOS from the internet (EDAS/SISNeT, set up in Settings). EDAS needs each user's own account: the EDAS helpdesk confirmed there's no shared or public access, and passing the data on through a server is limited to users from the EU and participating countries (details in SBAS.md). PRNs are assigned to systems from the current gps.gov PRN list. Optionally, the worldwide status of each SBAS satellite from galmon.eu (Settings → SBAS, off by default). See [SBAS.md](SBAS.md). | `library/…/egnos/`, `library/…/data/EgnosRepository.kt`, `GPSTest/…/ui/status/SbasScreen.kt`, `SBAS.md` | [`feature/egnos`](https://github.com/isarrider/gpstest/tree/feature/egnos), [`feature/egnos-phone-sbas`](https://github.com/isarrider/gpstest/tree/feature/egnos-phone-sbas), [`feature/egnos-card-no-login`](https://github.com/isarrider/gpstest/tree/feature/egnos-card-no-login), [`feature/sbas-card`](https://github.com/isarrider/gpstest/tree/feature/sbas-card), [`feature/sbas-galmon-status`](https://github.com/isarrider/gpstest/tree/feature/sbas-galmon-status), [`feature/sbas-mask-cache`](https://github.com/isarrider/gpstest/tree/feature/sbas-mask-cache), [`feature/sbas-answer`](https://github.com/isarrider/gpstest/tree/feature/sbas-answer) |
| **Signal check.** One answer ("No problem found") and a row per topic, with the details on a tap. A short card on the Status screen and a screen of its own (also in the side menu) for everything about the signals beyond the position: OSNMA, the phone's position compared with one from OSNMA-verified satellites only, UTC from authenticated data, a seal on the Status screen when position and time are checked that way, a look for contradictions in GPS and BeiDou (a position from each of them alone, orbit data that jumps, unusual signal strength), a cross-check of GNSS with what the phone knows without satellites (Wi-Fi and cell towers, motion sensors, barometer, internet time), SBAS, emergency warnings (EWSS) and rescue replies (SAR) sent by Galileo, and how many Galileo pages arrive, with a chart of the last 30 minutes that marks when the screen was off and when you were moving. All results can go to the log file. A notification for a position that differs and for an emergency warning, also in the background (can be turned off in Settings). See [GALILEO-SERVICES.md](GALILEO-SERVICES.md). | `library/…/signalcheck/`, `library/…/galservices/`, `library/…/orbit/`, `GPSTest/…/ui/signalcheck/` | [`test/galileo-features`](https://github.com/isarrider/gpstest/tree/test/galileo-features) and the branches merged into it, [`feature/signal-check-overview`](https://github.com/isarrider/gpstest/tree/feature/signal-check-overview), [`feature/signal-notifications`](https://github.com/isarrider/gpstest/tree/feature/signal-notifications), [`feature/galileo-screen`](https://github.com/isarrider/gpstest/tree/feature/galileo-screen), [`feature/signal-check-folding`](https://github.com/isarrider/gpstest/tree/feature/signal-check-folding), [`feature/subframe-colors`](https://github.com/isarrider/gpstest/tree/feature/subframe-colors), [`feature/osnma-older-data`](https://github.com/isarrider/gpstest/tree/feature/osnma-older-data), [`feature/signal-check-other-systems`](https://github.com/isarrider/gpstest/tree/feature/signal-check-other-systems), [`feature/reception-moving`](https://github.com/isarrider/gpstest/tree/feature/reception-moving), [`feature/signal-check-cross-check`](https://github.com/isarrider/gpstest/tree/feature/signal-check-cross-check), [`feature/osnma-data-versions`](https://github.com/isarrider/gpstest/tree/feature/osnma-data-versions), [`feature/osnma-partial-tags`](https://github.com/isarrider/gpstest/tree/feature/osnma-partial-tags) |
| **Repair of missing Galileo pages, by [Harvester57](https://github.com/Harvester57).** OSNMA makes up for lost pages: orbit data words calculated from the Reed-Solomon error correction data, and root key parts whose number was lost. Weak reception and phones that deliver only part of the pages gain the most: in a log of a Pixel 11 Pro, 4 satellites could be verified instead of none. Already included here, before upstream merged it, because it's a good feature. The Galileo screen of the Signal check has three steps, received, repaired and verified: it shows which of the 8 blocks of a satellite's orbit data were received, repaired or are still missing (any 4 are enough), and compares the satellites verified with and without repair on the same signals; the fork also fixes a crash after an OSNMA alert. See [GALILEO-SERVICES.md](GALILEO-SERVICES.md#repaired-reception). | `library/…/osnma/`, `GPSTest/…/ui/status/GalileoCards.kt` | from the upstream PRs [#906](https://github.com/barbeau/gpstest/pull/906) and [#907](https://github.com/barbeau/gpstest/pull/907) (open); fork branches [`test/osnma-page-loss`](https://github.com/isarrider/gpstest/tree/test/osnma-page-loss), [`feature/osnma-repair-comparison`](https://github.com/isarrider/gpstest/tree/feature/osnma-repair-comparison), [`feature/repairs-visible`](https://github.com/isarrider/gpstest/tree/feature/repairs-visible), [`feature/orbit-repair-details`](https://github.com/isarrider/gpstest/tree/feature/orbit-repair-details), [`feature/osnma-906-update`](https://github.com/isarrider/gpstest/tree/feature/osnma-906-update), [`feature/osnma-907-update`](https://github.com/isarrider/gpstest/tree/feature/osnma-907-update) |
| **Constellation order.** The GNSS filter dialog gets drag handles; the Status list and the Signals screen follow that order. | `GPSTest/…/ui/GnssFilterDialog.kt` | [`feature/gnss-order`](https://github.com/isarrider/gpstest/tree/feature/gnss-order) |
| **Signals screen.** A drawer entry with the C/N0 of every received signal, as a bar chart or a table by band, and the C/N0 history of all signals in one chart. | `GPSTest/…/ui/signals/` | [`feature/signal-overview`](https://github.com/isarrider/gpstest/tree/feature/signal-overview), [`feature/signal-history`](https://github.com/isarrider/gpstest/tree/feature/signal-history) |
| **GPX track recording.** A record button in the toolbar writes a GPX track to `Download/GPSTest`: standard fields plus GNSS details per point (satellites, HDOP, dual-frequency, SBAS, optionally every satellite), battery level, the OSNMA state, and the air pressure on phones with a barometer. Written every few minutes to spare the flash, with a configurable segment gap. See [LOGGING.md](LOGGING.md). | `GPSTest/…/io/Gpx*.kt`, `ForegroundOnlyLocationService.kt`, `LOGGING.md` | [`feature/gpx-track`](https://github.com/isarrider/gpstest/tree/feature/gpx-track), [`feature/gpx-battery`](https://github.com/isarrider/gpstest/tree/feature/gpx-battery), [`feature/gpx-osnma`](https://github.com/isarrider/gpstest/tree/feature/gpx-osnma), [`feature/track-barometer`](https://github.com/isarrider/gpstest/tree/feature/track-barometer) |
| **Track screen.** Cards for the summary (duration, moving and stopped time, distance), speed (current, averages, max, direction, pace), elevation (current, range, ascent and descent, gradient; from the barometer calibrated with GNSS where there is one), GNSS (satellites used, accuracy, HDOP, dual-frequency, SBAS, OSNMA), battery and the file (points, logging settings). Charts of distance, splits per km/mi/nmi, elevation, speed, speed distribution (with a slider for 10 to 500 bars), satellites and battery, with a values window when you touch them. Track distance units (km, mi, nautical miles) are separate from elevation units. "Arrange cards" in the toolbar sets the order of the cards and hides the ones you don't need. | `GPSTest/…/ui/track/`, `GPSTest/…/io/GpxTrackStats.kt` | [`feature/track-units`](https://github.com/isarrider/gpstest/tree/feature/track-units), [`feature/track-chart-marker`](https://github.com/isarrider/gpstest/tree/feature/track-chart-marker), [`feature/track-speed-card`](https://github.com/isarrider/gpstest/tree/feature/track-speed-card), [`feature/track-file-settings`](https://github.com/isarrider/gpstest/tree/feature/track-file-settings), [`feature/track-current-values`](https://github.com/isarrider/gpstest/tree/feature/track-current-values), [`feature/track-stopped-time`](https://github.com/isarrider/gpstest/tree/feature/track-stopped-time), [`feature/track-pace`](https://github.com/isarrider/gpstest/tree/feature/track-pace), [`feature/track-splits`](https://github.com/isarrider/gpstest/tree/feature/track-splits), [`feature/track-gradient`](https://github.com/isarrider/gpstest/tree/feature/track-gradient), [`feature/track-card-order`](https://github.com/isarrider/gpstest/tree/feature/track-card-order), [`feature/track-speed-distribution`](https://github.com/isarrider/gpstest/tree/feature/track-speed-distribution), [`feature/track-speed-bars`](https://github.com/isarrider/gpstest/tree/feature/track-speed-bars) |
| **Background switch.** GNSS always runs while the app is open; the toolbar switch decides whether it keeps running after the app is closed. It stays on while a track records. | `GPSTest/…/ui/MainActivity.kt`, `ForegroundOnlyLocationService.kt` | [`feature/background-switch`](https://github.com/isarrider/gpstest/tree/feature/background-switch) |
| **Fixes for issues of upstream.** GNSS only stops when the app is really hidden, not when it's paused (`onStop()` instead of `onPause()`); coming back starts nothing twice; the map stays where you moved it, also after a rotation. | `MainActivity.kt`, `SkyFragment.kt`, `InitialCameraMove.kt` | proposed upstream in [#929](https://github.com/barbeau/gpstest/pull/929), [#930](https://github.com/barbeau/gpstest/pull/930), [#931](https://github.com/barbeau/gpstest/pull/931), review fixes: [`fix/reviews-january-2027`](https://github.com/isarrider/gpstest/tree/fix/reviews-january-2027) |
| **Black and night theme.** Settings > Theme: Light, Dark, Black (for OLED screens: black background, side menu and sky, cards with a thin outline), Night (everything in red on black, the map inverted) or like the phone, with dark or black at night. Dialogs and menus follow the theme. The street map gets dark too, with its hues kept (`MapTint.kt`); the satellite map stays as it is. Dark looks as in the official app. | `library/…/util/ColorTheme.kt`, `GPSTest/…/util/ThemeUtils.kt`, `NightFilter.kt`, `library/…/res/values/styles.xml` | [`feature/amoled-black-bar`](https://github.com/isarrider/gpstest/tree/feature/amoled-black-bar), [`feature/black-theme`](https://github.com/isarrider/gpstest/tree/feature/black-theme) |
| **Android 15 or newer** (API 35), for the phone app, library and watch app; upstream supports Android 7 and newer. | `build.gradle` files | [`raise-min-version`](https://github.com/isarrider/gpstest/tree/raise-min-version) |
| **Known Android issues in the side menu.** The screen is in upstream since [#894](https://github.com/barbeau/gpstest/pull/894) (bugs of Galileo messages) and [#921](https://github.com/barbeau/gpstest/pull/921) (GPS, BeiDou and GLONASS), in the Help list. The fork has it in the side menu, below GNSS capabilities, on purpose; its Help list stays What's New and About. See [OSNMA.md](OSNMA.md#known-android-issues-screen). | `GPSTest/…/ui/knownissues/`, `library/…/osnma/KnownIssues.kt` | [`fork/known-issues-drawer-only`](https://github.com/isarrider/gpstest/tree/fork/known-issues-drawer-only), [`test/galileo-features`](https://github.com/isarrider/gpstest/tree/test/galileo-features) |
| **GNSS capabilities in the side menu.** The screen (what Android declares about the GNSS chip next to what the phone delivers) is in upstream since [#899](https://github.com/barbeau/gpstest/pull/899), in the Help list; the fork has it in the side menu, between Settings and Known Android issues. See [CAPABILITIES.md](CAPABILITIES.md). | `GPSTest/…/ui/MainActivity.kt` | [`feature/gnss-capabilities`](https://github.com/isarrider/gpstest/tree/feature/gnss-capabilities) |
| **File output explained in Settings.** Settings → Logging and Output is sorted by file: log file (`.txt`), antenna file (`.json`), track (`.gpx`), and no file (Android Studio). Each switch names the lines it adds and about how much an hour takes, and the first row says what's written now. The switches for the satellite status, orientation and OSNMA now keep the app running in the background as the others do, so their log no longer ends when you leave the app. Turning a switch off no longer turns running in the background on. See [LOGGING.md](LOGGING.md#which-setting-writes-what-into-which-file). | `GPSTest/…/res/xml/preferences.xml`, `Preferences.kt`, `PreferenceUtil.kt` | [`feature/file-output-clear`](https://github.com/isarrider/gpstest/tree/feature/file-output-clear) |
| **Updates.** Every `all-features` build is published as a pre-release, and the app shows a green dot on the menu button and on "Check for updates" in the side menu when a newer build is out; tapping it opens a dialog whose Download button opens the APK's link in the browser. See [Updates](#updates). | `GPSTest/…/update/`, `.github/workflows/android.yml` | [`feature/self-update`](https://github.com/isarrider/gpstest/tree/feature/self-update), [`feature/update-drawer-item`](https://github.com/isarrider/gpstest/tree/feature/update-drawer-item), [`feature/update-dot`](https://github.com/isarrider/gpstest/tree/feature/update-dot) |
| **Acknowledgment** in the About screen (Help → About), below Sean Barbeau: this fork, its main features, and that it was developed with Claude Code by Anthropic. In English in every language that has the Acknowledgments section. | `library/…/res/values*/strings.xml` | [`fork/about-acknowledgment`](https://github.com/isarrider/gpstest/tree/fork/about-acknowledgment) |
| **Upstream reviews workflow** (manual start, on `master`): prints the state of the PRs to barbeau/gpstest into its job log: checks with the error lines of failed jobs, reviews, review threads (resolved/outdated) and comments. Claude sessions can't use upstream's API but can start this and read the log. Read-only; workflow commands are switched off before upstream text is printed. | `.github/workflows/upstream-reviews.yml`, `.github/scripts/upstream_reviews.py` | [`feature/upstream-reviews-workflow`](https://github.com/isarrider/gpstest/tree/feature/upstream-reviews-workflow) |
| **CI builds `all-features`** on every push (and keeps its Gradle cache, so not every run downloads all dependencies), with Android 15 and 16 emulators (Android 17 emulators aren't available on GitHub's runners yet). Only the osmdroid debug app is built and tested; the Google flavor and the watch app are checked on the upstream PR branches. | `.github/workflows/android.yml` | – |

The branches build on each other where they need to: the Status, TSFF, EGNOS, constellation order and Signals branches started from the OSNMA branch of that time, as they show OSNMA marks; `feature/sats-in-view` builds on `feature/status-redesign`, `feature/signal-history` on `feature/signal-overview`, the GPX branches and `feature/background-switch` on `feature/gpx-track`, and the Track screen branches on `feature/track-units`. `feature/track-card-order`, `feature/track-speed-distribution` and `feature/track-speed-bars` start from `all-features`, as they arrange cards from several track branches. `feature/status-layout-dialog` also starts from `all-features`, as it changes the sort dialog the Status branches share, and so do `feature/self-update`, as it builds on the fork's CI workflow and Settings, and `feature/update-drawer-item` and `feature/update-dot`, which add its side menu entry and the dot. The capability branches, `fork/…` (fork-only differences), `fix/…` (fixes, e.g. from reviews) and `docs/…` branches also start from `all-features`; `merge/…` branches bring review fixes of the upstream PR branches into `all-features`. The other branches start from upstream `master`. `feature/galileo-osnma` was the branch of [#864](https://github.com/barbeau/gpstest/pull/864); upstream merged it as one squashed commit with the same content, so it is no longer needed.

To see the exact difference against upstream: [compare barbeau:master...isarrider:all-features](https://github.com/barbeau/gpstest/compare/master...isarrider:gpstest:all-features).

### Updates

The fork's app checks the [Releases page](https://github.com/isarrider/gpstest/releases) for a newer build on app start, at most every 6 hours, without interrupting. If there is one, a green dot appears on the menu button and on "Check for updates" in the side menu (below Known Android issues), which then names the build ("Build 152 available"). The dot also shows after a restart without network, as the found build is remembered.

Tapping "Check for updates" opens a dialog with the build's number, date and "What's new" (the highlights or commit titles since the previous build). Without a dot, it checks right away and shows the dialog, or "You have the newest build (build N)".

- **Download** opens the APK's link in the browser, which downloads it. Tap the finished download to install it over the app; Android keeps the settings and data, as all builds are signed with the same debug key from this repository. The dot goes once the new build is installed.
- **Later** closes the dialog; the dot stays.
- **Skip this build** removes the dot until a newer build is published; "Check for updates" still offers it.

How it works: CI builds with the GitHub Actions run number as build number (`-PforkBuild`, `BuildConfig.FORK_BUILD`, shown in the dialog and the "newest build" message) and publishes the build as pre-release `build-<number>`. The app asks GitHub's REST API for the newest releases (no sign-in needed; it uses far fewer requests than GitHub's limit of 60 per hour) and compares the numbers. Nothing is downloaded or installed without a tap, and there's no new permission or setting. Failures (no network) are silent on app start and shown as a short message from the side menu. Builds from before the update check (from the workflow artifacts) don't have it, so the first build with it is installed by hand. Code: `GPSTest/…/update/` and the step "Publish the build as a pre-release" in `.github/workflows/android.yml`.

The #1 open-source global navigation satellite system (GNSS) testing app.

## Install

[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png" alt="Get it on Google Play" height="80">](https://play.google.com/store/apps/details?id=com.android.gpstest)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/com.android.gpstest.osmdroid/)

## Features

It supports dual-frequency¹ GNSS for:

* GPS (USA Navstar)
* GLONASS (Russia)
* QZSS (Japan)
* BeiDou/COMPASS (China)
* Galileo (European Union)
* IRNSS/NavIC (India)
* Various satellite-based augmentation systems (SBAS):
    * Wide Area Augmentation System (WAAS) (USA)
    * European Geostationary Navigation Overlay Service (EGNOS) (European Union)
    * GPS-aided GEO augmented navigation (GAGAN) (India)
    * Multi-functional Satellite Augmentation System (MSAS) (Japan)
    * System for Differential Corrections and Monitoring (SDCM) (Russia)
    * Satellite Navigation Augmentation System (SNAS) (China)
    * Soluciόn de Aumentaciόn para Caribe, Centro y Sudamérica (SACCSA) (ICAO)
    * Southern Positioning Augmentation Network (SouthPAN) (Australia / New Zealand)
    * Korea Augmentation Satellite System (KASS) (South Korea)
    * Pakistan Satellite-Based Augmentation System (Pak-SBAS) (Pakistan)
    * Augmented Navigation for Africa (ANGA) (African Union / ASECNA)
    * Algerian Satellite-Based Augmentation System (A-SBAS) (Algeria)
    * United Kingdom Satellite-Based Augmentation System (UK SBAS) (United Kingdom)
    
¹*Dual-frequency GNSS requires device hardware support and Android 8.0 Oreo or higher. See [Dual-frequency GNSS on Android](https://medium.com/@sjbarbeau/dual-frequency-gnss-on-android-devices-152b8826e1c) for more details.*

</details>

## Screenshots
<img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" height="500">

<details>
  <summary>More screenshots</summary>
  
<img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" height="500"> <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/8.jpg" height="500">
  
</details>

## Contributing

I welcome contributions to the project!  Please see the [Contributing Guide](.github/CONTRIBUTING.md) for details, including Code Style Guidelines and Template.

- Don't know where to start?  Take a look at the issues marked with the [your-first-pr](https://github.com/barbeau/gpstest/labels/your-first-pr) label and comment to let me know if you're interested in working on it.

- Beta testing: Get early access to new GPSTest versions, and help us squash bugs! See the [Testing Guide](BETA_TESTING.md) for details.

- Translating: Want to improve existing translations, or add a new translation?  Translate on [Transifex](https://app.transifex.com/sean-barbeau/gpstest-android/dashboard/) or see the [Translations](/TRANSLATIONS.md) documentation.

## FAQ

Questions?  Check out the [FAQ](FAQ.md), the [Slack group](https://gpstest-android.herokuapp.com/), and [Google Group](https://groups.google.com/forum/#!forum/gpstest_android).

- Crowdsourcing GNSS data: Interested in better understanding the state of GNSS feature support on Android devices? See the article [*Crowdsourcing GNSS features of Android devices*](https://barbeau.medium.com/crowdsourcing-gnss-capabilities-of-android-devices-d4228645cf25).

- Accuracy: Measuring your device GNSS accuracy? Check out the [Measuring Accuracy using GPSTest](ACCURACY.md) page, as well as the corresponding article [*Measuring GNSS accuracy on Android devices*](https://medium.com/@sjbarbeau/measuring-gnss-accuracy-on-android-devices-6824492a1389).

- Galileo OSNMA: Want to check whether Galileo navigation data is authentic? See the [Galileo OSNMA](OSNMA.md) page.
- SBAS: Want to see which SBAS satellites (EGNOS, WAAS, ...) your phone uses and what corrections they currently send? See the [SBAS](SBAS.md) page.

- Data Output and Logging: Want to know how to output GNSS data to the system log for further analysis?  Check out the [Data Output and Logging](LOGGING.md) page.

- Building the project: You can open and build this project using [Android Studio](https://developer.android.com/studio).  For more details, see the [Build documentation](BUILD.MD).

## Trusted by industry experts

Notable appearances of GPSTest:

* Xiaomi - [*Xiaomi Redmi Note 9 Pro Max launch*](https://youtu.be/Y_5cfCZBOV4?t=3035), March 12, 2020.
* European Union Global Navigation Satellite Systems Agency (GSA) - [*Test your Android device’s satellite navigation performance*](https://www.euspa.europa.eu/newsroom-events/news-archive/test-your-android-devices-satellite-navigation-performance), August 21, 2018.
