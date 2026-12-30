# SBAS (EGNOS, WAAS, MSAS and others)

SBAS (Satellite Based Augmentation Systems) are regional systems whose geostationary satellites
(GEOs) broadcast corrections and integrity data for GPS (and GLONASS) on the GPS L1 frequency:
EGNOS in Europe, WAAS in North America, MSAS in Japan, GAGAN in India, and others. GPSTest shows
them on the screen **Correction (SBAS)** of the [Signal check](GALILEO-SERVICES.md). EGNOS, Europe's SBAS, has an extra: its messages
can also come from the internet (EDAS, below).

## On the device

The screen works on every phone, without any setup and without SBAS messages:

- **One answer**: whether the phone uses SBAS for the position, receives it without using it, or
  doesn't receive it. If there's SBAS data (below), it also says how many satellites are corrected.
  Android only tells that a satellite is used, not how much it helps, and SBAS can't be switched
  off, so the app makes no claim about accuracy.
  If none is received for 3 minutes although there's a position, it says that some phones never
  report these satellites. That's how it is on a Pixel 8 Pro with Android 17: none in 11 logs.
- **Where to look**: the satellites (GEOs) of every system the phone receives, or got messages
  from, and of the system made for the place, so there's something to look for while none is
  received. For each: PRN, name and orbital position, the direction and height in the sky (e.g.
  "SSE, 30° up"), and C/N0 with use in the fix, or "Not received"; "test (MT 0)" if its messages
  from the phone say "don't use".
- **Used over time**: the last 30 minutes, one block per minute. The darkest blocks are minutes in
  which the app wasn't listening.
- **Technical details**: which messages the phone delivers, and the SBAS data decoded from them or
  from EDAS (see below), each value with a line that says what it means.
- **What does this mean?**: SBAS in plain words.

All cards are open at first and fold with a tap on their title. The app remembers which are folded.

### Direction and share of the time

- A GEO turns with the Earth, so its direction only depends on the place. `GeoDirection` calculates
  it from the orbital position and the phone's position, also for GEOs that aren't received. The
  Earth is taken as a sphere, which is good for a few tenths of a degree; older GEOs also swing by
  some degrees a day. North is true north. The position isn't logged or sent for it.
- `SbasRegions` has rough boxes around the service areas of EGNOS, WAAS, MSAS, GAGAN, KASS, BDSBAS
  and SouthPAN. They only decide what's listed while nothing is received.
- `SbasUsage` counts the satellite updates (usually one per second) with a position, and those in
  which the position used an SBAS satellite. Time without a position doesn't count. A block is
  "used" if that was so for at least half of the minute.

The satellite details of the SBAS groups (tap the satellite) show the same name and position.

### SBAS GEOs

GPSTest assigns SBAS PRNs to systems, and names the GEOs, from the US government's
[L1 C/A PRN Code Assignments](https://www.gps.gov/technical/prn-codes), January 2026 edition
([PDF](https://www.gps.gov/sites/default/files/2026-02/L1CA-PRN-code-assignments-2026-Jan_2.pdf)),
in `SbasSatellites`. The list changes about once a year; to update, replace the table there with
PRNs 120-158 of the newest edition.

| PRN | System | Satellite | Position |
|-----|--------|-----------|----------|
| 120 | ANGA (ASECNA) | not named yet | 20° W–55° E |
| 121 | EGNOS | Eutelsat 5WB | 5° W |
| 122 | SouthPAN | Inmarsat 4F2 | 143.5° E |
| 123 | EGNOS | Astra 5B | 31.5° E |
| 124 | SouthPAN | Inmarsat 4F1 | 178° E |
| 125 | SDCM | Luch-5B | 16° W |
| 127 | GAGAN | GSAT-8 | 55° E |
| 128 | GAGAN | GSAT-10 | 83° E |
| 129 | MSAS | QZS-6 | 90.5° E |
| 130 | BDSBAS ("SNAS" in GPSTest) | BDSBAS G1 | 140° E |
| 131 | WAAS | Eutelsat 117 West B | 117° W |
| 132 | GAGAN | GSAT-15 | 93.5° E |
| 133 | WAAS | SES-15 | 129° W |
| 134 | KASS | MEASAT-3D | 91.5° E |
| 135 | WAAS | Galaxy 30 | 125° W |
| 136 | EGNOS | SES-5 | 5° E |
| 137 | MSAS | QZS-3 | 127° E |
| 138 | WAAS | GEO 8 | 117° W |
| 139 | MSAS | QZS-7 | 175° W |
| 140 | SDCM | Luch-5V | 95° E |
| 141 | SDCM | Luch-5A | 167° E |
| 142 | KASS | Koreasat 116N | 116° E |
| 143 | BDSBAS | BDSBAS G3 | 110.5° E |
| 144 | BDSBAS | BDSBAS G2 | 80° E |
| 145 | Pak-SBAS | PakSat-MM1 | 38.2° E |
| 147 | ANGA (ASECNA) | not named yet | 20° W–55° E |
| 148 | A-SBAS (Algeria) | Alcomsat-1 | 24.8° W |
| 150 | EGNOS | Hot Bird 13G | 13° E |
| 158 | UK SBAS | Inmarsat 3F5 | 53.9° W |

PRNs 126, 146, 149 and 151-157 are reserved or unallocated. Compared with GPSTest's earlier
hand-made list, this moves 120 (now ANGA), 124 (now SouthPAN) and 126 (now reserved) away from
EGNOS, 139 from GAGAN to MSAS (QZS-7), and adds 132 (GAGAN), 150 (EGNOS) and the systems KASS,
Pak-SBAS, ANGA, A-SBAS and UK SBAS. The new systems show by name; there are no flag images for them
yet.

Which GEO of a system is operational or in test isn't in the list and changes more often (e.g.
EGNOS PRN 121 became operational and PRN 123 moved to test in 2025), so GPSTest doesn't hard-code
it. A GEO in test broadcasts Message Type 0 ("don't use"), which the screen shows when the phone
delivers its messages or EDAS is set up.

## Worldwide status from galmon (fork only)

With **Settings → SBAS → Worldwide status from galmon** turned on (off by default), the screen adds,
for each GEO listed, its status as heard by [galmon](https://galmon.eu/sbas.html): an open GNSS
monitoring network run by volunteers, whose receivers around the world decode the SBAS messages.
That shows which GEOs are operational (*worldwide OK*) and which are in test (*worldwide: don't
use*, Message Type 0 in the last minute), also on phones that don't deliver SBAS messages, and
without any login. A GEO no galmon receiver heard for 5 minutes shows *not heard worldwide*. A
*Worldwide* line says when the status was last loaded, or why it couldn't be.

GPSTest reads galmon's `https://galmon.eu/sbas.json` (made by `navparse.cc` in
[galmon's code](https://github.com/berthubert/galmon)): per SBAS PRN, its health, when it was
last heard and by how many receivers. It holds no corrections. It's fetched once a minute, and
only while the SBAS screen is open; galmon.eu sees the phone's IP address. galmon states no terms for
this data and is run by volunteers, which is why the setting is off by default and the load kept
low. This is only in the fork (`GalmonSbasStatus`), not proposed upstream.

## SBAS messages: from the phone, or for EGNOS from EDAS

Android has a navigation message type for SBAS (`GnssNavigationMessage.TYPE_SBS`, Android 11
and newer): each message as its 250 bits in 32 bytes, the same message EDAS delivers. But whether
a phone's GNSS chip and its driver deliver SBAS messages to apps differs by phone, and it's
unknown which do. A phone using EGNOS in its fix doesn't necessarily deliver the messages, and the
other way round.

The row **From phone** shows it: the number of SBAS messages the phone delivered since the app
started, with the PRNs they came from and their data sizes (32 bytes expected). Below that, it
lists the other navigation message types the phone delivers, with counts (e.g. "Delivers: Galileo
I/NAV 3,377 · GPS L1 C/A 1,204"), so "no SBAS messages" can be told from "no navigation messages
at all".

If the phone delivers SBAS messages, GPSTest decodes them, **without any login**, for any SBAS
system (all use the same message format, RTCA DO-229), and the screen shows the same data as with
EDAS (below), with the chip *Live from phone* and *Data from: EGNOS, PRN 121 (phone)*. Each GEO's
messages are kept apart, and the data comes from one GEO that sent in the last 30 s, chosen in this
order:

1. not "don't use": a GEO in test broadcasts Message Type 0, which would otherwise mark all data
   unusable,
2. a GEO the phone uses in its fix,
3. the GEO that sent last.

The phone's messages carry no time, so the ages of the corrections use the phone's clock. Tapping
a GPS or GLONASS satellite shows its correction from the same data.

**Mask cache.** No correction can be decoded before its GEO's PRN mask (Message Type 1), and the
ionosphere needs the grid masks (Message Type 18); the GEOs send these only every minute or two,
so after an app start the data would stay empty for that long. GPSTest therefore keeps the newest
of these messages per GEO (and the GEO almanac, Message Type 17) as their raw 250 bits, in their
own preferences file (`sbas_cache.xml`, stored at most once a minute and left out of backups).
When a GEO sends its first message after the next start, its cached masks of the last 30 minutes
are applied, so corrections show from the first fast correction on. The *PRN mask* row then says
*(from cache, N min old)* until the GEO sends the mask live. A mask that changed meanwhile does no
harm: every correction names the mask it belongs to (IODP, for the ionosphere IODI), so it isn't
applied to an outdated one, and the live mask replaces the cached one. The corrections themselves
aren't cached, as they expire within seconds to minutes. Only the phone's messages are cached;
EDAS data isn't.

For EGNOS, GPSTest can also receive the same messages over the internet from the **EGNOS Data Access
Service (EDAS)**, using ESA's SISNeT protocol, also on phones that don't deliver them. While EDAS
is live, its data is shown; otherwise the phone's, while it's fresh. If both have data, the
*Data from* row says which is shown. All EDAS services (SISNeT, NTRIP, FTP, the raw data streams)
need a registration; see [About EDAS](https://edas-maritime.gsc-europa.eu/edas/about-edas).

EDAS is free of charge, but you need your own account. Why there's no easier way, according to
the EDAS helpdesk (December 2026, asked for this app):

- **No shared account:** EDAS access is given per registered user, so an account's login may not
  be published (e.g. in an open-source app).
- **No public access:** SISNeT messages are only available to registered EDAS users; there's no
  open endpoint or special access for apps.
- **A relay server is possible, with limits:** an EDAS user may offer services based on EDAS data
  (EDAS Service Definition Document, section 3.2.4). But by its terms of use (*Users'
  responsibilities*), EDAS data may only be passed on to nationals of EU member states or
  participating third countries, or to organisations registered there, unless the EDAS Service
  Provider authorises more. A server for an app anyone can install worldwide can't check that,
  so GPSTest has none; that would need that authorisation first.

Many users don't need an account at all: on a phone that delivers SBAS messages (the *From phone*
row shows it), GPSTest decodes the same EGNOS messages from the phone, without a login. That
depends on the phone delivering them to apps, not on whether it uses EGNOS in its fix (see above).
EDAS only adds them on phones that don't deliver them, or where the phone can't receive the GEOs
(e.g. indoors). The worldwide status from galmon (above) needs no account either.

To set up your account:

1. Register at the [EGNOS User Support website](https://egnos-user-support.essp-sas.eu/), then
   fill in the EDAS registration form (Services → EDAS Service → Registration).
2. From the EDAS user information you receive, take the SISNeT server, port, user name and
   password.
3. In GPSTest, open **Settings → SBAS**, turn on *Receive EGNOS messages from EDAS* and enter
   them.

While tracking, GPSTest then polls the server once per second. The card shows:

- **Connection**: server and state (live, login failed, no connection); *Stale* if no message
  arrived for 30 s,
- **Messages**: count, age of the last one, CRC errors, and the message types received,
- **PRN mask**: the satellites EGNOS corrects,
- **Corrected**: satellites with a current fast correction and a usable UDREI; satellites *not
  monitored* (UDREI 14) and *don't use* (UDREI 15) are listed separately,
- **Long-term**: satellites with current orbit and clock corrections,
- **Ionosphere**: monitored grid points out of those in the IGP mask,
- **GEO almanac**: the SBAS GEOs in Message Type 17.

In the satellite list, tap a GPS or GLONASS satellite to see its EGNOS fast correction, UDRE and
age.

Notes:

- GPSTest only shows the messages; it doesn't change the phone's position. Whether the phone uses
  EGNOS is up to its GNSS chipset.
- Timeouts are simplified (fast corrections 18 s, long-term 360 s, ionosphere 600 s), roughly the
  en route/NPA values; DO-229 derives the exact fast correction timeouts from the degradation
  parameters.
- SISNeT is plain TCP, so the user name and password are sent unencrypted. Don't reuse a password.
- EDAS may only be used for purposes that aren't safety critical.

### Decoded message types

| MT     | Content                                    |
|--------|--------------------------------------------|
| 0      | Don't use                                  |
| 1      | PRN mask                                   |
| 2-5    | Fast corrections and UDREIs                |
| 6      | Integrity (UDREIs)                         |
| 7      | Fast correction degradation factors        |
| 9      | GEO navigation                             |
| 17     | GEO almanacs                               |
| 18     | Ionospheric grid point mask                |
| 24     | Mixed fast and long-term corrections       |
| 25     | Long-term corrections                      |
| 26     | Ionospheric delays                         |

Other types are counted but not decoded. Messages are checked with the SBAS CRC-24Q, independently
of the SISNeT line checksum.

The decoder can also read files of ESA's EGNOS Message Server (EMS), which is used by the unit
tests. The phone's messages are tested in Android's format (`PhoneSbasDecoderTest`).
