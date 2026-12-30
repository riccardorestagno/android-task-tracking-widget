---
name: release-pr-message
description: Compare origin/develop with origin/main and write a PR title, label and description for a release pull request merging develop into main, after asking whether it is a major release. Text only, it never creates, pushes or merges anything. Use when the user asks what a develop-to-main / release PR should say, or wants to know what a release would ship.
---

# Release PR Message

Writes the title, label and description of a release pull request from `develop` into `main`, from what `develop` has that `main` doesn't.

**This skill only outputs text.** Never run `gh pr create`, `gh pr merge`, `git push`, `git merge` or anything else that changes a branch or GitHub. If the user then wants the PR opened, they ask for it separately.

## 1. Compare the branches

Always compare the remote branches, freshly fetched, not the local ones:

```bash
git rev-parse --is-shallow-repository             # true, as a cloud session's can be: git fetch --unshallow origin first
git fetch origin main develop
git log --oneline origin/main..origin/develop     # what the release ships
git log --oneline --no-merges origin/develop..origin/main     # on main but not develop
git log --format='--- %h %s%n%b' origin/main..origin/develop
git diff --stat origin/main...origin/develop
```

- If `origin/main..origin/develop` is empty, say there is nothing to release and stop.
- If the `--no-merges` log of `origin/develop..origin/main` is not empty (without that option it always lists past releases' merge commits), `main` has commits `develop` lacks (usually a `hotfix/`). Say so at the top. `main` should be merged into `develop` before releasing, otherwise the release PR can conflict or undo the fix.
- Each commit on `develop` is normally one squashed PR (`Subject (#NN)`) with its body. Build the summary from those bodies, and read the diff of a file whenever a body is missing or unclear.
- Look specifically for changes that matter when they reach a phone that has the app already, and read their diff:
  - `app/schemas/`, `AppDatabase.kt`: a database that changed needs a migration
  - `Backup.kt`: older backups still have to be read
  - `AndroidManifest.xml`: a new permission, or a widget's class renamed or moved (it disappears from Home screens)
  - `app/build.gradle.kts`: the app's id, `minSdk`, how the version and the signing are set
  - `.github/workflows/`: how a release is built and published
  - anything the README says must be done by hand

### Was it reviewed?

`release-review` leaves a `release-review` status on the commit it reviewed, on GitHub. This finds the latest one among the commits the release ships:

```bash
for sha in $(git rev-list origin/main..origin/develop); do
  review=$(gh api "repos/riccardorestagno/android-task-tracking-widget/commits/$sha/statuses?per_page=100" --jq '[.[] | select(.context == "release-review")][0] // empty | "\(.created_at[:10]) \(.description)"') || { echo "GitHub didn't answer: unknown"; break; }
  if [ -n "$review" ]; then echo "$sha $review"; git log --oneline "$sha..origin/develop"; break; fi
done     # the reviewed commit, then what was merged since; nothing at all: no review
```

Say which it is at the top of the answer, before the title:
- **Reviewed, nothing merged since:** one line, with the commit.
- **Reviewed, then more merged:** list what came after. The review's own fixes were reviewed as they were made; anything else wasn't.
- **No review on record:** warn that this release hasn't been reviewed, with its size (commits, changed lines) and whether it touches the database, the backup file, the widget or the release itself, and suggest running `release-review` first.
- **GitHub didn't answer:** say that you couldn't tell, not that there was no review.

It's a warning, not a stop: write the message all the same. When the user asked for the PR to be opened too and the release has no review, give the warning before opening it. Leave the review out of the PR's own text.

## 2. Work out the version

Merging the PR publishes `main` as the next version (the opening comment of `.github/workflows/release.yml`): a release from `develop` raises the minor number, and a PR labelled `release:major` raises the major one.

```bash
git fetch origin --tags
git tag --list 'v[0-9]*.[0-9]*.[0-9]*' --sort=-v:refname | head -n1   # none yet means v0.0.0
```

**Always ask the user whether this is a major release** before writing anything, with the AskUserQuestion tool (in chat, if it isn't available). Never decide it yourself, even when the changes look large or small. Show both versions in the options, e.g. *Minor: v0.4.0 → v0.5.0* (first, as the usual answer) and *Major: v0.4.0 → v1.0.0*, and mention any breaking change you found in step 1 in the question.

## 3. Write the outputs

### PR title
- Imperative, ≤ 70 characters, naming the release's main changes, e.g. `Release: weekly reminders, more widget colors`.
- The GitHub Release is titled with the version alone, so don't put the version in the PR's title.

### PR label
- Major release: `release:major`. Without it the release is minor, whatever the description says.
- Minor release: no label.

### PR description
- Bullets only, short lines, at the feature level. One bullet (or two) per feature PR, not one per file.
- Order by what someone using the app notices first, then CI and tooling.
- Add `### Included pull requests` listing each `#NN` with its subject, in the order they were merged.
- Add `### Before merging` only for things that must happen first: the signing secrets on the first release, trying the app on a phone, a `main` → `develop` merge for a hotfix.
- Add `### Notes` only for what a reviewer must know: what happens to the items and history already on a phone, new permissions, breaking changes.
- Start `### Notes` with the version it publishes: `Publishes v0.5.0.` For a major release: `Publishes v1.0.0 (major: needs the release:major label).`
- Always end `### Notes` with the reminder to merge with a **merge commit, never a squash**: a squash leaves `develop` without the release commit, so the next release conflicts.
- No filler, no attribution lines (`Co-Authored-By`, "Generated with Claude Code"), and nothing personal: the repository is public.

## 4. Output format

Start with one line saying how many commits `develop` is ahead of `main` and behind it, and one saying whether the release was reviewed (step 1). Then:

**PR title**
```text
<title>
```

**PR label**
```text
release:major
```
(For a minor release, write `None (minor release)` instead of the block.)

**PR description**
```markdown
- <change>
- <change>

### Included pull requests
- #NN <subject>

### Before merging
- <only if needed>

### Notes
- Publishes <version>.
- Merge with a merge commit, not a squash.
```

If the user then asks for the PR to be opened, a major release needs `--label release:major` on `gh pr create` (or `gh pr edit <n> --add-label release:major` on an open one). The label doesn't exist until the first major release, and `gh pr` fails on one that's missing: make it first with `gh label create release:major`. In a cloud session `gh pr` is refused but `gh api` works: open it with `gh api repos/<owner>/<repo>/pulls -f title=… -f head=develop -f base=main -F body=@<file>`, then add the label with `gh api repos/<owner>/<repo>/issues/<n>/labels -f 'labels[]=release:major'`.
