pluginManagement {
    repositories {
        google ()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Church Drive's shared UI kit (cd-ui-kit), published to GitHub Packages. GitHub never serves packages anonymously, so a read:packages token is needed:
        // locally gpr.user and gpr.key in ~/.gradle/gradle.properties, in CI GITHUB_ACTOR and GITHUB_TOKEN (see docs/ENTRANCE.md).
        maven {
            url = uri("https://maven.pkg.github.com/J45PER/church-drive-cards")
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
            }
            content { includeGroup("com.churchdrive") }
        }
    }
}

rootProject.name = "PanelElevate"
include(":app")
include(":dashboard")
 