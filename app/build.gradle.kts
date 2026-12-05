plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

val semverName =
  providers
    .gradleProperty("appVersionName")
    .orElse(providers.environmentVariable("APP_VERSION_NAME"))
    .orElse("1.0.76")
    .get()
    .removePrefix("v")
    .trim()
val semverCoreParts = semverName.substringBefore("-").substringBefore("+").split(".")
require(semverCoreParts.size == 3 && semverCoreParts.all { it.toIntOrNull() != null }) {
  "Expected semantic version MAJOR.MINOR.PATCH (e.g. 1.0.76), got '$semverName'"
}
val (semverMajor, semverMinor, semverPatch) = semverCoreParts.map { it.toInt() }
require(semverMajor >= 0 && semverMinor in 0..999 && semverPatch in 0..999) {
  "Semantic version components out of range for Play Store versionCode: '$semverName'"
}
// Android and Google Play require an integer versionCode; derive it monotonically from
// MAJOR.MINOR.PATCH (e.g. 1.0.76 -> 1000076, 1.0.77 -> 1000077).
val computedVersionCode = semverMajor * 1_000_000 + semverMinor * 1_000 + semverPatch
val explicitVersionCode =
  providers
    .gradleProperty("appVersionCode")
    .orElse(providers.environmentVariable("APP_VERSION_CODE"))
    .orNull
    ?.toIntOrNull()

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.nexuslauncher.vrtx"
    minSdk = 24
    targetSdk = 36
    versionCode = explicitVersionCode ?: computedVersionCode
    versionName = semverName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Use the explicit debug keystore when present; otherwise fall back to the Android Gradle
      // Plugin's auto-generated debug keystore (at $HOME/.android/debug.keystore) so debug builds
      // work out of the box without requiring a pre-existing debug.keystore file.
      val debugKeystoreFile = file("${rootDir}/debug.keystore")
      if (debugKeystoreFile.exists()) {
        signingConfig = signingConfigs.getByName("debugConfig")
      }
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // One worker JVM per test class.
      //
      // Robolectric reuses a sandbox loader, and the tests share JVM-wide statics: the Room
      // singleton in `AppDatabase`, Robolectric's own environment, and Compose's idling
      // registry. A `LauncherViewModel` whose scope is cancelled during activity teardown
      // can still have a Room query queued on the main looper; by the time it runs, the
      // harness has swapped to the next class's environment, so the query fails with
      // SQLITE_CANTOPEN. kotlinx-coroutines-test then reports that uncaught exception
      // against whichever test starts next, which fails with `UncaughtExceptionsBeforeTest`
      // or a 60 second "Compose did not get idle" timeout, several classes away from the
      // real cause. Forking per class keeps each class's statics to itself.
      all { it.forkEvery = 1 }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("GEMINI_API_KEY")
  // Signing values are consumed by Gradle via System.getenv, never by the
  // app at runtime. Keep them out of BuildConfig so they aren't packaged.
  ignoreList.add("KEYSTORE_PATH")
  ignoreList.add("STORE_PASSWORD")
  ignoreList.add("KEY_PASSWORD")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // Installs the bundled baseline profile on API 24-27, where the profile is not applied
  // at install time. No-op on newer releases.
  implementation(libs.androidx.profileinstaller)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  implementation(libs.play.services.auth)
  // implementation(libs.play.services.location)
  implementation(libs.zxing.core)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.tooling.preview)
  "ksp"(libs.androidx.room.compiler)
}
