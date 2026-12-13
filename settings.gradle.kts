pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com[.]github[.](teamnewpipe|TeamNewPipe)([.].*)?") }
        }
    }
}
rootProject.name = "YT"
include(":app", ":designsystem", ":core:diagnostics", ":core:settings", ":core:model")
include(":engine:extractor-api", ":engine:extractor-newpipe", ":engine:playback")
include(":feature:home", ":feature:shorts", ":feature:subscriptions", ":feature:profile", ":feature:search", ":feature:watch")

include(":core:database")

include(":core:cache")

include(":engine:recommendation")
