pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "YT"
include(":app", ":designsystem", ":core:diagnostics", ":core:settings", ":core:model")
include(":engine:extractor-api")
include(":feature:home", ":feature:shorts", ":feature:subscriptions", ":feature:profile")
