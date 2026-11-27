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
        // MRZKit, from this repository. In your own project use the address given in the README.
        maven { url = uri("../maven") }
    }
}
rootProject.name = "MRZKitExample"
include(":app")
