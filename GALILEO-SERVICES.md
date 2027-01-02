# Signal check

Fork only. What the app finds out about the signals beyond the position: whether they're genuine, whether they're corrected, what else they carry, and how well they're received. The Galileo and warnings rows need a phone that delivers Galileo I/NAV messages (as for [OSNMA](OSNMA.md)) and OSNMA turned on in Settings; the cross-check and SBAS rows work on every phone.

- The **short card** on the Status screen shows one line per topic. Problems turn red and move to the top: a failed OSNMA check, a position that differs, an orbit jump, a cross-check with two differences, or an emergency warning. Lines that don't apply are left out, e.g. SBAS without an SBAS satellite in view; the other systems only show up if something is wrong with them, and the cross-check only if it's a problem. Code: `library/…/signalcheck/SignalCheckSummary.kt`.
- The **Signal check screen** (tap on the card, or in the side menu) starts with one answer, e.g. "No problem found", and a row per topic with its result. A tap on a row opens the details; back returns. GNSS keeps running while it's open. Code: `library/…/signalcheck/SignalCheckOverview.kt` (which answer, which color), `GPSTest/…/ui/signalcheck/SignalCheckScreen.kt`.

| The answer | When |
| --- | --- |
| 🔴 Problem found | a check found a problem with the signals; it names which |
| 🔴 Emergency warning received | the signals are fine, but there's a public warning |
| 🟢 No problem found | no problem, and OSNMA verified at least one satellite |
| ⚪ Not verified yet | no problem so far, but nothing is verified |
| ⚪ Only a few checks possible | no Galileo pages, or OSNMA is turned off; the rows below still show what the other checks found |

| Row | Details | Answers |
| --- | --- | --- |
| Galileo | [Received, repaired, verified, position and time](#the-galileo-screen) | Is the orbit data of the satellites signed by Galileo? Do the phone's position and clock fit the verified satellites? |
| Other systems | [GPS and BeiDou](#other-systems) | Does anything contradict? These systems can't be verified |
| Cross-check | [Position, movement, altitude and time](#cross-check) | Does GNSS fit what the phone knows without satellites? |
| Correction (SBAS) | [SBAS](SBAS.md) | Does the phone receive EGNOS, WAAS or another system, use it, and where do the satellites stand? |
| Emergency warnings | Galileo services | Is there a public warning (EWSS)? Is Galileo answering emergency beacons (SAR)? |

The Galileo row is green when satellites are verified, position and clock fit and most pages arrive, and yellow when many pages are missing (less than 80 %), also while satellites are verified. Many pages or repairs alone don't make it green.

## The Galileo screen

Orbit data goes through three steps, and the fourth uses the result to check position and time. The screen shows them in this order, below one answer ("Position and time checked"). So it's visible that the repair is what makes some satellites verifiable, and that position and time can only be trusted because of them. Code: `GPSTest/…/ui/status/GalileoCards.kt`, `OsnmaCard.kt`, `OrbitRepair.kt`, `PositionAndTimeCard.kt`.

| Card | Shows |
| --- | --- |
| 1 Received | share of the pages that arrived, per satellite and over 30 minutes, see [Page reception](#page-reception) |
| 2 Repaired | orbit data blocks received, rebuilt or missing, and repaired keys, see [Repaired reception](#repaired-reception) |
| 3 Verified | satellites verified with [OSNMA](OSNMA.md), with and without step 2, and which ones. While nothing is verified, the progress of the root key; failed satellites and warnings only if there are any |
| 4 Position and time | the phone's position compared with one from the satellites of step 3 only, UTC from Galileo, and how far off the phone's clock is |
| Technical details | which satellite verified which, keys, tags, pages, timing and the latest events, each with a line that says what it means |
| What does this mean? | pages, repair, OSNMA, root key and the limits in plain words |

All cards are open at first and fold with a tap on their title. The app remembers which are folded, also after it was closed.

## Seals for position and time

On the Status screen, the latitude and the time have a seal. A tap on it opens the Galileo screen. Without OSNMA, or on phones without Galileo pages, there's none. Code: `library/…/signalcheck/VerifiedSeal.kt`.

| Seal | Position | Time |
| --- | --- | --- |
| 🟢 checked with Galileo | at least 4 verified satellites, and the position calculated from them matches | the time of the fix is within 3 s of the time from verified data |
| ⚪ not checked (yet) | one of these is missing | no verified time yet |
| 🔴 doesn't fit | the position differs | the time differs by more |

Both green seals also need a trusted time from the network within 15 s of Galileo's, and no satellite that failed the check in the last 10 minutes. The time of the fix is judged, not the phone's clock: if only the clock is wrong, the seal stays green and step 4 says so.

**Checked doesn't mean proven.** OSNMA proves where the data comes from, not how far away the satellite is. Someone who records all genuine signals and sends them again right away gets a green seal, too.

## Emergency warnings and rescue replies

Every I/NAV page on E1-B has a 22-bit field for two services (Galileo OS SIS ICD issue 2.3, sections 4.3.8, 5.3 and 5.4). Code: `library/…/galservices/`.

| | Rescue reply (short RLM) | Emergency warning (EWSS) |
| --- | --- | --- |
| Tells | an emergency beacon that its distress call was received | the public about a danger, in the Common Alert Message Format (CAMF) |
| Pages in a row | 4 (8 s) | 8 (16 s) |
| Recognized by | message code 0001 (acknowledgement) or 1111 (test) | message code 0101 |
| Checked by | page CRC and one check bit | page CRC and 20 check bits |

- **Beacon IDs are never shown, logged or saved.** They can identify the owner of a beacon. To count different beacons, the app keeps a number that is different in every session.
- **Warnings are marked "not verified".** The OSNMA tags this app checks cover the navigation data, not this field.
- The warning service hasn't officially started (December 2026), so usually nothing is received. **Don't rely on this app for warnings.**
- Hazard names and instructions follow CAMF issue 1.1, in short, own words. Issue 1.2 is in force and still has to be compared. Instructions are only shown for the international list, version 1; otherwise the card shows the codes.
- Whether you are in the area is only said when it's certain: inside the shorter half-axis or outside the longer one. In between it says "may be".

Tested with recorded logs of three phones: 41 complete rescue replies, all with the right check bit (38 tests, 3 acknowledgements). There's no recording of a real warning, so that part is only tested with messages built after the specification.

## Page reception

Each satellite sends a page every 2 seconds, so the app knows how many to expect. The card *1 Received* shows the share that arrived in the last 5 minutes, in all and per satellite. In recorded logs (5-minute windows):

| Phone | Pages received |
| --- | --- |
| Pixel 8 Pro | 6 to 35 % in October, 64 to 96 % with a good view of the sky in December |
| Pixel 10 Pro XL | 14 to 83 % |
| Pixel 11 Pro | 33 to 74 % |

A satellite close to the horizon counts as well, so 100 % isn't to be expected.

The chart below shows each of the last 30 minutes. A line under the bars marks the minutes with the screen off, a dot those in which the phone was moving (at least 0.7 m/s for most of the minute), so it's easy to see when the phone loses pages. Screen and movement are noted every second, also while no page arrives. A minute without any page counts as 0 %, and the chart and the share keep running in that time. After 10 minutes without any page the chart starts over.

**Walking costs nearly all pages.** From one walk with a Pixel 8 Pro in December, with the phone partly in the hand and partly put away:

| | Standing | Walking |
| --- | --- | --- |
| Galileo pages received | 19 % (194 of 1,015) | 0.2 % (3 of 1,540) |
| The same with a good signal (36 to 40 dB-Hz) | 57 % | 0 % |

The position isn't affected, as it doesn't need the data all the time. So when most of the last 5 minutes were spent moving, the card says that instead of its usual hint. Whether a screen that's off costs pages by itself isn't settled: in that log the chip kept running at full power, but the signal was about 6 dB weaker.

## Position check

Calculates a position from the raw measurements of Galileo satellites whose orbit data OSNMA authenticated, and compares it with the phone's. Code: `library/…/orbit/PositionCheck.kt`.

- Needs four such satellites measured at the same time.
- Corrects the satellite clocks, the rotation of the Earth and the delay in the troposphere. The ionosphere (1 to 10 m) isn't modelled.
- "Differs" appears only if the distance is more than five times the expected error plus 50 m.
- It's a strong hint, but no proof: OSNMA verifies the data, not the measured distances. Genuine signals repeated with a delay would pass.
- Only differences are shown, never the position.

Tested with calculated measurements and with real ones: two minutes of raw measurements of a Pixel 8 Pro standing still, once per second, with all received orbit data (also unverified). The distance to the phone's own position:

| System | Comparisons | Match | Median | Largest |
| --- | --- | --- | --- | --- |
| Galileo (4 to 5 satellites) | 109 | all | 19 m | 116 m |
| GPS | 113 | all | 14 m | – |
| BeiDou | 111 | all | 7 m | – |

For the position check only Galileo counts, and only satellites whose data OSNMA verified: at least four at once, which takes some minutes.

## Other systems

GPS and BeiDou don't sign the data of their open signals, so nobody can verify them. These checks only look for contradictions. They also work on phones without Galileo pages. Code: `library/…/orbit/SystemPositions.kt`, `library/…/signalcheck/SignalStrengthCheck.kt`, `GPSTest/…/ui/status/OtherSystemsCards.kt`.

| Check | A problem or a hint |
| --- | --- |
| **Position by system**: one position from GPS alone and one from BeiDou alone, compared with the one from verified Galileo satellites, or with the phone's as long as there's none | 🔴 if one differs (limit as above) in every comparison for 30 seconds. Whoever forges only GPS, the usual case, moves only that one |
| [Orbit data check](#orbit-data-check) | 🔴 if new data doesn't continue the previous one |
| **Signal strength**: the receiver's gain (AGC) compared with its median in the first minute | 🟡 if it's more than 10 dB lower for 20 seconds: something strong is on the frequency |
| **Signal strength**: how much the satellites differ (standard deviation of C/N0 of at least 8 GPS and Galileo satellites) | 🟡 if it's less than 1.5 dB for 20 seconds with an average of at least 30 dB-Hz: a single transmitter sends all of them equally strong |

The strength is never a problem by itself, only a hint. GPS uses L1 C/A, BeiDou B1I of its MEO and IGSO satellites. GLONASS isn't used: its orbit data has another form.

Replayed logs of a Pixel 8 Pro (all received orbit data, incl. unverified Galileo data):

| | Result |
| --- | --- |
| GPS alone | 645 comparisons, all match; median 8 to 24 m, largest 241 m |
| BeiDou alone | 580 comparisons, all match; median 7 to 21 m, largest 135 m |
| Gain | at most 4.2 dB below its usual value |
| Differences in strength | never below 3 dB |

No log contains forged signals or interference, so whether these are found is only tested with calculated data.

## Cross-check

Forged signals change what GNSS says, but not the Wi-Fi networks around, the motion sensors, the air pressure or the time on the internet. These comparisons work on every phone, also without navigation messages. The idea is from upstream's [#231](https://github.com/barbeau/gpstest/issues/231). Code: `library/…/signalcheck/CrossCheck.kt`, `library/…/data/CrossCheckRepository.kt`, `GPSTest/…/ui/status/CrossCheckCards.kt`.

| Card | Compared with | Differs if | Harmless reasons | Needs |
| --- | --- | --- | --- | --- |
| **Position** | Wi-Fi and cell towers (Android's network provider, every 20 s) | at least 500 m apart, and more than three times both accuracies plus 10 s of driving, in three comparisons in a row over 40 s | a router that moved house, the Wi-Fi in a train | a network, and location accuracy turned on in the phone's settings |
| **Movement** | acceleration sensor | GNSS is clearly faster than 3 m/s for 40 s while the phone lies perfectly still (acceleration varies by less than 0.05 m/s² in every second) | a very smooth ride | the sensor |
| **Altitude** | barometer, only the change within up to 5 minutes | at least 50 m apart (or 4 times the vertical accuracy) for 30 s, plus a tenth of the change. Not above 90 m/s, as a plane's cabin has its own pressure | tunnels, cable cars, poor reception | a barometer, otherwise there's no card |
| **Time** | the time Android got from the internet (`SystemClock.currentNetworkTimeClock()`) | more than 5 s apart for 30 s. Android asks only about once a day and counts on by itself | – | an internet connection once after a restart |

One difference is a hint (🟡 in this row, the answer at the top stays as it is). Two at the same time are a problem (🔴, also in the short card on the Status screen). What isn't available doesn't count. That everything fits is no proof: a forger who sends the right place and time isn't noticed.

GNSS that stands while the phone is shaken is no contradiction: that's what holding it looks like. The phone's own clock is compared with authenticated Galileo time on the [Galileo screen](#verified-time), so it's not repeated here.

What it's tested with:

| | Result |
| --- | --- |
| Altitude, on a recorded walk with a Pixel 8 Pro | 611 comparisons, all fit; median 3 m apart, at most 10 m |
| Position, movement and time | only with calculated data so far: no earlier recording contains the other source. The log file has it from now on (`CROSS_CHECK`) |

The app sends nothing itself. Android's network provider may ask its own service (Google's on most phones) which place belongs to the networks around, as it does for every app that asks for a position. All of it runs only while GNSS is running.

## Notifications

Code: `library/…/signalcheck/SignalAlertMonitor.kt`. Also in the background, while GPSTest runs there. The switch "Notify me about serious problems" in the OSNMA settings turns them off, together with the one for failed OSNMA checks.

| Notification | When | Not |
| --- | --- | --- |
| Your position may be wrong | "Differs" in every comparison for 30 seconds | again before the position matched for a minute |
| Emergency warning | an alert or update for an area the user may be in (or without a position) | for tests, an all-clear, other areas, or a repetition |

## Verified time

The difference between Galileo time and UTC (word type 6) is authenticated by OSNMA with ADKD 4. The card shows UTC from it, and how far the phone's clock is ahead. 
The difference includes the time from the end of a page until the app gets it. In logs of a Pixel 8 Pro, it's 1.0 to 1.1 s compared with the time in the NMEA sentences, so the app only warns from 3 s on. The same logs show what it's good for: the phone's clock really was 3 s fast one night, and right again the next morning.

## Orbit data check

New orbit data of a satellite must continue the orbit and clock of the data before. The app decodes the broadcast orbits of Galileo (I/NAV), GPS (L1 C/A) and BeiDou (D1) and compares both at the moment of the change. More than 50 m counts as a jump. Code: `library/…/orbit/`.

In the recorded logs the largest difference is below 0.6 m. All 23 satellites decoded from a log of the Pixel 8 Pro were above the horizon at the place of the recording.

Phones deliver the words of GPS messages in three ways, all of which are read:

| Phone | Words after a word that ends with 1 |
| --- | --- |
| Pixel 10 Pro XL | as sent: data bits inverted |
| Pixel 11 Pro | data bits restored, parity bits as sent |
| Pixel 8 Pro | the whole word incl. its parity bits turned over |

The Pixel 8 Pro also fills BeiDou words it didn't receive with `0x0BADC0DE`. Such messages fail the parity check and are ignored.

## Repaired reception

OSNMA makes up for missing pages with the methods of the upstream PRs [#906](https://github.com/barbeau/gpstest/pull/906) and [#907](https://github.com/barbeau/gpstest/pull/907). These were written by Harvester57 for GPSTest. #906 is in upstream since 1 January 2027; #907 is still open, but this fork already includes it, because it's a good feature.

**With and without repair.** The card *3 Verified* compares both on the same signals: a second OSNMA engine without the repairs gets every page as well, from the first one on and with the same stored and built-in keys. It shows the satellites verified by each, which ones are only verified with repair, and how long each took to verify the first one. Its results are never used for anything else. A stored key may come from an earlier session with repair, so the difference is rather too small than too large. It takes about 60 ms of computing time for a 31-minute log on a PC. Code: `library/…/osnma/RepairComparison.kt`.

**What can be repaired**

| Lost | How much can be made up for |
| --- | --- |
| Orbit and clock data | any 4 of the 8 blocks are enough: 4 with the data (word types 1 to 4) and 4 for the repair (17 to 20, Reed-Solomon) |
| Number of a root key part | worked out from the parts before and after it; the part itself has to arrive |
| Piece of a TESLA key | up to 16 bits, by trying all 65,536 values |
| End of the root key message | not needed, it's only filler |

It can't make up for a satellite with fewer than 4 blocks, or for the tags.

**How long a block takes.** Each block is one page, so 2 seconds. Measured in a recording of all satellites (`16_AUG_2023_GST_05_00_01_8min.csv`), which has every page:

| Block | Second of the 30 s subframe | Comes again after |
| --- | --- | --- |
| Data 2 and 4 (word types 2, 4) | 0, 2 | 30 s |
| Data 1 and 3 (word types 1, 3) | 20, 22 | 30 s |
| Repair (17 to 20) | 10, 12: two of the four, the other two in the next subframe | 60 s |

So without any loss, a complete set takes 14 to 32 seconds, depending on when the phone starts to listen, and 14 to 22 seconds with the repair blocks. A lost data block comes again 30 seconds later; often a repair block arrives sooner.

**What more would help.** Replaying logs with complete orbit data from the start (`orbit known`) shows the most that any further repair could bring. OSNMA also needs word type 5 (health and signal delays), which comes every 30 s and has no repair data. Most of the gain is from that word:

| Log | Satellites verified now | With complete orbit data | Time verified, summed over the satellites |
| --- | --- | --- | --- |
| Pixel 10 Pro XL, November | 6 | 8 | 10,598 s → 18,560 s |
| Pixel 11 Pro, November | 4 | 4 | 4,066 s → 4,458 s |
| Pixel 8 Pro, 29 December, 2 minutes | 0 | 4 | 0 s → 96 s |
| Pixel 8 Pro, 30 December, night | 5 | 6 | 300 s → 504 s |
| Pixel 8 Pro, 30 December, noon | 5 | 6 | 632 s → 1,146 s |
| Pixel 8 Pro, October | 0 | 0 | none: no tags could be checked |

- **Older words** than the tag's cut-off point (COP) are used too: if the tag matches, it's the data the tag is for, as it was received before the key was published, so it can't have been made to match. A mismatch only means the satellite sends newer data by now and isn't counted as a failure. On the Pixel 10 Pro XL this verifies E02 and adds time verified, on the other logs it changes nothing. Shown as *Older orbit data* under 2 Repaired. Code: `OsnmaEngine.verifyTagFor`, offered upstream too.
- **Incomplete tags** count with the bits that arrived. A tag has 40 bits plus 16 bits that say what it's for, spread over 2 or 3 pages. If one of these pages is lost, the received bits are still compared, at least 20 of them, the length of the shortest tags OSNMA allows. Only they are added up, and a satellite still needs 40 bits in total, so forging isn't any easier; nothing is guessed. If the 16 bits were lost, the tag is only used where its place says that it's for the sending satellite. It brings little: 17 more tags next to 261 on the Pixel 10 Pro XL, 10 next to 134 on the Pixel 11 Pro and 2 next to 31 on the Pixel 8 Pro (noon), all of them matching, but no further satellite. Shown as *Incomplete check codes* under 2 Repaired. Code: `OsnmaEngine.processMack` and `verifyTagFor`.
- **Two versions of the data side by side.** When a satellite changes to new orbit data, tags for the previous data still arrive for more than 5 minutes (Slow MAC). They used to undo what was verified of the new data. Now both are kept, which makes satellites count as verified for 10 % longer on the Pixel 10 Pro XL and 2 % on the Pixel 11 Pro. Code: `OsnmaEngine.AuthRecords`.
- **Using words that arrive later** wouldn't be safe: the key is public by then, so a forger could look for data that matches the tag.

**Error correction at other levels.**

| Level | Correction | Who applies it |
| --- | --- | --- |
| Page (2 s) | convolutional code with interleaving; a CRC finds what's left | the GNSS chip; an app only gets the result |
| Orbit data (4 of the 15 pages of a subframe) | Reed-Solomon | the app |
| Root key and TESLA key parts | see the table above | the app |
| Subframe as a whole, tags | none | – |

**Orbit data.** The card *2 Repaired* shows the 8 blocks of each satellite received in the last 5 minutes: received, rebuilt or missing. Satellites repeat their data all the time, so most lost blocks arrive later anyway, and the repair mainly saves the wait. That's why the card doesn't just count rebuilt blocks, but how much earlier data sets were complete, and how many blocks never arrived. Code: `library/…/osnma/OrbitRepairTracker.kt`. In recorded logs:

| Log | Complete earlier | Blocks never received | Of these rebuilt |
| --- | --- | --- | --- |
| Pixel 8 Pro (October) | 7 of 12 sets, typically by 50 s | 5 of 48 | 1 |
| Pixel 8 Pro (2 minutes, December) | 1 of 5 sets, by 20 s | 0 of 20 | – |
| Pixel 10 Pro XL | 21 of 28 sets, typically by 12 s | 13 of 112 | 1 |
| Pixel 11 Pro | 7 of 11 sets, typically by 12 s | 3 of 44 | 0 |
| POCO M4 Pro 5G | 3 of 6 sets, typically by 20 s | 5 of 24 | 2 |

Below, the card counts the other repairs: root key parts whose number was missing, root keys verified without their last part, and TESLA keys completed by trying all possible values.

With the built-in root key, as in normal use:

| Log | Satellites verified without / with | First one after |
| --- | --- | --- |
| Pixel 11 Pro | 4 / 4 | 132 s, no difference |
| Pixel 10 Pro XL | 5 / 6 | 102 s, no difference |
| Pixel 8 Pro (October), POCO M4 Pro 5G | 0 / 0 | – |

Without any stored or built-in key, i.e. from the signal alone:

| Log | Satellites verified without / with | What helped |
| --- | --- | --- |
| Pixel 11 Pro | 0 / 4 | root key parts whose number was lost |
| Pixel 10 Pro XL | 5 / 6 | data words from the error correction data |
| Pixel 8 Pro (October) | 0 / 0 | 12 words repaired, one more part of the root key |
| Pixel 8 Pro (2 minutes, December) | 0 / 0 | 2 words repaired, too short for more |

The fork also fixes a crash of these PRs: after an OSNMA alert, root key parts were moved while going through them.

## Log file

With **Galileo OSNMA and Signal check** turned on under Settings → Logging and Output → Log file, the log file contains the results of all checks every 30 seconds, new warnings right away, and the [known issues](OSNMA.md#known-android-issues-screen) whenever a state changes. So a log alone shows what the app showed. Fields that aren't known are empty. Code: `library/…/signalcheck/SignalCheckCsvLog.kt`.

```
GALILEO_PAGES,UnixTimeMillis,Percent5Min,ReceivedOfExpectedPerSatellite,PercentLastMinute,ScreenOffLastMinute,MovingLastMinute
RESCUE_REPLIES,UnixTimeMillis,Tests,Acknowledgements,Other,BeaconsAnswered
EWSS_WARNING,UnixTimeMillis,Satellites,CamfHex
POSITION_CHECK,UnixTimeMillis,Result,Satellites,DistanceMeters,HeightDifferenceMeters,ExpectedErrorMeters
SYSTEM_POSITIONS,UnixTimeMillis,ComparedWith,GpsResult,GpsSatellites,GpsDistanceMeters,BeiDouResult,BeiDouSatellites,BeiDouDistanceMeters
SIGNAL_STRENGTH,UnixTimeMillis,GainChangeDb,SpreadDb,Satellites,StrongSignal,TooEven
CROSS_CHECK,UnixTimeMillis,PositionResult,PositionDistanceMeters,GnssAccuracyMeters,NetworkAccuracyMeters,MovementResult,GnssSpeedMps,ShakeMps2,AltitudeResult,GnssChangeMeters,BarometerChangeMeters,AltitudeSeconds,TimeResult,GnssMinusInternetMillis
ORBIT_CHECK,UnixTimeMillis,Galileo,Gps,BeiDou,Comparisons,LargestMeters,JumpsOrbitAndClockMeters
OSNMA_REPAIRS,UnixTimeMillis,Words,RootKeyParts,TeslaKeys,RootKeysWithoutPadding,BytesDropped,VerifiedThanksTo
REPAIR_COMPARISON,UnixTimeMillis,VerifiedWithRepair,VerifiedWithoutRepair,FirstWithRepairSeconds,FirstWithoutRepairSeconds
ORBIT_REPAIR,UnixTimeMillis,DataSets,CompleteEarlier,TypicalSecondsEarlier,OnlyByRepair,BlocksNotReceived,BlocksRebuilt
VERIFIED_TIME,UnixTimeMillis,UtcMillis,PhoneClockAheadMillis
KNOWN_ISSUE,UnixTimeMillis,Issue,State,Checked,Found
```

These records contain neither positions nor beacon IDs. The log as a whole does contain positions if location, NMEA or raw measurements are logged too.

## Screenshots from CI

`SignalCheckScreenshotTest` draws the card and the screen with made-up data on an emulator, in the light and dark theme. The run's artifact `screenshots` has the pictures.
