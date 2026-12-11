plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "tr.tubitak.tagent.data.store"
    // Compose 1.13 (BOM 2026.12) API 37.1 ile derlenmeyi gerektiriyor.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.datastore.preferences)
    api(libs.kotlinx.coroutines.core)
}
