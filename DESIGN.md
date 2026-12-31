# Design notes

## Yes
- Clean and sleek, in the spirit of Apple's own screens: glass panels, big type, few items.
- Light and dark change by themselves.
- The highlighted item lifts and brightens.
- Several good versions become a setting with a sensible default.

## No
- No outline around the highlighted item.
- No illustrated backgrounds.
- Quran, never "music".

## Decided
- Four Home designs: Widgets, Lock Screen, Shelf, Photo. Default: Widgets. Tower was removed December 30, 2026 ("I don't think anyone's gonna use tower").
- Background color follows the weather. Time of day and fixed colors are in Settings, Look.
- Dark stays dark: whatever the weather or the team, the dark background is about as dark as Graphite, and the color only tints it. `DARK` (index.html) sets the limit. Light is untouched.
- Resting clock after 10 minutes, and the TV may sleep after 2 hours. Both can be turned off: the resting clock has its own switch in Settings, Home.
- Pages and lists glide by default. Settings, Look, Smooth movement turns that off for the earlier, quicker jumps.
- Night shift for Fajr: a dark, warm layer over every app, from 35 minutes before Fajr. Off, Low, Medium or High, in Settings, Prayer. Starts on Medium when the TV turns itself on for Fajr. Changes slowly, and a change in Settings shows itself for 4 seconds.
- Hold Select (or press Menu) on an app to open its own page.
- LG, Samsung and Vega show the same `index.html`. Things those TVs can't do are hidden or worded differently there (`BOX`), never shown broken.
- Nothing installs until someone presses Update.
- Widgets: right on the big tile goes to the next slide, and moves on after the last one. Holding right moves on at once.
- Highlights come only from the channels in `TRUST` (index.html): broadcasters first, then leagues and the clubs. No good video means no slide.

## Limits
- TV chips draw blurred shadows slowly. Only the highlighted tile has one; everything else uses gradients.
- Animate movement only, and nothing moves while the screen is idle.
- Some TVs never redraw a WebGL picture, so on TVs the background is drawn off screen and copied.
- Check every page at Standard and Largest text, light and dark, on a TV and a phone.
