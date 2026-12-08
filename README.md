# Vaultroid — Beyond Banking.

Vaultroid is a fictional digital banking app built as an Android fintech portfolio project. It handles no real money and provides no financial services.

## Current implementation

The `:app` Android application owns the Compose starter screen, Hilt setup, and app instrumentation tests. The starter screen uses the dark Material 3 theme and wordmark from `:core:designsystem`. The library also provides design tokens, locally bundled Inter typography, graphics, and reusable Compose components. See the [design system guide](docs/design-system.md).

- Kotlin with AGP built-in Kotlin, Jetpack Compose, and Material 3
- Hilt 2.61 with KSP 2.3.15 in `:app`
- Gradle Wrapper 9.6.0 and Android Gradle Plugin 9.5.3
- Minimum Android API 26, with compile and target SDK 37

## Planned architecture and features

The `:core:model`, domain, and data modules are deferred until features need those boundaries. Vaultroid is planned to grow into a Clean Architecture app using MVVM and unidirectional data flow. Planned banking features include account and balance views, transaction history, and transfers in simulated or sandbox environments.

- **Demo** will run offline with synthetic data and simulated banking operations.
- **OBP Sandbox** will connect to an explicitly configured Open Bank Project sandbox. It will surface configuration and connection errors without falling back to Demo.

## Build and test

Install Android SDK Platform 37.0 and Build Tools 36.0.0 through Android Studio. Use JDK 25 and configure the SDK through Android Studio or `ANDROID_HOME`. Run the committed Gradle Wrapper from the repository root (`gradlew.bat` on Windows).

```bash
./gradlew :qualityCheck
./gradlew --no-build-cache -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false \
  :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest \
  :core:designsystem:assembleRelease :core:designsystem:lintRelease :core:designsystem:testReleaseUnitTest
```

With a booted API 37 test emulator as the only connected device, run the app's debug instrumentation suite. It covers app identity and startup, plus component behavior such as loading and disabled buttons, input at large text sizes, navigation selection, sheet dismissal, and reduced motion.

```bash
./gradlew :app:connectedDebugAndroidTest
```

The [Android baseline validation](docs/android-baseline-validation.md) records the commands, results, and device coverage.

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests targeting `develop` or `main` and on pushes to either branch. The `Android Quality Gate` validates the Gradle Wrapper and runs `./gradlew :qualityCheck` for debug assembly, lint, and unit tests in both modules. Confirmed Markdown-only changes in the repository root or `docs/` pass the gate without running Gradle.

Run [Android Release and Instrumentation](.github/workflows/android-verification.yml) manually in GitHub Actions to assemble, lint, and unit-test both release variants. The workflow verifies the unsigned app APK and R8 mapping and runs app debug instrumentation on an API 37 emulator.

See the [development workflow](docs/development-workflow.md) and [security policy](SECURITY.md).
