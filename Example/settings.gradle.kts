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
        // MRZKit
        maven { url = uri("https://raw.githubusercontent.com/alexandruchis1987/AndroidDavaMRZReader/main/maven") }
    }
}
rootProject.name = "MRZKitExample"
include(":app")
