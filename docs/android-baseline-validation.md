# Android baseline validation

Initial validation and release unit-test correction ran on 2026-12-04. Final instrumentation ran on 2026-12-07. All runs used issue #10 baseline `243f6be84ade1152ed5e228af5e6c59fcd19389e`.
All required local checks passed. The debug and release APKs passed artifact inspection, both unit-test and lint checks passed, and debug instrumentation passed on the approved Pixel 10 Pro XL emulator. The document is ready for developer review and manual publication.

## Repository and environment

`git fetch origin --prune` succeeded. `develop` and the fetched `origin/develop` matched the pinned baseline at 0 ahead and 0 behind. There were no incoming tracked paths or ignored-path collisions. The task branch was absent from both local and fetched refs. The checkout used `git switch --no-overwrite-ignore develop` and `git switch --no-overwrite-ignore -c docs/10-android-baseline-validation`. The issue #9 branch still points to the baseline, and `main` and `origin/main` still point to `b42ea5eccd8f27978ec9cc9d2eadf9feb752c6bf`. The retained task branches were verified against the preflight inventory.

Both subsequent preflights verified the existing `docs/10-android-baseline-validation` branch and reviewed unstaged document, a clean tracked tree and index, and all previously recorded branch tips.

| Item | Verified value |
| --- | --- |
| Host and free space | macOS 27.2.1, ARM64. 30.0 GiB before builds and 29.8 GiB after, on the volumes backing the workspace, SDK, and Gradle cache. |
| Java | The incoming `JAVA_HOME` was JDK 17.0.17. JDK 21.0.10 was present in the Gradle toolchain cache. The launcher and effective Gradle daemon both used the installed Android Studio JBR 25.0.4.1. |
| Android SDK | The existing SDK was supplied via process-local `ANDROID_HOME`. Installed platforms were 34 rev 3, 35 rev 2, 36 rev 2, and 37.0 rev 2. Both generated lint models reported `compileTarget="android-37.0"`. |
| Android tools | Build Tools 34.0.0, 35.0.0, 36.0.0, and 36.1.0. APK inspection used 36.0.0. Platform Tools 37.0.3 and Emulator 37.3.10 were present. |
| App and build | One `:app` module, debug and release build types, Compose enabled, no product flavors. AGP 9.5.3. Java source/target configured at 11. `javap -verbose` reported class-file major version 55 for both variants' Kotlin `MainActivity`. The Java compile tasks had no sources. |

Gradle ran with process-local Java and SDK paths. The exact Gradle and AGP versions support the two auto-download flags shown below. The launch used the existing JBR 25, and the executable of the daemon serving task discovery also resolved to that JBR. Gradle initialized and resolved the required classpaths without provisioning a JDK, SDK, or emulator image. [AGP compatibility](https://developer.android.com/build/releases/agp-9-5-0-release-notes), [Gradle compatibility](https://docs.gradle.org/current/userguide/compatibility.html), [Gradle JVM provisioning](https://docs.gradle.org/current/userguide/toolchains.html), [Android SDK provisioning](https://developer.android.com/studio/intro/update#download-with-gradle), [built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)

## Gradle Wrapper verification

- The committed and working-copy JAR both hashed to `76805e32c009c0cf0dd5d206bddc9fb22ea42e84db904b764f3047de095493f3`, matching the official Gradle 9.0.0 and 9.1.0 JARs. This confirms the accepted mismatch between the older bootstrap JAR and the configured 9.6.0 distribution.
- Both scripts call the committed JAR via `-jar` and match the pinned Git tree after line-ending normalization. `gradlew` is executable with LF, and `.gitattributes` provides CRLF for the Windows working-copy script.
- The configured HTTPS `gradle-9.6.0-bin.zip` SHA-256 `bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01` matched Gradle's published value. Execution reused the extracted 9.6.0 cache. The original ZIP was absent, so an independent archive checksum was skipped. The cached receipt and runtime revision matched `3f750f03d77e42327c5f9fcb9992110088330a32`.

[Gradle release checksums](https://gradle.org/release-checksums/), [distribution checksum](https://services.gradle.org/distributions/gradle-9.6.0-bin.zip.sha256), [Wrapper guidance](https://docs.gradle.org/current/userguide/gradle_wrapper.html#sec:upgrading_wrapper)

## Executed Gradle commands

The launcher version check used `env JAVA_HOME="$JBR25" ANDROID_HOME="$SDK" ./gradlew --version` and exited 0. The `g` notation in the table records the common prefix of the initializing commands. `JBR25` and `SDK` denote the existing local installations.

```bash
g() {
  env JAVA_HOME="$JBR25" ANDROID_HOME="$SDK" ./gradlew --console=plain \
    -Dorg.gradle.java.installations.auto-download=false -Pandroid.builder.sdkDownload=false "$@"
}
```

| Execution | Command | Exit and actual result |
| --- | --- | --- |
| Task discovery | `g :app:tasks --all --info` | 0. Assembly, lint, debug unit and connected debug test tasks present. No release unit-test task or release unit-test component appeared. |
| Configuration report diagnostic | `g :app:resolvableConfigurations`, repeated with `--no-configuration-cache` and in a separate run with `--stacktrace` | 1 each time. `ConcurrentModificationException` in Gradle's `ConfigurationReportModelFactory.buildForProject`. The dependency inventory below provided an alternative. |
| Dependency inventory | `g :app:dependencies :app:buildEnvironment` | 0. Confirmed the requested configuration names. The supplemental metadata findings are below. |
| Selected dependency graphs | `g :app:dependencies --configuration debugRuntimeClasspath`, repeated separately with `releaseRuntimeClasspath` and `debugAndroidTestRuntimeClasspath` | 0 per graph. All three reports contained zero unresolved entries. |
| Metadata investigation | `g :app:dependencyInsight --configuration debugImplementationDependenciesMetadata --dependency androidx.compose.ui` | 0, with two unresolved versionless requests in this supplemental metadata configuration. |
| Debug validation | `g :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --continue` | 0 in 14 s. 23 tasks executed and 29 up to date. APK packaging, unit test, and lint tasks executed. `compileDebugKotlin` was `UP-TO-DATE`. |
| Release validation | `g :app:assembleRelease :app:lintRelease --continue` | 0 in 17 s. 47 tasks executed and one up to date. Release Kotlin compilation, APK packaging, optimization, and explicit release lint executed. |
| Correction task discovery | `g -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false :app:tasks --all` | 0. Registered `assembleReleaseUnitTest`, `compileReleaseUnitTestKotlin`, and `testReleaseUnitTest`. |
| Correction release unit test | `g -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false :app:testReleaseUnitTest` | 0 in 1 s. Seven tasks executed and 18 were up to date. `compileReleaseUnitTestKotlin` and `testReleaseUnitTest` executed. |
| Final debug instrumentation | `ANDROID_SERIAL="$TARGET_SERIAL" g :app:connectedDebugAndroidTest` | 0 in 10 s. 31 tasks executed and 37 were up to date. The Android test APK was assembled and `connectedDebugAndroidTest` executed on the verified sole target. |

The reporting exception matches the stack frame documented in [Gradle issue #36074](https://github.com/gradle/gradle/issues/36074). The proximate failure is concurrent modification during report-model construction. The cause of that modification was not established in this checkout.

The correction verified the same installed JBR 25 and SDK and used the same provisioning restrictions. The 30 prior evidence files matched their pre-correction SHA-256 values and byte counts. All 38 files in the later pre-instrumentation snapshot also matched after instrumentation. The later snapshot covered both app APKs and their metadata, manifest merger reports, both lint report sets, both unit-test report sets, and release optimization diagnostics.

For instrumentation, `TARGET_SERIAL` was the one verified AVD-4 serial, supplied only to the Gradle process and omitted here. The release unit-test override was absent from that invocation. JBR 25 emitted a `sun.misc.Unsafe::arrayBaseOffset` deprecation warning from Protobuf Java 3.25.5 during the run. The task and report checks passed.

## Resolved dependencies and Kotlin

Gradle's runtime reported embedded Kotlin 2.3.21. The application's built-in Kotlin compiler and both variant Compose compiler classpaths resolved to 2.2.10. The Compose compiler version is separate from the Compose library BOM.

| Classpath | Selected actual versions |
| --- | --- |
| Debug and release runtime | Kotlin stdlib 2.2.10, Core KTX 1.19.1, Lifecycle Runtime KTX 2.11.0, Activity Compose 1.13.0, Compose BOM 2026.02.01, Compose UI and tooling preview 1.10.4, Material 3 1.4.0. |
| Debug runtime additions | Compose UI tooling and UI test manifest 1.10.4. |
| Debug unit test | JUnit 4.13.2. |
| Debug Android test runtime | AndroidX Test runner 1.7.0, Test Ext JUnit 1.3.0, Espresso Core 3.7.0, Compose UI Test JUnit4 1.10.4, JUnit 4.13.2. |

The broad dependency report and `dependencyInsight` found `ui-test-manifest` and `ui-tooling` unresolved without a version in `debugImplementationDependenciesMetadata`. Both resolve to 1.10.4 in `debugRuntimeClasspath`. This observed metadata discrepancy did not prevent assembly or appear in the three required runtime graphs. Revisit it if a tooling or metadata consumer depends on that configuration. [Version catalog](../gradle/libs.versions.toml), [Compose BOM](https://developer.android.com/develop/ui/compose/bom), [Compose Compiler](https://kotlinlang.org/docs/compose-compiler-migration-guide.html)

## APK artifacts and release optimization

`output-metadata.json` confirmed both paths. `wc -c`, `shasum -a 256`, `unzip -tq`, `unzip -Z1`, `aapt2 dump badging`, `aapt2 dump permissions`, and `aapt2 dump xmltree --file AndroidManifest.xml` verified the artifacts and their contents. Both ZIP integrity checks and all AAPT2 inspections exited 0. Both APKs package `io.github.harunnorhan.vaultroid`, version code/name `1` / `1.0`, min SDK 26, target and compile SDK 37. Both package `libandroidx.graphics.path.so` for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`.

| APK | Bytes | SHA-256 | Debug and signature state |
| --- | ---: | --- | --- |
| `app/build/outputs/apk/debug/app-debug.apk` | 12,052,431 | `3901a621017c90fbb2522bb9f8370a2d934d6a91099f289291fdca424f785dc6` | Debuggable. `apksigner verify --verbose` exited 0, one valid v2 signer. |
| `app/build/outputs/apk/release/app-release-unsigned.apk` | 872,615 | `0adf75d9f8fdbf6b9578c184466153ed9ab4c9715978d6e5bb570c007c58a121` | Non-debuggable. Verifier exit 1 reported `Missing META-INF/MANIFEST.MF`. The valid ZIP had no v1 signature entries, APK Signing Block, or v4 sidecar. This confirms the expected unsigned artifact. |

`:app:minifyReleaseWithR8`, `:app:convertShrunkResourcesToBinaryRelease`, and `:app:optimizeReleaseResources` ran. R8 9.5.29 emitted `mapping.txt`, `configuration.txt`, `resources.txt`, and analysis output under `app/build/outputs/mapping/release/`. The active package scope covers AndroidX, Kotlin, and Kotlinx. Differences between the APK sizes also include variant dependencies and debug tooling. These hashes identify this run's artifacts. Bitwise reproducibility across hosts was outside the validation. [AAPT2](https://developer.android.com/tools/aapt2), [apksigner](https://developer.android.com/tools/apksigner), [R8 configuration](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization)

## Test and lint results

| Check | Result | Evidence |
| --- | --- | --- |
| Debug unit test | `PASSED` | One executed test, one pass, zero failures, errors, or skips. `addition_isCorrect` in `app/build/test-results/testDebugUnitTest/TEST-io.github.harunnorhan.vaultroid.ExampleUnitTest.xml` and HTML under `app/build/reports/tests/testDebugUnitTest/`. |
| Release unit test | `PASSED` | One executed test, one pass, zero failures, errors, or skips. `addition_isCorrect` in `app/build/test-results/testReleaseUnitTest/TEST-io.github.harunnorhan.vaultroid.ExampleUnitTest.xml` and `app/build/reports/tests/testReleaseUnitTest/index.html`. |
| Debug lint | `PASSED` | Zero errors, 12 warnings. `app/build/reports/lint-results-debug.{html,xml,sarif,txt}`. |
| Release lint | `PASSED` | Zero errors, 12 warnings. `app/build/reports/lint-results-release.{html,xml,sarif,txt}`. The separate lint-vital reporting tasks were skipped during assembly. Explicit release lint executed. |
| Debug instrumentation | `PASSED` | `ExampleInstrumentedTest.useAppContext` ran on AVD-4 under `androidx.test.runner.AndroidJUnitRunner`. One executed, one passed, zero failures, errors, or skips. Fresh XML and HTML reports agreed on the result. |

The default AGP 9.5.3 configuration creates unit-test components only for the tested build type, which is debug here. Initial task discovery therefore found no release unit-test task. The published 9.5.3 sources confirm the property defaults to `true`. The approved `-Pandroid.onlyEnableUnitTestForTheTestedBuildType=false` exposed and ran the release task for the correction only. Default invocations still expose only debug unit tests. The release unit result covers release-variant JVM test execution. Minified APK runtime behavior remains unverified. [AGP unit-test default](https://developer.android.com/build/releases/agp-9-0-0-release-notes#behavior-changes), [AGP 9.5.3 sources](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/9.5.3/gradle-9.5.3-sources.jar)

Each lint report contains seven unused template color warnings, one redundant launcher label warning, and four version update notices for the Gradle distribution, Lifecycle Runtime KTX, Compose BOM, and Compose compiler plugin. The unit test checks arithmetic and the instrumentation test checks the app context's package name. The executed tests validate the two JVM test harnesses and the Android test harness on one device. Compose interaction, integration, regression, accessibility, and performance coverage were outside the executed suite. [Android test reports](https://developer.android.com/studio/test/command-line), [lint reports](https://developer.android.com/studio/write/lint)

## Device evidence

Initial read-only ADB queries identified the sole connected target as AVD-2, API 37, booted, 1280 × 2856 px, 480 dpi, portrait. `io.github.harunnorhan.vaultroid` was present and `io.github.harunnorhan.vaultroid.test` absent for the active user. Instrumentation was withheld before installation to preserve that app state.

During the December 4 correction, AVD-2 was still the sole online target. The newly approved AVD-4 was unavailable, so instrumentation remained blocked at the target identity check.

On December 7, the developer prepared the Pixel 10 Pro XL profile (AVD-4). Read-only ADB inventory, `adb emu avd name`, `adb shell getprop`, `adb shell wm size`, `adb shell wm density`, and `adb shell dumpsys window displays` confirmed the live profile matched the local configuration. It was the sole connected and online emulator, fully booted, at API 37, 1344 × 2992 px, 480 dpi, portrait. The owner was the active and sole Android user. Before execution, both package IDs were absent from installed and retained package queries. Both were also absent after Gradle completed. The run used Gradle's normal test install and cleanup without manual device cleanup. Device serials and user IDs are omitted.

Before the run, the instrumentation report directories were absent. The run produced new JUnit XML at `app/build/outputs/androidTest-results/connected/debug/TEST-Pixel_10_Pro_XL(AVD) - 17.xml` and HTML at `app/build/reports/androidTests/connected/debug/index.html`. The XML identified `io.github.harunnorhan.vaultroid.ExampleInstrumentedTest.useAppContext`. The manifest in the new test APK confirmed `androidx.test.runner.AndroidJUnitRunner` and target package `io.github.harunnorhan.vaultroid`.

The initial inventory listed six AVD profiles and eight ARM64 images, including tablet, foldable, and 16 KB image options. API 26, 30, and 34 runtime images were absent from that inventory. The only executed device coverage was the portrait API 37 phone. Window resizing, rotation, and posture transitions were outside this run. [Android window-size testing](https://developer.android.com/training/testing/different-screens), [build-managed devices](https://developer.android.com/studio/test/managed-devices)

## Security and configuration

- **Permissions and surface:** Both packaged manifests export the launcher, keep AndroidX Startup's provider private, and export the profile installer receiver behind `android.permission.DUMP`. Both declare and request the app-scoped signature permission `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. Debug alone exports the tooling `PreviewActivity` and test-manifest `ComponentActivity` without a permission. These are low current-impact baseline findings. Keep tooling surfaces out of distributed builds. Neither variant requests `INTERNET`.
- **Backup and transport:** Both APKs enable backup. The packaged legacy backup rules have no exclusions, and the newer rules have an empty cloud-backup section and no device-transfer section. This has low current impact for the starter app and high future impact before sensitive persistence. Neither variant supplies an explicit network security or cleartext policy. API 26–27 defaults allow cleartext, which matters before Sandbox networking. [Android Auto Backup](https://developer.android.com/identity/data/autobackup), [network security configuration](https://developer.android.com/privacy-and-security/security-config)
- **Credentials and environments:** The root ignore rules cover common local credential and signing files. The template has no banking storage, financial logging, or Demo/Sandbox implementations. Add storage, logging redaction, session cleanup, and network isolation gates before introducing sensitive data. No authentication material or keystore contents were inspected. [Repository ignore rules](../.gitignore), [engineering instructions](../AGENTS.md)
- **Optimization and distribution:** The unsigned, non-debuggable release is suitable for the approved artifact checks. Production signing and behavior under broader R8 optimization require separate validation.

## CI readiness and follow-ups

The baseline has no tracked Actions workflow or managed-device configuration. Live required checks and branch protection were not inspected. A future CI task should pin the verified toolchain and SDK, authenticate the Wrapper, run both variant builds, tests and lint, and retain artifacts and reports. Provision an isolated API 37 instrumentation target. Add separately managed minimum-SDK and wider device coverage, then meaningful UI and behavior tests. Track backup and HTTPS hardening before persistence or networking, and Wrapper bootstrap alignment as a tooling task. [Development workflow](development-workflow.md)

Future CI should pass `-Pandroid.onlyEnableUnitTestForTheTestedBuildType=false` to `:app:testReleaseUnitTest` while the project uses AGP's current default, then retain XML and HTML reports. Apply the override to release unit-test invocations only. For instrumentation, use an isolated booted API 37 target, verify the selected device and installation state, run `:app:connectedDebugAndroidTest`, and retain fresh XML and HTML reports. The local validation gate is satisfied for developer review and manual publication.

## Final validation matrix

| Class | Checks and actual result |
| --- | --- |
| Required local | `PASSED` repository preflight, available environment and supported flags, Wrapper identity and distribution pin, toolchain/task discovery, three required dependency graphs, both assemblies, both APK inspections, both JVM unit-test runs, and both lint checks. |
| Required local | `PASSED` AVD-4 identity and install-safety checks, debug instrumentation, fresh report verification, and final package-state checks. |
| Required local | `PASSED` documentation scope, local links, and whitespace. The new-file diff is the review artifact and the index is empty. |
| Required PR | `NOT RUN`. No PR for this revision was evaluated. Check configured requirements on the actual PR revision. |
| Optional | `FAILED` exact Wrapper JAR/distribution version parity, configuration reporting helper, and the two supplemental metadata resolution entries. Required runtime dependency reports succeeded. |
| Optional | `SKIPPED` original ZIP hash because the archive is absent, and runtime smoke because the original install-safety gate failed. Rotation and other smoke checks were outside the correction scope. |
| Not applicable | `NOT APPLICABLE` production signing, new test coverage, expanded device provisioning, and performance benchmarking. |
