import java.time.Duration

// Clés API de l'app, injectées au build depuis l'environnement (GitHub Secrets en CI).
// Chaîne vide = secret absent : l'app retombe alors sur la saisie utilisateur.
// Voir docs/AUDIT_CLES_API.md.
fun buildSecret(name: String): String = (System.getenv(name) ?: "")
  .trim()
  .replace("\\", "\\\\")
  .replace("\"", "\\\"")

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.services) apply false
}

// CI validation must exercise local mode even if an older workflow writes secret files.
// The release script opts in only after validating the Firebase config and signing key.
val useReleaseInputs = providers.environmentVariable("GITHUB_ACTIONS").orNull != "true" ||
  providers.gradleProperty("lightSignedRelease").orNull == "true"

android {
  namespace = "com.example"
  compileSdk {
    version = release(36) { minorApiLevel = 1 }
  }

  defaultConfig {
    applicationId = "com.aistudio.elanstudy.vkmrxz"
    minSdk = 26
    targetSdk = 35
    versionCode = 4
    versionName = "1.3.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Clés fournies par Light (optionnelles) — voir docs/AUDIT_CLES_API.md
    buildConfigField("String", "LIGHT_AGENT_KEY_AGNES", "\"${buildSecret("LIGHT_AGENT_KEY_AGNES")}\"")
    buildConfigField("String", "LIGHT_AGENT_KEY_OPENAI", "\"${buildSecret("LIGHT_AGENT_KEY_OPENAI")}\"")
    buildConfigField("String", "LIGHT_AGENT_KEY_ANTHROPIC", "\"${buildSecret("LIGHT_AGENT_KEY_ANTHROPIC")}\"")
    buildConfigField("String", "LIGHT_AGENT_KEY_OPENROUTER", "\"${buildSecret("LIGHT_AGENT_KEY_OPENROUTER")}\"")
    buildConfigField("String", "LIGHT_AGENT_KEY_GROQ", "\"${buildSecret("LIGHT_AGENT_KEY_GROQ")}\"")
    buildConfigField("String", "LIGHT_SEARCH_KEY_TAVILY", "\"${buildSecret("LIGHT_SEARCH_KEY_TAVILY")}\"")
    buildConfigField("String", "LIGHT_SEARCH_KEY_EXA", "\"${buildSecret("LIGHT_SEARCH_KEY_EXA")}\"")
    buildConfigField("String", "LIGHT_IMAGE_KEY_OPENAI", "\"${buildSecret("LIGHT_IMAGE_KEY_OPENAI")}\"")
    buildConfigField("String", "LIGHT_IMAGE_KEY_OPENROUTER", "\"${buildSecret("LIGHT_IMAGE_KEY_OPENROUTER")}\"")
    buildConfigField("String", "LIGHT_DOCLING_TOKEN", "\"${buildSecret("LIGHT_DOCLING_TOKEN")}\"")
    buildConfigField("String", "LIGHT_COMPOSIO_API_KEY", "\"${buildSecret("LIGHT_COMPOSIO_API_KEY")}\"")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      val keystoreFile = rootProject.file(keystorePath)
      if (useReleaseInputs && keystoreFile.isFile) {
        storeFile = keystoreFile
        storePassword = System.getenv("STORE_PASSWORD") ?: "Light_App_Release_2026_KeySecure!"
        keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
        keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("STORE_PASSWORD") ?: "Light_App_Release_2026_KeySecure!"
      }
    }
    create("debugConfig") {
      val debugKeystoreFile = file("${rootDir}/debug.keystore")
      if (debugKeystoreFile.exists()) {
        storeFile = debugKeystoreFile
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      val releaseSigning = signingConfigs.getByName("release")
      if (releaseSigning.storeFile?.exists() == true) {
        signingConfig = releaseSigning
      }
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      val debugSigning = signingConfigs.getByName("debugConfig")
      if (debugSigning.storeFile?.exists() == true) {
        signingConfig = debugSigning
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// A build without Firebase configuration supports the app’s local mode.
if (useReleaseInputs && file("google-services.json").isFile) {
  apply(plugin = "com.google.gms.google-services")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
// Robolectric downloads its android-all-instrumented jars at TEST RUNTIME from Maven Central.
// On GitHub-hosted runners that access is flaky and intermittently fails a whole burst of
// Robolectric classes with `classMethod FAILED`. Pin the SDKs we use as an offline dependency,
// populated by syncRobolectricDeps, so tests never hit the network.
// Versions pinned to Robolectric 4.16.1 (PREINSTRUMENTED_VERSION=7); see DefaultSdkProvider.java.
// NOTE: same module, different versions in ONE configuration collapse to the HIGHEST version
// (conflict resolution). Keep one configuration per SDK.
val robolectricDeps14 by configurations.creating {
  isTransitive = false
  isCanBeResolved = true
  isCanBeConsumed = false
}
val robolectricDeps15 by configurations.creating {
  isTransitive = false
  isCanBeResolved = true
  isCanBeConsumed = false
}
val robolectricDeps16 by configurations.creating {
  isTransitive = false
  isCanBeResolved = true
  isCanBeConsumed = false
}

dependencies {
  robolectricDeps14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
  robolectricDeps15("org.robolectric:android-all-instrumented:15-robolectric-13954326-i7")
  robolectricDeps16("org.robolectric:android-all-instrumented:16-robolectric-13921718-i7")
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.haze)
  implementation(libs.koog.agents)
  implementation(libs.commonmark)
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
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
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.playintegrity)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.pdfbox.android)
  implementation(libs.mlkit.text.recognition)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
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
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

val syncRobolectricDeps by tasks.registering(Copy::class) {
  from(robolectricDeps14, robolectricDeps15, robolectricDeps16)
  into(layout.buildDirectory.dir("robolectric-deps"))
}

tasks.withType<Test> {
  dependsOn(syncRobolectricDeps)
  systemProperty("robolectric.offline", "true")
  systemProperty(
    "robolectric.dependency.dir",
    layout.buildDirectory.dir("robolectric-deps").get().asFile.absolutePath
  )
  timeout.set(Duration.ofMinutes(2))
  testLogging {
    events("passed", "failed", "skipped")
  }
}
