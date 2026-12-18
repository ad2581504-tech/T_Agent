plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

val tagentVersionName = providers.gradleProperty("tagentVersion").getOrElse("0.1.0-faz1")
val tagentVersionCode = providers.environmentVariable("GITHUB_RUN_NUMBER").map { it.toInt() }.getOrElse(1)

android {
    namespace = "tr.tubitak.tagent.app"
    // Compose 1.13 (BOM 2026.12) API 37.1 ile derlenmeyi gerektiriyor.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "tr.tubitak.tagent"
        minSdk = 26
        targetSdk = 36
        versionCode = tagentVersionCode
        versionName = tagentVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Konuşma tanıma kitaplığının yalnızca telefonlarda (ve CI emülatöründe) kullanılan mimarileri.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    signingConfigs {
        // Araştırma prototipi anahtarı: bkz. keystore/README.md. Play için kullanılmaz.
        create("prototype") {
            storeFile = rootProject.file("keystore/tagent-prototype.jks")
            storePassword = "tagent-prototype"
            keyAlias = "tagent"
            keyPassword = "tagent-prototype"
            // Tüm imza şemaları: eski ve üreticiye özel kurulum programlarıyla en geniş uyum.
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("prototype")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("prototype")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // EVREN anahtarı derlemede gömülür (CI'da EVREN_API_KEY gizli değeri); depoya yazılmaz.
    defaultConfig.buildConfigField("String", "EVREN_API_KEY", "\"${System.getenv("EVREN_API_KEY").orEmpty().trim()}\"")
    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

dependencies {
    implementation(project(":core:agent"))
    implementation(project(":data:store"))
    implementation(project(":platform:accessibility"))

    implementation(libs.androidx.core.ktx)
    // Vosk, JNA'nın masaüstü jar'ını ister; Android'de JNA'nın aar sürümü (yerel kitaplıklarıyla) gerekir.
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation(libs.onnxruntime.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.activity.compose)
    implementation(libs.thinking.orbs)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.compose.ui.test.junit4.accessibility)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
