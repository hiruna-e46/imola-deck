# Security

## Reporting a problem

Please don't open a public issue for a security problem. Use **Security › Report a
vulnerability** on this repository's GitHub page, which sends a private report to the maintainer.
If that button isn't there, open an issue titled "Security contact" with no details, and the
maintainer will arrange a private way to talk.

Useful to include: the app version (Settings › System › About Imola Deck), your head unit and
Android version, and the steps to reproduce it. Leave out serial numbers, addresses and raw
Discover logs.

## What is supported

Only the latest release gets fixes.

## Checking a download

Releases are built by this repository's GitHub Actions workflow and signed with the project key.
The SHA-256 fingerprint of its certificate is:

    2d3ddd98d0e354d264e54f6e0c8d980aa155d888e9f8521efe72ac490761ffd6

To check a file before you install it, run `apksigner verify --print-certs ImolaDeck-x.y.z.apk`
(apksigner comes with the Android SDK build-tools) and compare the line "certificate SHA-256
digest". Android also refuses an update signed with any other key, so if an "update" from
somewhere else won't install over your copy, don't uninstall to force it: it isn't from this
project.
