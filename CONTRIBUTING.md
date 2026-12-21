# Contributing to Imola Deck

Issues and pull requests are both welcome. One maintainer reviews every change and tests it in
a car, so small changes land sooner than large ones.

## Reporting

Use the Bug report form for something that doesn't work, and the My unit form to say how the app
runs on your head unit, even if everything works. The app has been driven on one unit so far,
so every unit report helps.

Never attach a raw Discover log, a serial number, an Android ID or a Bluetooth or Wi-Fi address
to a public issue. See [PRIVACY.md](PRIVACY.md).

## Building

You need JDK 17 and the Android SDK (platform 34, build-tools 34.0.0).

```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
tools/check.sh
```

`tools/check.sh` runs the formatter check (ktlint, fetched once and verified). `tools/check.sh -F`
reformats. A debug build can't install over a release (different signing key): uninstall the
release first.

## What a change has to respect

The reference unit reports Android 12 but runs API 28, so everything is planned against
Android 9 and anything newer needs a fallback.

The app is fully offline. No internet permission, no network code, no analytics or crash
reporting. CI fails a build whose APK asks for a network permission.

Every screen works by day and by night, with the driver on either side.

It is used in a moving car. Touch areas in the launcher's own screens are at least 76 dp tall,
text is readable at a glance (never under 24, main text 32, from the type scale in
`design/tokens.json`), and anything that needs reading or typing stays in Settings. Nothing
locks while the car moves, so keep every screen as calm to use driving as parked.

The unit's graphics chip is weak. Animate inside `graphicsLayer`, avoid off-screen layers, and
say in the pull request how you checked the frame rate (Settings › System › Diagnostics).

No BMW material: no logos, roundel, fonts, software or screenshots, and no "BMW" or "iDrive" in
the app's name. Describing compatibility ("for the E46") is fine.

No personal data in code, tests, screenshots or commit messages. (The Home picture in the
README shows the maintainer's own car and text, by his choice.)

Logic that doesn't need Android (timing rules, maths, text handling) goes in plain Kotlin with a
unit test under `app/src/test`, so it can be checked without a unit.

## Style

Code is formatted by ktlint with the settings in `.editorconfig`: 140 columns, no wildcard
imports.

A comment gives a reason, or a fact about the unit, the CAN box or Android that the code cannot
show. It is written in the present tense about the code as it is: how the code got there belongs
in the commit message. A fact about a unit says where it comes from ("seen on the AC8257",
"reported by LibreHU, not confirmed here").

Prose is in British spelling, wrapped at 100 columns. Menu paths are written as the app shows
them: Settings › System › About Imola Deck.

Commit subjects are imperative and at most 72 characters, with an area prefix where it helps
("Bar: hide while reversing"). One change per commit. The body says what was wrong, what the
commit does about it and how it was tested, including "not tested on a unit".

## Pull requests

Branch from `main` and open the pull request against `main`. Keep one change per pull request,
and add a line to the Unreleased section of [CHANGELOG.md](CHANGELOG.md) if a driver would notice
the change.

CI has to pass: format, unit tests, lint and a release build. It does not sign the build or keep
an APK; to try your change, build it yourself. Say what you tested and on which unit. If you
couldn't test on a unit, say so. The change stays marked unconfirmed until someone has.

You may use AI tools; say so in the pull request, and submit only code you have read, understand
and can explain yourself. Most of this project was written that way.

Be civil. Reports and reviews are about the code and the unit, not the person.

Releases are the maintainer's job and are described in [docs/releasing.md](docs/releasing.md).

By contributing you agree that your work is licensed under the [Apache License 2.0](LICENSE).
