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
        // Thinking Orbs (thinkingorbs.com, MIT) yalnızca JitPack'te; başka hiçbir paket buradan alınmaz.
        maven("https://jitpack.io") { content { includeGroup("com.github.yogesharc") } }
    }
}

rootProject.name = "t-agent-android"

// Saf Kotlin/JVM modülleri: Android SDK gerektirmez, her ortamda derlenir.
include(":core:model", ":core:safety", ":core:agent")

// Android modülleri. `-PjvmOnly` ile atlanır (Android SDK olmayan ortamlarda
// yalnızca çekirdek testlerini çalıştırmak için).
if (!providers.gradleProperty("jvmOnly").isPresent) {
    include(":app", ":platform:accessibility", ":data:store")
}
