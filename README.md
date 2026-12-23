# Claude TV Screen

![The home screen at night](screenshots/home-night.jpg)

A home screen for Fire TV: apps, prayer times, Quran radio, weather, matches, and slides with what to watch, highlights, and Makkah and Madinah live. Light by day, dark by night.

- `index.html` is the whole screen. It also opens in a normal browser.
- `tv-app/` is the small Android app that shows it when you press Home on the remote.

## Gallery

| Day | Night |
| --- | --- |
| ![Home, day](screenshots/home-day.jpg) | ![Home, night](screenshots/home-night.jpg) |
| ![Apps, day](screenshots/apps-day.jpg) | ![Apps, night](screenshots/apps-night.jpg) |
| ![Quran radio, day](screenshots/quran-day.jpg) | ![Quran radio, night](screenshots/quran-night.jpg) |
| ![Prayer times, day](screenshots/prayer-day.jpg) | ![Prayer times, night](screenshots/prayer-night.jpg) |
| ![Matches, day](screenshots/matches-day.jpg) | ![Matches, night](screenshots/matches-night.jpg) |
| ![Weather, day](screenshots/weather-day.jpg) | ![Weather, night](screenshots/weather-night.jpg) |

| Movie page | Free channels on now |
| --- | --- |
| ![Movie page](screenshots/movie-page.jpg) | ![On now](screenshots/on-now.jpg) |

![Team page](screenshots/team-page.jpg)

Sample city and clock times. Some screenshots are older than the current design.

## Set up

1. Copy `settings.example.json` to `settings.json` and put in your city.
2. Build: `bash tv-app/build.sh`. It expects a JDK, Android build tools 34 and the android-34 platform in `~/Library/Application Support/android-build`.
3. Turn on ADB Debugging on the TV, then run `bash tv-app/install.sh TV_ADDRESS`. This also turns on the app's accessibility service, which is how it notices the Home button. Turn ADB Debugging off afterwards.

Press Home three times quickly for Amazon's own home screen.

## Keeping it fast

Nothing animates while the screen is idle, there is no live blur on the TV, and pages and slides stay built in memory. Continuous animation makes the TV redraw the whole screen and slows every button press.

## Credits

- The Home button method comes from FireFrame (MIT, see `tv-app/LICENSE-FireFrame.txt`).
- Shows: TVmaze. Movies in theaters: Rotten Tomatoes and Fandango, with Apple's top movies feed as a fallback. Free channels: Pluto TV. Matches and tables: ESPN. Live video and highlights: YouTube.
- App names and logos belong to their owners.
