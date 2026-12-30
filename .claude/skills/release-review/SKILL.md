---
name: release-review
description: Review what a release would ship (origin/develop against origin/main) for critical bugs, lost data and updates that fail on a phone, verify each finding, ask which to fix, and fix those on a branch off develop. Reads the diff with a second, independent reader, checks that the items, history and backups of the version before are still read, and runs the tests. Use when the user asks to review a release, check develop before it goes to main, or look for what could go wrong with what's about to ship.
---

# Release Review

Reviews **`origin/develop`** against **`origin/main`** for what could go wrong on a phone that has the app already: years of history lost or unreadable, an update that doesn't install, a widget that disappears or stays blank.

A web app that breaks is fixed by the next deploy. Here a bad version stays on the phone until someone installs another, and nobody but them has the data. So data comes first.

**Rules:**
- Never change `develop` or `main`, never push, and never open a PR unless asked. The one thing a review writes to GitHub by itself is the status that says it was done (step 5). Fixes go on a new branch off `origin/develop` (step 6).
- Change no code before the user chooses what to fix (step 5).
- Every finding is checked against a concrete path to failure before it's reported (step 4).

**Values found in one command are written out in the next.** Each command runs in a new shell, so a variable set earlier is empty later, and `git diff $BASE HEAD` with an empty `$BASE` quietly shows something else. Below, `<main>`, `<develop>` and `<worktree>` stand for the values step 1 gives: type them in.

## 1. Pin what is being reviewed

```bash
git rev-parse --is-shallow-repository    # true, as a cloud session's can be: git fetch --unshallow origin first
git fetch origin main develop --tags
git rev-parse --short origin/main        # <main>
git rev-parse --short origin/develop     # <develop>
git log --oneline origin/main..origin/develop
git log --oneline --no-merges origin/develop..origin/main
git diff --stat origin/main...origin/develop
git diff --shortstat origin/main...origin/develop -- app/src/main app/build.gradle.kts gradle .github     # its size, for step 2
```

- **Nothing to release:** stop if `origin/main..origin/develop` is empty.
- **A hotfix on main:** if the `--no-merges` log of `origin/develop..origin/main` isn't empty, say so at the top of the report. Without `--no-merges` it always lists the merge commits of past releases, which aren't hotfixes.

Review a throwaway worktree, so the user's working tree isn't touched. Put it in your scratchpad, and remove it when the review ends, however it ends (`git worktree remove --force <worktree>`):

```bash
git worktree add --detach <scratchpad>/release-review-<develop> origin/develop     # <worktree>
```

## 2. Read the changes, twice

One reader misses things. So every release gets two readings that don't know of each other's findings.

### The second reader
Start it first, in the background: the `reviewer` subagent, one for the whole release. Over about 3,000 added lines, start one per area side by side, 3 at most, with every changed file in exactly one list. Give each, as it starts with no context:
- `<worktree>`, the range `origin/main...origin/develop`, its files, and a paragraph per feature of what it's meant to do (from the commit messages);
- the *What to check* list below;
- what isn't a finding: `<worktree>/.claude/skills/release-review/decided.md`;
- to say, at the end, which files it read closely, only skimmed, or left.

**Don't tell it what you suspect or have found:** it would look there too, and not elsewhere. Its findings are candidates like yours, and go through step 4.

### Your own reading
Read `decided.md`, beside this file, then the diff (`git diff origin/main...origin/develop -- <file>`), in the order of the list below. Read a whole file in the worktree where the diff can't be judged alone: `Item.kt`, `ItemStore.kt`, `AppDatabase.kt`, `Backup.kt`. Keep a list of the files read closely, skimmed and left, for the report. Tests can be left; code that touches data, the widget or the release can't.

### What to check
- **What is kept on the phone.** A table or column that changed (`data/AppDatabase.kt`) needs a higher `version`, a migration, and a new file in `app/schemas/`; a file already released there never changes. Without the migration the app stops as it opens. `fallbackToDestructiveMigration` deletes everything: never. Names that are stored can't be renamed: `RepeatUnit`, `Shown`, the keys in `ReminderStore` and `LookStore`, the fields of `WidgetLook` and `BackupFile`. A new field of either needs a default.
- **Backups.** A file of every earlier version is still read, and importing never removes anything. A higher `Backup.VERSION` has to come with the code that reads the one before.
- **History.** Every write goes through `ItemStore.change`, on the item as it is now: a page that saves what it once read loses a change made elsewhere meanwhile. Undo brings back exactly what was there.
- **Installing over the version before.** The same `applicationId` and signing key, a higher `versionCode`, and no higher `minSdk` without saying so. A widget's class (`LastDoneWidget`, `FullPageWidget`) that is renamed or moved disappears from every Home screen.
- **The widget.** Only views that a launcher can draw, everything under 1 MB in one message, right in the smallest size and on a whole page, and on the oldest Android it supports. A tap says what it does with the item that was tapped, not the one before.
- **Days and clocks.** Midnight, a new time zone, a day of 23 or 25 hours, February 29, an app left open overnight, a phone that was off when the reminder was due.
- **What runs by itself.** The alarms are set again after a restart and an update, once each. A receiver that ends before its work does loses the write.
- **Access and privacy.** The internet is only for updates from this repository's releases (`Updates.kt`), and nothing is sent. The tag and the file name in `release.yml` still match what the installed versions look for. Nothing new `exported` without a reason, no mutable PendingIntent without an explicit class. The repository is public: no personal items, no key, no password.
- **CI and the release.** Every workflow change read against GitHub's own rules: when it runs, with which permissions, and what happens when a secret is missing or a run is started twice.

## 3. Try it

Start these while the reading goes on.

### The data of the version before
```bash
git diff --stat origin/main...origin/develop -- app/schemas app/src/main/kotlin/com/riccardorestagno/lastdone/data app/src/main/kotlin/com/riccardorestagno/lastdone/widget/WidgetLook.kt app/src/test/kotlin/com/riccardorestagno/lastdone/data
```
- **Nothing changed:** say so, it's the best answer.
- **The database changed:** there has to be a test that makes a database of the version before with items and a history in it, opens it with the new code, and reads all of it back. Without one, write it in the worktree and run it; that it's missing is a finding too.
- **The backup or a look changed:** the tests that read the old form have to be there still, unchanged (`BackupTest`). A test edited to fit the new form is a finding.

### Tests, lint and the build
From `<worktree>`, what CI runs, with pictures of the widget (JDK 21 and the Android SDK; `.\gradlew` and `$env:PICTURES=1` in PowerShell):

```bash
PICTURES=1 ./gradlew lintRelease testDebugUnitTest assembleRelease
```

Look at `app/build/pictures`: every size, every preset and the screens. A test can pass on a widget that looks wrong. A failing test or build is a **Critical** finding.

### On a phone
The tests draw the widget without a launcher, and launchers differ. When the widget, the manifest or the alarms changed, list for the user what to try on their phone before merging, in a few steps: install over the version they have, check that the items are there, look at both widgets in the launcher's picker, resize the widget, tap an item and then **Open**, mark it done and go back.

**If a check can't run, say which and why. Don't call it passing.**

## 4. Verify and classify

Judge the second reader's candidates with your own. Try to disprove each one before it goes in the report: follow it from its entry point and see whether a guard or a caller already prevents it. Mark each one **Confirmed** (reproduced, or the path read end to end) or **Suspected** (with what would settle it).

- **Critical:** items or history lost or unreadable, an update that doesn't install or start, a key or personal data published, a broken build.
- **High:** a wrong due date or a reset on the wrong item, a widget that stays blank or old, reminders that don't come, a backup that doesn't import.
- **Medium:** an edge case few will meet, an unclear message, something noticeably slower.
- **Low:** cosmetic, or worth knowing but not worth holding the release.

Report all four. Critical and High get the full entry below; Medium and Low one line each.

## 5. Report, then ask

Paste the whole report into your reply: the user reads it in chat.

```markdown
### Release review: `<main>` → `<develop>`

#### Findings
**F1 · Critical · Confirmed — <what goes wrong, in a few words>**
- **Where:** `data/<File>.kt:142`
- **What goes wrong:** <what someone does, and what they get instead of what they should>
- **Fix:** <the smallest change that fixes it>

**F2 · Medium · Suspected — <one line: where, and what goes wrong>**

#### Checked
- **Read closely:** <the areas or files> · **Skimmed:** <...> · **Not read:** <..., and why>
- **Data of the version before:** <unchanged, or how it was shown to be still read>
- **Tests, lint, build and pictures:** <what ran, and how it went>
- **Not checked:** <what couldn't be, and what that leaves open>

#### To do by hand
- <What to try on a phone, a secret to add, a hotfix to merge back into develop first>
```

Say what wasn't read as plainly as what was: "nothing found" in files nobody opened isn't a result.

Before replying, record on GitHub that this commit was reviewed: a commit status, which `release-pr-message` reads. The repository is public, so it takes only counts, never what a finding is about:

```bash
gh api repos/riccardorestagno/android-task-tracking-widget/statuses/$(git rev-parse <develop>) -f state=success -f context=release-review -f description="Reviewed against <main>: <n> critical, <n> high, <n> medium, <n> low"
```

`success` means the review was done, whatever it found. A status can't be deleted: check the hash first. If GitHub refuses it, say in the report that the review isn't recorded, and why.

End that same reply by asking which findings to fix (`F1`, `F2`, ...), as its last line, and wait for the answer. Don't ask with the AskUserQuestion tool: its dialog covers the reply, so the user would see only the findings' titles. If the answer is none, go to step 7.

## 6. Fix what was chosen

1. Check `origin/develop` is still at `<develop>` (`git fetch origin develop`). If it moved, say so and review what's new before fixing.
2. Create the branch with the `create-feature-branch` skill, named for what it fixes (`fix-<what>`).
3. Fix each chosen finding completely and nothing else, **one commit per finding**, each with a test that fails without it. Look for the same bug in the code's other callers and copies, and fix it there too.
4. Run the checks of step 3 again, once.
5. Have a `reviewer` read the fixes (`git diff origin/develop..HEAD`). Judge what it reports, and put each correction in its finding's commit.

Don't push or open a PR unless asked.

## 7. Close

- The branch and its commits (`git log --oneline origin/develop..HEAD`), what was run and how it went.
- The findings left unfixed, and what must be done by hand.
- Remove the worktree: `git worktree remove --force <worktree>`.

**Findings left unfixed are written down**, or the next review finds them again and nobody remembers why they stayed. They go in `decided.md`, beside this file, in the fix branch: one that's declined or by design in its list, with the reason; one to fix later under *Left for later*, with what reproduces it and a sketch of the fix. When nothing was fixed there's no branch: offer to make one for them, and make it only on a yes.
