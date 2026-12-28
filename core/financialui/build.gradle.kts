plugins {
    alias(libs.plugins.android.library)
    id("vaultroid.android")
    id("vaultroid.android.compose")
}

android {
    namespace = "io.github.harunnorhan.vaultroid.core.financialui"
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    testImplementation(libs.junit)
}
