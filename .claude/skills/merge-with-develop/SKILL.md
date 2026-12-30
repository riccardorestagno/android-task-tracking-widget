---
name: merge-with-develop
description: Merge the latest origin/develop into the current feature/ or bugfix/ branch, after working out what develop changed since the branch started and whether it touches the branch's own work (same files, renamed or changed functions, types, layouts, resources, the database, the backup file, conventions). Resolves conflicts, runs the checks, and ends with either a detailed list of the changes the branch needs to fit develop, or why develop's changes have no impact on it. Use when the user asks to merge, update or sync their branch with develop, bring develop in, or check whether develop breaks their branch.
---

# Merge With Develop

Brings the latest **`origin/develop`** into the current `feature/` or `bugfix/` branch with a merge commit, and judges what develop's new changes mean for the work on this branch.

A clean `git merge` is not the goal on its own: two branches can merge without a single conflict and still break each other (develop renames a function the branch calls, adds a column the branch's code doesn't fill, raises the database to the same version number). **Always do the impact analysis in step 3, even when the merge will be clean.**

If the user passes an argument (e.g. `/merge-with-develop check only`), and it asks only for the analysis, do steps 1–3 and the report without merging.

## 1. Check the branch

```bash
git branch --show-current
git status --short
git status -sb | head -n1
ls "$(git rev-parse --git-dir)" | grep -E '^(MERGE_HEAD|rebase-merge|rebase-apply|CHERRY_PICK_HEAD)$'   # empty unless one is in progress
```

- **`develop` or `main`: stop.** Nothing is merged into them by hand; they change only through pull requests.
- **`hotfix/…`: stop.** A hotfix starts from `main` and goes into `main`; merging `develop` into it would ship unreleased work in the fix. Tell the user.
- `feature/…` or `bugfix/…`: carry on. Any other name: ask the user whether it is their own working branch before going on.
- A merge, rebase or cherry-pick already in progress (the last command printed something): stop and tell the user; don't stack a second one on it.
- If `git status -sb` says the branch is **behind** its own remote (`origin/<branch>`), someone pushed to it. Stop and ask before going further, so the merge doesn't fork the branch.
- **Uncommitted work** (staged, unstaged or untracked): tell the user, then put it aside and restore it after the merge with its staged/unstaged split intact:
  ```bash
  git stash push --include-untracked -m "merge-with-develop: carry-over <branch>"
  git stash list --format='%H %gs'       # note the <sha> of that line
  # ... merge ...
  git stash apply --index <sha>
  git stash list --format='%gd %H'       # find the entry with that <sha>
  git stash drop stash@{<n>}
  ```
  Every worktree of the repository shares the stash, so never `stash pop` the top entry: it may be another session's. The work still counts as the branch's in step 3. If `stash apply` conflicts, never `git stash drop` or `git stash clear` until the work is back; report the files and resolve them with the user.

## 2. Fetch develop and find where the branch started

```bash
git rev-parse --is-shallow-repository            # true, as a cloud session's can be: git fetch --unshallow origin first
git fetch origin develop
git log --oneline HEAD..origin/develop           # what develop gained since the branch started
git log --oneline origin/develop..HEAD           # the branch's own commits
```

Below, `git diff` takes three dots: `origin/develop...HEAD` is what the branch changed since it started, `HEAD...origin/develop` what develop did. Run these before the merge in step 4; after it, they no longer show develop's side.

- Always merge **`origin/develop`**, freshly fetched, never the local `develop` (it is usually stale). If the fetch fails, say so and stop rather than merging a stale `develop`.
- If `HEAD..origin/develop` is empty, the branch already has all of develop. Say so and stop; there is nothing to merge or to judge.

## 3. Work out the impact, before merging

### What each side changed

```bash
# This branch: its intent and its files (plus uncommitted work, if any)
git log --format='--- %h %s%n%b' origin/develop..HEAD
git diff --name-status origin/develop...HEAD
git diff --name-status HEAD            # uncommitted, if step 1 found any

# Develop: one squashed PR per commit, "Subject (#NN)" with its body
git log --format='--- %h %s%n%b' HEAD..origin/develop
git diff --name-status HEAD...origin/develop
```

Read the branch's own diff (`git diff origin/develop...HEAD`, or file by file when it's large) until you can say in a sentence what the branch does. Do the same for each develop PR, from its body and, where the body is short or unclear, its diff (`git show <sha>`).

### Same files

```bash
comm -12 <(git diff --name-only origin/develop...HEAD | sort) <(git diff --name-only HEAD...origin/develop | sort)
```

For each file in both lists, read both sides' changes to it:

```bash
git diff origin/develop...HEAD -- <file>
git diff HEAD...origin/develop -- <file>
```

Note whether they touch the same lines (a conflict to come), the same function or screen (a likely interaction even without a conflict), or unrelated parts.

### Same code, different files

This is where clean merges break. Check both directions:

- **Develop → branch.** List what develop renamed, removed, moved, or changed the parameters, return value or behaviour of: functions, classes, composables and their parameters, fields, columns, view ids, drawables and strings, constants, test helpers. Look for each one in the branch's work:
  ```bash
  git grep -n '<old name>' HEAD -- $(git diff --name-only origin/develop...HEAD)
  ```
  Also look at the files the branch **added**: they were written against the old code.
- **Branch → develop.** List what the branch renamed, removed or changed the parameters of, and look for **new** uses of the old form that develop added:
  ```bash
  git grep -n '<old name>' origin/develop
  ```
  A call that develop added after the branch started was never updated by the branch, and git won't flag it.
- **Behaviour.** If develop changed a rule in `domain/` that the branch relies on (what a reset or an undo does, when something is due, the order of the list), work out whether the branch's results or tests still hold.

### Places in this repo that need a look when either side touched them

Paths are under `app/src/main/kotlin/com/riccardorestagno/lastdone/` unless they start elsewhere.

| Area | What to check |
| --- | --- |
| `data/AppDatabase.kt`, `app/schemas/` | Both sides changed a table: they can't both be the same new version. The later one gets the next number and its own migration, and the schema files are made again by a build, never merged by hand. |
| `data/Backup.kt` | A field added on both sides: both kept, each with a default, and `BackupTest` still reads version 1. |
| `domain/Item.kt`, `domain/Words.kt` | A changed rule for resets, due dates or order that the other side's screens, widget or reminder count on. |
| `data/ItemStore.kt` | New writes go through `change`, and still tell the widgets. |
| `widget/WidgetLook.kt` | A choice added on both sides: each with a default (saved looks don't have it), and shown in `ui/LookControls.kt`. |
| `widget/WidgetViews.kt`, `app/src/main/res/layout/` | View ids that one side renamed or removed and the other still sets: this fails only when the widget is drawn. |
| `ui/MainActivity.kt` | Pages added on both sides: every route still handled. |
| `app/src/main/AndroidManifest.xml` | Permissions, receivers and activities from both sides, each once. |
| `app/src/test/…/TestSetup.kt` | Helpers develop changed that the branch's tests use. |
| `gradle/libs.versions.toml`, `app/build.gradle.kts` | Libraries added or raised on both sides: one entry each, the higher version. |
| `.github/workflows/` | New checks that the branch's code must now pass. |
| `README.md`, `.claude/skills/` | New conventions from develop that the branch's work must now follow. |

Keep notes as you go: for each develop PR, whether it affects the branch, and why or why not. Step 6 is built from them.

## 4. Merge

**Always merge, never rebase**: the branch may already be pushed, and its pull request is squashed into `develop` anyway, so the merge commit leaves no trace there.

```bash
git merge --no-ff --no-edit origin/develop
```

If it stops on conflicts:

```bash
git status --short                          # UU / AA / DU ... = unresolved
git diff --name-only --diff-filter=U
```

- Resolve each conflict by **keeping both sides' intent**, hunk by hunk, using what step 3 found about each side. Never resolve wholesale with `-X ours`/`-X theirs` or `git checkout --ours/--theirs .`.
- Ask the user when both sides changed the same logic and either choice loses behaviour; show both versions and what each loses.
- Generated files are made again with the repository's tooling, never edited by hand: `app/schemas/` by a build, the Gradle wrapper by `./gradlew wrapper`.
- Once every file is resolved: `git add <files>` and `git commit --no-edit`. The default message (`Merge remote-tracking branch 'origin/develop' into <branch>`) is fine; no attribution lines.
- To give up: `git merge --abort` puts the branch back as it was before the merge.

Fixes for the semantic issues found in step 3 do **not** go in the merge commit. They are listed in the report and made afterwards in their own commit, so the merge stays reviewable.

## 5. Check the merged branch

Unless both sides changed only text (`README.md`, `.claude/`), run what CI runs, from the repository's root (`.\gradlew` in PowerShell):

```bash
./gradlew lintRelease testDebugUnitTest assembleRelease
```

- It needs JDK 21 and the Android SDK. Without them, say which checks couldn't run. Never call the merge verified without running them.
- When either side changed how the widget looks, run the tests with `PICTURES=1` set and look at `app/build/pictures`: a test can pass on a widget that looks wrong.
- A failure after the merge: work out whose it is. If unsure, check `origin/develop` alone in a throwaway worktree (`git worktree add <scratch dir> origin/develop`, run the same check, then `git worktree remove <scratch dir>`). Failing on develop too → not the branch's, say so. Passing on both sides but failing merged → an interaction, and it goes in the report's list of changes.

## 6. Report

Do not push unless the user asks. Finish with:

**Merge**
- Branch, the merge commit (`git rev-parse --short HEAD`), and how many develop commits came in.
- The develop PRs merged, one line each: `#NN subject`.
- Conflicts and how each was resolved (or "none").
- Checks run and their result; checks that couldn't run and why.

Then **one** of the two verdicts:

**Changes needed to fit develop** — a numbered list, most important first. Each item gives:
1. **Where:** `path/to/file:line` in this branch's code (or the file to add).
2. **Because of:** the develop PR (`#NN`) and what it changed.
3. **Why it matters:** what breaks or goes wrong if left as is (a failing check, a wrong due date, a history that can't be read after the update, a convention not followed).
4. **Change:** exactly what to do, specific enough to make without re-doing the analysis (the new name or parameters to use, the migration to add, the default to give).

Then ask whether to make them now, as a separate commit after the merge.

**No impact on this branch** — say so plainly, then for **each** develop PR one line on why it doesn't touch the branch's work: different files and no shared code, shared file but unrelated parts, a renamed function the branch doesn't use, etc. Mention the checks from step 3 that came back empty (e.g. "no new callers of `withReset` on develop") so the user can see what was looked at, not just the conclusion.
