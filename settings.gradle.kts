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

rootProject.name = "Chartis"

include(
    ":app",
    ":core:common",
    ":core:database",
    ":core:security",
    ":core:storage",
    ":core:vision",
    ":core:ocr",
    ":core:pdf",
    ":core:domain",
    ":core:ui",
    ":feature:home",
    ":feature:scanner",
    ":feature:editor",
    ":feature:pdfviewer",
    ":feature:tools",
    ":feature:library",
    ":feature:search",
    ":feature:settings",
)
