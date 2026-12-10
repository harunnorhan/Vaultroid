plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

tasks.register("qualityCheck") {
    group = "verification"
    description = "Assembles, lints, and runs debug unit tests for the app and design system."
    dependsOn(
        ":app:assembleDebug",
        ":app:lintDebug",
        ":app:testDebugUnitTest",
        ":core:designsystem:assembleDebug",
        ":core:designsystem:lintDebug",
        ":core:designsystem:testDebugUnitTest",
    )
}
