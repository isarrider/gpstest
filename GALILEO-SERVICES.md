# Galileo services, position check, verified time and orbit check

Fork only. These cards and rows on the Status screen read more from the navigation messages the phone delivers. They need a phone that delivers Galileo I/NAV messages (as for [OSNMA](OSNMA.md)) and OSNMA turned on in Settings.

| What | Where | Answers |
| --- | --- | --- |
| Emergency warnings (EWSS) | Galileo services card | Is there a public warning on air? |
| Rescue replies (SAR) | Galileo services card | Is Galileo answering emergency beacons? |
| Page reception | Galileo services card | How many of the Galileo pages does the phone receive? |
| Position check | Position check card | Does the phone's position fit the verified satellites? |
| Repaired reception | OSNMA card | What could be made up for although pages were missing? |
| Verified time | OSNMA card | What time does Galileo send, and is the phone's clock right? |
| Orbit data check | OSNMA card | Does new orbit data fit the previous one? |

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

## Position check

Calculates a position from the raw measurements of Galileo satellites whose orbit data OSNMA authenticated, and compares it with the phone's. Code: `library/…/orbit/PositionCheck.kt`.

- Needs four such satellites measured at the same time.
- Corrects the satellite clocks, the rotation of the Earth and the delay in the troposphere. The ionosphere (1 to 10 m) isn't modelled.
- "Differs" appears only if the distance is more than five times the expected error plus 50 m.
- It's a strong hint, but no proof: OSNMA verifies the data, not the measured distances. Genuine signals repeated with a delay would pass.
- Only differences are shown, never the position.

Tested with calculated measurements. **Not yet tested with real ones**, as no recorded log contains raw measurements.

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

Shows what the methods of the upstream PRs [#906](https://github.com/barbeau/gpstest/pull/906) and [#907](https://github.com/barbeau/gpstest/pull/907) by Harvester57 achieve: data words calculated from the Reed-Solomon error correction data, root key parts whose number was missing, and TESLA keys completed by trying all possible values. It also names the satellites that could be verified thanks to repaired words. The PRs themselves only count this for their tests.
