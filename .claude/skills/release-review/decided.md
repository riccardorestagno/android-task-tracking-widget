# Already decided: not findings

Report one of these only if something new changes the decision, and say what.

- **The widget lists at most 100 items.** Everything in it goes to the launcher in one message, which Android limits to about 1 MB: 150 long rows took 572 KB on Android 12. The app itself lists them all.
- **The release isn't minified.** It makes the app about 26 MB, and nothing in it is stripped or renamed that only a phone would show to be missing.
- **The widget is made of XML layouts, not Compose.** Launchers draw only a few kinds of views.
- **The reminder can come some minutes late.** An exact alarm needs a permission that people have to grant by hand, and nothing here is due to the minute.

## Left for later

Real, but not fixed yet. Each has the date, what reproduces it and a sketch of the fix. The change that fixes one takes it off.

- Nothing yet.
