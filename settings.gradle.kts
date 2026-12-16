pluginManagement {
  buildscript {
    repositories {
      google()
      mavenCentral()
    }
    dependencies {
      classpath("com.android.tools:r8:9.6.3")
    }
  }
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

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    maven(url = "https://jitpack.io")
    maven(url = "https://api.xposed.info/")
  }
}

rootProject.name = "Global Icon Pack"

include(":app")
