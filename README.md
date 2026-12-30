# Vaultroid — Beyond Banking.

Vaultroid is a fictional digital banking app built as an Android fintech portfolio project. It handles no real money and provides no financial services.

## Current implementation

Android displays a dark launch window with the Vaultroid symbol. On first launch, swipe through the introduction or choose **Skip**. Both **Skip** and **Get Started** save onboarding progress for this installation and open Sign In. Clearing app data or reinstalling shows the introduction again.

### Try the offline demo

1. Tap **Use demo details** to fill the form with a fictional account. Never enter real banking credentials.
2. Tap **Sign In** to check the details locally. Only a successful match opens Home.
3. Explore Home, Cards, Analytics, More, and Profile. The app uses bottom navigation below 600 dp and a navigation rail on wider windows.
4. On Home, open an account or choose **View all**. Pick a currency to highlight its booked total. Every account stays in the list. Wide layouts show the list alongside the selected account.
5. Open **View all transactions** from Home for all accounts or from account details for that account alone. Tap a row to see its details. Use **Filters** to edit a draft, **Apply** to commit it or Back to discard it. Reset keeps the original account scope.
6. Choose **Log out** in Profile or on the locked screen to end the session immediately.

This simulation performs no identity verification and makes no calls to Open Bank Project (OBP). Registration, password recovery, PIN entry and biometric sign-in are unavailable.

The Demo locks after five minutes without interaction or 30 seconds in the background, whichever comes first. A short background visit does not restart the inactivity timer. When locked, use **Use demo details** and then **Unlock** to authenticate again. Unlock opens Home with a fresh tab history.

Rotation and resizing retain the live in-memory session and its deadlines. Logout, finishing the activity or losing the process ends the session. With onboarding complete, the next fresh launch opens Sign In. The app does not save entered credentials or restore access from navigation history.

Sign In and Unlock request screen capture protection for the entire window. On API 26–34, or whenever Android cannot confirm that the next screen is on display, Home and later screens stay protected until that window is destroyed. Screenshots and recordings may appear blank. On API 33 and later the activity also disables task screenshots in Recents.

Both forms exclude their fields from Android Autofill. Your keyboard and enabled accessibility services may still observe input. To check an email or phone number with TalkBack, focus the field and choose **TalkBack menu → Actions → Review identifier characters**. See [Sign In privacy and accessibility](docs/design-system.md#sign-in-privacy-and-accessibility) for details.

### Offline banking data

The first authorized banking read for the Demo profile initializes four fictional accounts and nine transactions in one Room transaction. The repositories expose account snapshots and bounded transaction histories. Home shows booked totals per currency, the accounts and up to five recent transactions. Account details shows up to five transactions for just that account. Select **Account information** for the label, currency and last update. An unknown available balance stays unknown. The eye button hides amounts across Home, accounts, transaction history and details until you reveal them or start a fresh session. Quick actions are unavailable in Demo. Reopening the database preserves existing balances and transactions.

History matches literal merchant and displayed category substrings. Search trims outer whitespace, preserves internal spaces and accepts up to 100 Unicode code points. ASCII letters match either case. Other characters must match exactly, including accents and Unicode normalization. Typing waits 300 ms. Submitting or clearing searches immediately. Incoming and outgoing mean positive and negative minor units. Zero appears under **All**.

Booking dates use the device time zone. **Last 7 days** includes today and **Last month** means the previous calendar month. A date range includes both selected dates and excludes undated rows. Transactions with no booking time stay last. Details distinguish pending, booked and unknown status. Receipts are unavailable.

Room filters before reading pages of 30, with one lookahead per account. Each page has its own read transaction. The graph retains visited rows for scrolling and Back, so memory grows with the history viewed. Room delivers changes asynchronously. Each detected change drops the pages and cursor, reloads membership and checks the selection again. A new session always starts fresh.

Room stores only synthetic banking data in `noBackupFilesDir/vaultroid.db` with its SQLite sidecars. Android excludes this directory from backup and device transfer. Session grants and authentication inputs stay in memory. Locking cancels banking access and retains fixtures. Unlock requires new observations. Process death ends access even when the database survives.

Logout revokes access immediately and schedules deletion of that Demo owner's partition once its last retained consumer releases it. The next authorized read completes any pending deletion before reseeding. A failed deletion blocks that read. A later request can retry. If the process ends during cleanup, synthetic fixtures can remain until a future logout.

The [exported schema](core/database/schemas/io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase/1.json) records version 1. Future versions require explicit, tested migrations. Destructive fallback is disabled.

### Modules

| Module | Responsibility |
| --- | --- |
| `:app` | Startup, onboarding storage, Hilt bindings, navigation, adaptive shell, and instrumentation tests |
| `:feature:onboarding` | Three-page introduction |
| `:feature:auth` | Sign In, Unlock, validation feedback and the activity-scoped Demo session |
| `:feature:home` | Adaptive dashboard, session-bound observations, currency summaries and bounded transaction preview |
| `:feature:accounts` | Protected account list and details, selection, balance summaries and recent account activity |
| `:feature:transactions` | Protected, searchable transaction history, account filters, pagination and adaptive details |
| `:core:financialui` | Shared grant contract, exact financial formatting, presentation models, rows and amount controls |
| `:core:domain` | Pure Kotlin authentication and banking contracts, financial models and input validation |
| `:core:data` | Stateless Kotlin Demo authentication repository and sign-in fixture |
| `:core:database` | Room storage, synthetic banking fixtures and session-guarded account and transaction repositories |
| `:core:designsystem` | Dark Material 3 theme, local Inter fonts, tokens, assets, and [shared components](docs/design-system.md) |

### Android stack

- Kotlin with AGP built-in Kotlin, Jetpack Compose, and Material 3
- AndroidX Core SplashScreen 1.2.0
- Preferences DataStore 1.3.0 for first-launch completion
- Hilt 2.61 with [KSP 2.3.16](docs/development-workflow.md#ksp-incremental-builds) in `:app` and `:feature:auth`
- Room 2.8.5 with KSP 2.3.16 in `:core:database`
- Gradle Wrapper 9.6.0 and Android Gradle Plugin 9.5.3
- Minimum Android API 26, with compile and target SDK 37

## Planned architecture and features

A separate `:core:model` module is deferred until features need shared models. Planned banking features include simulated transfers.

- **Demo** uses the local synthetic accounts and transaction histories.
- **OBP Sandbox** will require explicit sandbox configuration. Configuration or connectivity problems must surface to the user without falling back to Demo.

## Build and test

Install Android SDK Platform 37.0 and Build Tools 36.0.0 through Android Studio. Use JDK 25 and configure the SDK through Android Studio or `ANDROID_HOME`. Run the committed Gradle Wrapper from the repository root (`gradlew.bat` on Windows).

```bash
./gradlew :core:domain:build :core:data:build
./gradlew :qualityCheck
./gradlew --no-build-cache -Pandroid.onlyEnableUnitTestForTheTestedBuildType=false \
  :core:domain:build :core:data:build \
  :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest \
  :core:database:assembleRelease :core:database:lintRelease :core:database:testReleaseUnitTest \
  :core:designsystem:assembleRelease :core:designsystem:lintRelease :core:designsystem:testReleaseUnitTest \
  :core:financialui:assembleRelease :core:financialui:lintRelease :core:financialui:testReleaseUnitTest \
  :feature:auth:assembleRelease :feature:auth:lintRelease :feature:auth:testReleaseUnitTest \
  :feature:home:assembleRelease :feature:home:lintRelease :feature:home:testReleaseUnitTest \
  :feature:accounts:assembleRelease :feature:accounts:lintRelease :feature:accounts:testReleaseUnitTest \
  :feature:transactions:assembleRelease :feature:transactions:lintRelease :feature:transactions:testReleaseUnitTest \
  :feature:onboarding:assembleRelease :feature:onboarding:lintRelease :feature:onboarding:testReleaseUnitTest
```

The first command checks the pure JVM modules independently. Both the debug quality check and release command also build and test these modules. For instrumentation, run the following command separately on an API 37 phone and an API 36 tablet with only the intended test device connected. The app suite covers onboarding, Demo sign-in, protected navigation, restoration, adaptive layouts, and accessibility semantics.

```bash
./gradlew :app:connectedDebugAndroidTest
```

For focused financial UI validation, run `./gradlew :core:financialui:testDebugUnitTest :feature:home:testDebugUnitTest :feature:accounts:testDebugUnitTest :feature:transactions:testDebugUnitTest :app:testDebugUnitTest` and select `TransactionsScreenTest`, `TransactionsNavigationTest`, `AccountsScreenTest`, `AccountsNavigationTest`, `HomeScreenTest`, `BankingSessionTest`, `AppNavigationTest` and `AppNavigationMotionTest` in the app instrumentation suite. Use an offline test device for the Demo checks. Review `TransactionsPreviews.kt`, `AccountsPreviews.kt` and `HomePreviews.kt` in the debug variant and compare the compact and expanded layouts at 1.0, 1.3 and 2.0 font scale. Keep window protection enabled.

Run the database integration tests on an isolated API 37 emulator with `./gradlew :core:database:connectedDebugAndroidTest`. The app's `BankingSessionTest` covers Hilt wiring and guarded reads. To verify process death separately from recreation, keep the same debug and test APKs installed and run each probe in a new instrumentation process. Verify distinct app processes and preserve the database between invocations.

```bash
runner=io.github.harunnorhan.vaultroid.test/androidx.test.runner.AndroidJUnitRunner
suite=io.github.harunnorhan.vaultroid.BankingSessionTest
adb shell am instrument -w -e bankingProbe true -e waitForActivitiesToComplete false \
  -e class "$suite#authenticatedReadsSeedOfflineFixtures" "$runner"
adb shell am instrument -w -e bankingProbe true -e class "$suite#freshProcessRequiresAuthentication" "$runner"
```

The [Android baseline validation](docs/android-baseline-validation.md) records the original single-module checks. See the [design system guide](docs/design-system.md#local-verification) for preview and manual device checks.

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests targeting `develop` or `main` and on pushes to either branch. The `Android Quality Gate` validates the Gradle Wrapper and runs `./gradlew :qualityCheck` for debug assembly, lint, and unit tests across all nine Android modules, plus both JVM builds and their tests. Confirmed Markdown-only changes in the repository root or `docs/` pass the gate without running Gradle.

The manual [Android Release and Instrumentation](.github/workflows/android-verification.yml) workflow checks the app, design system, authentication, onboarding and both JVM modules. It verifies the unsigned app APK and R8 mapping and runs app debug instrumentation on an API 37 emulator. Run the Home, Accounts, Transactions, financial UI and database release checks locally as shown above. Database instrumentation also runs locally.

See the [development workflow](docs/development-workflow.md) and [security policy](SECURITY.md).
