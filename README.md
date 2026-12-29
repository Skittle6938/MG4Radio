# MG4Radio — redesigned radio for the MG4

> [!WARNING]
> **This repository is no longer maintained.**
>
> **v1.6.6 is the last standalone release of MG4Radio.** Starting with the upcoming releases, the radio feature will be integrated directly into **[MG4Dash](https://github.com/Skittle6938/MG4Dash)** for simplicity, easier maintenance, and better responsiveness between apps.
>
> *(FR : Ce dépôt n'est plus maintenu. La v1.6.6 est la dernière version autonome : à partir des prochaines versions, la fonction radio sera directement intégrée dans [MG4Dash](https://github.com/Skittle6938/MG4Dash).)*

*Called **Radio Dash** before 1.6.5: same app, same package. MG4Dash and older release notes may still use that name.*

MG4Radio restyles the stock SAIC radio app to match **[MG4Dash](https://github.com/Skittle6938/MG4Dash)**: favourites-only station switching, station logos in FM and DAB+, an automatic switch from DAB+ to FM, and MG4Dash's colours and light mode. It keeps every fix of the original patch it comes from ([MG4-Radio-DABplus-Fix](https://github.com/Skittle6938/MG4-Radio-DABplus-Fix), summed up at the end).

**Firmware compatibility** (from our own tests and users' reports, December 2026):

| Firmware | Status | How it installs |
|---|---|---|
| **SWI69** (every revision) | ✅ Works | Replaces the stock radio |
| **SWI68** | ✅ Works, confirmed on R46, R59 and R67 | Replaces the stock radio through the bridge |
| **SWI133** | ✅ Works, confirmed on R36 | Replaces the stock radio through the bridge |
| **SWI165 R11** | ✅ Works, confirmed (DAB+, FM and AM) | Replaces the stock radio through the bridge |
| SWI131, SWI132, SWI173, SWI181, other SWI165 | ❔ No report yet | Depends on the stock radio |

- **The bridge** (since 1.6.5, on by default): on SWI68, SWI133 and SWI165 R11 the stock radio is another app. MG4Radio recognises it and takes its place by itself: the home screen, the top bar, the cluster and the steering wheel then show and control MG4Radio. The screen asks once for a soft reset, as when it freezes. *Replace the stock radio* in MG4Radio's settings turns it off.
- On firmwares whose stock radio is `com.saicmotor.radio` (SWI69, SWI131…), MG4Radio installs over it, without the bridge.
- If the stock radio is another app that MG4Radio does not recognise, MG4Radio installs **next to it**, and MG4Dash turns it off in maintenance mode.
- MG4Dash keeps its own list of validated firmwares, updated with its releases. On a firmware missing from that list it still offers MG4Radio, after a warning (*Not validated on this firmware*, *Install anyway*).

![MG4Radio in DAB+: the player, favourites with their logos, the clock and the reception](screenshots/radio-dash-logos-sim.png)

![MG4Radio in FM: favourites with their logos and the tuning ruler](screenshots/radio-dash-fm-logo-sim.png)

![MG4Radio in light mode: every DAB+ station with its star, and Scan](screenshots/radio-dash-light-all-sim.png)

*The screens of 1.6.6 beta 4, drawn on a computer with fictional stations and logos. Top: DAB+ favourites, with the clock and the reception at the bottom. Middle: FM favourites, with the play button in the colour of the logo and the tuning ruler at the bottom. Bottom: light mode, every station with its star, and Scan at the bottom.*

### Installing and updating

**First install**
1. Download `Radio_Dash_<version>.apk` from the [Releases](https://github.com/Skittle6938/MG4Radio/releases) page and copy it to a USB stick.
2. On the car, open the **Files** app. If you have never installed an app on the car:
   1. Open **Bluetooth Settings** and select the car's name.
   2. Hold down the **comma** key until the keyboard settings appear.
   3. Select **Android Keyboard Settings → Languages**.
   4. Search for **file** with the search box at the top: this opens the **Files** app.

   This video shows the same steps: [access to the Android system](https://youtu.be/vcSrf5ON90U).
3. Select the USB stick and install the APK. On SWI69 it installs on top of the stock radio.
4. **Restart the head unit** by holding the **Home** button about 20 s, until the screen turns off. The radio is a system service: until this restart, the old version keeps running and the steering wheel buttons do not reach the new one.

**Updates**: from [MG4Dash](https://github.com/Skittle6938/MG4Dash), Settings › System › *Update MG4Radio* (turn on *Include beta versions* there to get the betas). Restart the head unit after each update too. Your favourites and station lists are kept.

**Uninstalling**: in MG4Dash, Settings › System › *Uninstall MG4Dash, MG4Radio or MG4Link…*, choose MG4Radio. The stock radio comes back. Favourites and station lists are lost (see *Good to know*).

MG4Radio works on its own, but several features need MG4Dash: its colours and light mode, the country used for FM logos, the logo settings and the data counter.

### The screen

Since 1.6.6 beta 4, the radio looks like MG4Dash's *Simple* home: large rounded panels, and what is on filled with the theme's colour. It follows MG4Dash's style too: no outlines with *Soft*, thin outlines with *Classic*.
- **On the left, the player**: the picture or logo of the station, its name, its text, ◀, play / pause and ▶, and the star that adds it to the favourites.
- **On the right, the stations** of the current band, as large tiles.
- **At the bottom, one row for the rest**:
  - on the left, the bands: DAB+ and FM, and AM when it is turned on;
  - in the middle, with *Favourites*: the clock and the DAB+ reception, or in FM and AM a ruler to tune by hand (slide it, or press − and +; its dots are your favourites). With *All*: the clock and *Scan*;
  - on the right, *Favourites*, *All* and *Settings*.

### ★ Favourites and all stations

**Favourites** and **All**, at the bottom right, choose what the tiles show, and which stations every control goes through:
- **Favourites** (default): the tiles show your favourites of the current band only, and the steering wheel, the home screen, the MG4Dash media card, the ◀ ▶ buttons of the player and a swipe on the player all go from one favourite to the next.
- **All**: the tiles show every station the radio knows for the band (DAB+ in alphabetical order, FM by frequency), and all those controls go through every station.

A tap on a tile tunes the station. The star adds it to the favourites or removes it: the star of the player for the station playing, or in *All* the one on each tile. The area that reacts around a tile's star is larger than the star but stays in its corner, so choosing a station never changes your favourites. The tiles of *Favourites* have no star. Favourites stay in the list even when they are out of range. When the station changes, the list scrolls to show it.

**Favourites follow their station from one city to another** (since 1.6.6 beta 2). The same station often has another DAB+ code or another FM frequency there:
- **DAB+**: a favourite remembers every code its station was received under: the same service on another multiplex, or a station of the same name. When one is not received, MG4Radio tries the others by itself, without a scan.
- **City versions, in DAB+**: *NRJ PARIS* is recognised as NRJ, because its multiplex (*PARIS 6A*) carries the same city name. It takes the place of an NRJ favourite where NRJ itself is not received, and the other way round, unless both have their own star. Local public stations (ICI, France Bleu, BBC, ABC) never replace one another: each has its own programmes.
- **FM**: a favourite learns its station's RDS code, then every frequency where that code was received: while you listen, during a scan, and in DAB+ too, when the tuner reports the FM stations around. The frequency alone is never trusted, since it can carry another station elsewhere: when you choose the favourite, MG4Radio checks the code, and tries the station's next known frequency if it is not there. The tuner needs about 5 seconds to give the code, sometimes up to 15.
- **In both**, the code or frequency that worked last is kept, even with the car off, and comes first: each favourite searches once when you arrive in another city, not every time. The name, the logo and the star follow the station. The favourite you saved does not change, and removing its star forgets what it learned.
- **Limits**: the first time in a city, FM often still needs a scan. An FM station without RDS stays on its own frequency. In DAB+, a city version is only recognised if its multiplex is named after the same city. In FM, the regional versions of a station count as different stations while *Stay on the regional version (REG)* is on in the radio settings.

The AM band is hidden by default (there are hardly any AM stations left); MG4Dash can show it (see *Settings in MG4Dash*).

**Scan**, at the bottom in the middle, only appears with *All*. On FM it steps through the band with seek, from the bottom: it moves on as soon as the RDS name is known, or after 5 seconds. Meanwhile, the frequency, the number of stations found and the progress show in place of the clock, and the stations appear as they are found. After a complete scan, a station that was not found again is removed from the list, unless it is a favourite. **Stop**, in the same place, ends the scan without removing anything, and the radio goes back to the station playing before. On AM, the tuner scans the band by itself in 20 seconds. On DAB+, Scan asks the tuner for its latest station list.

![An FM scan: the frequency, the number of stations found, and Stop](screenshots/radio-dash-scan-sim.png)

On the player, **◀ ▶** go to the previous / next station of the list; a **long press** searches for the next station received, like the stock buttons. With an empty list, ◀ ▶ search as well.

### Station logos, in FM and in DAB+

**FM** stations do not send a picture, so MG4Radio finds their logo itself:
1. The tuner gives the **RDS code (PI)** of the station a few seconds after you tune.
2. With that code and the **country of reception**, MG4Radio downloads the logo from the community [FM-DX logo collection](https://tef.noobish.eu/logos/) (PNG, JPEG, WebP or SVG). When it has none, it asks RadioDNS, the broadcasters' own directory.
3. The logo is **kept on the head unit**: it shows at once next time, without a connection. Each kept logo is checked again once a month, and nothing is downloaded when it has not changed.

The country comes from MG4Dash (found from the car's position, or chosen by hand in the settings of the media card). Without MG4Dash, MG4Radio tries the country of the mobile network, which the head unit often does not give: FM logos then mostly need MG4Dash.

Nothing is looked up while you go through stations quickly: only once you stay on one. A station without a logo shows its initials, and one whose name is not known yet shows its frequency.

**DAB+** stations send their own pictures (slideshow, logo). They also get the same logo as in FM, which is usually the real logo of the station: the one with the same code (the DAB+ code of a station often matches its FM code), or else the one of the FM station of the same name. You often do not have to listen in FM first: MG4Radio knows the FM code of ten French networks (NRJ, RTL, RMC…), and the tuner reports others with their name while you listen to DAB+. This logo comes **before the one the station sends**, which only shows while the FM logo is not there yet, or when there is none. A city version without any logo of its own (*NRJ PARIS*) shows the logo of its network (NRJ). On the station tiles, the logo comes first, then the last slideshow picture. On the player and on MG4Dash's media card, a slideshow picture received less than 5 minutes ago comes first, then the same picture as on the station's tile: an older cover no longer matches what is on air, so it only stays when the station has no logo.

**Where logos show**: on the station tiles, in the player, and on MG4Dash's media card. On that card, an FM logo follows MG4Dash's setting (*On the right* or *As a watermark*). In DAB+, the logo shows large as soon as you change station, like the station's own picture, which then takes its place when it arrives. On the tiles and in the player, a logo that is a plain square or rectangle (straight edges, one colour all around) extends in its own colour; any other logo sits on a light or a dark background, the one it stands out on.

**Settings, in MG4Dash** (long press on the media card, *FM station logos*): turn the download off, see how many logos are kept and their size, and clear them all. The cache holds at most 10 MB. Logo downloads are counted on their own line in MG4Dash's data counter.

### Auto FM: switching from DAB+ to FM when DAB+ is lost

![Auto FM, step by step](screenshots/auto-fm-sim.png)

DAB+ cuts out at once when the signal gets too weak (tunnels, covered car parks, some valleys), where FM only gets noisy. **Auto FM** switches to the FM frequency of the same station for you, then goes back to DAB+ when it can.

- **Turning it on**: *Switch to FM when DAB+ drops out*, in the DAB+ tab of the radio settings (*Settings*, at the bottom right; in French: *Passer en FM quand le DAB+ ne passe plus*). It is **off by default** and stays as you leave it.
- **When it switches**: the station is lost for 4 seconds while the radio plays. Losses in the first 8 seconds after a station change do not count (the tuner always needs a moment). With the radio paused, nothing happens.
- **DAB+ first**: if the station is received under another code where you are (another city), the switch goes to that DAB+ station instead of FM (since 1.6.6 beta 1).
- **Which FM frequency**: only a frequency MG4Radio has **already heard in FM** for that station, with the same RDS code or the same name (NRJ for *NRJ PARIS*). For a national station, the frequency heard most recently comes first, so the one of the region you drive in. When no FM frequency is known, it stays on DAB+.
- **Back to DAB+**: short tries after 1, 2 and 4 minutes, then every 8 minutes. Each try lasts at most 6 seconds: the radio stays on DAB+ if the reception is good, otherwise it goes back to FM. Expect a short silence during a try, and MG4Dash's media card shows DAB+ for those few seconds. From the third try on, every other try uses another code of the favourite, in case you have reached another city (since 1.6.6 beta 2).
- **You stay in charge**: choosing a station or a band yourself stops it at once. When DAB+ comes back, the FM station you had chosen before the switch is put back in the FM band. If the radio follows the FM station to another frequency on its own (RDS), the switch keeps going.
- After a restart of the radio during a switch, the tries to go back to DAB+ start again.

Why not let the tuner do it? The head unit has a *service following* option, but on the cars tested it did not switch to FM when a DAB+ station was lost. And the tuner can only measure the source it plays: there is no way to check DAB+ while listening to FM without cutting the sound, hence the short tries.

### Easier to read while driving

Large station names, the tile of the station playing filled with the theme's colour, and no text over a logo ([#16](https://github.com/Skittle6938/MG4Radio/issues/16) to [#19](https://github.com/Skittle6938/MG4Radio/issues/19)). Many stations send their name all in capitals: it is written normally on the screen (*Nova Wave* for *NOVA WAVE*). The play / pause pill takes the colour of the station's logo. With 1 to 8 stations, the grid shows 2 rows of 4 bigger tiles ([#21](https://github.com/Skittle6938/MG4Radio/issues/21)).

In DAB+, 4 bars show the reception quality, next to the multiplex name at the bottom with *Favourites*, or next to the station's name with *All*: orange when it gets worse, all off with *Not received* when the station is lost ([#22](https://github.com/Skittle6938/MG4Radio/issues/22)). They appear a few seconds after a station change, once the tuner gives a real measurement.

### Settings in MG4Dash

*Settings*, at the bottom right, opens MG4Radio's settings page, in MG4Dash's style (since 1.6.5): DAB+ (automatic switch to FM, service following, DAB+ announcements), FM (the RDS options of the stock radio) and, on SWI68, SWI133 and SWI165 R11, Stock radio (*Replace the stock radio*, on by default). MG4Radio is designed to run with MG4Dash. The rest is set in MG4Dash:
- **Colours and light mode**: MG4Radio follows MG4Dash's background and button colours and its light / dark / Auto mode, the next time it opens.
- **Long press on MG4Dash's media card**: source and playback at startup (as when the car was switched off, always paused or always playing), *MG4Radio: DAB and FM as two sources* (the source button and the media card then treat them apart), *MG4Radio: AM band*, and the *FM station logos* settings described above.

MG4Radio follows the car's language in the 9 languages supported by MG4Dash (Czech, Dutch, English, French, German, Greek, Italian, Spanish and Turkish), and falls back to English in other languages.

### Instrument cluster artwork

On cars with an instrument cluster display (SWI68/SWI133), MG4Radio can show the current station's logo or artwork on the cluster's media page while it holds audio focus (since 1.6.6 beta 6), in the same rounded style as MG4Link. A **Cluster** tab appears in Radio settings on those cars with two options: *Artwork on cluster* (on by default) and *Faded edges* (off by default).

**Yielding to other cluster apps** (works with or without MG4Link installed): an app that draws its own pages on the instrument cluster (e.g. MG4 Control) can ask MG4Radio to leave the media page free by sending a broadcast (no permission needed) with:
- action `com.allgo.app.androidauto.CLUSTER_YIELD` (untargeted, which reaches both MG4Link and MG4Radio at once on Android 9, or targeted to package `com.saicmotor.radio`), **or** action `app.mg4dash.radiodash.CLUSTER_YIELD` (targeted to `com.saicmotor.radio`);
- boolean extra `hidden`: `true` (default) when its page shows, `false` when it goes;
- optional string extra `page`: `media` or omitted (a request for `navigation` alone is ignored by MG4Radio).

Each request lasts 60 s: repeat it every 30 s or so while the page stays shown.

### What's new

**[1.6.5](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5) (latest)**: MG4Radio in place of the stock radio on SWI68, SWI133 and SWI165 R11, station logos in FM and DAB+, an automatic switch from DAB+ to FM, a DAB+ reception indicator, a settings page in MG4Dash's style, every language of the original radio, a player and tiles easier to read while driving, a side bar the same as MG4Dash's, reworked scans in every band, and a paused radio that stays silent in reverse. The full list is in the release notes.

**[1.6.4](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.4)**: everything in 1.6.4 beta 1 below (MG4Dash's 24 colours, the vertical bar the same size as MG4Dash's), and lighter on the head unit: the layout work done before each frame no longer looks up the radio's views and functions by name every time. Needs MG4Dash 1.7.4 beta 19 or later for the 24 colours.

**[1.6.3](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.3)**: everything in 1.6.3 beta 1 to 4 below: MG4Dash no longer switching back to DAB+ on FM, DAB+ pictures and RDS accents kept, the RDS station name sent to MG4Dash, the left bar at full height when MG4Dash hides the fog light button, an easier to see favourite star, and the Android Auto button following MG4Dash's choice (Android Auto, CarPlay or an app, with its icon). Needs MG4Dash 1.7.3 for the last one.

<details><summary>Older history (1.6.5 betas, 1.6.4 beta 1 and before)</summary>

**[1.6.5 beta 15](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.15)**: a settings page in MG4Dash's style behind the ⚙ of the player, with the automatic switch to FM (moved from the stations header) and, on older firmwares, taking the radio back from the stock radio.

**[1.6.5 beta 10](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.10)**: player buttons like MG4Dash's media widget (#25), favourites in 2 rows of 4 up to 8 stations (#21), a DAB+ reception indicator (#22), and, on older firmwares, taking the radio back from the stock radio (#26, trial, off by default, needs MG4Dash 1.9.2 beta 11 or later).

**[1.6.5 beta 9](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.9)**: more FM logos: SVG logos with an internal stylesheet, and logos named after their code and the station name (Portugal, MG4Dash #210).

**[1.6.5 beta 8](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.8)**: the "Auto FM" switch moved to the stations header in DAB+, and a more reliable automatic switch from DAB+ to FM (#22).

**[1.6.5 beta 7](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.7)**: easier to read while driving (#16 to #19), station logos in DAB+ too, and an automatic switch from DAB+ to FM when the DAB+ station is lost (#22, off by default; its button was in the top bar in this beta).

**[1.6.5 beta 6](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.6)**: more FM stations get their logo (large logo files, stations whose RDS name scrolls), a failed download is tried again, and the monthly check downloads nothing when the logo has not changed.

**[1.6.5 beta 5](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.5)**: FM station logos (MG4Dash #210), found from the RDS station code and the country of reception, kept on the head unit, shown in the FM player, on the tiles and on MG4Dash's media card. SVG logos included (Europe 1, Europe 2...). Needs MG4Dash 1.9.2 beta 4 or later.

**[1.6.5 beta 3](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.5-beta.3)**: the vertical bar exactly like MG4Dash's (same width, wide bar and Grand affichage included, same icon sizes and placement).

**1.6.5 beta 2**: the Home button of the bar opens MG4Dash, even when the SAIC home screen is set as the default ([MG4Dash #153](https://github.com/Skittle6938/MG4Dash/issues/153)).

**1.6.5 beta 1**: when the bar's button opens CarPlay, the same neutral pictogram as Android Auto, like MG4Dash (#38); another app keeps its own icon, in grey.

**1.6.4 beta 1**
- **24 colours**: Radio Dash follows the new background and button colours of MG4Dash (24 of each instead of 5, backgrounds more clearly tinted), in dark and light mode. Needs MG4Dash 1.7.4 beta 19; with an older MG4Dash, the 5 colours work as before.
- **Vertical bar the same size as MG4Dash's**: same width (normal and wide bar), same distance from the screen edge, and same place under the fog light button.

**1.6.3 beta 4**
- **Favourite star easier to see**: a rounded square filled with the theme colour and a white star for a favourite, a dark square with a light hollow star otherwise, on the station tiles of every band and on the star button of the station playing.
- **Android Auto button icon** ([#5](https://github.com/Skittle6938/MG4Radio/issues/5)): CarPlay's icon or the chosen app's icon when MG4Dash's button opens them.

**1.6.3 beta 3**
- **Android Auto button follows MG4Dash** ([#5](https://github.com/Skittle6938/MG4Radio/issues/5)): the button of the bars opens what MG4Dash's button opens (Android Auto, CarPlay or the chosen app), and the bottom bar shows its name. Needs MG4Dash 1.7.3 beta 24.

**1.6.3 beta 2**
- **RDS station name in MG4Dash**: the stock radio only puts in its media session the RDS name known when it tunes, nearly always empty since the name arrives a few seconds later. Radio Dash now sends MG4Dash the name it receives with the station's frequency: the music card shows the name as the title and the frequency below (MG4Dash 1.7.3 beta 18 or later).
- **Left bar at full height when MG4Dash hides the fog light button**: with MG4Dash's *Shortcuts menu* option, the vertical bar on the left loses its space at the top left, as in MG4Dash.

**1.6.3 beta 1**
- **MG4Dash no longer switches back to DAB+ while on FM** ([MG4Dash #80](https://github.com/Skittle6938/MG4Dash/issues/80)): the DAB+ tuner keeps receiving in the background during FM (station info, slideshow, and the return to the logo after 5 minutes), and each of these put DAB+ back in the media session. The music card then showed DAB while the sound stayed on FM. DAB+ info now only reaches the session when the radio is on DAB+.
- **DAB+ picture kept on the player and in MG4Dash**: on a station that sends no logo, the player and MG4Dash showed no picture 5 minutes after the last slideshow, while the station list kept it. They now show that last picture too (recent slideshow, then logo, then last slideshow picture).
- **RDS accents shown**: RDS has its own character set (é, è, à, ç… are not coded as in Latin-1), and the tuner passes the bytes as they are, so accented letters were invisible. Radio text and station names are now converted, in Radio Dash and in MG4Dash.

**[1.6.2](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.2)**: everything in 1.6.2 beta 1 to 8 below, with DAB+ slideshow pictures shown for 5 minutes at most then the station logo, AM as an option in MG4Dash, the vertical bar following MG4Dash's side and width, the reworked station box, and fixes for older firmwares (SWI68, SWI165…).

**1.6.2 beta 8**
- **DAB+ station logos kept, slideshow pictures only while they are current**: a DAB+ station sends two kinds of pictures. Its **logo** comes with the programme guide (SPI) and the radio keeps it per station; its **slideshow** (covers, hosts, ads…) changes all the time. A slideshow picture is now shown for **5 minutes at most**, or until the next one. After that, the player and MG4Dash show the station logo, or no picture when the station has never sent one.
- **Station list**: each DAB+ station shows its logo. A station without a logo keeps its last slideshow picture, as before (many multiplexes broadcast no SPI logo), and a station never heard shows its name in large type, like an FM station.

**1.6.2 beta 7**
- **AM back as an option**: MG4Dash's settings (Home, Audio source) get a *Radio Dash: AM band* switch, **off by default**, shown on firmwares whose radio can have AM (SWI68, SWI165…). When on, the AM tab, dial, scan and favourites come back as in 1.6.2 beta 1, and the band change goes through AM again. Needs an MG4Dash version with this switch.
- **No more RDS text from the previous station in MG4Dash** ([MG4Dash #80](https://github.com/Skittle6938/MG4Dash/issues/80)): the tuner sometimes sends the last RDS text again after switching to DAB+ and back, or to another station. A text identical to the last one sent for another frequency, or received on DAB+, is now ignored.

**1.6.2 beta 6**
- **Favourites easier to tell apart** in All stations: a station that is not a favourite now shows only the dark round badge, without a grey star, on DAB+ and FM. Tapping the badge still adds it. The big star of the player is unchanged.

**1.6.2 beta 5**
- **DAB+ picture in MG4Dash right away**: on a station change, the media session now carries the picture cached by Radio Dash, so MG4Dash shows it at once instead of waiting for the station to send its slideshow again.
- **No more AM** (back as an option in beta 7): there are no AM stations left to listen to, so the AM tab is hidden even where the car configuration offers it, the steering wheel source button and MG4Dash only switch between DAB+ and FM, and a radio left on AM goes back to FM.
- **Vertical bar like in MG4Dash**: on the right for right-hand drive (or when the side is forced in MG4Dash), and twice as wide with MG4Dash's *wide bar* setting. Needs an MG4Dash version that publishes these two settings.

**1.6.2 beta 4** (included in beta 5)
- **No more panel behind the stations box**: the station cards sit directly on the screen background, in light and dark mode. When scrolling, they still stop at the edges of the box, without going over the switch, Scan or the FM / AM dial.
- **Bigger ★ Favourites | All stations switch and Scan button** (as tall as the band tabs), and the stations of the box on the right are aligned with the top and bottom of the player, on DAB+, FM and AM. The cards get a little shorter to keep 3 rows before scrolling.
- **The station list opens at the top**: on opening, coming back to the app or changing band, the first row is whole, or the station playing is shown if it is further down. ◀ ▶ still scroll the list to the new station.
- **Playback buttons right from the opening**: the play pill and the bare ◀ ▶ icons are now in the page itself, instead of a round play button and boxed arrows for a second or two.

**1.6.2 beta 3** (included in beta 5)
- **Older firmwares (SWI68, SWI165…): the radio no longer restarts by itself over CarPlay** ([MG4Dash #99](https://github.com/Skittle6938/MG4Dash/issues/99)). The stock radio resumes whenever the sound comes back to it, even after losing it for good; there, it now waits for a source or play command. After a short interruption (call, navigation prompt, Siri) it resumes as before. Nothing changes on SWI69.

**1.6.2 beta 2** (included in beta 5)
- **Three band tabs really narrower** next to the settings gear (beta 1 resized the wrong view, so nothing changed).
- **DAB+ player right away**: the centred controls and the channel are set before the page is drawn, instead of about 1 s later.
- **DAB+ with the MG4Dash bar at the bottom**: the player and the favourites go down to the same 12 dp gap above the bar as the other boxes.
- **Band change from MG4Dash on SWI68** ([MG4Dash #80](https://github.com/Skittle6938/MG4Dash/issues/80)): the radio reads its bands from the car configuration, empty on SWI68, so the band commands of its media session did nothing. Radio Dash then uses DAB, FM, AM.

**1.6.2 beta 1**
- **Three band tabs fit next to the settings gear** (AM on SWI68): the tabs get narrower instead of going under the gear.
- **◀ ▶ and play centred** on the DAB+ player.
- **Bigger FM station names**: the name gets the size of the frequency of a station without a name (smaller only if it doesn't fit), with the frequency in the top left corner of the card.
- **DAB+ station names in bold** in the box on the right.
- **FM / AM dial**: with the MG4Dash bar at the bottom, the dial goes down to the same 12 dp gap as between the other boxes.

**[1.6.1](https://github.com/Skittle6938/MG4Radio/releases/tag/v1.6.1)**: everything in 1.6.1 beta 1 to 8 below, with the ★ Favourites | All stations switch, the AM page, Scan on every band and the direct band change for MG4Dash.

**1.6.1 beta 8**
- **Bigger settings gear**, redrawn as a filled icon in the MG4Dash style.
- **DAB+ channel back** after the multiplex name: a station named after its multiplex no longer hides it.
- **Real Radio Dash version for MG4Dash**: the app now carries its own version (`radiodash.version`), so MG4Dash shows the installed one, even after an install made outside MG4Dash.

**1.6.1 beta 7**
- **★ Favourites | All stations switch** in the header of the box on the right, replacing the ★ Favourites button of the player. **Scan** sits next to it, with All stations only.
- **Tidier player** on DAB+, FM and AM: the star moves to the top right corner, and the RDS / DAB+ settings gear moves to the tab row, on the right edge of the player.

**1.6.1 beta 6**
- **Same star everywhere**: FM and AM stations get the DAB+ star, on a dark round badge in the top right corner of the card.
- **Bigger DAB / FM / AM tabs** (180 × 64 dp, larger text), easier to reach while driving.
- **Scan result**: at the end of a scan, the header shows the number of stations for 10 s, on DAB+ too.
- **No more DAB+ text on the FM page**: the last DAB+ text no longer shows on FM / AM until the first RDS text, nor on the MG4Dash music card.
- **DAB+ channel**: the multiplex line of the player adds the channel (11C…), unless the multiplex name already contains it.
- **Direct band change for MG4Dash**: a new media session command takes the radio straight to DAB+, FM or AM, instead of stepping band by band (for the source menu of the MG4Dash music card).

**1.6.1 beta 5**
- **Stations in the box on the right**: the full-screen Stations window is gone. ★ Favourites now switches the box on the right between your favourites and every station known, with a star on each station to add or remove it (see above).
- **Every station control follows the same list**: steering wheel, home screen, MG4Dash media card, ◀ ▶ of the player and a new horizontal **swipe on the player** go through the favourites, or through every station when ★ Favourites is off. A long press on ◀ ▶ searches for the next station received.
- **FM / AM dial easier to read**: much bigger frequency numbers under the track, and while dragging, the frequency bubble shows above the finger instead of under it.
- **◀ ▶ and the settings wheel of the FM / AM player in the theme's text colour**: they were white or light grey, hard to see in light mode.
- **Band tabs centred** in the free space above the player, horizontally and vertically, with two or three tabs (AM on SWI68).
- **Boxes aligned at the bottom**: on DAB+ the favourites box ends at the same height as the player, and on FM / AM the dial bar leaves the same gap to the screen edge as at the top and on the right.
- **Theme change applied to the whole screen at once**, instead of the background first and the panels after.
- **Scan button** in the player when ★ Favourites is off, with the frequency and the number of stations found in the header above the stations. A complete scan removes the stations no longer received, except favourites. The default listening time per station is now 5 s.

**1.6.1 beta 1 to 4**
- **AM page with the same layout as FM**: frequency, favourite star, playback buttons and the full-width dial at the bottom, from 522 to 1620 kHz in 9 kHz steps, with the AM favourites. The stock AM ruler is hidden. AM favourites are shown in kHz (1098 kHz instead of 1,1 MHz).
- **Band tabs aligned on the player** when the AM tab is shown (SWI68), so the third tab no longer covers the favourites.
- **★ Favourites button renamed ★ Stations**: it lists every station received, the favourites are already on the right.
- **FM dial**: while dragging, only the labels under the frequency bubble are hidden.
- **First start**: while the radio knows no station yet, the favourites bar says to open ★ Stations to search for them.
- **RDS name of FM favourites kept up to date**: a new RDS name received after tuning (after 6 s on the frequency) replaces the stored name, so a favourite no longer keeps the name of the previous station.
- **FM favourite names kept**: the stock radio rewrote every FM favourite name from the latest station list, so a favourite missing from it lost its name. Radio Dash now puts the last known name back.
- **AM scan in the Stations window** steps through the band with seek, from 522 kHz, and lists every station it stops on (the radio's own AM scan didn't fill the list on SWI68).
- **Band switch without delay**: the player, its buttons and the favourites grid take the new band's layout as soon as the tab is touched.

**1.6.0**
- **New FM and AM page**: full-width dial under the same panels as DAB+, 0.1 MHz steps on FM, 3 rows of favourites, same playback buttons and favourite star as DAB+.
- **FM scan** in the Stations window: stations found one after the other, with an adjustable listening time per station; it moves on as soon as the RDS name is known.
- **Band change at once**, and the **Favourites window in 5 columns**, replacing the DAB+ search list button.
- **RDS text** sent to the music card of MG4Dash (1.7.2 beta 6 or later).

**1.5.2**
- **Immersive DAB+ player refined**: black bars are cropped as long as the image still fits the panel, and the rest takes the average colour of the image's left edge with a fade. No more image from the previous station: without an image the panel is white or black following the theme.
- **FM page without album art box**: FM stations never send artwork; the station name and frequency take the whole width.
- **Auto-resume removed**: the radio stays paused at boot, as stock. Playback at car start is set in MG4Dash, for every source.
- No more flash of 3 columns of favourites when opening the radio or changing theme.

**1.5.1**
- **Always Immersive on DAB+**, and the **★ Favourites window in 4 columns** (20 stations visible at once).

**1.5.0**
- **Immersive DAB+ player**: the station image covers a square player panel, extended by the colour of its edge when it is not square, with the title in white and a play button in the image's main colour, like the Android Auto player. FM keeps its dial.
- **5 columns of square favourites** on DAB+, sized so that 3 full rows fit before scrolling.
- **★ Favourites window**: every DAB+ station received, alphabetically, with its logo and multiplex; one tap adds or removes a favourite. Favourites already chosen stay ticked, even out of range. *Refresh* asks the tuner for its latest station list.
- **Bigger DAB+ text** (30 sp on up to 3 lines instead of a single scrolling line), star next to the station name, playback buttons centred.

**Earlier**
- **Full-screen dark glass design**: the SAIC side bar and top banner are hidden (swipe from the left or top edge to bring them back), DAB / FM tabs as pills, the top-left corner is left free for MG's fog-light overlay button.
- **MG4Dash dock** at the bottom (clock, Home, Vehicle, Climate, Energy, Android Auto, Settings) to jump straight to the MG4Dash pages.
- **Large square station artwork**, the same image as on the home screen (DAB+ slideshow, with the per-station cache as fallback).
- **One favourites bar on the right**, 3 columns: the favourite stations of the current band with their image (DAB) or their RDS name in the theme colour above the frequency (FM/AM). One tap tunes the station. The old bottom row is gone and the central controls are bigger.
- **Favourites-only skipping**: the steering-wheel buttons and the ◀ ▶ buttons of the home screen now cycle through your favourites only (DAB and FM). Without favourites, the original behaviour is kept. The arrows inside the radio app are unchanged (they follow the favourites since 1.6.1 beta 5).
- **Modern FM dial** replacing the stock frequency ruler: gradient track, glowing cursor, small stars for favourites. Drag the cursor to tune.
- **Stars instead of hearts** for favourites, in the colour of the MG4Dash theme you chose.
- Restyled favourite cards, playback buttons (identical on FM and DAB) and frequency colours.
- **Follows the MG4Dash theme** (background and button colour chosen in MG4Dash 0.8 settings): the radio recolours itself the next time it opens.
- **Light mode** (MG4Dash 0.9.4 or later): when MG4Dash is light, or in Auto during the day, the radio uses light backgrounds with dark text and icons, and switches back to dark when the car's lights come on.

</details>

### How it is built

The redesign is applied on top of `apk/Radio_patched_signed.apk`:
- `dash/` — modified layouts (all original view IDs kept), drawables, colours and a few smali files (`RadioService$6` for favourites skipping, `RadioMainActivity` for the lifecycle hooks, `RadioMBService` for the direct band command, and others for the RDS text);
- `helper/src/` — a Java module compiled to smali and added to the app: the screen (`RadioDash`, `Panes`, `Player`, `Tile`, `BottomRow`, `Tuner`, `Skin`, `Palette`), stations and favourites (`Stations`, `Favorites`, `Bands`; `Follow`, `DabFollow`, `DabCodes` and `LocalName` for favourites from one city to another), logos (`FmLogo`, `Art`, `Svg`), Auto FM (`DabFallback`, `Reception`), and a few helpers;
- `build.ps1` — compiles the module, decodes the base APK, applies `dash/`, rebuilds and signs with the AOSP platform test key (`keys/`, the public test key of Android, the same one the car's system apps are signed with).
- `scripts/build.sh` — the same build on Linux (apktool 2.10.0, Android build-tools), used by GitHub Actions; `scripts/verify_apk.sh` checks the result (alignment, package, version, signature).
- GitHub Actions: **CI** runs the unit tests, the lint checks and a full APK build on every push; **Publish release** (run by hand from main) tests, builds, signs and publishes a beta (`1.6.5-beta.1`) or an official release (`1.6.5`) from `VERSION` and `release-notes/`.

Install as described in *Installing and updating* above, then **reboot the head unit**. To go back to the stock radio, see *Uninstalling* above.

**Good to know**
- On SWI69 (and every firmware whose stock radio is `com.saicmotor.radio`), MG4Radio **replaces** the stock radio app: while it is installed, the stock radio cannot be opened separately. Uninstalling MG4Radio brings the factory radio back. On SWI68, SWI133 and SWI165 R11, the bridge takes the place of the stock radio; turning off *Replace the stock radio* brings the factory radio back.
- Favourites and the station list are stored by the radio app itself, so **uninstalling MG4Radio also removes them**. Updating MG4Radio keeps them.
- **At first start the station lists are empty** until the tuner has found stations. The screen then says so: choose **All**, then press **Scan**, both at the bottom, to search for them (band scan on FM and AM, refreshed list on DAB+).
- **MG4Dash's maintenance mode** (stock SAIC home screen put back for a workshop visit) also turns MG4Radio's additions off until it ends.
- **Logos need a connection the first time** only (the head unit's 4G or a hotspot). Without one, a station shows its name until its logo can be downloaded.

---

## What the original patch brings

MG4Radio keeps the three fixes of [MG4-Radio-DABplus-Fix](https://github.com/Skittle6938/MG4-Radio-DABplus-Fix):
- **DAB+ pictures on the home screen**: the slideshow picture (logo, album cover…) reaches the home screen and MG4Dash's media card, not only the radio app. A picture of a station is remembered and shown at once next time (for 5 minutes at most in MG4Radio, then the station logo).
- **Live text and pictures while paused**: pausing only mutes the sound, so the home screen keeps the station's text and picture up to date.
- **Playback at car start**: in MG4Radio this is set in MG4Dash (long press on the media card) for every source; the original patch's own toggle is hidden.

<details><summary>Technical details of the original patch</summary>

### The original patch in detail

Patch for the SAIC MG4 (EH32 LL firmware) head unit that:
1. Fixes missing **DAB+ station artwork** on the stock launcher home screen.
2. Adds **automatic radio resume** when the car starts — the radio plays again on its own, without opening the app.
3. Keeps **live metadata (artwork, text) flowing to the launcher even while paused**.

![DAB+ artwork displayed on the MG4 launcher home screen](screenshots/launcher-with-artwork.jpg)

*Virgin Radio artwork displayed live on the launcher home screen — song title included.*

---

> ## ⚠️ A REBOOT IS REQUIRED AFTER INSTALLING
>
> This is **not optional**. The radio runs as a system service that is already loaded in memory; the new APK only takes effect once the head unit restarts. After installing, **reboot the unit** (hold the Home button ~20 s until the screen turns off and it restarts). Until you reboot, you will keep running the old version and may think the patch "did nothing".

---

#### What this fixes

##### 1. DAB+ artwork on the launcher

On the stock MG4 head unit, when you listen to a DAB+ station that broadcasts artwork (station logo, album cover, show image…), the image appears correctly **inside the radio app** — but the launcher home screen always shows a generic placeholder instead of the actual artwork.

After this patch, **the artwork appears directly on the launcher home screen**, along with the station name and current song title, without having to open the radio app.

> **⏱️ Be patient with the image — 10–60 s is normal.** DAB+ stations only push their slideshow image periodically (typically every 10–30 s), and reception conditions add delay. So after a fresh start or a station change, the artwork can take **anywhere from ~10 to ~60 seconds** to appear or update, depending on signal quality and how often that particular station transmits images. A few stations send **no images at all** — this is rare, but when it happens there is nothing the patch can do. The per-station cache (below) makes already-seen stations show instantly.

##### 2. Auto-resume on car start

> **In MG4Radio this auto-resume is turned off** (its toggle is hidden): playback at car start is now set in **MG4Dash**, for every source, with a long press on its media card, *Playback at startup* (as when the car was switched off, always paused or always playing). The section below describes the original DAB+ patch.

If the radio was playing when you switched the car off, it now **starts playing again automatically** the next time you start the car — no need to open the radio app or press play.

- Controlled by an **on-screen toggle** added to the FM and DAB pages ("Auto-resume: ON / OFF"). Default is **ON**.
- If you **manually paused** the radio before switching off, it stays paused on the next start (your choice is respected).
- Works for both **FM/AM** and **DAB+**.

![Auto-resume toggle added to the DAB radio page](screenshots/auto-resume-toggle.jpg)

*The "REPRISE AUTO : ON" toggle added at the bottom-left of the radio page.*

**How it works:** at boot the car asks the radio to load as the active media source but in a *muted / paused* state (this is the stock behaviour — it's why the station name shows on the launcher but no sound plays). The patch intercepts that moment and, when auto-resume is enabled and the radio was playing at shutdown, routes it through the radio's normal tune-and-play path instead, so audio actually starts.

**Playing started from the steering wheel or the home screen also counts** (this fork): the "was playing" flag used to be updated only by the play button inside the radio app, so a radio started any other way was not resumed at the next start. A pause sent by the car at shutdown deliberately does not clear it.

##### 3. Live metadata while paused

On the stock firmware, pausing the radio makes the launcher home screen **freeze or drop** the now-playing card — the artwork and text stop updating until you press play again.

After this patch, when you pause the radio the **artwork, song/programme text (DAB+ DLS) and FM RDS text keep updating live on the launcher**, exactly as if it were playing. Only the audio is muted.

**How it works:** pausing only mutes the audio — the tuner stays tuned and keeps decoding metadata. The stock code, however, called `MediaSession.setActive(false)` on pause, which removes the session from the system's *active* media session and stops the launcher from receiving further updates. The patch keeps the session **active** while paused (state still reported as `PAUSED`, so the play/pause button stays correct), so live metadata keeps reaching the launcher.

##### Bonus: instant artwork on station switch

DAB+ stations only broadcast their slideshow image every 10–30 seconds. Without caching, you'd have to wait up to half a minute each time you switch stations for the image to appear on the launcher.

This patch also **remembers the last image received for each station** and restores it immediately the next time you tune to that station, so the artwork is visible right away. (The first time you ever hear a station, you still have to wait for its first broadcast — see the 10–60 s note above.)

> **MG4Radio 1.6.2 beta 8 and later:** a remembered slideshow image only comes first while it is less than 5 minutes old. Older ones give way to the station logo (since 1.6.5 beta 10, the one from the FM logo collection first, then the one the station sends): an older cover no longer matches what is on air. Without any logo, the last image stays (since 1.6.5 beta 13).

##### Image cropping

Some stations broadcast rectangular images with side bars (e.g. France Info). When the bars are a single uniform colour the patch **center-crops to a clean square**; otherwise it **letterboxes** the image onto a square canvas. Either way images fit the launcher widget correctly without distortion.

---

#### How it works (technical)

##### DAB+ artwork

The stock radio app receives slideshow bitmaps via `onDabSlideShowChanged()` in `RadioService$DabTunerCallback` and forwards them to its own UI — but never publishes them to the Android `MediaSession` (`ALBUM_ART` metadata key). The launcher reads artwork exclusively from `MediaSession`, so it never received anything.

**This adds:**
- Forward of each received bitmap to `MediaSession` via `IRadioMBSCallback.setSessionMetadataDabBitmap()`
- Per-station disk cache (`dab_<serviceId>.jpg`) — saved on receive, restored on tune
- Uniform-colour side-bar crop to square, with letterbox fallback for non-uniform bars
- Proper synchronization (`synchronized(mMBSCallbacks)`) and null-guards matching the existing code patterns

##### Auto-resume

At boot the car sends `RadioService.onStartCommand()` a "resume as source" command (event `0x8006`), which the stock code handles via `resumeOnlySource()` / `resumeDabOnlySource()` — these deliberately `mute(true)` and set the session to **PAUSED** (source loaded, silent). That is why the launcher shows the station name but nothing plays.

**This adds:** a gate at the top of `resumeOnlySource()` / `resumeDabOnlySource()` — when the **Auto-resume** preference is ON **and** the radio was playing at shutdown, it instead calls the radio's existing `resumeTunerChannel()` / `resumeDabTunerChannel()` (full tune + `PLAYING` state) so audio actually starts. The preference and last-playing state are persisted in `RadioSharedPreference`; the on-screen toggle and play-state tracking live in the FM/DAB presenters and fragments.

##### Live metadata while paused

Pausing routes through `RadioMBService.toSetSessionPlaybackStatePaused()`, which set the playback state to `STATE_PAUSED` **and** called `MediaSession.setActive(false)`. An inactive session is no longer the system's active media session, so the launcher stops receiving metadata/art updates even though the tuner is still decoding them (pause = `RadioTuner.setMute(true)` only — the tuner stays tuned).

**This removes** the `setActive(false)` call on pause. The state is still reported as `STATE_PAUSED` (correct play/pause button, audio stays muted), but the session stays **active**, so the existing slideshow/DLS/RDS forwarding (which already runs with no play-state condition) keeps the launcher's artwork and text live.

Everything is contained in the **radio APK** — the launcher APK is untouched. See [`patches/radio/`](patches/radio/) for the exact modified smali and resource files.

</details>

## Licence

The code of this project (the `helper/` sources, the `dash/` overlay, the `patches/` and the build script) is free software under the [GNU General Public License v3](COPYING) or later.

The original radio application it patches (`com.saicmotor.radio`) belongs to SAIC Motor and is not covered by this licence.

Personal project, not affiliated with SAIC / MG. Use at your own risk.
