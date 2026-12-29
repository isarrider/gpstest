# <img src="/icons/ic_launcher-playstore.png" width="50"/> GPSTest 
[![Build Status](https://github.com/barbeau/gpstest/actions/workflows/android.yml/badge.svg)](https://github.com/barbeau/gpstest/actions/workflows/android.yml) 
[![GitHub issues](https://img.shields.io/github/issues/barbeau/gpstest?color=red)](https://github.com/barbeau/gpstest/issues)
[![Twitter Follow](https://img.shields.io/twitter/follow/sjbarbeau.svg?style=social&label=Follow)](https://twitter.com/sjbarbeau)
[![GitHub](https://img.shields.io/github/license/barbeau/gpstest)](/LICENSE)

## About this fork

This is [isarrider/gpstest](https://github.com/isarrider/gpstest), a fork of [barbeau/gpstest](https://github.com/barbeau/gpstest). It follows upstream `master` and adds the changes below, which are not in upstream yet. The branch [`all-features`](https://github.com/isarrider/gpstest/tree/all-features) contains all of them and upstream `master`; the fork's `master` follows upstream, with only a short version of this section in its README. Each change also lives on its own branch, from which it is (or could be) proposed upstream. Once upstream merges a change, its row is removed here; the [pull request table](#pull-requests-to-upstream) keeps it as merged.

**Getting the app:** every push to `all-features` is built by the [Android CI Build](https://github.com/isarrider/gpstest/actions/workflows/android.yml?query=branch%3Aall-features) workflow and published as a pre-release on the [Releases page](https://github.com/isarrider/gpstest/releases), with an APK per map flavor (`gpstest-osmdroid-build-<number>.apk` and `gpstest-google-build-<number>.apk`) and the commit titles since the previous build. The APKs need Android 15 or newer, and use the same app ID as GPSTest from Google Play or F-Droid but a different signing key, so uninstall that one first (its settings and data are lost). After that, the app offers new builds itself (see [Updates](#updates)).

### Updates

The fork's app checks the [Releases page](https://github.com/isarrider/gpstest/releases) for a newer build on app start, at most every 6 hours, without interrupting. If there is one, a green dot appears on the menu button and on "Check for updates" in the side menu (below Known Android issues), which then names the build ("Build 152 available"). The dot also shows after a restart without network, as the found build is remembered.

Tapping "Check for updates" opens a dialog with the build's number, date and "What's new" (the commit titles since the previous build). Without a dot, it checks right away and shows the dialog, or "You have the newest build (build N)".

- **Download** opens the APK's link in the browser, which downloads it. Tap the finished download to install it over the app; Android keeps the settings and data, as all builds are signed with the same debug key from this repository. The dot goes once the new build is installed.
- **Later** closes the dialog; the dot stays.
- **Skip this build** removes the dot until a newer build is published; "Check for updates" still offers it.

How it works: CI builds with the GitHub Actions run number as build number (`-PforkBuild`, `BuildConfig.FORK_BUILD`, shown in the dialog and the "newest build" message) and publishes the build as pre-release `build-<number>`. The app asks GitHub's REST API for the newest releases (no sign-in needed; it uses far fewer requests than GitHub's limit of 60 per hour) and compares the numbers. Nothing is downloaded or installed without a tap, and there's no new permission or setting. Failures (no network) are silent on app start and shown as a short message from the side menu. Builds from before the update check (from the workflow artifacts) don't have it, so the first build with it is installed by hand. Code: `GPSTest/…/update/` and the step "Publish the build as a pre-release" in `.github/workflows/android.yml`.

| Change | Main files | Upstream |
| --- | --- | --- |
| **Status screen redesign.** Satellites grouped by constellation, one row per satellite (one line on wide screens), group headers that stay visible while scrolling, with satellites used, the average C/N0 of the strongest signals and "8/12 in view of 31" (received / possible / in the whole constellation). Tap a satellite for its signals, which are used in the fix, and a C/N0 history chart of up to an hour. Signals not used in the fix are dimmed. The classic table (one row per signal) is still there: the sort dialog has a "Layout" switch on top ("All signals" or "By satellite"), with the sort options of that layout below; a dot on the sort icon points to it until the dialog was opened once. | `GPSTest/…/ui/status/GroupedStatusList.kt`, `SatelliteGrouping.kt` | proposed upstream in [#890](https://github.com/barbeau/gpstest/pull/890) as the "By satellite" layout (upstream keeps "All signals" as default and leaves out "of 31 total", the size of the constellation, on purpose), [`feature/status-layout-toggle`](https://github.com/isarrider/gpstest/tree/feature/status-layout-toggle); fork branches [`feature/status-redesign`](https://github.com/isarrider/gpstest/tree/feature/status-redesign), [`feature/sats-in-view`](https://github.com/isarrider/gpstest/tree/feature/sats-in-view), [`feature/status-layout-dialog`](https://github.com/isarrider/gpstest/tree/feature/status-layout-dialog) |
| **Time since first fix** next to the TTFF in the fix card. | `GPSTest/…/ui/status/StatusScreen.kt` | proposed upstream in [#892](https://github.com/barbeau/gpstest/pull/892) from [`feature/tsff-pr`](https://github.com/isarrider/gpstest/tree/feature/tsff-pr); fork branch [`feature/tsff`](https://github.com/isarrider/gpstest/tree/feature/tsff) |
| **SBAS card (EGNOS and others).** An SBAS card on the Status screen, always shown and foldable: the GEOs of every SBAS system the phone receives (EGNOS, WAAS, MSAS, ...) by name and position, with "not in view" for the system's others; which navigation messages the phone delivers ("From phone"); and SBAS data (corrections, integrity, ionosphere) decoded from the phone's own SBAS messages where it delivers them, so without a login (with a cache of the masks, so corrections show right after an app start), or for EGNOS from the internet (EDAS/SISNeT, set up in Settings). EDAS needs each user's own account: the EDAS helpdesk confirmed there's no shared or public access, and passing the data on through a server is limited to users from the EU and participating countries (details in SBAS.md). PRNs are assigned to systems from the current gps.gov PRN list. Optionally, the worldwide status of each SBAS satellite from galmon.eu (Settings → SBAS, off by default). See [SBAS.md](SBAS.md). | `library/…/egnos/`, `library/…/data/EgnosRepository.kt`, `GPSTest/…/ui/status/SbasCard.kt`, `SBAS.md` | fork only, [`feature/egnos`](https://github.com/isarrider/gpstest/tree/feature/egnos), [`feature/egnos-phone-sbas`](https://github.com/isarrider/gpstest/tree/feature/egnos-phone-sbas), [`feature/egnos-card-no-login`](https://github.com/isarrider/gpstest/tree/feature/egnos-card-no-login), [`feature/sbas-card`](https://github.com/isarrider/gpstest/tree/feature/sbas-card), [`feature/sbas-galmon-status`](https://github.com/isarrider/gpstest/tree/feature/sbas-galmon-status), [`feature/sbas-mask-cache`](https://github.com/isarrider/gpstest/tree/feature/sbas-mask-cache) |
| **Signal check.** A short card on the Status screen and a screen of its own (also in the side menu) for everything about the signals beyond the position: OSNMA, the phone's position compared with one from OSNMA-verified satellites only, UTC from authenticated data, a check that new orbit data of Galileo, GPS and BeiDou fits the previous one, SBAS, emergency warnings (EWSS) and rescue replies (SAR) sent by Galileo, and how many Galileo pages arrive, with a chart of the last 30 minutes. All results can go to the CSV log. Includes the upstream PRs [#906](https://github.com/barbeau/gpstest/pull/906) and [#907](https://github.com/barbeau/gpstest/pull/907) (not merged there yet). See [GALILEO-SERVICES.md](GALILEO-SERVICES.md). | `library/…/signalcheck/`, `library/…/galservices/`, `library/…/orbit/`, `GPSTest/…/ui/signalcheck/` | fork only, in testing on [`test/galileo-features`](https://github.com/isarrider/gpstest/tree/test/galileo-features) |
| **Constellation order.** The GNSS filter dialog gets drag handles; the Status list and the Signals screen follow that order. | `GPSTest/…/ui/GnssFilterDialog.kt` | fork only, [`feature/gnss-order`](https://github.com/isarrider/gpstest/tree/feature/gnss-order) |
| **Signals screen.** A drawer entry with the C/N0 of every received signal, as a bar chart or a table by band, and the C/N0 history of all signals in one chart. | `GPSTest/…/ui/signals/` | fork only, [`feature/signal-overview`](https://github.com/isarrider/gpstest/tree/feature/signal-overview), [`feature/signal-history`](https://github.com/isarrider/gpstest/tree/feature/signal-history) |
| **GPX track recording.** A record button in the toolbar writes a GPX track to `Download/GPSTest`: standard fields plus GNSS details per point (satellites, HDOP, dual-frequency, SBAS, optionally every satellite), battery level, the OSNMA state, and the air pressure on phones with a barometer. Written every few minutes to spare the flash, with a configurable segment gap. See [LOGGING.md](LOGGING.md). | `GPSTest/…/io/Gpx*.kt`, `ForegroundOnlyLocationService.kt`, `LOGGING.md` | fork only, [`feature/gpx-track`](https://github.com/isarrider/gpstest/tree/feature/gpx-track), [`feature/gpx-battery`](https://github.com/isarrider/gpstest/tree/feature/gpx-battery), [`feature/gpx-osnma`](https://github.com/isarrider/gpstest/tree/feature/gpx-osnma), [`feature/track-barometer`](https://github.com/isarrider/gpstest/tree/feature/track-barometer) |
| **Track screen.** Cards for the summary (duration, moving and stopped time, distance), speed (current, averages, max, direction, pace), elevation (current, range, ascent and descent, gradient; from the barometer calibrated with GNSS where there is one), GNSS (satellites used, accuracy, HDOP, dual-frequency, SBAS, OSNMA), battery and the file (points, logging settings). Charts of distance, splits per km/mi/nmi, elevation, speed, speed distribution (with a slider for 10 to 500 bars), satellites and battery, with a values window when you touch them. Track distance units (km, mi, nautical miles) are separate from elevation units. "Arrange cards" in the toolbar sets the order of the cards and hides the ones you don't need. | `GPSTest/…/ui/track/`, `GPSTest/…/io/GpxTrackStats.kt` | fork only, [`feature/track-units`](https://github.com/isarrider/gpstest/tree/feature/track-units), [`feature/track-chart-marker`](https://github.com/isarrider/gpstest/tree/feature/track-chart-marker), [`feature/track-speed-card`](https://github.com/isarrider/gpstest/tree/feature/track-speed-card), [`feature/track-file-settings`](https://github.com/isarrider/gpstest/tree/feature/track-file-settings), [`feature/track-current-values`](https://github.com/isarrider/gpstest/tree/feature/track-current-values), [`feature/track-stopped-time`](https://github.com/isarrider/gpstest/tree/feature/track-stopped-time), [`feature/track-pace`](https://github.com/isarrider/gpstest/tree/feature/track-pace), [`feature/track-splits`](https://github.com/isarrider/gpstest/tree/feature/track-splits), [`feature/track-gradient`](https://github.com/isarrider/gpstest/tree/feature/track-gradient), [`feature/track-card-order`](https://github.com/isarrider/gpstest/tree/feature/track-card-order), [`feature/track-speed-distribution`](https://github.com/isarrider/gpstest/tree/feature/track-speed-distribution), [`feature/track-speed-bars`](https://github.com/isarrider/gpstest/tree/feature/track-speed-bars) |
| **Background switch.** GNSS always runs while the app is open; the toolbar switch decides whether it keeps running after the app is closed. It stays on while a track records. | `GPSTest/…/ui/MainActivity.kt`, `ForegroundOnlyLocationService.kt` | fork only, [`feature/background-switch`](https://github.com/isarrider/gpstest/tree/feature/background-switch) |
| **Black top bar** in the dark theme, for AMOLED screens. | `library/…/res/values/styles.xml`, `attrs.xml` | fork only, [`feature/amoled-black-bar`](https://github.com/isarrider/gpstest/tree/feature/amoled-black-bar) |
| **Opening the app from the notification** keeps its state instead of restarting it. | `GPSTest/…/ForegroundOnlyLocationService.kt` | proposed upstream in [#897](https://github.com/barbeau/gpstest/pull/897) from [`fix/notification-keep-state`](https://github.com/isarrider/gpstest/tree/fix/notification-keep-state); fork branch [`fix/notification-reopen`](https://github.com/isarrider/gpstest/tree/fix/notification-reopen) |
| **Android 15 or newer** (API 35), for the phone app, library and watch app; upstream supports Android 7 and newer. | `build.gradle` files | fork only, [`raise-min-version`](https://github.com/isarrider/gpstest/tree/raise-min-version) |
| **Known Android issues.** A screen that shows which of the known bugs in the navigation messages of Galileo, GPS, BeiDou and GLONASS (most of them reported to Google or, for MediaTek phones, to GPSTest) this phone and its Android build have, detected in the received data and kept per build, so it shows whether a system update fixed them. GNSS keeps running while it's open; the results aren't included in backups or moved to a new phone. In the fork it's in the side menu, below GNSS capabilities, on purpose: upstream PR #894 puts it in the Help list (as asked in its review), the fork's Help list stays What's New and About. See [OSNMA.md](OSNMA.md#known-android-issues-screen). | `ui/knownissues/`, `osnma/KnownIssues.kt`, `data/KnownIssuesStore.kt` | proposed upstream in [#894](https://github.com/barbeau/gpstest/pull/894), [`feature/known-android-issues`](https://github.com/isarrider/gpstest/tree/feature/known-android-issues); side menu instead of Help: fork only, [`fork/known-issues-drawer-only`](https://github.com/isarrider/gpstest/tree/fork/known-issues-drawer-only) |
| **Target Android 17 (API 37)** instead of Android 16. | `build.gradle` files | proposed upstream in [#893](https://github.com/barbeau/gpstest/pull/893), [`feature/target-sdk-37`](https://github.com/isarrider/gpstest/tree/feature/target-sdk-37) |
| **GNSS capabilities.** A screen in the side menu (between Settings and Known Android issues) that compares what Android declares about the GNSS chip with what the phone actually delivered (raw measurements, navigation message types, OSNMA, SBAS messages, carrier phase, AGC, antenna info by band, NMEA, signals by band), kept per Android build and not included in backups, the bands used in the fix, navigation messages by band, and every capability apps can't check, one row each, all with the labels of the OSNMA card (DECLARED, SEEN, IN FIX, ...). It reads the declarations again when Android changes them; the share button in the title bar shares it all as text for issue reports. See [CAPABILITIES.md](CAPABILITIES.md). | `library/…/capabilities/`, `GPSTest/…/ui/knownissues/CapabilitiesScreen.kt`, `CAPABILITIES.md` | fork only, [`feature/gnss-capabilities`](https://github.com/isarrider/gpstest/tree/feature/gnss-capabilities), [`feature/capabilities-bands-in-fix`](https://github.com/isarrider/gpstest/tree/feature/capabilities-bands-in-fix), [`feature/capabilities-nav-per-band`](https://github.com/isarrider/gpstest/tree/feature/capabilities-nav-per-band), [`feature/capabilities-copy-text`](https://github.com/isarrider/gpstest/tree/feature/capabilities-copy-text), [`feature/capabilities-share-button`](https://github.com/isarrider/gpstest/tree/feature/capabilities-share-button); proposed upstream in [#899](https://github.com/barbeau/gpstest/pull/899) from [`feature/gnss-capabilities-pr`](https://github.com/isarrider/gpstest/tree/feature/gnss-capabilities-pr) (in the Help list, Android 14+) |
| **Updates.** Every `all-features` build is published as a pre-release, and the app shows a green dot on the menu button and on "Check for updates" in the side menu when a newer build is out; tapping it opens a dialog whose Download button opens the APK's link in the browser. See [Updates](#updates). | `GPSTest/…/update/`, `.github/workflows/android.yml` | fork only, [`feature/self-update`](https://github.com/isarrider/gpstest/tree/feature/self-update), [`feature/update-drawer-item`](https://github.com/isarrider/gpstest/tree/feature/update-drawer-item), [`feature/update-dot`](https://github.com/isarrider/gpstest/tree/feature/update-dot) |
| **Acknowledgment** in the About screen (Help → About), below Sean Barbeau: this fork, its main features, and that it was developed with Claude Code by Anthropic. In English in every language that has the Acknowledgments section. | `library/…/res/values*/strings.xml` | fork only, [`fork/about-acknowledgment`](https://github.com/isarrider/gpstest/tree/fork/about-acknowledgment) |
| **Upstream reviews workflow** (manual start, on `master`): prints the state of the PRs to barbeau/gpstest into its job log: checks with the error lines of failed jobs, reviews, review threads (resolved/outdated) and comments. Claude sessions can't use upstream's API but can start this and read the log. Read-only; workflow commands are switched off before upstream text is printed. | `.github/workflows/upstream-reviews.yml`, `.github/scripts/upstream_reviews.py` | fork only, [`feature/upstream-reviews-workflow`](https://github.com/isarrider/gpstest/tree/feature/upstream-reviews-workflow) |
| **CI builds `all-features`** on every push (and keeps its Gradle cache, so not every run downloads all dependencies), with Android 15 and 16 emulators (Android 17 emulators aren't available on GitHub's runners yet). | `.github/workflows/android.yml` | fork only |

### Pull requests to upstream

Everything proposed to [barbeau/gpstest](https://github.com/barbeau/gpstest/pulls?q=is%3Apr+author%3Aisarrider), newest first. Each PR comes from its own branch in this fork; "Merged" means it is in upstream `master`.

| PR | Change | Branch | Status | In release |
| --- | --- | --- | --- | --- |
| [#900](https://github.com/barbeau/gpstest/pull/900) | Settings: no empty space above the first category | [`fix/settings-top-gap-pr`](https://github.com/isarrider/gpstest/tree/fix/settings-top-gap-pr) | 🟡 open | – |
| [#899](https://github.com/barbeau/gpstest/pull/899) | GNSS capabilities screen (declared vs. seen), in the Help list; builds on #894 | [`feature/gnss-capabilities-pr`](https://github.com/isarrider/gpstest/tree/feature/gnss-capabilities-pr) | 🟡 open | – |
| [#897](https://github.com/barbeau/gpstest/pull/897) | Opening the app from the notification keeps its state | [`fix/notification-keep-state`](https://github.com/isarrider/gpstest/tree/fix/notification-keep-state) | 🟡 open | – |
| [#894](https://github.com/barbeau/gpstest/pull/894) | Known Android issues screen (Galileo I/NAV bugs per phone and build), in the Help list | [`feature/known-android-issues`](https://github.com/isarrider/gpstest/tree/feature/known-android-issues) | 🟡 open | – |
| [#893](https://github.com/barbeau/gpstest/pull/893) | Target Android 17 (API 37) | [`feature/target-sdk-37`](https://github.com/isarrider/gpstest/tree/feature/target-sdk-37) | 🟡 open | – |
| [#892](https://github.com/barbeau/gpstest/pull/892) | Time since first fix (TSFF) next to the TTFF | [`feature/tsff-pr`](https://github.com/isarrider/gpstest/tree/feature/tsff-pr) | 🟡 open | – |
| [#891](https://github.com/barbeau/gpstest/pull/891) | Gradle 9.9, Android Gradle Plugin 9.5, KSP instead of kapt | [`feature/gradle-9`](https://github.com/isarrider/gpstest/tree/feature/gradle-9) | 🟢 merged | after 3.11.0 |
| [#890](https://github.com/barbeau/gpstest/pull/890) | Status screen: "By satellite" layout (grouped by constellation, one row per satellite). The CLA check stays red: 9 early commits have "Claude" as author; a squash merge (as for #864 and #871) gives one commit by isarrider | [`feature/status-layout-toggle`](https://github.com/isarrider/gpstest/tree/feature/status-layout-toggle) | 🟡 open | – |
| [#871](https://github.com/barbeau/gpstest/pull/871) | GPS times more than 5 days in the future are invalid | – | 🟢 merged | 3.11.0 |
| [#864](https://github.com/barbeau/gpstest/pull/864) | Galileo OSNMA navigation message authentication, see [OSNMA.md](OSNMA.md) | [`feature/galileo-osnma`](https://github.com/isarrider/gpstest/tree/feature/galileo-osnma) | 🟢 merged | 3.11.0 |

UI changes need before/after screenshots in light and dark theme (upstream AGENTS.md, #901). #899 is stacked on #894: it also shows #894's commits until that one is merged; review fixes of the lower PR are merged into the upper one. When a PR is merged, its row moves to 🟢 here and the feature's row above is removed. The [Upstream reviews workflow](https://github.com/isarrider/gpstest/actions/workflows/upstream-reviews.yml) shows the current checks and review threads of all of them.

The branches build on each other where they need to: the Status, TSFF, EGNOS, constellation order and Signals branches started from the OSNMA branch of that time, as they show OSNMA marks; `feature/sats-in-view` builds on `feature/status-redesign`, `feature/signal-history` on `feature/signal-overview`, the GPX branches and `feature/background-switch` on `feature/gpx-track`, and the Track screen branches on `feature/track-units`. `feature/track-card-order`, `feature/track-speed-distribution` and `feature/track-speed-bars` start from `all-features`, as they arrange cards from several track branches. `feature/status-layout-dialog` also starts from `all-features`, as it changes the sort dialog the Status branches share, and so do `feature/self-update`, as it builds on the fork's CI workflow and Settings, and `feature/update-drawer-item` and `feature/update-dot`, which add its side menu entry and the dot. The capability branches, `fork/…` (fork-only differences), `fix/…` (fixes, e.g. from reviews) and `docs/…` branches also start from `all-features`; `merge/…` branches bring review fixes of the upstream PR branches into `all-features`. The other branches start from upstream `master`. `feature/galileo-osnma` was the branch of [#864](https://github.com/barbeau/gpstest/pull/864); upstream merged it as one squashed commit with the same content, so it is no longer needed.

To see the exact difference against upstream: [compare barbeau:master...isarrider:all-features](https://github.com/barbeau/gpstest/compare/master...isarrider:gpstest:all-features).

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
