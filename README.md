<p align="center">
  <img src="docs/logo.svg" width="96" alt="RailWatch logo" />
</p>

<h1 align="center">RailWatch</h1>

<p align="center">
  <strong>Know when to book, what's booked and what to do next, for every train trip.</strong><br />
  A private, offline-first Android app for planning Indian Railways journeys.
</p>

<p align="center">
  <a href="https://github.com/harish2k01/railwatch-app/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/harish2k01/railwatch-app?label=download&color=4C4DDC" /></a>
  <a href="https://github.com/harish2k01/railwatch-app/actions/workflows/release.yaml"><img alt="Release" src="https://img.shields.io/github/actions/workflow/status/harish2k01/railwatch-app/release.yaml?label=release" /></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/android-8.0%2B-3DDC84" />
  <a href="LICENSE"><img alt="Licence: GPL-3.0" src="https://img.shields.io/badge/licence-GPL--3.0-blue" /></a>
</p>

---

<p align="center">
  <img src="docs/screenshots/welcome.png" width="200" alt="1. Welcome" />
  <img src="docs/screenshots/booking-windows.png" width="200" alt="2. Booking windows explained" />
  <img src="docs/screenshots/add.png" width="200" alt="3. Add a ticket, journey, routine or holiday" />
  <img src="docs/screenshots/routines.png" width="200" alt="4. Routines and time off" />
</p>
<p align="center">
  <img src="docs/screenshots/permissions.png" width="200" alt="5. Permissions" />
  <img src="docs/screenshots/reminders.png" width="200" alt="6. Reminder settings" />
  <img src="docs/screenshots/about.png" width="200" alt="7. About RailWatch" />
</p>

## Features

- **Booking windows, worked out for you.** For every trip, RailWatch knows the day and minute booking opens,
  for both general and Tatkal (AC and non-AC), and reminds you before it does. If IRCTC changes the days or times,
  change them in the settings.
- **Routines.** Set a regular trip once, for example every Friday from Kanpur to Delhi, and RailWatch plans
  each journey months ahead.
- **Tickets.** Share an IRCTC PDF to RailWatch or pick it from Files. It reads the train, coach, berth, fare and
  PNR, links the ticket to its trip (or creates one) and keeps it available offline. A second ticket for the same trip is
  kept beside the first, with a daily reminder until you cancel the one you won’t use.
- **PNR status for every passenger.** Partly or fully cancelled tickets are flagged, and waitlisted or RAC trips
  get reminders to check again before travel.
- **Snooze.** Hold a trip’s reminders for 30 minutes, an hour or a day, then get reminded again.
- **Calendar** by month, week or agenda, with trips, booking windows and time off together.
- **Live booking countdown** on the lock screen in the last 15 minutes before a window opens.
- **Home-screen widget** showing the next thing to do: a window about to open, today's trip, trips to book.
- **Holidays and leave.** Trips that clash with time off are flagged, and long weekends are spotted.
- **Checklists** for each trip, built from your own lists: for every trip, a regular trip, a route, a class, a train or
  overnight travel. Add, leave out or skip a list on any trip, and get a reminder the evening before.
- **Stats**: your year in trains, Tatkal and booking streaks, records, and spending.
- **Phone calendar sync**, a notifications inbox, and a light and dark theme.
- **Export and restore**: everything, ticket PDFs included, in one file.

## Private by design

RailWatch has no account, no server, no analytics and no ads. Your plans and tickets stay in the app's private
storage on your phone. The only network requests are a PNR check you start yourself (you type the
CAPTCHA) and a daily check for a new RailWatch release. See the [privacy policy](PRIVACY.md).

## Install

Download the latest `RailWatch-x.y.z.apk` from
[**Releases**](https://github.com/harish2k01/railwatch-app/releases/latest), open it on your phone and allow
installing from that app when asked. Android 8.0 or newer. Installing a newer release over an older one keeps
your data. Each release lists its SHA-256 checksum.

On first launch, a short tour explains each feature and asks for the two permissions reminders need.

## Building

Requirements: JDK 17 or newer, and the Android SDK (compile SDK 37).

```bash
./gradlew :shared:jvmTest :androidApp:assembleDebug   # tests and a debug APK
./gradlew :androidApp:assemblePreview                  # optimised build, debug-signed, for testing on a phone
```

| Path | What it holds |
|---|---|
| `shared/` | Kotlin Multiplatform core: planning rules, reminders, ticket and PNR parsing, storage. JVM tests. |
| `androidApp/` | The Jetpack Compose app, notifications, widget and calendar sync. |
| `fixtures/` | Synthetic parity cases the shared rules are tested against. No real ticket data. |
| `docs/` | Screenshots for this page. |

## Releases and versioning

Every merge to `main` is released automatically by [`release.yaml`](.github/workflows/release.yaml):

1. **Version.** The merged pull request's label sets the next [semantic version](https://semver.org):
   - `release: major`: a breaking change (2.0.0)
   - `release: minor`: a new feature (1.3.0)
   - `release: patch`: a fix or improvement (1.2.4)
   - `skip-release`: merge without a release, for docs or CI

   Every pull request needs exactly one version label, or `skip-release` (which wins over any other); a check
   blocks merging until it has one.
2. **Build.** Tests and lint run, and an optimised release APK is built and signed with the release key, which
   is held in repository secrets.
3. **Publish.** The commit is tagged `vX.Y.Z`, and a GitHub release is published with GitHub's generated
   notes: merged pull requests grouped by label, contributors, and a full-changes link. The APK and its SHA-256
   checksum are attached.

Pull requests are checked by [`ci.yaml`](.github/workflows/ci.yaml): tests, lint, a debug APK, and the version
label.

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately ([SECURITY.md](SECURITY.md)) and accessibility barriers with the [accessibility issue form](ACCESSIBILITY.md).

## Roadmap

- A full accessibility pass (TalkBack and large text)
- Google Play listing
- iOS, built on the same shared core

## Disclaimer

RailWatch is an independent project. It is **not affiliated with, endorsed by or connected to Indian
Railways, IRCTC or CRIS.** You book on IRCTC. PNR status is shown as returned by Indian Railways' public
enquiry service.

## Licence

RailWatch is free software, released under the [GNU General Public License v3.0](LICENSE).
Copyright © 2026 Harish T.
The Manrope typeface is bundled under the [SIL Open Font License](MANROPE-OFL.txt).
