# Vaultroid — Beyond Banking.

Vaultroid is a fictional digital banking app built as an Android fintech portfolio project. It handles no real money and provides no financial services.

## Current implementation

Android displays a dark launch window with the Vaultroid symbol. On first launch, swipe through the introduction or choose **Skip**. Both **Skip** and **Get Started** save onboarding progress for this installation and open Sign In. Clearing app data or reinstalling shows the introduction again.

### Try the offline demo

1. Tap **Use demo details** to fill the form with a fictional account. Never enter real banking credentials.
2. Tap **Sign In** to check the details locally. Only a successful match opens Home.
3. Explore Home, Cards, Analytics, More, and Profile. The app uses bottom navigation below 600 dp and a navigation rail on wider windows.
4. Choose **Log out** in Profile or on the locked screen to end the session immediately.

This simulation performs no identity verification and makes no calls to Open Bank Project (OBP). Registration, password recovery, PIN entry and biometric sign-in are unavailable.

The Demo locks after five minutes without interaction or 30 seconds in the background, whichever comes first. A short background visit does not restart the inactivity timer. When locked, use **Use demo details** and then **Unlock** to authenticate again. Unlock opens Home with a fresh tab history.

Rotation and resizing retain the live in-memory session and its deadlines. Logout, finishing the activity or losing the process ends the session. With onboarding complete, the next fresh launch opens Sign In. The app does not save entered credentials or restore access from navigation history.

Sign In and Unlock request screen capture protection for the entire window. On API 26–34, or whenever Android cannot confirm that the next screen is on display, Home and later screens stay protected until that window is destroyed. Screenshots and recordings may appear blank. On API 33 and later the activity also disables task screenshots in Recents.

Both forms exclude their fields from Android Autofill. Your keyboard and enabled accessibility services may still observe input. To check an email or phone number with TalkBack, focus the field and choose **TalkBack menu → Actions → Review identifier characters**. See [Sign In privacy and accessibility](docs/design-system.md#sign-in-privacy-and-accessibility) for details.

### Modules

| Module | Responsibility |
| --- | --- |
| `:app` | Startup, onboarding storage, Hilt bindings, navigation, adaptive shell, and instrumentation tests |
| `:feature:onboarding` | Three-page introduction |
| `:feature:auth` | Sign In, Unlock, validation feedback and the activity-scoped Demo session |
| `:core:domain` | Pure Kotlin authentication contract, result types, and input validation |
| `:core:data` | Stateless Kotlin Demo repository and the single synthetic account fixture |
| `:core:designsystem` | Dark Material 3 theme, local Inter fonts, tokens, assets, and [shared components](docs/design-system.md) |

### Android stack

- Kotlin with AGP built-in Kotlin, Jetpack Compose, and Material 3
- AndroidX Core SplashScreen 1.2.0
- Preferences DataStore 1.3.0 for first-launch completion
- Hilt 2.61 with [KSP 2.3.16](docs/development-workflow.md#ksp-incremental-builds) in `:app` and `:feature:auth`
- Gradle Wrapper 9.6.0 and Android Gradle Plugin 9.5.3
- Minimum Android API 26, with compile and target SDK 37

## Planned architecture and features

A separate `:core:model` module is deferred until features need shared models. Planned banking features include account and balance views, transaction history, and simulated transfers.

- **Demo** will extend the offline sign-in experience with synthetic banking data.
- **OBP Sandbox** will require explicit sandbox configuration. Configuration or connectivity problems must surface to the user without falling back to Demo.

## Build and test

Install Android SDK Platform 37.0 and Build Tools 36.0.0 through Android Studio. Use JDK 25 and configure the SDK through Android Studio or `ANDROID_HOME`. Run the committed Gradle Wrapper from the repository root (`gradlew.bat` on Windows).

```bash
./gradlew :core:domain:build :core:data:build
./gradlew :qualityCheck
./gradlew --no-build-cache -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false \
  :core:domain:build :core:data:build \
  :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest \
  :core:designsystem:assembleRelease :core:designsystem:lintRelease :core:designsystem:testReleaseUnitTest \
  :feature:auth:assembleRelease :feature:auth:lintRelease :feature:auth:testReleaseUnitTest \
  :feature:onboarding:assembleRelease :feature:onboarding:lintRelease :feature:onboarding:testReleaseUnitTest
```

The first command checks the pure JVM modules independently. Both the debug quality check and release command also build and test these modules. For instrumentation, run the following command separately on an API 37 phone and an API 36 tablet with only the intended test device connected. The app suite covers onboarding, Demo sign-in, protected navigation, restoration, adaptive layouts, and accessibility semantics.

```bash
./gradlew :app:connectedDebugAndroidTest
```

The [Android baseline validation](docs/android-baseline-validation.md) records the original single-module checks. See the [design system guide](docs/design-system.md#local-verification) for preview and manual device checks.

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests targeting `develop` or `main` and on pushes to either branch. The `Android Quality Gate` validates the Gradle Wrapper and runs `./gradlew :qualityCheck` for debug assembly, lint, and unit tests across all four Android modules, plus both JVM builds and their tests. Confirmed Markdown-only changes in the repository root or `docs/` pass the gate without running Gradle.

Run [Android Release and Instrumentation](.github/workflows/android-verification.yml) manually in GitHub Actions to assemble, lint, and unit-test the four Android release variants and check both JVM modules. The workflow verifies the unsigned app APK and R8 mapping and runs app debug instrumentation on an API 37 emulator.

See the [development workflow](docs/development-workflow.md) and [security policy](SECURITY.md).
