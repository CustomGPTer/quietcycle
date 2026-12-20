# QuietCycle security

This page explains how QuietCycle keeps your cycle private, in plain terms, with pointers to the code so anyone can check it.

## No internet

QuietCycle has no internet permission. There is no account, no server and nothing for anyone else to read. Links to torusapps.com open in your own browser.

## What QuietCycle keeps

- Everything you log is encrypted with AES-GCM using a key held in Android Keystore.
- Backups are locked with your own password (key stretched with PBKDF2-HMAC-SHA256).
- An optional PIN or fingerprint lock, screenshots blocked, a home-screen name and icon of your choice, and Android backup switched off.
- Reminders are off until you switch them on, and are worded discreetly.

## Permissions

Notifications (reminders), starting after a restart (to keep reminders) and fingerprint (optional). Nothing else. No adverts, trackers or analytics.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds QuietCycle from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "QuietCycle security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
