---
name: release-summary
description: Compare origin/main with the last release's tag and say what a release would ship, whether it was reviewed, and which version number to raise (minor, patch or major). Text only, it never starts a release or changes anything. Use when the user asks what a release would ship, whether main is ready to release, or which version comes next.
---

# Release Summary

Says what the next release would put on people's phones, from what `main` has that the last release doesn't.

**This skill only outputs text.** Never start the Release workflow, create a tag or a GitHub Release, push, or merge. If the user then wants the release started, they ask for it separately (step 4).

**Values found in one command are written out in the next.** Each command runs in a new shell, so a variable set earlier is empty later. Below, `<last>` stands for the last release's tag: type it in.

## 1. Compare main with the last release

```bash
git rev-parse --is-shallow-repository             # true, as a cloud session's can be: git fetch --unshallow origin first
git fetch origin main --tags
git tag --list 'v[0-9]*.[0-9]*.[0-9]*' --sort=-v:refname | head -n1     # <last>
git log --format='--- %h %s%n%b' <last>..origin/main     # what the release ships
git diff --stat <last>...origin/main
```

- If `<last>..origin/main` is empty, say there is nothing to release and stop.
- Each commit on `main` is normally one squashed PR (`Subject (#NN)`) with its body. Build the summary from those bodies, and read the diff of a file whenever a body is missing or unclear.
- Look specifically for changes that matter when they reach a phone that has the app already, and read their diff:
  - `app/schemas/`, `AppDatabase.kt`: a database that changed needs a migration
  - `Backup.kt`: older backups still have to be read
  - `AndroidManifest.xml`: a new permission, or a widget's class renamed or moved (it disappears from Home screens)
  - `app/build.gradle.kts`: the app's id, `minSdk`, how the version and the signing are set
  - `.github/workflows/`: how a release is built and published
  - anything the README says must be done by hand

## 2. Was it reviewed?

`release-review` leaves a `release-review` status on the commit it reviewed, on GitHub. This finds the latest one among the commits the release ships:

```bash
for sha in $(git rev-list <last>..origin/main); do
  review=$(gh api "repos/riccardorestagno/android-task-tracking-widget/commits/$sha/statuses?per_page=100" --jq '[.[] | select(.context == "release-review")][0] // empty | "\(.created_at[:10]) \(.description)"') || { echo "GitHub didn't answer: unknown"; break; }
  if [ -n "$review" ]; then echo "$sha $review"; git log --oneline "$sha..origin/main"; break; fi
done     # the reviewed commit, then what was merged since; nothing at all: no review
```

- **Reviewed, nothing merged since:** one line, with the commit.
- **Reviewed, then more merged:** list what came after. The review's own fixes were reviewed as they were made; anything else wasn't.
- **No review on record:** warn that this release hasn't been reviewed, with its size (commits, changed lines) and whether it touches the database, the backup file, the widget or the release itself, and suggest running `release-review` first.
- **GitHub didn't answer:** say that you couldn't tell, not that there was no review.

It's a warning, not a stop: write the summary all the same.

## 3. Report

Short lines, at the feature level, in the order someone using the app notices them, then CI and tooling:

```markdown
**Reviewed:** <the result of step 2>

**What it ships** (<n> pull requests since <last>)
- <change> (#NN)

**On a phone that has the app already**
- <what happens to the items, history and backups there; new permissions; or "Nothing to know">

**Before releasing**
- <only if needed: a secret to add, something to try on a phone>

**Number to raise:** <minor | patch>: <last> → <next>
```

Suggest **minor** when anything new can be noticed in the app, and **patch** when it only fixes things. Never decide on **major**: give its version too, and mention any breaking change you found. The choice is the user's.

## 4. How a release is started

End with how: on GitHub, *Actions → Release → Run workflow*, with the branch on `main` and the number to raise. It publishes everything on `main` at that moment, and installed apps then update to it.

Only when the user asks you to start it, and has said which number to raise:

```bash
gh api -X POST repos/riccardorestagno/android-task-tracking-widget/actions/workflows/release.yml/dispatches -f ref=main -f 'inputs[bump]=<minor|patch|major>'
```

If `main` has moved since the summary, say what's new before starting it. If there is no review on record, give that warning first.
