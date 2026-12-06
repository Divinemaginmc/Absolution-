// MAGIN X — standalone AI chat app (separate APK, own appId). GitHub CI builds and releases :maginx.
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.absolute.maginx"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.absolute.maginx"
    minSdk = 24
    targetSdk = 36
    versionCode = System.getenv("VERSION_CODE")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    versionName = "1.3"
    buildConfigField("String", "MX_LABEL", "\"MAGIN X v-1:3\"")
  }

  signingConfigs {
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      buildConfigField("boolean", "APPCHECK_DEBUG_FALLBACK", "false")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
      buildConfigField("boolean", "APPCHECK_DEBUG_FALLBACK", "true")
    }
    create("optimized") {
      initWith(getByName("debug"))
      isDebuggable = false
      isJniDebuggable = false
      matchingFallbacks += listOf("release", "debug")
      buildConfigField("boolean", "APPCHECK_DEBUG_FALLBACK", "true")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  // SUPABASE_URL / SUPABASE_ANON_KEY (publishable) ARE baked: accounts, chat sync, owner console - all through
  // validated RPCs. MX_GOOGLE_WEB_CLIENT_ID is added to .env by CI from google-services.json.
  // Free-tier chat keys only. Paid/premium keys stay owner-side (gateway), never in this APK.
  // Keep NVIDIA_API_KEY out of ignoreList because SecretsPluginExtension shares ignoreList across
  // subprojects in multi-module builds and would strip BuildConfig.NVIDIA_API_KEY from :app.
  listOf(
    "JSON2VIDEO_API_KEY", "KIE_API_KEY", "WAVESPEED_API_KEY", "FAL_KEY", "VOICEACT_API_KEY",
    "KLIPY_API_KEY", "GIPHY_API_KEY"
  ).forEach { ignoreList.add(it) }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.okhttp)
  implementation(libs.coil.compose)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  testImplementation(libs.junit)
}
