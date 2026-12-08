plugins {
    `kotlin-dsl`
}

dependencies {
    compileOnly(libs.android.gradle.api)
}

gradlePlugin {
    plugins {
        register("androidConvention") {
            id = "vaultroid.android"
            implementationClass = "io.github.harunnorhan.vaultroid.buildlogic.AndroidConventionPlugin"
        }
        register("androidComposeConvention") {
            id = "vaultroid.android.compose"
            implementationClass = "io.github.harunnorhan.vaultroid.buildlogic.AndroidComposeConventionPlugin"
        }
    }
}
