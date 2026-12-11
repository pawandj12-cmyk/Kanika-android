pluginManagement {
    repositories {
        maven { url = uri("[https://maven.google.com](https://maven.google.com)") } 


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
rootProject.name = "KANIKA"

