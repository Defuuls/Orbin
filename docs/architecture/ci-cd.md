# CI/CD

Orbin uses GitHub Actions for continuous integration, automated tag-driven releases, and
publishing its wiki and landing page. All workflows live in
[`.github/workflows/`](https://github.com/Defuuls/Orbin/tree/main/.github/workflows).

## Workflows

### `ci.yml` — on every push to `main` and every PR
Three jobs, the last gated on the first two. JDK 17 + Gradle setup is shared via the composite
action [`.github/actions/setup-jdk-gradle`](../../.github/actions/setup-jdk-gradle/action.yml)
(`actions/checkout@v6`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, and
`actions/download-artifact@v8`; jobs still set up independently — Actions isolation — but the steps
stay DRY and the Gradle action's cache is shared across jobs on the same runner image).
1. **static-analysis** — architecture/repo checks, `ktlintCheck` + `detekt` + Android Lint, plus
   an advice-only `./gradlew buildHealth` (dependency-analysis; `continue-on-error`).
2. **unit-tests** — `./gradlew test -Porbin.warningsAsErrors=true`, uploads HTML test reports.
3. **build-debug** — assembles the debug APK and compiles (but does not run) instrumentation
   test sources, then uploads the APK as an artifact.

Runs are cancelled when superseded on the same ref (`concurrency`).

### `ios.yml` — on push to `main` and PRs touching shared/iOS modules
Builds and tests the shared KMP modules and Xcode project on macOS (`Xcode 16.4`) for the iOS
simulator without requiring signing secrets. The Release archive job in this workflow also
runs on those same pull requests and `main` pushes.

### `ios-xcode-27.yml` — nightly on `main`, on demand, and called by a release
Builds and tests the iOS app on the simulator with Xcode 27 and the iOS 27 SDK. The schedule
is `23 7 * * *` (07:23 UTC every day); the job continues only when that scheduled ref is
`main`. The same workflow also runs from `workflow_dispatch`, and `release.yml` calls it
(`workflow_call`) so publish can wait for it. It has no `v*` tag trigger: a tag push would
otherwise start this workflow and the release's call, and the one `xcode-27` runner would
build the tag twice. Inside a call, `github.event_name` is the caller's event (`push` for a
tag, `workflow_dispatch` for a manual release), not `workflow_call`, so the schedule guard
(`event_name != 'schedule' || ref == refs/heads/main`) lets the release run. It does not run
on pull requests or on pushes to branches, so the required iOS checks stay the simulator
job and the Release archive in `ios.yml`.

### `instrumentation.yml` — on every push to `main` and every PR
Boots API 31 and API 35 emulators (KVM on the GitHub runner) and runs `connectedDebugAndroidTest` for the
modules that have `androidTest` sources, discovered per run. Kept separate from `ci.yml` because
an emulator boot plus a test run is minutes of wall clock.

### `codeql.yml` — scheduled and on push
A manual CodeQL setup that runs a clean Android debug build for Java/Kotlin analysis instead of
GitHub's autobuild, which does not understand this project's Gradle convention plugins.

Kotlin stays on **2.4.10** while CodeQL's extractor supports through 2.4.10 only (CodeQL 2.26.2+).
Do not bump past that until the CodeQL changelog lists 2.4.20+; Dependabot ignores
`org.jetbrains.kotlin.*` `>=2.4.20` for the same reason. Re-check before closing Dependabot
alert #63 (build-cache metadata) — that fix needs the compiler bump.


### `screenshots.yml` — on PRs touching UI modules
Verifies Roborazzi goldens for UI modules: `verifyRoborazziDebug` for Android modules and
`verifyRoborazziAndroidHostTest` for the Compose Multiplatform ones (`core:designsystem`,
`ui-next`). Re-record locally with `./gradlew recordRoborazziDebug recordRoborazziAndroidHostTest` when intentional UI changes move the goldens; failed runs upload
a diffs artifact.

### `baseline-profile.yml` — relevant PRs, manual (`workflow_dispatch`), and monthly
Boots a **rooted** API 35 emulator, records a baseline profile with `:benchmark`, uploads it as
the `baseline-profile` artifact, and opens a draft PR on monthly/manual runs. Pull-request runs
generate artifacts without publishing another PR. Coverage includes real launcher startup and
populated catalog list/grid, thread, Files, and two-pane renderer journeys; benchmark-only fixture
rules are excluded from the shipping profile. A light monthly schedule keeps the committed profile
from rotting between intentional re-records. Generation has read-only repository permissions;
the separate publisher job receives write permissions only on monthly/manual events.

The PR step needs **Settings → Actions → General → "Allow GitHub Actions to create and approve
pull requests"**. Without it that step fails and the run warns saying so; the profile is still
uploaded as an artifact, because the upload deliberately happens first — every run before that
ordering recorded a profile successfully and then threw it away.

### `performance.yml` — on PRs touching performance-sensitive paths
Compile/performance gates (including the benchmark compile gate) for changes that can affect
startup or scrolling cost. CI measures real cold/warm startup plus five deterministic, populated
reader renderer journeys, including exact two-pane catalog scroll retention. Empty/stationary
journeys fail. Actual drawn window/pane dimensions are checked, and required XML/JSON results must
contain nonempty finite frame samples for each iteration. These measure UI rendering, including
the production prepared rich-text renderer, while host tests verify repository/network behavior.
See [benchmark coverage and commands](../../benchmark/README.md). Kept separate from `ci.yml` so
the main suite stays focused.

### `cut-release.yml` — on push to `main` touching `release/next.toml` (or manual)
The release cutter, driven by a manifest rather than by dispatch inputs. `release/next.toml`
describes one release — number, codename, `versionCode`, changelog sections — and merging it
to `main` is the whole procedure; see [`release/README.md`](../../release/README.md).

The workflow picks its phase from the repository state rather than from an input. If
`gradle.properties` does not yet name the manifest's version it **prepares**: applies the
edits via `scripts/prepare_release.py`, runs `scripts/validate_repo.py`, and opens the
`release/prep-v<tag>` pull request. Once that PR merges the same push re-triggers it and it
**publishes**: re-verifies the merged metadata and dispatches `release.yml`. If the tag
already exists it is a no-op.

The edits live in `scripts/prepare_release.py` rather than in the workflow, so they can be
run and reviewed locally, and so there is one implementation of them rather than one per
release. This replaced the retired `new-version.yml` workflow and the per-release `cut-<number>-<codename>.yml`
workflows: each cutter carried its own copy of the same edits, and every past cutter stayed
live on `main`, re-running on each subsequent release and failing its own "tag must not
exist" assertion. `validate_repo.py` fails if a `cut-<number>-*.yml` reappears.

### `release.yml` — on every `v*` tag (or manual dispatch with a tag name)
Jobs stay split so no build code ever runs next to a credential. **publish** needs both
**build** and **xcode-27**, so a failing Xcode 27 check blocks signing and publishing.
`xcode-27` calls `ios-xcode-27.yml` with the same ref the APK is built from and passes no
secrets. That workflow does not also trigger on the tag.

**build** (`contents: read`, checkout without persisted credentials, no signing secrets)
1. Checks out full history and validates the tag.
2. Runs the release preflight.
3. Builds an **unsigned** release APK (`assembleRelease -Porbin.unsignedRelease=true`).
4. Uploads the R8 `mapping.txt` as a private workflow artifact, `orbin-<tag>-mapping`, kept 90
   days. It decodes crash stack traces and is not published with the release.
5. Hands the unsigned APK to the next job as a one-day artifact.

**publish** (`contents: write`; runs no Gradle or repository code)
1. Downloads the unsigned APK and signs it with the SDK's `zipalign` and `apksigner` (APK
   Signature Scheme v2, as before). The keystore is decoded, used and shredded inside that one
   step; the passwords reach `apksigner` through `env:` references.
2. Verifies the signature and refuses to publish unless the signing certificate's SHA-256 matches
   `RELEASE_CERT_SHA256` in the workflow. Update that value only with a deliberate key rotation.
3. On manual dispatch, creates and pushes the annotated tag (the token is passed to that one
   `git push`).
4. Computes the APK's **SHA-256** checksum and generates release notes from the commit log since
   the previous tag.
5. Publishes a GitHub Release with the APK and its `.sha256` checksum attached.

### `wiki-sync.yml` — on push to `main` touching `docs/wiki/**` (or manual)
Mirrors `docs/wiki/` onto the repository's GitHub wiki with `rsync --delete`. `docs/wiki` is the
source of truth — pages removed there are removed from the wiki too, and the wiki itself is
never edited directly.

### `pages.yml` — on push to `main` touching `site/**` (or manual)
Deploys the static landing page in `site/` to GitHub Pages
(https://defuuls.github.io/Orbin/).

## Required repository secrets

| Secret | Purpose |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded release keystore (`base64 -w0 orbin-release.jks`) |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Signing key alias |
| `RELEASE_KEY_PASSWORD` | Signing key password |

The app's `signingConfigs.release` reads these from environment variables
(`ORBIN_KEYSTORE_FILE`, `ORBIN_KEYSTORE_PASSWORD`, `ORBIN_KEY_ALIAS`, `ORBIN_KEY_PASSWORD`) and
falls back to the debug signing config locally when they are absent, so local `assembleRelease`
works without secrets. `-Porbin.unsignedRelease=true` leaves the release build unsigned instead
(no fallback), which is how CI builds it.

## Release codenames

Codename eras change; the tag format `v<number>-<Codename>` does not:

| Range | Theme |
| --- | --- |
| v136+ | Fruits (current; `[fruit]` in [`release/codenames.txt`](../../release/codenames.txt)) |
| v129–v135 | Highly contagious diseases (closed; `[disease]` in the same file) |
| v100–v128 | Popular Japanese female names |
| v91–v99 | Pasta |
| v30–v90 | Stars / astronomical names |
| Earlier | Multiple early themes |

Orbin Minimal uses its **own** codename file (terminal clinical conditions from its v17). Names must
not be reused across either product. See [`docs/wiki/Release-History.md`](../wiki/Release-History.md).

From v136, pick an unused Display name from the `[fruit]` section of `release/codenames.txt` — check
`git tag --list 'v*'` as well, not memory or an existing doc. Disease-era names under `[disease]` remain
valid only for manifests in the v129–v135 range.

## Cutting a release

Do **not** hand-edit `gradle.properties` / CHANGELOG and push a tag as the primary path. The
manifest-driven cutter is the source of truth:

1. Open a PR that updates [`release/next.toml`](../../release/next.toml) (number, unused codename,
   `version_code`, changelog sections). See [`release/README.md`](../../release/README.md).
2. Merge it. `cut-release.yml` opens `release/prep-v<tag>`.
3. Merge the prep PR (after `validate_repo.py` / CI). The cutter then dispatches `release.yml`.
4. Confirm the GitHub Release has the signed APK and its `.sha256` checksum, and the run has the
   `orbin-<tag>-mapping` artifact.

Manual `release.yml` / tag dispatch remains available as a fallback, but normal releases should
go through `release/next.toml`. Developer walkthrough:
[`docs/wiki/Developer-Guide.md`](../wiki/Developer-Guide.md).
