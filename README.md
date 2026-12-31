# Last Time

An Android app and Home screen widget that tracks the last time you did things, and when each is due next.

- **Track or repeat.** An item can only show the time since you last did it. Turn on *Repeat*, or set a due date, for the ones that have to be done in time.
- **Tap an item on the widget** to see its details there, and **Open** for its own page. That is where you mark it done today or on another day, undo that, and edit or delete it. Nothing on the widget itself marks an item done, so a stray tap changes nothing. **+** adds one.
- **Not now.** Something that is due can wait until tomorrow, the weekend, next week or any other day, from its page. Its history stays as it is, and it remembers when it was first due.
- **Your rhythm.** Once you did something three times, it shows how often you usually do it, and marks what takes longer than usual. The daily reminder can name that too, if you turn it on for the item.
- **Your own order.** Hold an item in the app's list and drag it where you want it. The widget has the same order. Tap **My order** at the top to see what is late or comes up soonest first: that lasts until you tap again, or until the next day.
- **A line that fills up** under each item on the widget. Full means that it is time to do it again, by its due date or else by how often you usually do it.
- **History.** Every reset is kept, with the time between them. You can add a day that you forgot and remove a wrong one.
- **Widgets of any size,** up to the whole page of the Home screen. Each has its own look: background, text and accent colors, transparency, corners, text size, and which items it lists.
- **Reminders.** One notification a day, only when there is something to do again, at the time you choose. They are off until you turn them on in Settings.
- **Your data stays on your phone.** No account, and nothing is sent anywhere. *Settings → Export* writes a backup file with every item and its whole history, and *Import* adds one to what is there. Android's own backup covers it too, if your phone has that on.
- **Updates by itself.** When you open the app it looks here for a new release, downloads it (about 26 MB) and installs it once you leave the app. That is the only thing it uses the internet for, and *Settings → Update by itself* turns it off.

It needs Android 12 or later.

## Install

1. On your phone, open the [latest release](https://github.com/riccardorestagno/android-task-tracking-widget/releases/latest) and download the `.apk` file.
2. Open it. The first time, Android asks you to allow installs from your browser.
3. Open **Last Time** and tap **Settings → Add a full page**. Or touch and hold the Home screen, tap **Widgets** and find Last Time.

**Updates** come by themselves after that and keep your data. The first time, tap **Update** at the top of the list and allow Last Time to install apps. If Android has a question about an update, it waits there until you tap it. A download that was cut off goes on the next time. Version 0.0.1 can't update itself yet: install the next one by hand, over it.

**A full page:** Android keeps the status bar and the row of apps at the bottom, so a widget can cover everything between them. It needs an empty page. If a strip stays free, touch and hold the widget and drag its edges. **To change its look,** touch and hold it and tap its settings, or open *Settings* in the app.

## The code

The app was called Last Done at first. The package, the files of a release and the inside of a backup keep that name, since installed apps and saved backups depend on it.

Kotlin, with Jetpack Compose for the screens, `RemoteViews` for the widget and Room (SQLite) for the data.

```
app/src/main/kotlin/com/riccardorestagno/lastdone/
  App.kt            the one copy of everything that the parts share
  domain/           Item: resets, undo, due dates, order. Rhythm: how often it is usually done. Words: "3w 2d", "Dec 26, 4d late". No Android in here
  data/             the database, ItemStore (every read and write), the backup file
  widget/           WidgetLook (colors and choices), WidgetViews (draws it), Widgets (finds and redraws them), taps
  alarms/           the redraw at midnight, the daily reminder
  update/           finds, downloads and installs a new release
  ui/               the list, an item's page, the form to add or edit one, settings, the look of a widget
app/schemas/        the database's tables in each version, to write migrations from
```

- The backup file and the database hold what people have kept for years. A change to either needs a new version that still reads the old one (`BackupTest`, `app/schemas/`).
- Launchers only draw a few kinds of views in a widget, so it uses XML layouts and not Compose.

## Build and test

You need JDK 21 and the Android SDK, or Android Studio, which brings both. In PowerShell, from the repository's folder:

```powershell
.\gradlew testDebugUnitTest    # tests, on the computer: no phone or emulator
.\gradlew lintRelease          # Android's own checks
.\gradlew installDebug         # on a phone that is connected with USB debugging
```

`$env:PICTURES=1; .\gradlew testDebugUnitTest --rerun` also saves pictures of the widget in `app/build/pictures`.

## Branches and releases

`main` is the only lasting branch. Work goes into it through squashed pull requests, where CI runs lint, the tests and a build. It runs on `main` too, so that the others can reuse what it downloaded. Merging publishes nothing.

To release what is on `main`, open *Actions → Release → Run workflow* on GitHub, keep the branch on `main`, and choose the number to raise: minor for new features, patch for fixes only, major for a big change. It publishes a GitHub Release with the app (`.github/workflows/release.yml`), which the installed apps then find. A phone doesn't go back to an older version, so a bad release is fixed by the next one.

`.claude/skills/` has the steps that Claude Code follows here:

- `create-feature-branch`: a new `feature/` branch off `main`, with the uncommitted work.
- `done-message`: the commit message and the pull request's text.
- `merge-with-main`: brings `main` into a branch, and says what that changes for it.
- `release-review`: looks for lost data, updates that fail and other bugs before a release.
- `release-summary`: what a release would ship, whether it was reviewed, and which number to raise.

### The signing key

A phone only installs an update that is signed with the same key as the version it has, so releases need one key for good. It is in two repository secrets (*Settings → Secrets and variables → Actions*) and never in the repository:

- `SIGNING_KEY`: the keystore file, in base64. Its key is called `last-done`.
- `SIGNING_PASSWORD`: its password.

On your own computer they go in the folder `signing/`, which git ignores. Keep a second copy somewhere else, such as a password manager: a new clone doesn't have that folder, and `git clean -x` deletes it. Without the key, the only way to update is to export a backup, uninstall, install and import.

To make a key, in PowerShell from the repository's folder (`keytool` comes with the JDK):

```powershell
New-Item -ItemType Directory -Force signing
keytool -genkeypair -keystore signing\last-done.keystore -storetype PKCS12 -alias last-done -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Last Done"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\signing\last-done.keystore")) | Set-Clipboard    # the value of SIGNING_KEY
```
