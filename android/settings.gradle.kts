pluginManagement {
    // Resolve the Compose implementation directly from its published Maven coordinates.
    // Keep the version requested by the root build, aligned with Kotlin Gradle Plugin.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose" && requested.version != null) {
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Kadb берёт для сопряжения SPAKE2 с JitPack
        maven("https://jitpack.io") {
            content { includeGroup("com.github.Flyfish233") }
        }
    }
}

rootProject.name = "D-STREAM"
include(":app")
// Свисток: Android-стик в USB ГУ, гонит AOA-поток по Wi-Fi на телефон с Headswap
include(":dongle")
