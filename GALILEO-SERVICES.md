# Signal check

Fork only. What the app finds out about the signals beyond the position: whether they're genuine, whether they're corrected, what else they carry, and how well they're received. Most of it needs a phone that delivers Galileo I/NAV messages (as for [OSNMA](OSNMA.md)) and OSNMA turned on in Settings.

- The **short card** on the Status screen shows one line per topic. Problems turn red and move to the top: a failed OSNMA check, a position that differs, an orbit jump, or an emergency warning. Lines that don't apply are left out, e.g. SBAS without an SBAS satellite in view. Code: `library/…/signalcheck/SignalCheckSummary.kt`.
- The **Signal check screen** (tap on the card, or in the side menu) has the details, ordered by question. GNSS keeps running while it's open. Code: `GPSTest/…/ui/signalcheck/`.

| Question | Card | Answers |
| --- | --- | --- |
| Is the signal genuine? | [Galileo OSNMA](OSNMA.md) | Is the orbit data of the satellites signed by Galileo? |
| | Position check | Does the phone's position fit the verified satellites? |
| | Time and orbits | Is the phone's clock right, and does new orbit data fit the previous one? |
| Is it corrected? | [SBAS](SBAS.md) | Does the phone receive EGNOS, WAAS or another system, and use it? |
| What else does Galileo send? | Galileo services | Is there a public warning (EWSS)? Is Galileo answering emergency beacons (SAR)? |
| How good is the reception? | Galileo pages | How many pages arrive, over time and per satellite, and what could be made up for? |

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

Each satellite sends a page every 2 seconds, so the app knows how many to expect. The card shows the share that arrived in the last 5 minutes, in all and per satellite. In recorded logs (5-minute windows):

| Phone | Pages received |
| --- | --- |
| Pixel 8 Pro | 6 to 35 % |
| Pixel 10 Pro XL | 14 to 83 % |
| Pixel 11 Pro | 33 to 74 % |

A satellite close to the horizon counts as well, so 100 % isn't to be expected.

The chart below shows each of the last 30 minutes. A line under the bars marks the minutes with the screen off, so it's easy to see whether the phone then loses more pages. A minute without any page counts as 0 %; after 10 minutes without pages the chart starts over.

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

In the app only Galileo counts, and only satellites whose data OSNMA verified: at least four at once, which takes some minutes.

## Notifications

Code: `library/…/signalcheck/SignalAlertMonitor.kt`. Also in the background, while GPSTest runs there. The switch "Notify me about serious problems" in the OSNMA settings turns them off, together with the one for failed OSNMA checks.

| Notification | When | Not |
| --- | --- | --- |
| Your position may be wrong | "Differs" in every comparison for 30 seconds | again before the position matched for a minute |
| Emergency warning | an alert or update for an area the user may be in (or without a position) | for tests, an all-clear, other areas, or a repetition |

## Verified time

The difference between Galileo time and UTC (word type 6) is authenticated by OSNMA with ADKD 4. The card shows UTC from it, and how far the phone's clock is ahead. The time a page needs until the app gets it, some tenths of a second, is part of that.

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

Always shown on the Signal check screen, also with zeros, and as a line of the short card. These repairs were written by Harvester57 for GPSTest; this fork includes them already, before upstream does, because it's a good feature. The card shows what the methods of the upstream PRs [#906](https://github.com/barbeau/gpstest/pull/906) and [#907](https://github.com/barbeau/gpstest/pull/907) by Harvester57 achieve: data words calculated from the Reed-Solomon error correction data, root key parts whose number was missing, and TESLA keys completed by trying all possible values. It also names the satellites that could be verified thanks to repaired words. The PRs themselves only count this for their tests.

What they changed in recorded logs, starting without a stored root key:

| Log | Satellites verified without / with | What helped |
| --- | --- | --- |
| Pixel 11 Pro | 0 / 4 | root key parts whose number was lost |
| Pixel 10 Pro XL | 5 / 6 | data words from the error correction data |
| Pixel 8 Pro (October) | 0 / 0 | 12 words repaired, one more part of the root key |
| Pixel 8 Pro (2 minutes, December) | 0 / 0 | 2 words repaired, too short for more |

The fork also fixes a crash of these PRs: after an OSNMA alert, root key parts were moved while going through them.

## Log file

With **Galileo OSNMA and Signal check** turned on under Settings → file output, the CSV log contains the results of all checks every 30 seconds, new warnings right away, and the [known issues](OSNMA.md#known-android-issues-screen) whenever a state changes. So a log alone shows what the app showed. Fields that aren't known are empty. Code: `library/…/signalcheck/SignalCheckCsvLog.kt`.

```
GALILEO_PAGES,UnixTimeMillis,Percent5Min,ReceivedOfExpectedPerSatellite,PercentLastMinute,ScreenOffLastMinute
RESCUE_REPLIES,UnixTimeMillis,Tests,Acknowledgements,Other,BeaconsAnswered
EWSS_WARNING,UnixTimeMillis,Satellites,CamfHex
POSITION_CHECK,UnixTimeMillis,Result,Satellites,DistanceMeters,HeightDifferenceMeters,ExpectedErrorMeters
ORBIT_CHECK,UnixTimeMillis,Galileo,Gps,BeiDou,Comparisons,LargestMeters,JumpsOrbitAndClockMeters
OSNMA_REPAIRS,UnixTimeMillis,Words,RootKeyParts,TeslaKeys,RootKeysWithoutPadding,BytesDropped,VerifiedThanksTo
REPAIR_COMPARISON,UnixTimeMillis,VerifiedWithRepair,VerifiedWithoutRepair,FirstWithRepairSeconds,FirstWithoutRepairSeconds
VERIFIED_TIME,UnixTimeMillis,UtcMillis,PhoneClockAheadMillis
KNOWN_ISSUE,UnixTimeMillis,Issue,State,Checked,Found
```

These records contain neither positions nor beacon IDs. The log as a whole does contain positions if location, NMEA or raw measurements are logged too.

## Screenshots from CI

`SignalCheckScreenshotTest` draws the card and the screen with made-up data on an emulator, in the light and dark theme. The run's artifact `screenshots` has the pictures.
