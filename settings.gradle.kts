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

rootProject.name = "Folio"

include(":app")
include(":core:ui")
include(":core:network")
include(":core:database")
include(":feature:auth")
include(":feature:timeline")
include(":feature:media")
include(":feature:composer")
include(":feature:discovery")
include(":feature:settings")
