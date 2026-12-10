plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

// CI passes -PmaginVersionCode=$(date +%s) -PmaginBuildLabel=<github.run_id> so every test
// build carries a strictly increasing versionCode. Shipping a constant versionCode of 1 makes
// some OEM installers reject an update of an already-installed build as an "invalid package".
val maginBuildLabel = findProperty("maginBuildLabel") as String?
val maginVersionCode = (findProperty("maginVersionCode") as String?)?.toIntOrNull()

android {
  namespace = "com.absolute.magincut"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  defaultConfig {
    applicationId = "com.absolute.magincut"
    minSdk = 26
    targetSdk = 36
    versionCode = maginVersionCode?.coerceIn(1, 2_100_000_000) ?: 1
    versionName = maginBuildLabel
        ?.filter { it.isDigit() }
        ?.takeIf { it.isNotEmpty() }
        ?.let { "0.1-foundation+$it" }
        ?: "0.1-foundation"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }
  buildFeatures { compose = true }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  implementation("androidx.media3:media3-exoplayer:1.6.1")
  implementation("androidx.media3:media3-ui:1.6.1")
  implementation("androidx.media3:media3-transformer:1.6.1")
  // Preview effects (setVideoEffects) and title burn-in overlays need the effect module on the
  // runtime classpath; Transformer pulls it in transitively but the requirement is explicit.
  implementation("androidx.media3:media3-effect:1.6.1")
  testImplementation(libs.junit)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  androidTestImplementation(libs.androidx.core)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
