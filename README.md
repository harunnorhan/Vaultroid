# Vaultroid — Beyond Banking.

Vaultroid is an Android banking portfolio project. It handles no real money and provides no financial services.

**The offline Demo is the current banking foundation.** You can explore fictional accounts, search transaction history, make simulated transfers and manage fictional cards. All of these operations run locally.

**Release requires real Open Bank Project (OBP) Sandbox integration.** Sandbox will power the primary banking experience with test funds. The Android app has no OBP integration yet. See the [engineering direction](docs/engineering-direction.md) for the approved requirements and milestones.

## Current implementation

Android displays a dark launch window with the Vaultroid symbol. On first launch, swipe through the introduction or choose **Skip**. Both **Skip** and **Get Started** save onboarding progress for this installation and open Sign In. Clearing app data or reinstalling shows the introduction again.

### Try the offline demo

1. Tap **Use demo details** to fill the form with a fictional account. Never enter real banking credentials.
2. Tap **Sign In** to check the details locally. Only a successful match opens Home.
3. Explore Home, Cards, Analytics, More, and Profile. The app uses bottom navigation below 600 dp and a navigation rail on wider windows.
4. On Home, open an account or choose **View all**. Pick a currency to highlight its booked total. Every account stays in the list. Wide layouts show the list alongside the selected account.
5. Open **View all transactions** from Home for all accounts or from account details for that account alone. Tap a row to see its details. Use **Filters** to edit a draft, **Apply** to commit it or Back to discard it. Reset keeps the original account scope.
6. Tap **Transfer** on Home or **Send** on an account. Try **Everyday** to **Savings** for TRY 250.00. Select **Review transfer**, verify both accounts, the amount and the zero Demo fee, then choose **Confirm Demo transfer**. Select **View receipt** to see the booked result.
7. Open **Cards** and select **Physical debit** or **Virtual debit**. Review **Card details**, then try **Freeze card** and **Unfreeze card**. Each change asks for confirmation.
8. Choose **Log out** in Profile or on the locked screen to end the session immediately.

This simulation performs no identity verification and makes no calls to OBP. Registration, password recovery, PIN entry and biometric sign-in are unavailable.

The Demo locks after five minutes without interaction or 30 seconds in the background, whichever comes first. A short background visit does not restart the inactivity timer. When locked, use **Use demo details** and then **Unlock** to authenticate again. Unlock opens Home with a fresh tab history.

Rotation and resizing retain the live in-memory session and its deadlines. Logout, finishing the activity or losing the process ends the session. With onboarding complete, the next fresh launch opens Sign In. The app does not save entered credentials or restore access from navigation history.

Sign In and Unlock request screen capture protection for the entire window. On API 26–34, or whenever Android cannot confirm that the next screen is on display, Home and later screens stay protected until that window is destroyed. Screenshots and recordings may appear blank. On API 33 and later the activity also disables task screenshots in Recents.

Both forms exclude their fields from Android Autofill. Your keyboard and enabled accessibility services may still observe input. To check an email or phone number with TalkBack, focus the field and choose **TalkBack menu → Actions → Review identifier characters**. See [Sign In privacy and accessibility](docs/design-system.md#sign-in-privacy-and-accessibility) for details.

### Offline banking data

The first authorized banking read for the Demo profile initializes four fictional accounts, nine transactions and two fictional debit cards in one Room transaction. The repositories expose account snapshots and bounded transaction histories. Home shows booked totals per currency, the accounts and up to five recent transactions. Account details shows up to five transactions for just that account. Select **Account information** for the label, currency and last update. An unknown available balance stays unknown. The eye button hides amounts across Home, accounts, history, transfer and receipt screens until you reveal them or start a fresh session. Each Home or Account Details update reads membership, balances and its bounded history together in one Room transaction. Separate windows can refresh at different times. Reopening the database preserves existing balances and transactions.

History matches literal merchant and displayed category substrings. Search trims outer whitespace, preserves internal spaces and accepts up to 100 Unicode code points. ASCII letters match either case. Other characters must match exactly, including accents and Unicode normalization. Typing waits 300 ms. Submitting or clearing searches immediately. Incoming and outgoing mean positive and negative minor units. Zero appears under **All**.

Booking dates use the device time zone. **Last 7 days** includes today and **Last month** means the previous calendar month. A date range includes both selected dates and excludes undated rows. Transactions with no booking time stay last. Details distinguish pending, booked and unknown status. Only verified internal Demo transfers have receipts. Open **Transfer activity** from **Money transfer** to find them.

Room filters before reading pages of 30, with one lookahead per account. Each page has its own read transaction. The graph retains visited rows for scrolling and Back, so memory grows with the history viewed. Room delivers changes asynchronously. Each detected change drops the pages and cursor, reloads membership and checks the selection again. A new session always starts fresh.

Room stores only synthetic banking data in `noBackupFilesDir/vaultroid.db` with its SQLite sidecars. Android excludes this directory from backup and device transfer. Session grants and authentication inputs stay in memory. Locking cancels banking access and retains fixtures. Unlock requires new observations. Process death ends access even when the database survives.

### Demo cards

Cards shows a masked display alias, type, status, last update and linked account name and currency. The four display digits have no underlying payment number. These fictional cards cannot make payments. Freezing changes only the selected card's simulated status. It has no effect on balances, transfers or account history.

Each review belongs to a single card, status revision and live session. An already satisfied request leaves the revision and timestamp unchanged, even if the review is old. A different target requires the reviewed revision to match. If the result is uncertain, use **Check status** to read the stored result. Leaving the screen does not undo an admitted change. The Demo provider supports conditional updates. A provider without that capability must expose the card as read-only.

### Internal Demo transfers

Choose two different accounts you own in one currency. The source must cover the amount with both its booked and known available balances. The destination keeps an unknown available balance unknown. The keypad accepts digits and the local decimal separator without grouping. A hardware keyboard also works. Use **Delete** to correct invalid input. Amounts convert exactly to signed integer minor units without rounding. The app checks both resulting balances for overflow. Hidden amounts remove the editor and confirmation action. Show amounts and review the details again before confirming.

The review belongs to one live session and one immutable request. Changing it discards its operation ID. On confirmation, Room commits a prepared request, then runs a second transaction for both balances, both booked history entries and the successful receipt, or a verified rejection. There are no external payment rails, scheduled work, conversion, sharing or exports. A receipt's **Demo reference** identifies this simulation only.

If interrupted, use **Transfer activity** or **Check status** before attempting anything else. A prepared request needs a fresh explicit confirmation. A missing or inconsistent record cannot produce a receipt or authorize a replacement. Leaving the screen does not prove cancellation. A foreground, original-grant check gates each write. Losing authorization before the final check aborts the transaction. During the subsequent SQLite commit, the complete transfer may still take effect. Obsolete sessions cannot receive the result.

The idempotency key is the provider, owner and canonical UUID v4 within one persisted Demo ledger. Matching requests also require the same command and versioned fingerprint. Prepared and terminal records survive rotation, lock, relaunch and time passing. There is no time-based expiry. An intentional scoped reset ends that lifetime when it removes those records. Never reuse an old reference to start another transfer.

Logout revokes access immediately. Durable reset finishes separately. The store closes the partition to writes, orders a reset marker after any admitted write and waits for independently authorized retained readers to leave. It then deletes the owner's operations, cards, accounts and history and checks the deletion before removing the matching ticket in that transaction. A failed marker write or cleanup blocks reuse. Retry after closing other Demo sessions. Reseeding waits for successful cleanup.

A durable marker at startup requires cleanup first. A process can die after revocation but before the marker commits. In that window logout cannot guarantee durable deletion. On a new process with previous transfers or a positive card revision and no marker, sign in and choose **Continue previous Demo** or **Log out and reset** before viewing any financial data. The choice does not execute any operation. Freezing and then unfreezing still leaves a positive revision. An unchanged ledger opens normally after integrity checks. Recovery assumes application-controlled storage. It cannot prove whether logout began before a missing reset marker, detect arbitrary removal of all card rows, or guarantee durability after physical power loss.

The [version 2 schema](core/database/schemas/io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase/2.json) adds operations and reset tickets to [version 1](core/database/schemas/io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase/1.json). The explicit migration preserves accounts and transactions. Fresh and migrated databases install the same integrity triggers. Test their behavior separately from Room schema validation. The [version 3 schema](core/database/schemas/io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase/3.json) adds scoped cards and their account index. The migration leaves financial records and transfer triggers untouched. Authorized initialization inserts the two cards together when their parents exist and the partition has no cards. Destructive fallback is disabled.

### Modules

| Module | Responsibility |
| --- | --- |
| `:app` | Startup, onboarding storage, Hilt bindings, navigation, adaptive shell, and instrumentation tests |
| `:feature:onboarding` | Three-page introduction |
| `:feature:auth` | Sign In, Unlock, validation feedback and the activity-scoped Demo session |
| `:feature:home` | Adaptive dashboard, session-bound observations, currency summaries and bounded transaction preview |
| `:feature:accounts` | Protected account list and details, selection, balance summaries and recent account activity |
| `:feature:cards` | Protected card selection, adaptive details and confirmed status changes |
| `:feature:transfer` | Protected own-account draft, localized keypad, review, result, recovery and Demo receipt |
| `:feature:transactions` | Protected, searchable transaction history, account filters, pagination and adaptive details |
| `:core:financialui` | Shared grant contract, exact financial formatting, presentation models, rows and amount controls |
| `:core:domain` | Pure Kotlin authentication and banking contracts, financial models and input validation |
| `:core:data` | Stateless Kotlin Demo authentication repository and sign-in fixture |
| `:core:database` | Room storage, synthetic banking fixtures and session-guarded reads, persistent card status, atomic transfers and scoped reset |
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

The first Sandbox integration must support real registration, authentication, profile retrieval and access to the signed-in user's own accounts and balances. Provisioned test accounts alone cannot demonstrate registration. Each capability requires verification against the actual provider and permissions, including transfers, card controls and payments.

- **Sandbox** will require explicit configuration. The server will be authoritative for balances, history and financial operations. Room will serve as a scoped offline read cache. Configuration and connectivity failures must be visible without falling back to Demo.
- **Demo** will remain an optional, isolated environment with local synthetic data. It must never contact Sandbox services.

A separate `:core:model` module is deferred until features need shared models.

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
  :feature:cards:assembleRelease :feature:cards:lintRelease :feature:cards:testReleaseUnitTest \
  :feature:accounts:assembleRelease :feature:accounts:lintRelease :feature:accounts:testReleaseUnitTest \
  :feature:transactions:assembleRelease :feature:transactions:lintRelease :feature:transactions:testReleaseUnitTest \
  :feature:transfer:assembleRelease :feature:transfer:lintRelease :feature:transfer:testReleaseUnitTest \
  :feature:onboarding:assembleRelease :feature:onboarding:lintRelease :feature:onboarding:testReleaseUnitTest
```

The first command checks the pure JVM modules independently. Both the debug quality check and release command also build and test these modules. For instrumentation, run the following command separately on an API 37 phone and an API 36 tablet with only the intended test device connected. The app suite covers onboarding, Demo sign-in, protected navigation, restoration, adaptive layouts, and accessibility semantics.

```bash
./gradlew :app:connectedDebugAndroidTest
```

For focused financial UI validation, run `./gradlew :core:financialui:testDebugUnitTest :feature:home:testDebugUnitTest :feature:accounts:testDebugUnitTest :feature:cards:testDebugUnitTest :feature:transactions:testDebugUnitTest :feature:transfer:testDebugUnitTest :app:testDebugUnitTest` and select `CardsScreenTest`, `CardsNavigationTest`, `CardsBankingTest`, `CardsRecoveryTest`, `TransferScreenTest`, `TransferNavigationTest`, `TransferBankingTest`, `TransferRecoveryTest`, `TransactionsScreenTest`, `TransactionsNavigationTest`, `AccountsScreenTest`, `AccountsNavigationTest`, `HomeScreenTest`, `BankingSessionTest`, `AppNavigationTest` and `AppNavigationMotionTest` in the app instrumentation suite. Use an offline test device for the Demo checks. Review `CardsPreviews.kt`, `TransactionsPreviews.kt`, `AccountsPreviews.kt` and `HomePreviews.kt` in the debug variant and compare the compact and expanded layouts at 1.0, 1.3 and 2.0 font scale. Keep window protection enabled.

Run the database integration tests on an isolated API 37 emulator with `./gradlew :core:database:connectedDebugAndroidTest`. The app's `BankingSessionTest` covers Hilt wiring and guarded reads. To verify process death separately from recreation, keep the same debug and test APKs installed and run each probe in a new instrumentation process. Verify distinct app processes and preserve the database between invocations.

```bash
runner=io.github.harunnorhan.vaultroid.test/androidx.test.runner.AndroidJUnitRunner
suite=io.github.harunnorhan.vaultroid.BankingSessionTest
adb shell am instrument -w -e bankingProbe true -e waitForActivitiesToComplete false \
  -e class "$suite#authenticatedReadsSeedOfflineFixtures" "$runner"
adb shell am instrument -w -e bankingProbe true -e class "$suite#freshProcessRequiresAuthentication" "$runner"
```

For the transfer process probe, use a fresh isolated test installation. Keep that installation between invocations and verify distinct process IDs under the TransferProbe tag. The second invocation verifies the protected choice, ledger and receipt and then resets the Demo owner. To check reset directly at the choice, pair a new writer with a reader using `reset` in place of `read`.

```bash
suite=io.github.harunnorhan.vaultroid.TransferRecoveryTest
adb shell am instrument -w -e transferProbe write -e waitForActivitiesToComplete false -e class "$suite" "$runner"
adb shell am instrument -w -e transferProbe read -e class "$suite" "$runner"
```

For card-only process recovery, keep the same isolated installation and use the runner above. Run the following pair once, then use `writeActive` and `resetActive` to verify the recovery choice after a freeze and unfreeze. Confirm distinct processes using the CardsProbe tag. Neither path executes a transfer.

```bash
suite=io.github.harunnorhan.vaultroid.CardsRecoveryTest#cardOnlyHistoryRequiresAnExplicitRecoveryChoice
adb shell am instrument -w -e cardsProbe writeFrozen -e waitForActivitiesToComplete false -e class "$suite" "$runner"
adb shell am instrument -w -e cardsProbe readFrozen -e class "$suite" "$runner"
```

The [Android baseline validation](docs/android-baseline-validation.md) records the original single-module checks. See the [design system guide](docs/design-system.md#local-verification) for preview and manual device checks.

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests targeting `develop` or `main` and on pushes to either branch. The `Android Quality Gate` normally validates the Gradle Wrapper and runs `./gradlew :qualityCheck` for debug assembly, lint, and unit tests across all eleven Android modules, plus both JVM builds and their tests. For confirmed Markdown-only changes in the repository root or under `docs/`, the gate still runs and skips both Wrapper validation and Gradle execution.

The manual [Android Release and Instrumentation](.github/workflows/android-verification.yml) workflow checks the app, design system, authentication, onboarding and both JVM modules. It verifies the unsigned app APK and R8 mapping and runs app debug instrumentation on an API 37 emulator. Run the Home, Accounts, Cards, Transactions, Transfer, financial UI and database release checks locally as shown above. Database instrumentation also runs locally.

See the [development workflow](docs/development-workflow.md) and [security policy](SECURITY.md).
