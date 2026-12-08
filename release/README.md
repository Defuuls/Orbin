# Cutting a release

A release is described once, as data, in `release/next.toml`. Merging that file to `main`
is the whole procedure — the **Cut Release** workflow
([`.github/workflows/cut-release.yml`](../.github/workflows/cut-release.yml)) does the rest.

## The manifest

```toml
number       = 136          # release number; the tag becomes v136-<Codename>
codename     = "Romanesco"  # from release/codenames.txt [vegetable] (v168+); never one already tagged
version_code = 154          # Android versionCode; must exceed the current value

# Optional. One line for the README's "What's new in <number>:" highlight.
# Omitting it REMOVES that line rather than leaving the previous release's copy,
# which is how the README came to advertise "What's new in 128" beside a current
# release of 139.
highlight = "Gallery paging survives a mid-scroll cache eviction."

# Optional. The release PR's summary bullets; derived from the version when omitted.
summary = [
  "bump Orbin to 136-Apple / versionCode 154",
  "restore gallery paging on low-memory devices",
]

# Required. Keep a Changelog sections, rendered in the order written here.
[changelog]
Fixed = [
  "Restored gallery paging after the media cache evicts a page mid-scroll.",
]
Reliability = [
  "Added regression coverage for gallery paging across cache eviction.",
]
```

## What happens

The workflow runs on every push to `main` that touches the manifest, `gradle.properties`,
`scripts/prepare_release.py`, or itself, and picks its phase from the repository state:

| State | Phase | Effect |
| --- | --- | --- |
| `gradle.properties` does not name the manifest's version | **prepare** | Applies all synchronized release edits, runs `scripts/validate_repo.py`, and opens the `release/prep-v<tag>` pull request. |
| It does, and the tag does not exist | **publish** | Re-verifies the merged metadata, then dispatches `release.yml` to build, sign and publish. |
| The tag exists | **done** | No-op. The manifest can stay on `main` until the next release replaces it. |

So the sequence is: open a PR adding `release/next.toml` → merge it → the cutter opens the
release PR → merge that → the cutter dispatches the signed build.

### `RELEASE_BOT_TOKEN`

The cutter pushes the prep branch and opens the release PR with the `RELEASE_BOT_TOKEN`
secret, falling back to the workflow's own `GITHUB_TOKEN` when it is unset.

The fallback opens a PR that cannot be merged without manual help. GitHub does not start
workflow runs from events raised by `GITHUB_TOKEN` — a guard against a workflow triggering
itself — so the release PR's required checks stay *expected* and never run, and branch
protection refuses the merge with `N of N required status checks are expected`. The way out
is to dispatch CI by hand against the prep branch (`gh workflow run ci.yml --ref
release/prep-v<tag>`), which is what v140-Elderberry needed.

A personal access token with `repo` scope, or a GitHub App installation token, raises those
events as a real actor, so CI starts on its own and the PR merges normally. Set it as the
repository secret `RELEASE_BOT_TOKEN`. The cutter logs a warning on every run where it is
missing.

## Files updated automatically

`scripts/prepare_release.py` is the single implementation of the release metadata update. Every
full Orbin release updates these together:

- `gradle.properties` — `versionCode` and `versionName`
- `CHANGELOG.md` — closes the release section and updates comparison links
- `README.md` — current release label and GitHub Release link, plus the one-line
  `**What's new in <number>:**` highlight when the manifest sets `highlight`
- `docs/wiki/Home.md` — current release row and release date

The README and the website also publish two static Violet marketing images. The cutter checks
that they exist and does not rewrite them:

- `docs/assets/orbin-hero-screenshot.png` sha256 `84711c2c2ec5894c5aeddb6ccc242460fd9eef5363b1a6126d95839ac903f179` — hero for the README and the website
- `docs/assets/orbin-thread-screenshot.png` sha256 `8ae687b315d04045d8d49bde053209998d1c7860fc657f3b8003d41fea78b8f8` — thread image on the website

`scripts/marketing/build_marketing.py` writes only under `build/marketing/`. Copying a render over these approved PNGs is a manual, reviewed step.

The release verifier and `scripts/validate_repo.py` both check that the README and Wiki home
agree with `gradle.properties`. A stale version badge therefore blocks release publication
instead of silently shipping mismatched documentation. The same now holds for the README highlight:
`validate_repo.py` fails when a `What's new in <number>` line names anything but the current
release, and `prepare_release.py verify` fails when it disagrees with the manifest or lingers after
`highlight` is dropped.

Run and review the same logic locally:

```bash
python3 scripts/prepare_release.py plan
python3 scripts/prepare_release.py prepare
python3 scripts/prepare_release.py verify
python3 scripts/validate_repo.py
```

Dispatching **Cut Release** manually with `dry_run` applies the manifest and prints the diff without
pushing a branch, opening a PR, or dispatching a build.

## Notes

- **Codename eras:** diseases for **v129–v135** (closed; `[disease]`), fruits for **v136–v167**
  (closed; `[fruit]`), and unusual vegetables from **v168** (current; pick from `[vegetable]` in
  [`release/codenames.txt`](codenames.txt)).
  `prepare_release.py` enforces the pool for the manifest's release number.
- **Codenames are never reused across either product line.** The cutter refuses a codename matching
  any existing tag; check `git tag --list` before writing one down.
- **A multi-word codename is hyphenated in the tag and versionName but displayed with spaces**, so
  `Sirius B` becomes `v48-Sirius-B` while the README displays `48 — Sirius B`.
- **The release title is derived from the tag, never typed** — see the "Derive the release name"
  step in [`release.yml`](../.github/workflows/release.yml).

## Security checks that code cannot make

Run these before a release that touches the area named; tests cannot establish them.

- **iOS encrypted DNS (any change to `EncryptedDns.kt`, `OrbinApp.swift` or the Darwin client).**
  On a device, capture traffic while browsing a board: there must be no plain DNS query (UDP/TCP
  port 53) for an imageboard hostname from the app's own requests. With **Strict encrypted DNS**
  on, there must be none for video hosts or `find.4chan.org` either, because streaming and web
  search are off.
- **Bundled FFmpeg (quarterly, and any change to `iosApp/Packages/OrbinFFmpegNative`).** Follow
  "Exposure and review" in that package's README and note the FFmpeg version reviewed.
- **iCloud sync schema (before first enabling `IOS_ICLOUD_ENABLED`).** In the CloudKit console,
  confirm `secureItemID`, `secureOrigin` and `securePayload` are Encrypted String fields in the
  Production schema, as `docs/ios.md` describes.
- **Release provenance.** After publishing, `gh attestation verify orbin-<tag>.apk --repo
  Defuuls/Orbin` must succeed for the uploaded APK.
- **`PRIVACY.md`.** A new host the app contacts, or a new place data is stored or sent, is listed
  there in the same change. `scripts/validate_repo.py` checks the host list.
