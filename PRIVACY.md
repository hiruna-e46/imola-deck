# Privacy

Imola Deck works entirely on your head unit. It has no internet permission, so it cannot send
anything anywhere: no accounts, no analytics, no crash reporting, no ads.

## What it reads

- The list of installed apps, to show them in All apps and to open the phone app, Radio and the
  others.
- The unit's speed, screen brightness, phone mode and driver-side setting, to follow the
  headlights, show whether the phone is connected and place the controls. The speed is only
  listed in the Unit report, the Unit check and About's Car signals: nothing locks while you
  drive.
- Your phone's name, as the unit announces it when CarPlay connects. It is shown on the phone
  tile and kept in memory only, never saved.
- What is playing in other apps, only if you grant notification access: the song, artist, cover
  and whether it is playing or paused. This includes Bluetooth music from your phone. It is shown
  on the Music card and Now playing, and kept in memory only.
- The unit's time zone and clock, to work out sunset and sunrise for night mode. No location is
  used. The unit's count of its own start-ups is read to tell a new drive from the last one.
- Whether Wi-Fi, Bluetooth and the hotspot are on, whether Wi-Fi is connected, and the name of
  the connected Bluetooth device when the unit gives it. To find it the app asks Android which
  paired device is connected, and holds that device's address in memory to notice when it
  disconnects. They are shown in Quick controls and on the bar, and kept in memory only. The
  Wi-Fi network's name is not read.
- Which app is in front, only while Menu bar in other apps is switched on, so the bar can show
  over other apps and hide for the reverse camera, the phone app and the apps you choose. See
  below.
- Facts about the unit's hardware and Android build (screen, memory, processor, graphics chip)
  and frame timing, while Diagnostics is open. They are shown, not kept.
- The unit's chip, Android version, model, firmware name, screen size in pixels and, on units
  that report it, the CAN box's version, while the Unit report is open, for you to copy into the
  "My unit" form yourself. They are shown, not kept or sent.
- The Android ID, only so that it can be hidden from the logs below.

## What it keeps on the unit

- Your settings, and the text and photo you add to the My car tile.
- When you opened each app from Imola Deck over the last 30 days (up to 200 launches), so All
  apps can show your 5 most used first. It stays on the unit, in a file of its own, and is kept
  when you reset Settings. This launch history is not in the health log or any saved report; the
  health log notes only an app that failed to open, by its package name. Uninstalling the app
  removes it.
- Three yes-or-no notes of whether this unit has ever sent a speed reading, reported the phone
  connection, or dimmed its screen for the headlights, and a count of how many drives Imola Deck
  has seen begin (up to 100). The This unit sheet uses them to tell "not seen yet" from "not on
  this unit". These notes hold no speeds, times or places.
- A health log of the launcher itself: its starts, crashes, freezes and errors, which of its
  screens was open, which settings were changed (not the My car text), which of the unit's pages
  you opened, which app the Music card followed, when the bar showed or hid and for which app,
  when Wi-Fi or Bluetooth was switched from Quick controls, Android's own warnings about the app,
  and the last crash. Bluetooth/Wi-Fi addresses and the Android ID are hidden before a line is
  written.

All of this sits in the app's private storage and is removed when you uninstall the app.

## Permissions

The app's manifest asks for these and no others:

| Permission | Why |
| --- | --- |
| `QUERY_ALL_PACKAGES` | To list the unit's apps, and for Discover's scan |
| `CHANGE_WIFI_STATE` | The Wi-Fi switch in Quick controls |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | The Bluetooth switch and device name, up to Android 11 |
| `WRITE_SECURE_SETTINGS` | Switching the bar on. Held only if you grant it with `adb` (below) |

A library the app is built with (AndroidX Core) adds
`io.github.hiruna_e46.imoladeck.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` to the built app. The
app defines it for itself, no other app can hold it, and it gives access to nothing.

Notification access (for the Music card) and the accessibility service (for Menu bar in other apps)
are not permissions but switches in Android's own settings. Both are off until you turn them on,
except that Imola Deck switches the bar's service on by itself if you have granted the permission
below.

## What it can change on the unit

Wi-Fi and Bluetooth can be switched on or off when you tap their tiles in Quick controls. Neither
permission is an internet permission. Android's Bluetooth permission would also let an app talk to
a paired device; Imola Deck has no code that does.

Menu bar in other apps is an Android accessibility service. Imola Deck wants it on by default, but
Android keeps it off until you switch it on in Android's own Accessibility page (the first run
and Settings › System lead there). If you have granted the permission below, Imola Deck switches
it on by itself, which skips Android's page and its warning; switching it off in Settings ›
System stops that. Android tells it which app and
window came to the front; that message can also carry the window's title, which the bar never
looks at. It cannot read the contents of the screen (window content is switched off in its
declaration), and it never types or taps for you. Its Back and Home keys ask Android for Back and
Home. The names of the last apps and windows it was told about are kept in memory, so you can
hide the bar for one of them and so the Unit check can list them; your list of hidden apps is
saved with your settings.

`WRITE_SECURE_SETTINGS` is declared, but stock Android does not give it to an installed app. The
app holds it only if you run this yourself from a computer:

    adb shell pm grant io.github.hiruna_e46.imoladeck android.permission.WRITE_SECURE_SETTINGS

It is used for one thing: switching the bar's own accessibility service on, at start while the
bar is wanted (it is by default) and again after the unit has closed the launcher.

## Unit check

Settings › System › Diagnostics › Unit check lists what the launcher can read and do on this
unit: the firmware's build type, whether Wi-Fi, Bluetooth and music details are readable, which
of the unit's pages open, the launcher's own starts and restarts from the health log, the apps
the bar has seen, the last speed reading, and the names of the unit maker's apps. Serial numbers,
the Android ID and Bluetooth/Wi-Fi addresses are hidden. It stays on the unit unless you save it,
to the same places as a Discover log, and it is also added to Discover saves. It does not record
song titles, network names or your phone's name, only whether the unit gives them. Read it before
you share it all the same.

## Discover logs

Settings › System › Diagnostics › Discover is a tool for adding support for a head unit. It
records only while you have pressed Start, and a log leaves the unit only if you save it and copy
it off yourself. While it records, the menu bar shows an amber dot, and a copy of the log so far
is written on the unit every 5 minutes, when the screen goes off and when recording stops, to
`Android/data/…/files/ImolaDeck/imoladeck-discover-autosave.txt`, each copy over the last.

A log holds a lot: the unit's installed apps and content providers, its system properties and
settings, the broadcasts it sends, media sessions, key presses, which app posted what kind of
notification (never its title or text), which windows came to the front (only while the bar in
other apps is on), when one of the unit's cameras was taken into use (no picture is read), a
Unit check read at the moment of the save, and the health log above.

Serial numbers, the Android ID and Bluetooth/Wi-Fi addresses are hidden, and so are the values
of settings that hold a device name, a network name or a password. In the broadcasts it records,
a caller's or contact's number and name, a paired phone's name and a Wi-Fi network's name are
hidden, and so is any phone number written with a + or after a key that names one. A log can
still contain personal details where the unit announces them some other way: your phone's name, a Wi-Fi
network's name, song titles. **Read a log before you share it, and never post one in a public
issue.**

A saved log is written where you choose (a USB stick), or to the unit's shared storage
(`Download/ImolaDeck`, or `Android/data/…/files/ImolaDeck` on Android 9 and earlier). That is
outside the app's private storage: other apps on the unit may be able to read it, and on newer
Android versions it stays after an uninstall. Delete saved logs once you have copied them.

## Changes

If this ever changes, it will be listed in [CHANGELOG.md](CHANGELOG.md) and described here first.
