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
rootProject.name = "PetaloReloj"
include(":core")   // Lógica pura en Kotlin (la misma que usa la app del teléfono)
include(":wear")   // App del Galaxy Watch (Wear OS 3+)
