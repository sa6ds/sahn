# Sahn

[![Watch the 30-second demo](screenshots/demo.jpg)](demo/sahn.mp4)

*Press the picture for the 30-second demo.*

Sahn is Arabic for the open courtyard at the center of a mosque or a home. It's a calm, fast home screen for Fire TV that replaces Amazon's. No ads and no sponsored rows: just your apps, prayer times, Quran radio, weather, your teams, and what's worth watching.

The whole screen is one HTML file, shown by a small Android app when you press Home. There are no accounts, no API keys and no server.

## What it does

- **Home:** the apps you opened last come first. Slides change by themselves: Makkah live, movies in theaters, new episodes, and your team's highlights.
- **Four designs for Home:** Widgets, Lock Screen, Shelf and Photo. Switch any time in Settings, Home.
- **Apps:** everything on the TV, movies in theaters and coming soon, free apps, and devices on HDMI such as an Xbox.
- **Movies:** story, scores, cast and trailer, plus a note when a movie comes out to stream.
- **Free live TV:** the sports, movies and news on now. Press one to open it in Pluto TV.
- **Quran:** up to six reciters, picked from a long list of stations, with a daily verse and a sleep timer. It switches to Surah Al-Kahf on Fridays.
- **Prayer times:** the whole day drawn as one sky, with the sun or moon where it is now, a countdown, reminders over any app, an optional adhan, and Ramadan countdowns.
- **Matches:** next games, league tables, and goal alerts over any app.
- **Look:** Liquid Glass panels over a soft wallpaper. The colors follow the time of day and the weather, and turn warmer after Isha.

## Pick your Home

| Widgets | Lock Screen |
| --- | --- |
| ![Widgets](screenshots/home-night.jpg) | ![Lock Screen](screenshots/home-lock.jpg) |

| Shelf | Photo |
| --- | --- |
| ![Shelf](screenshots/home-shelf.jpg) | ![Photo](screenshots/home-photo.jpg) |

## Gallery

| Day | Night |
| --- | --- |
| ![Apps, day](screenshots/apps-day.jpg) | ![Apps, night](screenshots/apps-night.jpg) |
| ![Quran, day](screenshots/quran-day.jpg) | ![Quran, night](screenshots/quran-night.jpg) |
| ![Matches, day](screenshots/matches-day.jpg) | ![Matches, night](screenshots/matches-night.jpg) |
| ![Prayer times, day](screenshots/prayer-day.jpg) | ![Prayer times, night](screenshots/prayer-night.jpg) |
| ![Weather, day](screenshots/weather-day.jpg) | ![Weather, night](screenshots/weather-night.jpg) |
| ![Settings, day](screenshots/settings-day.jpg) | ![Settings, night](screenshots/settings-night.jpg) |

| Movie page | Free live TV | Team page |
| --- | --- | --- |
| ![Movie page](screenshots/movie-page.jpg) | ![Free live TV](screenshots/on-now.jpg) | ![Team page](screenshots/team-page.jpg) |

Taken in a desktop browser, with a sample city, time and weather.

## Try it in a browser

```bash
cp settings.example.json settings.json
python3 -m http.server 8000
```

Open `http://localhost:8000` and use the arrow keys, Enter and Escape. Theater movies, free live TV, live video from Makkah and highlights need the TV app, because a web page can't fetch them by itself.

## Put it on a Fire TV

Built and tested on one TV: a Fire TV on Fire OS 7 (Android 9), from a Mac. Other models may need changes.

**1. Get the tools.** `build.sh` looks for them in `~/Library/Application Support/android-build`:

| Folder | What goes in it |
| --- | --- |
| `jdk/` | A Java JDK for macOS, so that `jdk/Contents/Home` exists |
| `build-tools/android-14/` | Android SDK Build Tools 34 |
| `platforms/android-34/` | Android SDK Platform 34 |

You also need `adb`, from Android's Platform Tools. To keep the tools somewhere else, change the paths at the top of `build.sh`.

**2. Set your city.** Copy `settings.example.json` to `settings.json` and edit it, or skip this and pick a city on the TV. Git ignores `settings.json`, so your location stays out of the repo. It does go inside the app you build, so don't share that file.

**3. Turn on ADB Debugging** in the TV's developer options.

**4. Build and install.**

```bash
bash tv-app/build.sh
bash tv-app/install.sh TV_ADDRESS
```

`install.sh` also turns on the app's accessibility service. That is how it notices the Home button and shows itself over Amazon's home screen. Unless you need ADB Debugging for something else, turn it off afterwards.

**Going back:** Amazon's home screen is under Settings, This TV. To remove this one completely, run `adb uninstall home.tv`.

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
| `HomeService.java` | Notices Home, and shows or hides the screen |
| `Page.java` | Runs the page and fetches what a web page can't |
| `Store.java` | Keeps pictures, fonts and lists on the TV |
| `Apps.java` | Finds and opens apps and HDMI inputs |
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
- **Privacy:** your city's coordinates go to Open-Meteo for the weather. Prayer times are worked out on the TV. There are no analytics.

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

No license has been chosen yet, so all rights are reserved for now. The parts that come from FireFrame stay under its MIT license.
