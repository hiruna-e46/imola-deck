# Changelog

What changed in each release, newest first. Betas are published from the Unreleased section.

## Unreleased

This will be 0.2.0, the first public release.

### Added
- Home: Radio, All apps, a phone tile (Apple CarPlay, Android Auto or Phone) and a My car tile
  with your own text and photo, under the menu bar.
- The menu bar on every screen, Home included: the time and date, Wi-Fi and Bluetooth marks, and
  Quick controls, Back and Home keys on the driver's side. Quick controls is underlined while it is
  open. On Imola Deck's other screens the screen's name takes the date's place, so they need no
  title of their own; Settings keeps its two tabs in a row under the bar. On Now playing, the
  playing app's name above the song opens that app.
- Music card: while music plays, from Bluetooth or any app on the unit, the Radio tile shows the
  cover, the song and previous, play and next keys. Needs notification access.
- Now playing: one screen for every source, with the cover, song, artist, album, progress and
  large keys.
- All apps in three layouts: List, Cards and Grid. Your 5 most used apps come first, then every
  app from A to Z.
- Quick controls: Wi-Fi, Bluetooth, hotspot status, a shortcut to the unit's sound page and Night
  mode, in one sheet that works while driving.
- Settings in two tabs: Imola Deck for the launcher, and Unit with tiles that open the unit's own
  pages.
- Three accent reds (Dash red, Imola red and Cardinal red) and three text sizes.
- Driver side: what you press sits nearest you, for right-hand or left-hand drive.
- Night mode by sunset (from the unit's time zone, no location), by the headlights, or fixed.
- First run: two questions, the driver side and which phone you plug in, then a third step with
  cards for what is still missing: Imola Deck as the Home app, music from other apps and the Menu bar
  in other apps. Each card has a switch; Done opens Android's pages one at a time.
- Opening feedback: a tile or row says "Opening…" when an app takes a moment, and a short message
  says so when an app didn't open. If the radio app doesn't open, Imola Deck asks which app to use.
- Most used in All apps: worked out on the unit from the apps you open from Imola Deck over the
  last 30 days. Until there are five, the phone app and radio app chosen in Settings › Apps,
  then music, Bluetooth and a maps app fill the gaps. Reset keeps your most used apps.
- Settings › System shows whether Imola Deck is the Home app.
- This unit (Settings › Unit): the signals Imola Deck reads from the unit, each marked Working,
  Not seen yet or Not on this unit.
- Open the phone app at start-up (Settings › Start-up, off by default): once per drive.
- Menu bar in other apps (Settings › System, on by default): the same bar over other apps, so it
  is on every screen. It hides for the reverse camera, and for CarPlay and Android Auto, which draw
  their own bars. It is an Android accessibility service: Imola Deck switches it on by itself where
  the unit allows that, and otherwise the first run and Settings open Android's Accessibility page.
  Experimental: which app draws the reverse camera differs between units, so check with the car
  parked that the bar never covers the camera before driving with it on.
- Unit report (Settings › System): what the GitHub "My unit" form asks for, line by line in the
  form's order, with the form's address written out. Copy it by hand or take a photo of the
  screen. It shows no serial number, Android ID or Bluetooth/Wi-Fi address.
- Diagnostics (Settings › System): frame timing, the last crash, a Unit check of what the
  launcher can read and do on this unit, and the Discover logger for adding support for a unit.
  Their keys are clear buttons with one main action each, saves say where the file went (or that
  it wasn't saved), Clear and Reset ask first, a recording shows in the menu bar and is copied to
  the unit every 5 minutes, and phone numbers, Bluetooth names and Wi-Fi network names are hidden
  in logs.

### Changed
- Imola Deck is always full screen: its menu bar takes the place of Android's status and
  navigation bars, so the Full screen setting is gone.
- A new look from the Imola Deck design system: new buttons and switches, status tags such as
  Working and Not seen yet, every message in one band along the bottom of the screen, app faces
  set into the panel, and step dots in the first run.
- Bigger text: nothing is smaller than 24, and the main text on each screen is 32. Text size ›
  Large makes all text 15% bigger and Small 15% smaller, Android's own steps. Title weight now
  also sets the screen's name in the menu bar.
- Secondary text (the hint under a setting, sub-labels, captions and status lines) is a quieter
  grey, so the main text stands out.
- The driving lock is removed: Settings, the My car editor, the first run and All apps no longer
  lock or close while the car moves.
- All apps is your 5 most used apps, then every app from A to Z. Editing All apps (pin, hide,
  rename) and the Navigation app row in Settings › Apps are gone; earlier edits are cleared once.
- Menu bar in other apps shows the date beside the clock, and turns to its night colours with the
  launcher, also while the launcher is hidden behind another app.
- Settings › Home screen › Clock chooses 12-hour or 24-hour only: the clock is always in the menu
  bar, so its Off choice is gone (and is cleared from the saved settings once).
- The health log no longer says Android asked Imola Deck to free memory each time another app
  comes to the front.

### Permissions and privacy
- No internet permission. The app cannot reach the internet or the local network.
- `CHANGE_WIFI_STATE`, `BLUETOOTH` and `BLUETOOTH_ADMIN` for the Quick controls switches.
- `QUERY_ALL_PACKAGES` to list the unit's apps.
- `WRITE_SECURE_SETTINGS` is declared, but stock Android gives it only if you grant it yourself
  with `adb`. It lets the bar switch itself on, and back on after the unit closes the launcher.
- Saved logs hide serial numbers, the Android ID, Bluetooth and Wi-Fi addresses, and the values
  of settings that hold a device name, a network name or a password. They never contain the text
  of a notification. A log can still hold your phone's name or a song title: read it before you
  share it.
- When you opened each app from Imola Deck, for most used, stays on the unit: 30 days at most,
  in a file of its own. The launch history is not in the health log or a saved report; the
  health log notes only an app that failed to open.

See [PRIVACY.md](PRIVACY.md).
