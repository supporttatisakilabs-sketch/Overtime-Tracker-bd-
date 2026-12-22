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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

val appIdentityFile = file("app_identity.properties")
require(appIdentityFile.exists()) {
  "Missing app_identity.properties at project root (${appIdentityFile.absolutePath})."
}
val canonicalAppName = appIdentityFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
  lines
    .map { it.removePrefix("\uFEFF").trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
    .firstOrNull { it.startsWith("identity.canonicalName=") }
    ?.substringAfter("=")
    ?.takeIf { it.isNotBlank() }
} ?: error("identity.canonicalName is missing or blank in app_identity.properties.")

rootProject.name = canonicalAppName

include(":app")
