package io.github.harunnorhan.vaultroid.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidComposeConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        project.pluginManager.withPlugin("com.android.application") {
            project.extensions.configure<ApplicationExtension> { buildFeatures.compose = true }
        }
        project.pluginManager.withPlugin("com.android.library") {
            project.extensions.configure<LibraryExtension> { buildFeatures.compose = true }
        }
    }
}
