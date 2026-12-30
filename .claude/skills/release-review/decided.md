# Already decided: not findings

Report one of these only if something new changes the decision, and say what.

- **The widget lists at most 100 items.** Everything in it goes to the launcher in one message, which Android limits to about 1 MB: 150 long rows took 572 KB on Android 12. The app itself lists them all.
- **The release isn't minified.** It makes the app about 26 MB, and nothing in it is stripped or renamed that only a phone would show to be missing.
- **The widget is made of XML layouts, not Compose.** Launchers draw only a few kinds of views.
- **The reminder can come up to an hour late.** An exact alarm needs a permission that people have to grant by hand, and nothing here is due to the minute.

## Left for later

Real, but not fixed yet. Each has the date, what reproduces it and a sketch of the fix. The change that fixes one takes it off.

From the review of `906f49a` (2026-12-30):

- **After "Done today" the item page still shows the due date that it cleared** (`ItemScreen.kt`, `due` keeps what the page started with). Saving is right. Show `item.due` as long as the field wasn't touched.
- **A tap on the preview in "Widget look" acts on the real items** (`LookActivity.kt`): it is the real widget. Catch the taps over it.
- **Tapping another item on the widget drops an unsaved new item without asking** (`MainActivity.onNewIntent`). Ask as Back does.
- **Leaving Settings during an import cancels it without a word** (`SettingsScreen.kt`, `rememberCoroutineScope`). Nothing is half-written. Run it in `app.scope`.
- **An import drops days after the phone's date without a word** (`Backup.toItem`): exported in Tokyo, imported the same hour in Los Angeles. Keep them, or say so.
- **Picking a huge file to import stops the app** (`readBytes` in `importFrom`). Refuse one over some MB.
- **Two widgets can swap looks after a move to a new phone** (`LookStore.move` runs once per kind of widget; ids 5 to 6 and 6 to 7). Only the looks.
- **`versionCode` runs out after 99 minor versions**: 0.100.0 and 1.0.0 are both 10000. The formula can change any time as long as the numbers rise.
- **GitHub may refuse to publish a hotfix while the workflow files on `main` and `develop` differ** (suspected). The first hotfix tells.
- **The notification stays after everything on it is done.** Cancel it in `ItemStore`'s `onChange` when nothing is due.
