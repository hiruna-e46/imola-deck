# Releasing

For the maintainer. A release is always started by hand; a push or a merge never publishes.

## Test builds

A push or a pull request only checks the code. It tests, lints and builds, but the signing key
is not used and no APK is kept.

For a build to install in the car, run the Build workflow by hand: Actions › Build › Run
workflow on `main`, with "publish" unticked. The run waits for the maintainer: open it, check
that it is on the commit you expect, press Review deployments, tick `signing` and approve. It
then signs the app and keeps the APK under Artifacts on its page for 14 days.

Anyone signed in to GitHub can download that APK while it is kept. Delete the run when the test
is done.

## Version numbers

The version lives in `gradle.properties` as `appVersion`, written `0.2.0` or `0.2.0-beta.1`.
Android's version code is worked out from it, so a beta sorts below its release and above
everything before it:

    major * 1,000,000 + minor * 10,000 + patch * 100 + (beta number, or 99 for a full release)

A beta of a later version blocks a fix release of an earlier one: 0.2.1 can't follow
0.3.0-beta.1. Publish the fix as part of the later version.

## Publishing

1. Open a pull request that sets `appVersion` and brings the changelog up to date. For a full
   release, rename the Unreleased section to `## 0.2.0 - 2027-01-31` (the version and the date).
   A beta takes its notes from Unreleased. For the first release, also take the "There is no
   release yet" paragraph out of the README's Install section. Merge it.
2. Run the Build workflow by hand on that commit, and run the hand test below on its APK,
   installed over the previous release.
3. Run the Build workflow on `main` with "publish" ticked, and approve it as for a test build.
4. Straight after, raise `appVersion` to the next beta, so later test builds don't share the
   published version's number.

The workflow refuses a version that isn't newer than every tag, builds and signs the app, checks
the signature against the pinned certificate, and publishes the APK with its mapping file and
the notes. Betas are marked as pre-releases. A bad release is fixed by a new patch version, never
by replacing files.

Leave "release immutability" switched off in the repository's settings. For a beta, the publish
step publishes the release first and adds the files after, which an immutable release would
refuse.

Before publishing, check:

- The checks are green on the exact commit, and its lint report has no new warning left
  unexplained.
- The permission list in the workflow log is unchanged, or the change is in the changelog and
  PRIVACY.md.
- A Discover log and a Unit check saved from that build have been read through for private data.

## The signing key

Android refuses an update signed with a different key, so losing the key means every user has to
uninstall and start again, and a leaked key lets someone else publish an update.

The key file and its password are kept by the maintainer outside GitHub, in two places. GitHub
holds a copy in three secrets of the `signing` environment (Settings › Environments). The
environment has the maintainer as required reviewer and allows `main` only, so a job can read
the secrets only on `main` and only after he has approved that run. "Prevent self-review" is
unticked, or he could not approve a run he started, and "Allow administrators to bypass" is
unticked. There are no signing secrets at repository level.

| Secret | Holds |
| --- | --- |
| `SIGNING_KEYSTORE_B64` | The key file, base64-encoded |
| `SIGNING_KEYSTORE_PASSWORD` | The key file's password |
| `SIGNING_KEY_PASSWORD` | The key's password. For this key it is the same as the file's |

The key's name inside the file, `imoladeck`, is written in the workflow. It is not a secret, and
as one it would be starred out of every log line that names the app.

The repository variable `SIGNING_CERT_SHA256` pins the certificate. The first signed build prints
the fingerprint to set it to; after that a build signed with any other key fails, and nothing can
be published until it is set.

To restore the secrets from the backup:

    base64 -i imoladeck.jks | pbcopy      # macOS; on Linux: base64 -w0 imoladeck.jks

Paste the result into `SIGNING_KEYSTORE_B64` in the `signing` environment and re-enter the other
two. Run the Build workflow by hand without "publish" and check that the certificate line in its
log matches `SIGNING_CERT_SHA256`.

The workflow uses the secrets only in a run started by hand. Without them such a run still
tests, lints and builds, and says that the build only checks the code.

## Hand test in the car

What matters most only exists on the head unit, so every build that goes into the car gets
part A, and a release also gets part B. Note the build (version and CI run number), whether it
was installed over an earlier version, and the unit. A step without a video or a saved log
counts as not run. A bug found in the car adds a step here in the same change as its fix.

### A. Every build (about five minutes)

1. Start from ignition off. Home appears with the right time; nothing flashes black.
2. Press the unit's Home key from another app. Home shows.
3. Open All apps, scroll, open an app, then come back to All apps with Back. The list draws fully
   and the dial returns. The app you opened already counts towards the 5 most used at the top, on
   the first frame, and the five stay in place while you look at the list. Go Home and open All
   apps again: the same.
4. Play music. The Music card shows the song; its keys work; Now playing opens.
5. Open Quick controls. Switch Bluetooth off and on.
6. Drive off. Nothing locks or closes: Settings and the My car editor work as they do parked.
7. The menu bar is at the top of Home, All apps (List, Cards and Grid), Settings, Now playing,
   the My car editor and the first run, with the right time; the date on Home and the first run,
   the screen's name everywhere else. Its Back key steps back as
   the unit's Back does, its Home key goes Home, and its Quick controls key opens and closes Quick
   controls just under the bar. No key is underlined on Home. Repeat with Text size › Large: nothing
   is cut off, and lists scroll.
8. Open another app. The same bar shows over it, in the same place, with no second bar on Home
   when you come back. It is not shown over CarPlay or Android Auto.
9. With another app in front, select reverse while parked. The menu bar must not sit on the
   camera picture.
10. Save a Discover log. Open it and search for your phone's name, its number, the unit's
    Bluetooth name, your Wi-Fi network's name and an address.

### B. Before a release (about twenty minutes more)

11. Wake after a short stop and after a night parked. The launcher is in front; the phone app
    opens only if Start-up says so.
12. Uninstall, install fresh, answer the first-run questions (the Menu bar in other apps card
    starts on), then install the update over it. Settings, the My car photo and notification
    access survive the update.
13. Every Settings row once.
14. Night mode with the headlights on and off, by day and after dark.
15. The phone tile with the phone connected and not connected.
16. My car editor: a large photo, a cut-out, and a cancelled picker.
17. Reset all settings. The car photo, the driver side, the first-run answers and the most used
    apps stay.
18. Diagnostics, Unit check and Discover open, record and save. The Unit report's lines match
    the "My unit" form and show no serial number or address.
