# Changelog

What changed in each release, newest first. Betas are published from the Unreleased section.

## Unreleased

This will be 0.2.0, the first public release.

### Added
- Home: Radio, All apps, a phone tile (Apple CarPlay, Android Auto or Phone) and a My car tile
  with your own text and photo. The top strip shows the time and date.
- Music card: while music plays, from Bluetooth or any app on the unit, the Radio tile shows the
  cover, the song and previous, play and next keys. Needs notification access.
- Now playing: one screen for every source, with the cover, song, artist, album, progress and
  large keys.
- All apps in three layouts: List, Cards and Grid. The apps for driving come first.
- Quick controls: Wi-Fi, Bluetooth, hotspot status, a shortcut to the unit's sound page and Night
  mode, in one sheet that works while driving.
- Settings in two tabs: Imola Deck for the launcher, and Unit with tiles that open the unit's own
  pages. On a unit that sends the car's speed, only Night mode can be changed while moving.
- Three accent reds (Dash red, Imola red and Cardinal red) and three text sizes.
- Driver side: what you press sits nearest you, for right-hand or left-hand drive.
- Night mode by sunset (from the unit's time zone, no location), by the headlights, or fixed.
- First run: two questions, the driver side and which phone you plug in, then a third step with
  cards for what is still missing: Imola Deck as the Home app, music from other apps and the Menu bar
  in other apps. Each card has a switch; Done opens Android's pages one at a time.
- Opening feedback: a tile or row says "Opening…" when an app takes a moment, and a short message
  says so when an app didn't open. If the radio app doesn't open, Imola Deck asks which app to use.
- Edit All apps (parked only): pin up to four apps to the top, hide apps you never use and
  rename them. Reset keeps these edits.
- Navigation app (Settings › Apps): your maps app is listed with the apps for driving.
- Settings › System shows whether Imola Deck is the Home app.
- This unit (Settings › Unit): the signals Imola Deck reads from the unit, each marked Working,
  Not seen yet or Not on this unit.
- Open the phone app at start-up (Settings › Start-up, off by default): once per drive.
- Menu bar in other apps (Settings › System, off by default): a slim bar with the clock and Quick
  controls, Back and Home keys over other apps. It is an Android accessibility service that you
  switch on yourself. Experimental: which app draws the reverse camera differs between units, so
  check with the car parked that the bar never covers the camera before driving with it on.
- Unit report (Settings › System): what the GitHub "My unit" form asks for, line by line in the
  form's order, with the form's address written out. Copy it by hand or take a photo of the
  screen. It shows no serial number, Android ID or Bluetooth/Wi-Fi address.
- Diagnostics (Settings › System): frame timing, the last crash, a Unit check of what the
  launcher can read and do on this unit, and the Discover logger for adding support for a unit.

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

See [PRIVACY.md](PRIVACY.md).
