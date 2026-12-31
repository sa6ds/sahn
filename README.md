# Sahn

[![Sahn's home screen](screenshots/home-night.jpg)](https://sahn-tv.vercel.app)

**[Website](https://sahn-tv.vercel.app)** · **[Try it in your browser](https://sahn-tv.vercel.app/try/)** · **Download for [Fire TV](https://github.com/sa6ds/sahn/releases/latest/download/sahn.apk), [LG](https://github.com/sa6ds/sahn/releases/latest/download/sahn-lg.ipk), [Samsung](https://github.com/sa6ds/sahn/releases/latest/download/sahn-samsung.wgt) or [Fire TV with Vega](https://github.com/sa6ds/sahn/releases/latest/download/sahn-vega.vpkg)** · [Watch the demo](demo/sahn.mp4)

Sahn is Arabic for the open courtyard at the center of a mosque or a home. It's a calm, fast home screen for Fire TV that replaces Amazon's. No ads and no sponsored rows: just your apps, prayer times, Quran radio, weather, your teams, and what's worth watching.

The whole screen is one HTML file, shown by a small Android app when you press Home. There are no accounts, no API keys and no server. It also runs in any browser, on a computer or a phone.

## What it does

- **Home:** the apps you opened last come first. Slides change by themselves: Makkah live, movies in theaters, new episodes, and your team's highlights.
- **Four designs for Home:** Widgets, Lock Screen, Shelf and Photo. Switch any time in Settings, Home.
- **Apps:** everything on the TV, movies in theaters and coming soon, free apps, and devices on HDMI such as an Xbox.
- **Movies:** story, scores, cast and trailer, plus a note when a movie comes out to stream.
- **Free live TV:** the sports, movies and news on now. Press one to open it in Pluto TV.
- **Quran:** up to six reciters, picked from a long list of stations, with a daily verse and a sleep timer. It switches to Surah Al-Kahf on Fridays.
- **Prayer times:** the whole day drawn as one sky, with the sun or moon where it is now, a countdown, reminders over any app, an optional adhan, and Ramadan countdowns.
- **Night shift for Fajr:** the whole TV gets darker and warmer around Fajr, in every app, then slowly brightens. Choose how dark and when it ends in Settings, Prayer.
- **Weather:** the next hours and days for your city.
- **Matches:** your own teams, next games, league tables, and goal alerts over any app.
- **Prayer times that match your mosque:** many ways to calculate them, each prayer can move by a few minutes, and each can have its own notes.
- **Make it yours:** hold Select on an app to move, hide or remove it. Choose what Home shows, which slides play, the text size, the background color and a 12 or 24 hour clock.
- **Rests when you do:** a big quiet clock when nobody touches the remote, and after two hours the TV may sleep. Both can be changed or turned off.
- **Updates on the TV:** Settings, This TV tells you when there's a new version, and installs it when you say so.
- **First start:** pick your city on the screen, and it's ready.
- **Look:** Liquid Glass panels over a soft wallpaper. The colors follow the time of day and the weather, and turn warmer after Isha.

## Pick your Home

| Widgets | Lock Screen |
| --- | --- |
| ![Widgets](screenshots/home-night.jpg) | ![Lock Screen](screenshots/home-lock.jpg) |

| Shelf | Photo |
| --- | --- |
| ![Shelf](screenshots/home-shelf.jpg) | ![Photo](screenshots/home-photo.jpg) |

| Widgets, by day |
| --- |
| ![Widgets by day](screenshots/home-day.jpg) |

## Gallery

| Day | Night |
| --- | --- |
| ![Apps, day](screenshots/apps-day.jpg) | ![Apps, night](screenshots/apps-night.jpg) |
| ![Quran, day](screenshots/quran-day.jpg) | ![Quran, night](screenshots/quran-night.jpg) |
| ![Matches, day](screenshots/matches-day.jpg) | ![Matches, night](screenshots/matches-night.jpg) |
| ![Prayer times, day](screenshots/prayer-day.jpg) | ![Prayer times, night](screenshots/prayer-night.jpg) |
| ![Weather, day](screenshots/weather-day.jpg) | ![Weather, night](screenshots/weather-night.jpg) |

| Home on a phone | Prayer times | Quran | Weather |
| --- | --- | --- | --- |
| ![Home on a phone](screenshots/phone-home.jpg) | ![Prayer times on a phone](screenshots/phone-prayer.jpg) | ![Quran on a phone](screenshots/phone-quran.jpg) | ![Weather on a phone](screenshots/phone-weather.jpg) |

Taken in a desktop browser, with a sample city, time and weather.

## Use it on a computer

Open **[the live version](https://sahn-tv.vercel.app/try/)**. It remembers your city and settings in that browser.

To run your own copy:

```bash
git clone https://github.com/sa6ds/sahn.git
cd sahn
python3 -m http.server 8000
```

Open `http://localhost:8000`. Use the mouse, or the arrow keys, Enter and Escape. To start with your own city and teams, copy `settings.example.json` to `settings.json` and edit it.

Theater movies, free live TV, live video from Makkah and highlights need the TV app, because a web page can't fetch them by itself.

## Put it on a Fire TV

Built and tested on one TV: a Fire TV on Fire OS 7 (Android 9). Other models may need changes. It also runs on a Google TV emulator (Android 14), but hasn't been tried on a real Google TV. Fire TVs that run Vega OS, such as the Fire TV Stick 4K Select, need [their own version](#put-it-on-a-fire-tv-with-vega).

**1. Turn on ADB Debugging** in the TV's developer options. The [website](https://sahn-tv.vercel.app/#get) shows where to find it.

**2. Get two things on your computer:** [sahn.apk](https://github.com/sa6ds/sahn/releases/latest/download/sahn.apk), and `adb` from Google's [Platform Tools](https://developer.android.com/tools/releases/platform-tools).

**3. Install it.** On a Mac or Linux, from a copy of this repo:

```bash
bash tv-app/install.sh TV_ADDRESS path/to/sahn.apk
```

Or run the commands yourself, on any computer:

```bash
adb connect TV_ADDRESS
adb install -r sahn.apk
adb shell settings put secure enabled_accessibility_services home.tv/home.tv.HomeService
adb shell settings put secure accessibility_enabled 1
```

The last two lines turn on Sahn's accessibility service. That is how it notices the Home button and shows itself over Amazon's home screen. They replace any other accessibility service, such as VoiceView, so use `install.sh` if you have one: it keeps the others.

**4. Press Home** and pick your city. Unless you need ADB Debugging for something else, turn it off.

**Without a computer:** you can also install `sahn.apk` from the TV itself, with an app that downloads files. Sahn then opens from your apps list like any other app, but doesn't take over the Home button.

**Updating:** version 1.1 and older can't update themselves, so install the next version the same way as the first. After that, use Settings, This TV, Check for updates. The first time, the TV asks you to allow Sahn to install apps.

**Going back:** Amazon's home screen is under Settings, This TV. To remove Sahn completely, run `adb uninstall home.tv`.

## Put it on an LG or Samsung TV

For TVs from 2022 or newer. **This is new and hasn't been tried on a real LG or Samsung TV yet**, only in Chrome with a simulated remote. If you try it, [say how it went](https://github.com/sa6ds/sahn/issues).

No app store is involved. Both TVs have a developer mode that accepts apps from your computer:

- **LG:** turn on LG's [Developer Mode app](https://webostv.developer.lge.com/develop/getting-started/developer-mode-app), then install [sahn-lg.ipk](https://github.com/sa6ds/sahn/releases/latest/download/sahn-lg.ipk) with [webOS Dev Manager](https://github.com/webosbrew/dev-manager-desktop). Developer Mode runs out after a while, and the TV then removes the app, so press Extend before that.
- **Samsung:** turn on [Developer Mode](https://github.com/Apps2Samsung/Apps2Samsung/wiki/FAQ), then install [sahn-samsung.wgt](https://github.com/sa6ds/sahn/releases/latest/download/sahn-samsung.wgt) with [Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung). It signs the app with your own free Samsung account.

The [website](https://sahn-tv.vercel.app/#get) has the steps. Sahn is an app you open there, not the home screen. It can't show reminders over other apps, wake the TV, dim other apps or keep the Quran playing behind them. Theater movies, free live TV, live video from Makkah and highlights may be missing.

## Put it on a Fire TV with Vega

The newest sticks, such as the Fire TV Stick 4K Select, run Amazon's Vega OS, which can't open Android apps. This version is for them. **It runs on Amazon's simulated stick, but hasn't been tried on a real one yet.** If you try it, [say how it went](https://github.com/sa6ds/sahn/issues).

You need a Mac or Linux computer, a free [Amazon developer account](https://developer.amazon.com) and Amazon's free [Vega SDK](https://developer.amazon.com/docs/vega/latest/install-vega-sdk).

1. On the TV, open Settings, My Fire TV, About, and press OK seven times on the TV's name. In Developer Options, turn on Developer Mode. It shows a 6-digit code.
2. Download [sahn-vega.vpkg](https://github.com/sa6ds/sahn/releases/latest/download/sahn-vega.vpkg), and [connect the TV to the computer](https://developer.amazon.com/docs/vega/0.24/run-apps).
3. In the download's folder:

```bash
vega devmode login
vega devmode enable-device --code YOUR_CODE   # the TV restarts
vega device install-app --packagePath sahn-vega.vpkg
```

Sahn is an app you open there too, with the same limits as on LG and Samsung. Theater movies, live video and highlights do work.

## Build the LG, Samsung and Vega files yourself

You need a Mac (for the icons) and Node. The Vega file also needs the Vega SDK, and is left out without it.

```bash
cd other-tvs && npm install && npm run build
```

## Build the TV app yourself

You need a Java JDK (17 or newer), and Android SDK Build Tools 34 and Platform 34. Android Studio can install all of them. Set `ANDROID_HOME` and `JAVA_HOME` if the script doesn't find them.

```bash
bash tv-app/build.sh          # your own copy, with your settings.json inside
bash tv-app/build.sh public   # a copy with no settings, safe to share
```

Git ignores `settings.json`, so your location stays out of the repo. The first command does put it inside the app, so don't share that file. Android only updates an app with a copy signed by the same key, so uninstall the ready-made app before installing one you built.

## Make it yours

Most things can be changed on the TV, in Settings. The rest is near the top of the script in `index.html`, under "Things you can change":

| Name | What it sets |
| --- | --- |
| `DEFAULTS` | The Quran stations you start with |
| `TEAMS` | Your teams: ESPN's team number, then the name |
| `LEAGUES` | The leagues on the Matches page |
| `AYAHS` | The daily verses |

`DEF`, a little further down, holds how every setting starts, including which Home design comes first (`design`). After that, `TABLE` and `TC` set a team's league table and color, and `APPS` holds the app tiles.

### How it fits together

| File | Job |
| --- | --- |
| `index.html` | Every page, style and animation |
| `other-tvs/` | Turns `index.html` into the LG, Samsung and Vega apps. `bridge.js` does there what the Java files do on Fire TV |
| `site/` | The website, put together by `site/build.sh` |
| `HomeService.java` | Notices Home, and shows or hides the screen |
| `Page.java` | Runs the page and fetches what a web page can't |
| `Store.java` | Keeps pictures, fonts and lists on the TV |
| `Apps.java` | Finds and opens apps and HDMI inputs |
| `Updates.java` | Looks for new versions, checks them and installs them |
| `Reminders.java`, `Notice.java` | Notes over other apps |
| `Leaving.java`, `VolumeBar.java`, `Equalizer.java` | The few moving parts drawn outside the page, to stay smooth |

The Java files are in `tv-app/src/home/tv/`.

## Keeping it fast

TV chips are slow, mostly at drawing. These rules came from measuring on the real TV:

- Only the highlighted tile has a soft shadow. Blurred shadows cost more than anything else tested, so the light inside the glass is made of plain gradients.
- Animate movement, not colors or shadows. Nothing moves while the screen is idle.
- Hidden pages and off-screen rows aren't drawn, and posters load just before they scroll into view.
- Change only the parts of a page that differ. Don't rebuild it.
- Do nothing while another app is open.

| On the TV | Before | After |
| --- | --- | --- |
| Script time to open Apps | 91 to 124 ms | 9 to 11 ms |
| Script time to open Quran | 48 to 57 ms | 13 to 25 ms |
| Page blocked while starting | 1.26 s | 0.68 s |
| Downloads at startup | 119 | 49 |

## Good to know

- **Sources can break.** Several aren't official APIs: movies are read from Rotten Tomatoes' web pages, YouTube videos from YouTube's pages, and matches and channels from ESPN's and Pluto TV's undocumented feeds. If one changes, that part goes missing.
- **Changing HDMI inputs** works by pressing the tile on Amazon's own home screen, so an Amazon update could break it.
- **Goal alerts** pass their tests but haven't been seen in a real match yet.
- **Privacy:** your city's coordinates go to Open-Meteo for the weather. Prayer times are worked out on the TV. Once a day the TV asks GitHub whether there's a new version; you can turn that off. There are no analytics.

## Credits

- **Home button method:** [FireFrame](tv-app/LICENSE-FireFrame.txt) by CJ Dyas, MIT license.
- **Movies:** Rotten Tomatoes and Fandango, and Apple's top movies list.
- **Shows:** TVmaze.
- **Live TV:** Pluto TV.
- **Matches:** ESPN.
- **Weather and city search:** Open-Meteo.
- **Quran:** alquran.cloud and Islamic Network for verses and audio, and mp3quran.net, Qurango and RadioJar for stations.
- **Adhan:** aladhan.com.
- **Video:** YouTube, including Saudi Quran TV.
- **Fonts:** Inter and Amiri Quran, from Google Fonts.

App names, logos, team crests, posters and photos belong to their owners. This project isn't affiliated with or endorsed by any of them, or by Amazon or Anthropic.

## License

[MIT](LICENSE): use it, change it and share it. The parts that come from FireFrame stay under [their own MIT license](tv-app/LICENSE-FireFrame.txt).

The license covers the code. App names, logos, team crests, posters and photos belong to their owners.
