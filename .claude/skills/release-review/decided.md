# Already decided: not findings

Report one of these only if something new changes the decision, and say what.

- **The widget lists at most 100 items.** Everything in it goes to the launcher in one message, which Android limits to about 1 MB: 150 long rows took 572 KB on Android 12. The app itself lists them all. They are the first 100 in the order that the widget goes by, so with more than that an item that is due can be missing from one that goes by "My order". Nobody here gets near 100.
- **The release isn't minified.** It makes the app about 26 MB, and nothing in it is stripped or renamed that only a phone would show to be missing.
- **The widget is made of XML layouts, not Compose.** Launchers draw only a few kinds of views.
- **The reminder can come up to an hour late.** An exact alarm needs a permission that people have to grant by hand, and nothing here is due to the minute.
- **The details that are open in a widget close when it is drawn again**: after a change to an item, a new look, midnight or the hourly redraw. Only a resize keeps them.

## Left for later

Real, but not fixed yet. Each has the date, what reproduces it and a sketch of the fix. The change that fixes one takes it off.

From the review of `906f49a` (2026-12-30):

- **Opening another item from the widget drops an unsaved new item or edit without asking** (`MainActivity.onNewIntent`). Ask as Back does.
- **Leaving Settings during an import cancels it without a word** (`SettingsScreen.kt`, `rememberCoroutineScope`). Nothing is half-written. Run it in `app.scope`.
- **An import drops days after the phone's date without a word** (`Backup.toItem`): exported in Tokyo, imported the same hour in Los Angeles. Keep them, or say so.
- **Picking a huge file to import stops the app** (`readBytes` in `importFrom`). Refuse one over some MB.
- **Two widgets can swap looks after a move to a new phone** (`LookStore.move` runs once per kind of widget; ids 5 to 6 and 6 to 7). Only the looks.
- **`versionCode` runs out after 99 minor versions**: 0.100.0 and 1.0.0 are both 10000. The formula can change any time as long as the numbers rise.
- **The notification stays after everything on it is done.** Cancel it in `ItemStore`'s `onChange` when nothing is due.

From the review of `7434f04` (2026-12-31):

- **Turning the phone loses a color or a reminder time that is being picked** (`ColorDialog` in `LookControls.kt`, `isPicking` in `SettingsScreen.kt`): the color goes back to the one before, the time dialog closes. Nothing saved is lost. Keep them with `rememberSaveable`.
- **An item's line on the widget can be full a day early after flying west** (`Item.passed`, where `whole <= 0`): added as not done yet in Tokyo, looked at the same hour in Los Angeles. Right again at midnight. Full only when `today` has reached `next`.
