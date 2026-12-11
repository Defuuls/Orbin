# Video characterization recordings

These are the recordings the [video playback specification](../../docs/media/video-playback-spec.md)
asks for under **Before deletion** (CH-01 to CH-18). They capture what the shipped playback does, so
the clean-room replacement can be compared against it. Parity is the default. A difference is
allowed only where the specification asks for the new behaviour on purpose, and each allowed
difference is listed with the specification line that justifies it.

## Clean-room rules for this folder and its scenarios

- Scenarios reach playback only through the caller-compatibility signatures in the specification,
  and the server only through the app's dependency graph (`VideoMediaEntryPoint`). They import nothing
  else from `com.orbin.media.video`.
- Scenarios record. They do not judge, and they never fail because a behaviour differs from the
  specification. A scenario that the shipped code fails or hangs on is recorded as it happened. Nobody
  investigates it by reading the shipped sources.
- Recordings hold no token, no loopback path, no exception message and no stack trace. An exception
  from the implementation itself is recorded only as `implementation exception`.

## Format

One JSON file per scenario and implementation, named `<id>-<scenario>-<subject>.json`, where
`subject` is `old` or `new`:

| Field | Meaning |
| --- | --- |
| `id` | `CH-06` and so on |
| `scenario` | The variant, in words |
| `subject` | `old` for the shipped code, `new` for the replacement |
| `commit` | The commit the run was built from |
| `device`, `os` | Manufacturer and model; Android or iOS version and API level |
| `network` | The network profile |
| `inputs`, `outputs`, `timingsMs` | What the scenario did, what it saw, and how long things took |
| `notes` | Anything the run could not observe |

## Where each recording comes from

| IDs | Source | Runs in |
| --- | --- | --- |
| CH-06, 07, 08, 10, 15, 16 | `app/src/androidTest/.../ch/ChServerScenariosTest.kt` | The Instrumentation tests workflow (emulator) |
| CH-02, 03, 09 | `app/src/androidTest/.../ch/ChPlayerScenariosTest.kt` | The same workflow |
| CH-01 | `scripts/ch01_record.py` over the JUnit XML of the shipped suites (counts only) | Locally on the JVM, and from the workflow's `instrumentation-reports` artifact |
| CH-17 | `scripts/bench_android.sh` and `bench_ios.sh` with `CH_OUT` set ([device-runbook.md](device-runbook.md)) | The Pixel 10 Pro XL, an iPhone with ProMotion, an iPad |
| CH-04, 05, 11 to 14, 18 | By hand, following [device-runbook.md](device-runbook.md) | The same devices |

The Instrumentation tests workflow uploads the JSON as the `video-characterization-api-<level>`
artifact. Baselines from the shipped code are copied here from that artifact, unchanged, under
`baseline/<device>/`. The first set, `baseline/android-emulator-api35/`, is from commit `560f225`.

## Coverage

`scripts/video_spec_trace.py` checks that every acceptance test (1 to 55) and every recording has a
test, a device-script entry, or (for a CH item) a committed baseline recording. Items still to come are in `trace-pending.txt`, which can only shrink
and is empty before the old playback files are deleted.
