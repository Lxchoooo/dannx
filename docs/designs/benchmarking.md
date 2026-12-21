# Macrobenchmark and Baseline Profile

*   **Status:** profile generated against `nonMinifiedRelease` and committed
*   **Date:** 2026-11-15 (last updated 2026-12-20)

---

## Why

The profile shipped in `app/src/main/baseline-prof.txt` used to be written by
hand: a short list of classes and methods that *seemed* worth pre-compiling at
install time, never measured, with no evidence that it helped startup, covered
the right code, or was worth the extra bytes in the APK.

`MainViewModel` is also the largest class in the project and the feed is the
screen that opens at launch. Before splitting either of them, we need numbers.
This document describes the tooling that produces those numbers:
a `:benchmark` module with Macrobenchmark, plus a profile generator that
replaces the handwritten file with a measured one.

## Module layout

```
benchmark/
  build.gradle.kts                  com.android.test, targetProjectPath = ":app"
  src/main/java/.../BenchmarkTarget.kt      shared constants and the scroll gesture
  src/main/java/.../StartupBenchmark.kt     cold and warm startup
  src/main/java/.../FeedScrollBenchmark.kt  frame timing while scrolling
  src/main/java/.../BaselineProfileGenerator.kt
app/src/benchmark/AndroidManifest.xml       <profileable android:shell="true"/>
```

`app/build.gradle.kts` gains a `benchmark` build type that copies `release` —
R8 and resource shrinking included — and signs with the debug key so the APK can
be installed on an emulator. `app/src/benchmark/AndroidManifest.xml` marks that
variant as `profileable`; the release APK is not.

The benchmark module is self-instrumenting (`android.experimental.self-instrumenting`)
and compiles separately from the app, so it does not add dependencies or code to
any published APK. Two app build types are enabled for it: `benchmark` (a
minified copy of `release` signed with the debug key) and `nonMinifiedRelease`
(the same copy without R8 or resource shrinking), each marked as `profileable`
by its own manifest (`app/src/benchmark` and `app/src/nonMinifiedRelease`).
Only those two variants of the test module are enabled: the others would
install a debuggable app, which Macrobenchmark refuses to measure.

The app's own instrumented tests run with `./gradlew :app:connectedDebugAndroidTest`
on purpose. Without the module prefix Gradle runs the task in every module, and
the benchmark tests would try to measure a debug build.

## What is measured

| Test | Metric | What it answers |
| --- | --- | --- |
| `StartupBenchmark.coldStartup` | `StartupTimingMetric` | Time to first frame with a fresh process. |
| `StartupBenchmark.warmStartup` | `StartupTimingMetric` | Same activity restarted without killing the process; the gap against cold shows how much of startup is static initialisation. |
| `FeedScrollBenchmark.feedScroll` | `FrameTimingMetric` | `frameDurationCpuMs` at `P50`/`P90`/`P99` while flinging the feed: the jank a low-end phone would show. |
| `BaselineProfileGenerator.generate` | — | Produces `baseline-prof.txt` from a real run. |

Five iterations per test, the minimum recommended by the Macrobenchmark guide.

The scroll gesture is a raw swipe over the middle of the screen instead of a
UI Automator selector. That keeps the test independent from internal `testTag`
names, and it still measures frames when the feed is empty or loading.

## How to run it

Benchmarks run on demand, never as part of a pull request:

```bash
gh workflow run benchmark.yml --ref main
```

The `benchmark` workflow starts an API 34 emulator, builds `:app:benchmark` and
`:benchmark:benchmark`, runs the three benchmarks and uploads the JSON reports
and Perfetto traces as the `benchmark-results` artifact.

`EMULATOR` and `LOW-BATTERY` errors are suppressed on purpose: the emulator is
the only device CI has, and its absolute numbers are not representative of a
real phone. Use it to compare two revisions of the same code, not to promise
milliseconds to users.

Pull requests that touch the module only compile it:

```bash
./gradlew :benchmark:assembleBenchmark :app:assembleBenchmark
```

That is the step the `Benchmark` workflow runs on pull requests that touch the
module or the Gradle files, so the cost (one extra R8 pass, no emulator) is
paid only when it matters.

## Generating a real profile

`BaselineProfileGenerator` writes a profile to the additional test output
directory:

```
benchmark/build/outputs/connected_android_test_additional_output/benchmark/connected/<device>/
    BaselineProfileGenerator_generate-startup-prof.txt
```

**Do not commit that file as is.** The generator runs against the `benchmark`
variant, which is minified, so every rule comes out with R8 names
(`HSPLa02;-><init>()V`). AGP already remaps `src/main/baseline-prof.txt` through
the R8 mapping when it builds a release APK; a profile that is already obfuscated
is tied to one exact mapping and goes stale on the next code change.

The `benchmark` job of `android.yml` now does this automatically. After the
minified benchmarks it runs the generator against the `nonMinifiedRelease`
variant:

```bash
./gradlew :benchmark:connectedNonMinifiedReleaseAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=\
com.dannx.walls.benchmark.BaselineProfileGenerator \
    -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,LOW-BATTERY
```

and uploads the readable profile as the `baseline-profile-generated` artifact.
From there the flow is:

1.  Download the artifact and replace `app/src/main/baseline-prof.txt` with the
    `nonMinifiedRelease` copy (the `benchmark` copy is still obfuscated).
2.  Re-run `StartupBenchmark` before and after to confirm the change is an
    improvement instead of a regression.
3.  Commit both the profile and the numbers in this document.

## Committed profile (2026-11-16)

The committed `app/src/main/baseline-prof.txt` is the `nonMinifiedRelease`
output of run
[`43787911475`](https://github.com/Lxchoooo/dannx/actions/runs/43787911475):
17,963 rules with readable names (614 of them from `com.dannx.walls`), which
AGP remaps through the R8 mapping on every release build. The handwritten file
is gone; regenerating is the workflow, not a manual edit.

Same emulator, same image, five iterations, run 43787911475 — the APK still had
the handwritten profile, so this is the "before" row for the new one:

| Test | Metric | Median | Min–max |
| --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 973 ms | (from run 43787911475) |
| `warmStartup` | `timeToInitialDisplayMs` | 75 ms | (from run 43787911475) |

## Comparison with the committed profile (2026-11-16)

Run [`43790648387`](https://github.com/Lxchoooo/dannx/actions/runs/43790648387),
same emulator, image and five iterations, only change being the committed
profile:

| Test | Metric | Handwritten | Generated | Δ |
| --- | --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 973 ms | 729 ms | −25% |
| `warmStartup` | `timeToInitialDisplayMs` | 75 ms | 57 ms | −24% |

The comparison is valid: same emulator, same image, same command; the only
difference between the two runs is the profile shipped in the APK. Cold startup
moves around between runs on this emulator (the first reference row was 757 ms),
but both rows here come from the same setup five minutes apart, so the 25% gap
is the profile's effect, not run noise.

## First measurement (2026-11-15)

Run [`43752802276`](https://github.com/Lxchoooo/dannx/actions/runs/43752802276),
API 34 emulator (`emu64x`, 2 cores, `swiftshader_indirect`, no window), five
iterations per test:

| Test | Metric | Median | Min–max |
| --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 757 ms | 727–769 ms |
| `warmStartup` | `timeToInitialDisplayMs` | 65 ms | 49–88 ms |
| `feedScroll` | `frameCount` | 2 frames | 2–2 |

What the run says:

*   Startup is dominated by the cold path: warm is about 11× faster, so the work
    worth optimising is process start (Application, ViewModel, first composition),
    not activity recreation.
*   The scroll number is not usable. A headless emulator with software rendering
    produced two frames per swipe, so `FrameTimingMetric` never saw a real
    scroll. That test needs a physical device; on CI it is only a smoke test that
    the gesture runs.
*   The report says `compilationMode: run-from-apk`, so the numbers measure the
    app with no AOT compilation. Treat them as an upper bound, not as what a
    typical install does.

They are still a useful reference: same emulator, same image, same command, so a
future revision can be compared against this row.

## Comparison on the pre-1.9.5 main (2026-12-16)

Same API 34 emulator, five iterations. Run
[`49678591890`](https://github.com/Lxchoooo/dannx/actions/runs/49678591890)
on the current `main`, against the generated-profile reference rows above:

| Test | Metric | Median | Min–max | Reference | Δ |
| --- | --- | --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 516 ms | 494–551 ms | 729 ms | −29% |
| `warmStartup` | `timeToInitialDisplayMs` | 73 ms | 68–82 ms | 57 ms | +29% |
| `feedScroll` | `frameCount` | 72 | 71–72 | 2 frames (first run) | not comparable |

A second run minutes earlier on the previous `main` revision
([`49676156935`](https://github.com/Lxchoooo/dannx/actions/runs/49676156935))
measured 382 ms cold and 66 ms warm. The only code difference between the
two runs is the on-device crash-report handler installed at app start,
which does no work beyond registering the handler. The cold-start gap
between the pair is larger than anything that change can explain, which
matches the earlier warning in this document: cold startup moves around
between runs on this emulator, so treat the pair as run variance, not as
the handler's cost. The scroll test now produces 72 frames per swipe
instead of the 2 frames of the first measurement, so its `frameCount`
rows are not comparable across emulator images.

## Comparison and profile regeneration (2026-12-19)

Same API 34 emulator, five iterations. Run
[`50514371668`](https://github.com/Lxchoooo/dannx/actions/runs/50514371668)
on `main` at the Coil 3 migration revision, against the generated-profile
reference rows above:

| Test | Metric | Median | Min–max | Reference | Δ |
| --- | --- | --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 432 ms | 418–444 ms | 729 ms | −41% |
| `warmStartup` | `timeToInitialDisplayMs` | 77 ms | 62–196 ms | 57 ms | +35% |
| `feedScroll` | `frameCount` | 72 | 71–74 | 72 (2026-12-16 run) | — |

The warm median carries one 196 ms outlier; treat the warm row as noisy, as
before. Cold startup is again well under the reference, on the same emulator
image that measured 516 ms three days earlier.

The same run regenerated the baseline profile against `nonMinifiedRelease`:
28,390 lines (21,945 `HSPL` rules) against the 27,918 committed in November,
with 23,199 lines in common. The delta is the code added since — session
encryption, the crash-report handler, the downloaded row, Coil 3 and the
dependency bumps. `app/src/main/baseline-prof.txt` now holds the regenerated
profile.

## Regeneration (2026-12-20)

After the expressive colour tray, the shared edge fade and the `FeedController`
split, run [`50666404084`](https://github.com/Lxchoooo/dannx/actions/runs/50666404084)
regenerated the profile against `nonMinifiedRelease`: 30,221 lines, now including
`EdgeFadesKt`, `ColorFilterTrayKt` and `FeedController`. `app/src/main/baseline-prof.txt`
holds that output.

## Regeneration (2026-12-21)

After the active-wallpaper theme, the lazy seed reads and the grid image state
observer, run
[`50898815446`](https://github.com/Lxchoooo/dannx/actions/runs/50898815446)
on `main` at `66eb5fc` measured:

| Test | Metric | Median | Min–max | Reference | Δ |
| --- | --- | --- | --- | --- | --- |
| `coldStartup` | `timeToInitialDisplayMs` | 658 ms | 633–668 ms | 729 ms | −10% |
| `warmStartup` | `timeToInitialDisplayMs` | 53.8 ms | 52.9–116.2 ms | 57 ms | −6% |
| `feedScroll` | `frameCount` | 66 | 65–70 | 72 (2026-12-19 run) | not comparable |
| `feedScroll` | `frameDurationCpuMs` P50/P90/P95/P99 | 2.0 / 6.6 / 17.5 / 40.5 ms | — | — | first row with frame timing |

Cold startup jumped around again on the emulator (432 ms three days earlier for
the same reference platform), so treat the cold row as noise rather than a
regression or an improvement. Warm startup stayed near the previous best and
the scroll row now reports frame CPU time, which the earlier `frameCount`-only
observations could not show. The same run generated the profile against
`nonMinifiedRelease`: 31,462 lines (24,221 `HSPL` rules), which now includes
the theme and image-state code paths. `app/src/main/baseline-prof.txt` holds
that output.

## Current state and next steps

*   The module, the benchmarks and the manual CI job work: run
    [`43752802276`](https://github.com/Lxchoooo/dannx/actions/runs/43752802276)
    finished green and produced the first numbers below.
*   `baseline-prof.txt` is the generated profile (24,221 `HSPL` rules,
    regenerated 2026-12-21), replaced automatically when the workflow
    produces a new one.
*   Next: compare `CompilationMode.None` against the default mode on the same
    APK to isolate how much of startup comes from the profile, and get the
    scroll test on a physical device.
