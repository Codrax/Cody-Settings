pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CodySettings"
include(":app")
include(":core:ui")
include(":core:preferences")
include(":core:logging")
include(":core:shizuku")
include(":core:apps")
include(":feature:home")
include(":feature:settings")
include(":feature:apps")
include(":feature:files")
include(":feature:device")
include(":feature:other")
