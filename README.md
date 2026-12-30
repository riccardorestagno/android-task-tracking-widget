# Android task tracking widget

A Home screen widget that tracks the last time you did things, and when each is due next.

- The list puts what is due first. Each item has a bar that fills from the last time to the due date.
- Tap the ring to mark an item done today, and again to undo it.
- Tap an item to change its due date, how often it repeats and when it was last done, to rename or delete it, or to see its history.
- Tap + to add an item in plain words: `Water plant, every 2 weeks, last Dec 3`, `Dentist due Jan 15`, `Fertilize plant every 3 months (0.5ml/4L of water)`.
- Each reset is kept in the item's history, with the time between them.

## What it is

The widget runs inside the [Claude app](https://claude.ai) on Android 12 or later, which draws it and keeps its data on the phone. It isn't a standalone app, so there is no APK to build here.

```
widget/widget.js      the widget: its state, actions and layout for each size
widget/widget.json    its name, text input and how it stays up to date
test/                 tests of the actions, dates, typed words and history
```

The starting items in `widget.js` have example dates.

## Tests

```bash
node --test
```

Node 20 or later, nothing to install.

## Branches

`develop` is the default branch and takes the pull requests. Releases go `develop` → `main`.
