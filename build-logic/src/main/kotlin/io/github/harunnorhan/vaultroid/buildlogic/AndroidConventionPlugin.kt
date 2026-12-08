package io.github.harunnorhan.vaultroid.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.withPlugin("com.android.application") {
            project.extensions.configure<ApplicationExtension> { configureAndroid() }
        }
        project.pluginManager.withPlugin("com.android.library") {
            project.extensions.configure<LibraryExtension> { configureAndroid() }
        }
    }

    private fun CommonExtension.configureAndroid() {
        compileSdk {
            version = release(37)
        }
        defaultConfig.minSdk = 26
        compileOptions.sourceCompatibility = JavaVersion.VERSION_11
        compileOptions.targetCompatibility = JavaVersion.VERSION_11
    }
}
