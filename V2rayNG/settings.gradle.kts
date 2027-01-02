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
        // Chapar: no jitpack.io. Nothing here comes from it, and it would only be one more place that could
        // answer for the name of a library.
        mavenCentral()
    }
}

rootProject.name = "v2rayNG"
include(":app")
