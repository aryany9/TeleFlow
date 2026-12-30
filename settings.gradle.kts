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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "TeleFlow"

include(":app")
include(":core:models")
include(":core:common")
include(":core:security")
include(":core:database")
include(":telegram")
include(":automation:sdk")
include(":automation:validation")
include(":automation:isolation")
include(":automation:engine")
include(":monitoring")
