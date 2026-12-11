plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "tr.tubitak.tagent.data.store"
    compileSdk = 36
    defaultConfig { minSdk = 30 }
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
