# Vaultroid design system

`:core:designsystem` provides a dark Material 3 theme, locally bundled typography, design tokens, graphics, and reusable Compose components. `:feature:onboarding` owns the introduction UI, and `:feature:auth` owns Sign In. `:app` owns the native starting theme, typed navigation hosts, adaptive app shell, and Hilt bindings.

## Theme and components

- Wrap screens in `VaultroidTheme`. It applies the Vaultroid palette regardless of the device's light or dark preference. Inter is the default font family. Pass `FontFamily.SansSerif` to use the system sans-serif family.
- Use `MaterialTheme` roles for colors, typography, and shapes alongside `VaultroidColors`, `VaultroidSpacing`, and `VaultroidRadius` where their named tokens match the design. The dark background is `#090909` and the primary accent is `#E4FF00`.
- Pass the available width to `vaultroidWidth`. The ranges are compact below 600 dp, medium from 600 dp, expanded from 840 dp, and large from 1200 dp.
- Use `VaultroidButton`, `VaultroidTextField`, `VaultroidPasswordField`, `VaultroidCard`, `VaultroidSkeleton`, `VaultroidState`, `VaultroidNavigationBar`, `VaultroidBottomSheet`, `VaultroidResultMark`, and `VaultroidWordmark` as UI primitives. The host owns localized labels, inputs and validation, navigation selection, and sheet visibility.
- Give interactive controls descriptive labels and touch targets of at least 48 dp. Supply text for errors and results. Use a null content description for decorative graphics or when nearby text already conveys their meaning. Use `VaultroidIcons` for icon resource IDs and pair status icons with text.
- Loading buttons prevent repeat clicks while busy. A localized `loadingLabel` can describe the loading state. Pass `reduceMotion` when the host requests reduced motion. The button progress indicator, skeleton, and result mark also use a static presentation when Android's animation duration scale is zero.

## Startup

The launcher activity uses `Theme.Vaultroid.Starting` with a solid `#090909` background and a static vault symbol. `MainActivity` calls `installSplashScreen()` before `super.onCreate()`. The app resolves the onboarding preference and lays out the selected destination before Android draws its first frame under `Theme.Vaultroid`. If the read fails or times out, the first frame offers a retry.

The app shows onboarding until the completion flag is saved. A returning user without a live Demo session sees Sign In.

## Onboarding

The pager uses the existing wordmark, acid-yellow controls, Inter typography, and illustrations `ill_onboarding_banking.webp`, `ill_onboarding_security.webp`, and `ill_investment.webp` in page order. The third illustration's rising bars match the spending theme. The visible indicator follows the pager on all three pages. The Next chevron has an accessible label, and the pill-shaped Get Started action uses the shared button.

Keep the artwork's aspect ratio and allow vertical scrolling on short windows when content grows. Keep a single page-position announcement, at least 48 dp targets, and scalable text. The pager snaps to the next page for button and Back actions when Android animation scale is zero.

## Demo sign-in

The centered form has a maximum width of 480 dp and scrolls vertically to accommodate the keyboard, short windows, and large text. It reuses the vault symbol, `VaultroidWordmark`, italic “Beyond Banking.” tagline, and decorative `bg_ambient_glow.webp`. **Use demo details** fills the fields without submitting them. The Demo disclosure explains that the account is fictional.

The identifier accepts an email or phone number. The password starts masked and has a labeled visibility button. Keep both values out of saved state. Use only synthetic data in previews. Provide text for field errors and a single generic message for a rejected combination.

The primary **Sign In** button uses `VaultroidIcons.Forward`. **Create Account**, **Forgot Password**, and the fingerprint and face controls are disabled with an explanation. The face tile uses the kit's generic `Scan` icon with an explicit accessible label.

### Locked session

The locked screen reuses the scrollable Demo form. A **Session locked** heading announces the change, and a short message explains whether inactivity or time in the background triggered it. Keep the fields initially empty. **Use demo details** fills them without submitting. **Unlock** checks the same Demo identity and opens Home. A failed attempt displays the generic error and allows retry. Keep **Log out** available even while verification is pending.

### Sign In privacy and accessibility

- Sign In and Unlock request `FLAG_SECURE` for the entire window, even with empty fields. On supported API 35+ devices, each form releases only its own protection after Android confirms that the replacement screen reached the display. It preserves pre-existing protection.
- Without that confirmation, including on API 26–34, Home and later screens stay protected until the window is destroyed. This can limit screenshots and recordings after sign-in to avoid exposing the previous frame.
- A revealed password hides again on window focus loss or pause. Submission clears the password. Stopping or leaving the form clears both fields and their undo history.
- Both editors mask their text in Compose semantics diagnostics, even during password reveal. Length and selection remain available for editing. Redaction does not prevent a keyboard or an enabled accessibility service from observing input or character feedback. Use only simulated details.
- With **Email or phone** focused, choose **TalkBack menu → Actions → Review identifier characters**. Move the caret to hear the character immediately before it. Choose **Stop identifier review** under **Actions** or leave the field to stop. The password has no character review action.
- The form excludes its view hierarchy from Android Autofill, rejects fill requests and cancels autofill sessions. This leaves the device's provider enabled. Keyboard suggestions and clipboard history are separate.

## App navigation

The app shell presents Home, Cards, Analytics, More, and Profile in that order. It switches from a bottom navigation bar below 600 dp to a navigation rail at 600 dp and wider. The app owns the destinations, localized labels, selection, and back-stack state. Sign In and Unlock each open a fresh Home stack. Locking discards protected tabs and their saved state. **Log out** in Profile or on the lock screen returns immediately to Sign In.

The bottom bar uses equal-width tabs when their labels fit at the current font scale. Otherwise it sizes tabs around their labels and scrolls horizontally if they still need more room. Each label stays on one line, and the selected tab stays visible when the layout changes.

## Asset provenance

The supplied Vaultroid Design Kit's `LICENSES.md` records that the new artwork and Kotlin starter code were generated for Vaultroid. Its package READMEs identify each source group. Paths in the provenance column refer to those documents in the supplied kit. The kit's documents stay with the source package.

| Imported group | Repository resources | Provenance in the supplied kit |
| --- | --- | --- |
| Custom icons | 102 VectorDrawables in `res/drawable` | `packages/03_Custom_Icon_Library/README.md` identifies original hand-authored vectors, including the three-arc `ic_contactless` icon. |
| Signature graphics | 8 WebPs in `res/drawable-nodpi` | `packages/04_Signature_Graphics/README.md` identifies original backgrounds derived from programmatic graphics. |
| Card artwork | 5 text-free card faces and 1 chip WebP in `res/drawable-nodpi` | `packages/05_Bank_Card_Assets/README.md` identifies fictional card assets. The included artwork has no payment network logos. |
| Illustrations | 10 WebPs in `res/drawable-nodpi` | `packages/06_Illustration_Library/README.md` identifies original geometric illustrations. |
| Wordmark | One 512 × 144 transparent PNG in `res/drawable-nodpi` | `packages/01_Brand_Identity/README.md` documents the outlined Inter Bold lettering. `ic_vaultroid_wordmark_primary.png` is the kit's standalone `png/wordmark_primary_512.png`. |
| Vaultroid logo | 3 VectorDrawables in `:core:designsystem` | `packages/01_Brand_Identity/README.md` documents the vault symbol and its color variants. |
| Launcher icons | 17 resources in `:app` | `packages/02_Android_App_Icon_Kit/README.md` documents the adaptive and monochrome layers and the five density fallbacks for each launcher variant. |
| Compose foundation | Theme, tokens, typography, width classes, icon IDs, components, and motion | `packages/07_Motion_Kit/README.md`, `packages/08_Design_Tokens/README.md`, and `packages/09_Compose_Design_System/README.md` describe the eight starter Kotlin sources adapted to Vaultroid's module. The repository adds the wordmark component. |

The Vaultroid developer confirmed that the project owns the vault-symbol and launcher artwork and may redistribute it publicly in source and APKs. The logo and launcher resources were copied byte for byte from the design kit's consolidated `android/` export. The manifest selects the primary and round launcher icons, with adaptive layers on API 26 and later and a monochrome layer on API 33 and later. The app uses its existing `ic_vaultroid_launcher_foreground.xml` for the native splash icon. It matches the kit's standalone `ic_vaultroid_splash.xml` byte for byte. The standalone wordmark contains lettering only.

The kit's `card_contactless.webp` was excluded because its four arcs resemble the licensed EMVCo Contactless Indicator. The separately authored three-arc `ic_contactless` remains available as a generic UI icon. [EMVCo Trademark Centre](https://www.emvco.com/trademark-centre/)

### Inter

The four bundled static TrueType faces are Regular, Medium, SemiBold, and Bold from `extras/ttf/` in the official Inter 4.1 release archive. The font files were copied byte for byte and renamed for Android resources. They load from `res/font` without a network request. The SIL Open Font License 1.1 notice from the archive is bundled with the app. [Official Inter 4.1 release](https://github.com/rsms/inter/releases/tag/v4.1) · [Bundled license](../core/designsystem/src/main/assets/licenses/inter-ofl.txt)

`Inter-4.1.zip` has SHA-256 `9883fdd4a49d4fb66bd8177ba6625ef9a64aa45899767dde3d36aa425756b11e`.

### Imported asset checksums

Each value hashes the UTF-8 manifest of the matching files, sorted lexicographically by repository-relative path. Each line contains the file's lowercase SHA-256 digest, two spaces, its slash-delimited path, and an LF newline.

| Group | Repository file selection | Files | Manifest SHA-256 |
| --- | --- | ---: | --- |
| Custom icons | `core/designsystem/src/main/res/drawable/ic_*.xml` excluding `ic_vaultroid_logo_*` | 102 | `3ae5656842b99a75d1e59c5a1d5e2f79ea419be3b2ffb2bedc32b19db4349edc` |
| Signature graphics | `core/designsystem/src/main/res/drawable-nodpi/bg_*.webp` | 8 | `7f9b14fad4f954792a11c8f451a64a9455fc27b381b5efbeb8cd872fcc1b3cc9` |
| Card artwork | `core/designsystem/src/main/res/drawable-nodpi/card_*.webp` | 6 | `ea410f0e005f1d1c38eab368c2d6f46b245b6c41187d48f345821e8897112a4d` |
| Illustrations | `core/designsystem/src/main/res/drawable-nodpi/ill_*.webp` | 10 | `97ab8200e0c56959d1d4a65beddbe12144fd385a71b51248340038b889740aa4` |
| Wordmark | `core/designsystem/src/main/res/drawable-nodpi/ic_vaultroid_wordmark_primary.png` | 1 | `a70f68e8fc67dfa9ca77517a1d2f7daf573c296fd352529d2268db023b729013` |
| Vaultroid logo | `core/designsystem/src/main/res/drawable/ic_vaultroid_logo_*.xml` | 3 | `2573b70625cd4534f6891269762e5bc86b66726d1a3d2da9bf0fadd5a2623f51` |
| Launcher icons | `mipmap-*/ic_launcher*`, `drawable/ic_vaultroid_launcher_*.xml`, and `values/vaultroid_icon_colors.xml` under `app/src/main/res/` | 17 | `90f5c4af23ea3657c3e0d8749067ddbba8832d255421ff65f2e38618e051ec78` |
| Inter fonts | `core/designsystem/src/main/res/font/inter_*.ttf` | 4 | `c7d29e982021321f7d009f0f5933a27ac5e75e471d59cbf49ad13a8941653242` |
| Inter license | `core/designsystem/src/main/assets/licenses/inter-ofl.txt` | 1 | `d04f145909f6110c75c0f489ee33b17361c3cdf31c527f7135a33915814083b8` |

## Local verification

- Open `VaultroidPreviews.kt` with the debug build variant selected in Android Studio. `VaultroidComponentsPreview` provides compact at 393 dp, compact at 320 dp with 2× font scale, and expanded at 960 dp. Use interactive mode for `VaultroidSheetPreview` to open and dismiss the sheet.
- Open `OnboardingPreviews.kt` with the debug build variant selected to inspect each page and the short 200% text layout.
- In Android Studio, use Layoutlib previews in the debug variant of `SignInPreviews.kt` for visual review of compact, 320 dp at 200% text, expanded, short landscape, field errors, authentication failure, loading, locked state and password visibility. Inspect the running forms directly on a phone or emulator. Keep capture protection enabled even if screenshots or recordings appear blank.
- Run `./gradlew :core:designsystem:testDebugUnitTest` to check width breakpoints and the contrast of theme colors. Run `./gradlew :qualityCheck` for Android debug assembly, lint, unit tests, and the JVM module builds and tests.
- Run `./gradlew :app:connectedDebugAndroidTest` with the intended test device connected. The suite exercises onboarding paging and persistence, signed-out startup, Demo sign-in, typed navigation and restoration, access isolation, adaptive navigation, semantics, compact layout at 2× font scale, and motion.
- Verify spoken labels, identifier review and error announcements with TalkBack. Check hardware keyboard traversal and IME actions. With an autofill provider enabled, check that neither field offers autofill and that submission and exit produce no save prompt. Keep input values out of captures.
- On applicable devices, check focus order, screen-reader labels, system animation settings, and layout around width boundaries, in landscape, and in resized or folded windows. Use the [device matrix and reporting guidance](development-workflow.md#desired-multi-device-coverage).
