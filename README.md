# Vaultroid — Beyond Banking.

Vaultroid is a fictional digital banking app built as an Android fintech portfolio project. It handles no real money and provides no financial services.

## Current implementation

The repository contains a single `:app` module with a Compose starter screen, debug and unsigned release builds, and JVM and Android smoke tests.

- Kotlin with AGP built-in Kotlin, Jetpack Compose, and Material 3
- Gradle Wrapper 9.6.0 and Android Gradle Plugin 9.5.3
- Minimum Android API 26, with compile and target SDK 37

## Planned architecture and features

Vaultroid is planned to grow into a multi-module Clean Architecture app using MVVM and unidirectional data flow. Planned banking features include account and balance views, transaction history, and transfers in simulated or sandbox environments.

- **Demo** will run offline with synthetic data and simulated banking operations.
- **OBP Sandbox** will connect to an explicitly configured Open Bank Project sandbox. It will surface configuration and connection errors without falling back to Demo.

## Build and test

Install Android SDK Platform 37.0 and Build Tools 36.0.0 through Android Studio. Use JDK 25 and configure the SDK through Android Studio or `ANDROID_HOME`. Run the committed Gradle Wrapper from the repository root (`gradlew.bat` on Windows).

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease :app:lintRelease
./gradlew -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false :app:testReleaseUnitTest
```

With a booted API 37 test emulator as the only connected device, run the debug instrumentation suite.

```bash
./gradlew :app:connectedDebugAndroidTest
```

The [Android baseline validation](docs/android-baseline-validation.md) records the commands, results, and device coverage.

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests targeting `develop` or `main` and on pushes to either branch. The `Android Quality Gate` validates the Gradle Wrapper and runs debug lint, unit tests, and assembly. Confirmed Markdown-only changes in the repository root or `docs/` pass the gate without running Gradle.

Run [Android Release and Instrumentation](.github/workflows/android-verification.yml) manually in GitHub Actions to verify release assembly and R8 output, run release lint and unit tests, and run debug instrumentation on an API 37 emulator.

See the [development workflow](docs/development-workflow.md) and [security policy](SECURITY.md).
