<p align="center"><img src="screens/quietcycle-icon.svg" width="96" height="96" alt="QuietCycle icon"></p>

<h1 align="center">QuietCycle</h1>

<p align="center"><b>A private period diary.</b><br>A free Android app. No adverts, no tracking, no internet access.</p>

<p align="center"><a href="https://torusapps.com/quietcycle/"><b>Download QuietCycle APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/quietcycle/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/quietcycle-1.webp" width="220" alt="QuietCycle screen 1"> <img src="screens/quietcycle-2.webp" width="220" alt="QuietCycle screen 2"> <img src="screens/quietcycle-3.webp" width="220" alt="QuietCycle screen 3"></p>

## Open source

QuietCycle is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`QuietCycle/`](QuietCycle/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds QuietCycle from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on QuietCycle by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd QuietCycle
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
python3 ../.github/verify_apk.py QuietCycle.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

## About QuietCycle

QuietCycle logs your periods and symptoms, shows your next period as an honest range and has 44 short guides drawn from NHS pages, with a PDF for your GP. It has no internet permission, so nothing leaves your phone.

### Every day

- **The cycle ring:** One look shows the day of your cycle, your period days and what is coming, drawn as a ring that fills as the cycle goes on.
- **Logging in a few taps:** Flow, pain, the signs of a heavy period, body, mood, discharge and a note. Every tap is saved as you make it.
- **A calendar you can edit:** Add or correct period days for any month in one go, including past periods, so the estimates start from your own pattern.

### Honest estimates

- **A range, not a single date:** Your next period is shown as a likely date with a range either side and a plain label for how sure the estimate is.
- **Worked out from your own cycles:** It uses the middle value of your last six cycles, so one odd month does not throw it off. Nothing is assumed to be 28 days.
- **Fertile days, clearly marked as an estimate:** Shown as a wide span using the NHS figures, with a reminder each time that it is not a method of contraception. You can switch them off.

### For every stage

- **Periods just started:** A setting that hides sex, contraception and pregnancy throughout, with five starter guides.
- **Trying for a baby, and pregnancy:** NHS advice in the app's own words, with no "best day" prompts. In pregnancy the estimates pause and the weeks are counted.
- **Perimenopause:** Extra symptoms to log, and a note when twelve months have passed without a period.

### Understanding

- **44 short guides:** Plain English, a minute or two each, on periods, pain, heavy bleeding, PMS, conditions, pregnancy and the menopause. Each names the NHS page it comes from and that page's review date.
- **Worth mentioning to a GP:** Gentle cards when what you have logged matches something the NHS says to get checked, such as periods lasting longer than 7 days.
- **Patterns, trends and a PMS diary:** See which symptoms come when, how your cycle lengths vary, and compare the week before a period with the week after.

### Your record

- **A report for your GP:** One or two pages as a PDF: your periods, cycle lengths, heavy-bleeding signs, pain and symptoms. Facts only, with a preview first.
- **Backup and spreadsheet:** A backup file locked with your own password, and a plain spreadsheet of every logged day if you want one.
- **Share an update:** A simple picture to send to a partner or parent through your own messaging app. The app itself sends nothing.

### Private by design

- **It cannot go online:** QuietCycle has no internet permission. There is no account, no server, no advertising and no tracking.
- **Locked and discreet:** Encrypted on your phone, an optional PIN or fingerprint lock, screenshots blocked, and a home-screen name and icon of your choice.
- **Reminders that give nothing away:** A reminder before your period and a daily nudge to log, both off until you switch them on, worded discreetly unless you choose otherwise.

## Download the QuietCycle APK

- **Official download:** [torusapps.com/quietcycle](https://torusapps.com/quietcycle/), with the app's screens, release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/quietcycle/releases).
- **Needs:** Android 8 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | No |

Full details: [privacy policy](https://torusapps.com/quietcycle/privacy/) and [terms of use](https://torusapps.com/quietcycle/terms/).

---

QuietCycle is developed by Jonathan Jackson and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
