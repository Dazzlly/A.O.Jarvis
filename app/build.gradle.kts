import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import groovy.json.JsonSlurper

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

if (file("google-services.json").exists()) {
  apply(plugin = "com.google.firebase.crashlytics")
}

data class GoogleServicesOAuthInfo(
  val webClientId: String = "",
  val androidClientId: String = "",
  val registeredSha1: String = ""
)

fun extractGoogleServicesOAuthInfo(googleServicesFile: File, targetPackage: String): GoogleServicesOAuthInfo {
  if (!googleServicesFile.exists()) return GoogleServicesOAuthInfo()
  return runCatching {
    @Suppress("UNCHECKED_CAST")
    val root = JsonSlurper().parse(googleServicesFile) as? Map<String, Any?> ?: return GoogleServicesOAuthInfo()
    @Suppress("UNCHECKED_CAST")
    val clients = root["client"] as? List<Map<String, Any?>> ?: return GoogleServicesOAuthInfo()

    val matchingClient = clients.firstOrNull { client ->
      @Suppress("UNCHECKED_CAST")
      val clientInfo = client["client_info"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
      androidInfo?.get("package_name")?.toString()?.trim() == targetPackage
    } ?: return GoogleServicesOAuthInfo()

    @Suppress("UNCHECKED_CAST")
    val oauthClients = matchingClient["oauth_client"] as? List<Map<String, Any?>> ?: emptyList()

    var webClientId = oauthClients.firstOrNull { (it["client_type"] as? Number)?.toInt() == 3 }
      ?.get("client_id")?.toString()?.trim().orEmpty()

    if (webClientId.isEmpty()) {
      @Suppress("UNCHECKED_CAST")
      val services = matchingClient["services"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val appInvite = services?.get("appinvite_service") as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val otherOauth = appInvite?.get("other_platform_oauth_client") as? List<Map<String, Any?>> ?: emptyList()
      webClientId = otherOauth.firstOrNull { (it["client_type"] as? Number)?.toInt() == 3 }
        ?.get("client_id")?.toString()?.trim().orEmpty()
    }

    val androidOAuth = oauthClients.firstOrNull { entry ->
      if ((entry["client_type"] as? Number)?.toInt() != 1) return@firstOrNull false
      @Suppress("UNCHECKED_CAST")
      val aInfo = entry["android_info"] as? Map<String, Any?>
      aInfo?.get("package_name")?.toString()?.trim() == targetPackage
    }
    val androidClientId = androidOAuth?.get("client_id")?.toString()?.trim().orEmpty()
    @Suppress("UNCHECKED_CAST")
    val rawCertHash = (androidOAuth?.get("android_info") as? Map<String, Any?>)
      ?.get("certificate_hash")?.toString()?.trim().orEmpty()
    val formattedSha1 = if (rawCertHash.length == 40) {
      rawCertHash.uppercase().chunked(2).joinToString(":")
    } else {
      rawCertHash.uppercase()
    }

    GoogleServicesOAuthInfo(
      webClientId = webClientId,
      androidClientId = androidClientId,
      registeredSha1 = formattedSha1
    )
  }.getOrDefault(GoogleServicesOAuthInfo())
}

val packageOAuthInfo = extractGoogleServicesOAuthInfo(
  googleServicesFile = file("google-services.json"),
  targetPackage = "com.aistudio.openjarvis.vkmqrx"
)

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.openjarvis.vkmqrx"
    minSdk = 24
    targetSdk = 36
    versionCode = 10
    versionName = "1.3.6"

    buildConfigField("String", "GOOGLE_OAUTH_WEB_CLIENT_ID", "\"${packageOAuthInfo.webClientId}\"")
    buildConfigField("String", "GOOGLE_OAUTH_ANDROID_CLIENT_ID", "\"${packageOAuthInfo.androidClientId}\"")
    buildConfigField("String", "FIREBASE_REGISTERED_SHA1", "\"${packageOAuthInfo.registeredSha1}\"")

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
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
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
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.crashlytics)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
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
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
