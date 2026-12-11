import java.io.FileInputStream
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) {
  FileInputStream(keystorePropsFile).use { keystoreProps.load(it) }
}

android {
  namespace = "com.safemess.app"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.safemess.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 38
    versionName = "1.0.0"
    buildConfigField("String", "CREATOR_SIGNATURE", "\"vaibhavvermaseth\"")
    buildConfigField("String", "BUILD_LABEL", "\"Polished Build\"")
  }

  signingConfigs {
    create("release") {
      val storePath = keystoreProps.getProperty("storeFile")
        ?: System.getenv("SAFEMESS_KEYSTORE_PATH")
        ?: "safemess-release.jks"
      storeFile = file(storePath)
      storePassword = keystoreProps.getProperty("storePassword")
        ?: System.getenv("SAFEMESS_KEYSTORE_PASSWORD")
      keyAlias = keystoreProps.getProperty("keyAlias")
        ?: System.getenv("SAFEMESS_KEY_ALIAS")
        ?: "safemess"
      keyPassword = keystoreProps.getProperty("keyPassword")
        ?: System.getenv("SAFEMESS_KEY_PASSWORD")
    }
    create("playRelease") {
      val playPath = keystoreProps.getProperty("playStoreFile")
        ?: System.getenv("SAFEMESS_PLAY_KEYSTORE_PATH")
        ?: "play-upload-keystore.jks"
      storeFile = file(playPath)
      storePassword = keystoreProps.getProperty("playStorePassword")
        ?: System.getenv("SAFEMESS_PLAY_KEYSTORE_PASSWORD")
      keyAlias = keystoreProps.getProperty("playKeyAlias")
        ?: System.getenv("SAFEMESS_PLAY_KEY_ALIAS")
        ?: "safemess-upload"
      keyPassword = keystoreProps.getProperty("playKeyPassword")
        ?: System.getenv("SAFEMESS_PLAY_KEY_PASSWORD")
    }
  }

  flavorDimensions += "distribution"
  productFlavors {
    create("play") {
      dimension = "distribution"
      buildConfigField("Boolean", "ENABLE_IN_APP_OTA", "false")
      val playConfig = signingConfigs.findByName("playRelease")
      if (playConfig != null && !playConfig.storePassword.isNullOrBlank() && playConfig.storeFile?.exists() == true) {
        signingConfig = playConfig
      }
    }
    create("sideload") {
      dimension = "distribution"
      buildConfigField("Boolean", "ENABLE_IN_APP_OTA", "true")
      val relConfig = signingConfigs.getByName("release")
      if (!relConfig.storePassword.isNullOrBlank() && relConfig.storeFile?.exists() == true) {
        signingConfig = relConfig
      }
    }
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-debug"
    }
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Networking & Coroutines
  implementation(libs.okhttp)
  implementation(libs.kotlinx.coroutines.android)
}
