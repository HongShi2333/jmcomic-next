pluginManagement {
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
    }
}

rootProject.name = "jm-mobile-android6"
include(":app", ":jm-mobile-clock")
project(":jm-mobile-clock").projectDir = file("jm-mobile-clock")

