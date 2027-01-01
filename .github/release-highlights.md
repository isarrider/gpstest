**New in this build**

- Status screen: signals with impossible data from the phone, such as the same frequency twice, are red. A tap shows the details (by Sean Barbeau, from upstream)
- Black and night themes: the text of the dialogs is always readable
- Fixes from Sean Barbeau's reviews: the map stays where you moved it when you rotate the phone, "GNSS running…" no longer appears again after each rotation, and the fix card fits again after choosing other units
- Less battery while recording a track: the Track screen rests while you don't see it, and its charts are only drawn for new points
- New flags from upstream, also for KASS, Pak-SBAS, ANGA, A-SBAS and UK SBAS
- Signal check: a new row "Cross-check" compares GNSS with what the phone knows without satellites: position (Wi-Fi and cell towers), movement (motion sensors), altitude (barometer) and time (internet). One difference is a hint, two at the same time are a problem. It works on phones without navigation messages, too
- Page reception: the chart marks minutes in which you were moving, as walking costs nearly all Galileo pages, and it keeps running when no page arrives. The hint now says to hold the phone still. The log file records movement, too
- SBAS screen: says so when it only lacks the internet, and explains the dark blocks in the chart
- Settings, Logging and Output: sorted by file, and each switch says which lines it adds to which file and how much an hour takes. Three switches (satellite status, orientation, OSNMA) no longer stop logging when you leave the app
- Signal check: position and time are step 4 of the Galileo screen. A green seal next to them on the Status screen means they were checked with verified Galileo satellites; a tap on it says more
- New row "Other systems": a position from GPS alone and one from BeiDou alone, orbit data that jumps, and unusual signal strength
- Satellites stay verified when check codes for their previous orbit data arrive, 10 % longer in a Pixel 10 Pro XL log
- Incomplete check codes count with the bits that arrived
- The Galileo screen shows everything only once, and its cards can be folded
