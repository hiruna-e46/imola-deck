# Imola Deck

Imola Deck is a home screen (launcher) for the aftermarket Android head units fitted to older
BMWs. Its look is inspired by BMW's 2012 to 2018 iDrive screens: dark background, large tiles, a
red accent. The code, layout and icons are original. The typeface is Barlow, an open font (see
Licence).

> **Unofficial project.** Imola Deck is an independent, non-commercial open-source project. It is
> not affiliated with, endorsed by, sponsored by or approved by Bayerische Motoren Werke AG (BMW),
> any BMW Group company, Apple or Google. BMW, iDrive and BMW's model designations are trademarks
> of BMW AG. They are named here only to say which cars the project fits and what inspired its
> look. Apple CarPlay is a trademark of Apple Inc. Android and Android Auto are trademarks of
> Google LLC. Bluetooth is a trademark of Bluetooth SIG, Inc. Wi-Fi is a trademark of Wi-Fi
> Alliance. This project contains no BMW software, logos, icons, fonts or artwork.

## What it has been tested on

So far it has been driven in one car, an E46, on one unit:

| Part | Tested with |
| --- | --- |
| Head unit | AutoChips AC8257, Jancar firmware, 1024×600 |
| Android | 9 (API 28). The unit's own Settings say 12 |
| CAN box | Raise, for the 3 Series 1998 to 2006 |
| CarPlay app | CPLink |

## Will it work on my unit?

Probably as a home screen, yes, but nobody has tried: it has only been run on the unit above.

It is built for Android 8 and later. Its screens have been drawn on a computer at sizes from
800×480 to 2000×1200, ultra-wide panels included, and they fit. An upright screen works but is
not laid out for yet. Finding your CarPlay, Android Auto and radio apps, the Music card, Now
playing and Quick controls use standard Android, so they should not depend on the unit.

What depends on the unit is what the car tells it. The car's speed (listed in the Unit report)
and the "connected" line on the phone tile are read the way Jancar firmware on AutoChips units
sends them. On a unit that sends them another way those features stay off and the rest carries
on. Settings › Unit › This unit shows which signals have arrived.

If you try it, please tell us how it went, working or not, with the
[My unit form](https://github.com/hiruna-e46/imola-deck/issues/new?template=unit_report.yml).
It asks for the lines on Settings › System › Unit report: type them in, or attach a phone photo
of that page instead. The page shows the app's version, the unit's chip, model, firmware and
Android version, the screen's resolution, the driver side and which car signals are working,
and nothing that identifies you or the unit. Reports are how other units' signals get added:
they cannot be guessed.

## Screens

| Home | All apps |
| --- | --- |
| ![Home: the menu bar, My car with a photo, the phone tile, Music and All apps](docs/images/home.png) | ![All apps as a list beside the Home dial, most used first](docs/images/all-apps.png) |

| Quick controls | Now playing |
| --- | --- |
| ![Quick controls over Home](docs/images/quick-controls.png) | ![Now playing with cover, song and keys](docs/images/now-playing.png) |

![Home, then All apps opening as a list, scrolled down and back up, and closing again](docs/images/home-all-apps.gif)

The pictures are drawn by the app's own screen code on a computer, at 1024×600, right-hand drive,
with a made-up song. The My car tile shows the maintainer's own text and car, with the badge and
number plate painted out. They are not photos of a unit, where small details can differ. The
moving picture is drawn the same way, frame by frame at the speed the app asks for, and a white
dot marks each tap. A unit may play it less smoothly.

Home is one page: Radio and All apps on the driver's side, then the phone tile (Apple CarPlay,
Android Auto or Phone) and a My car tile with your own text and photo. While music plays, Radio
becomes a Music card with the cover, the song and previous, play and next keys. Tapping it opens
Now playing.

All apps shows your 5 most used apps first, then every app from A to Z. Until you have opened a
few, the apps for driving fill the top five. It has three layouts: List (a list on an arc beside
a dial that is the Home button), Cards and Grid.

The menu bar runs along the top of every screen, Home included: the time and date, Wi-Fi and
Bluetooth marks, and Quick controls, Back and Home keys on the driver's side.

Quick controls, the key in the menu bar, holds Wi-Fi, Bluetooth, hotspot status, a shortcut to
the unit's sound page and Night mode. Settings opens from there. It has two tabs: Imola Deck
(Display, Home screen, Apps, Start-up, System) and Unit (tiles that open the unit's own pages).

Every screen mirrors for left-hand and right-hand drive. Text is never smaller than 24 (on a
1024×600 screen), and the main text on each screen is 32; Settings › Display › Text size › Large
makes all of it 15% bigger, and Small 15% smaller. The menu bar is as tall as the unit's status
bar; its keys grow with that height, while its text stays at 24. On Home it shows the time and
date; on Imola Deck's other screens the screen's name takes the date's place.

Menu bar in other apps (Settings › System, on by default) draws the same bar over other apps, so
it is on every screen, also on units with no Back button. It hides for the reverse camera and for
CarPlay and Android Auto, which draw their own bars. It is an Android accessibility service:
Imola Deck switches it on by itself where the unit allows that, and otherwise the first run opens
Android's Accessibility page for you to switch it on. It is experimental. See Known limits.

## Install

There is no release yet. Until one is published the Releases page is empty, and the only way to
try Imola Deck is to build it (see [CONTRIBUTING.md](CONTRIBUTING.md)).

Once there is one: open Releases on this repository's page and download the newest
`ImolaDeck-x.y.z.apk`. Versions marked Pre-release are betas.

1. Copy the `.apk` to a USB stick and plug it into the unit.
2. Open the unit's file manager and tap the file. If Android asks, allow installs from the file
   manager ("Install unknown apps").
3. Press the unit's Home key. When it asks which app to use, choose Imola Deck and Always. If it
   doesn't ask, open Imola Deck from the unit's app list, then Quick controls › Settings ›
   System › Default home app.
4. Answer the two first-run questions: which side the steering wheel is on, and which phone you
   plug in.
5. Tap the phone tile. If the phone app can't be found, Imola Deck asks you to pick it once.

To update, install the newer `.apk` over the old one. Your settings stay. To go back to the
stock screen, open the unit's Android settings › Apps › Default apps › Home app (the path
differs between units) and choose the original launcher.

Releases are signed with one project key, and Android refuses an update signed with any other.
[SECURITY.md](SECURITY.md) gives the key's fingerprint.

## What it reads from the unit

Found with the built-in Discover logger (Settings › System › Diagnostics) on the unit above.
Where a signal does not exist, the feature that needs it stays off. Settings › Unit › This unit
shows which signals your unit has sent.

| Signal | Used for |
| --- | --- |
| Media sessions (needs notification access) | The Music card and Now playing |
| `Settings.Global` `phoneMode` | The phone tile's Connected line |
| `Settings.System` `screen_brightness` dropping | Night mode › Headlights |
| `com.autoai.action.carinfo` `driving_speed` | The Unit report's car signals only |
| The unit's time zone and clock | Night mode › Sunset |
| `persist.jancar.right.drive` | The starting answer for Driver side |

The app has no internet permission and sends nothing anywhere. [PRIVACY.md](PRIVACY.md) lists
everything it reads, keeps and can change.

## Driving

Set Imola Deck up while parked. It is a hobby project that has been driven in one car. Nobody has
assessed it against any rule on driver distraction, and it comes with no warranty (see the
licence).

Nothing locks while the car moves: Settings, the My car editor and every other screen work the
same parked or driving, and what is safe to touch is up to the driver. This departs from
guidelines such as NHTSA's driver-distraction guidelines, which ask for settings and typing to be
locked while moving.

## Known limits

- Menu bar in other apps must not cover the reverse camera, and how a unit shows its camera differs.
  On the tested unit the camera gives no signal an app can see, so whether the bar stays out of
  its way there is not yet confirmed. The bar is on by default: check with the car parked before
  driving, and switch it off in Settings › System if it ever covers the camera.
- Door, temperature and other CAN readouts are not shown. The CAN box gives them only to the
  unit's built-in apps.
- Night mode › Sunset works from the unit's time zone, not its location. Far from the zone's
  reference city it can be out by an hour or more. Use Headlights there.
- English only, with a 24-hour or 12-hour clock and a fixed date format.
- Android 10 and later are untested.

## Building it yourself

See [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence

Imola Deck is licensed under the [Apache License 2.0](LICENSE). That covers the code, the
documents and the drawn pictures. It does not cover the car photo in `docs/images/home.png` and
`docs/images/home-all-apps.gif`, which stays the maintainer's, or the Barlow font files, which
have their own licence (below). It grants no rights to any trademark.

It bundles the Barlow typeface, © 2017 The Barlow Project Authors, under the SIL Open Font
License 1.1 ([OFL-Barlow.txt](OFL-Barlow.txt)). The app ships no car photo: the My car tile uses
the one each owner adds. Third-party notices are in [NOTICE](NOTICE) and on the app's
Settings › System › About Imola Deck screen.
