plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.hilt) apply false
}

tasks.register("qualityCheck") {
    group = "verification"
    description = "Assembles, lints, and runs debug unit tests for all Android modules and builds and tests JVM modules."
    dependsOn(
        ":core:domain:build",
        ":core:data:build",
        ":app:assembleDebug",
        ":app:lintDebug",
        ":app:testDebugUnitTest",
        ":core:database:assembleDebug",
        ":core:database:lintDebug",
        ":core:database:testDebugUnitTest",
        ":core:designsystem:assembleDebug",
        ":core:designsystem:lintDebug",
        ":core:designsystem:testDebugUnitTest",
        ":core:financialui:assembleDebug",
        ":core:financialui:lintDebug",
        ":core:financialui:testDebugUnitTest",
        ":feature:accounts:assembleDebug",
        ":feature:accounts:lintDebug",
        ":feature:accounts:testDebugUnitTest",
        ":feature:auth:assembleDebug",
        ":feature:auth:lintDebug",
        ":feature:auth:testDebugUnitTest",
        ":feature:cards:assembleDebug",
        ":feature:cards:lintDebug",
        ":feature:cards:testDebugUnitTest",
        ":feature:home:assembleDebug",
        ":feature:home:lintDebug",
        ":feature:home:testDebugUnitTest",
        ":feature:onboarding:assembleDebug",
        ":feature:onboarding:lintDebug",
        ":feature:onboarding:testDebugUnitTest",
        ":feature:transactions:assembleDebug",
        ":feature:transactions:lintDebug",
        ":feature:transactions:testDebugUnitTest",
        ":feature:transfer:assembleDebug",
        ":feature:transfer:lintDebug",
        ":feature:transfer:testDebugUnitTest",
    )
}
