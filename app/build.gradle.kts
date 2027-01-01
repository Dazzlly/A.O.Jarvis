import groovy.json.JsonSlurper

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

data class GoogleServicesOAuthInfo(
  val projectId: String = "",
  val webClientId: String = "",
  val androidClientId: String = "",
  val registeredSha1: String = "",
  val registeredSha1s: String = "",
  val otherPackageSha1s: String = "",
  val hasMatchingPackageClient: Boolean = false,
  val foundPackages: String = ""
)

fun formatCertSha1(rawCertHash: String): String {
  val cleaned = rawCertHash.trim().replace(":", "").uppercase()
  return if (cleaned.length == 40) {
    cleaned.chunked(2).joinToString(":")
  } else {
    cleaned
  }
}

fun extractGoogleServicesOAuthInfo(googleServicesFile: File, targetPackage: String): GoogleServicesOAuthInfo {
  if (!googleServicesFile.exists()) return GoogleServicesOAuthInfo()
  return runCatching {
    @Suppress("UNCHECKED_CAST")
    val root = JsonSlurper().parse(googleServicesFile) as? Map<String, Any?> ?: return GoogleServicesOAuthInfo()
    @Suppress("UNCHECKED_CAST")
    val projectInfo = root["project_info"] as? Map<String, Any?>
    val projectId = projectInfo?.get("project_id")?.toString()?.trim().orEmpty()
    @Suppress("UNCHECKED_CAST")
    val clients = root["client"] as? List<Map<String, Any?>> ?: return GoogleServicesOAuthInfo(projectId = projectId)

    val otherSha1Pairs = mutableListOf<String>()
    val allFoundPackages = mutableListOf<String>()
    var matchingClient: Map<String, Any?>? = null

    for (client in clients) {
      @Suppress("UNCHECKED_CAST")
      val clientInfo = client["client_info"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
      val pkg = androidInfo?.get("package_name")?.toString()?.trim().orEmpty()
      if (pkg.isNotEmpty()) {
        allFoundPackages.add(pkg)
      }
      if (pkg == targetPackage) {
        matchingClient = client
      } else if (pkg.isNotEmpty()) {
        @Suppress("UNCHECKED_CAST")
        val otherOauth = client["oauth_client"] as? List<Map<String, Any?>> ?: emptyList()
        otherOauth.forEach { entry ->
          if ((entry["client_type"] as? Number)?.toInt() == 1) {
            @Suppress("UNCHECKED_CAST")
            val aInfo = entry["android_info"] as? Map<String, Any?>
            val hash = formatCertSha1(aInfo?.get("certificate_hash")?.toString().orEmpty())
            if (hash.isNotEmpty()) {
              otherSha1Pairs.add("$pkg=$hash")
            }
          }
        }
      }
    }

    val foundPackagesStr = allFoundPackages.distinct().joinToString(",")
    if (matchingClient == null) {
      return GoogleServicesOAuthInfo(
        projectId = projectId,
        otherPackageSha1s = otherSha1Pairs.distinct().joinToString(";"),
        hasMatchingPackageClient = false,
        foundPackages = foundPackagesStr
      )
    }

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

    val matchingAndroidEntries = oauthClients.filter { entry ->
      if ((entry["client_type"] as? Number)?.toInt() != 1) return@filter false
      @Suppress("UNCHECKED_CAST")
      val aInfo = entry["android_info"] as? Map<String, Any?>
      val entryPkg = aInfo?.get("package_name")?.toString()?.trim().orEmpty()
      entryPkg.isEmpty() || entryPkg == targetPackage
    }

    val androidClientId = matchingAndroidEntries.firstOrNull()
      ?.get("client_id")?.toString()?.trim().orEmpty()

    val sha1List = matchingAndroidEntries.mapNotNull { entry ->
      @Suppress("UNCHECKED_CAST")
      val aInfo = entry["android_info"] as? Map<String, Any?>
      formatCertSha1(aInfo?.get("certificate_hash")?.toString().orEmpty()).takeIf { it.isNotEmpty() }
    }.distinct()

    GoogleServicesOAuthInfo(
      projectId = projectId,
      webClientId = webClientId,
      androidClientId = androidClientId,
      registeredSha1 = sha1List.firstOrNull().orEmpty(),
      registeredSha1s = sha1List.joinToString(","),
      otherPackageSha1s = otherSha1Pairs.distinct().joinToString(";"),
      hasMatchingPackageClient = true,
      foundPackages = foundPackagesStr
    )
  }.getOrDefault(GoogleServicesOAuthInfo())
}

val packageOAuthInfo = extractGoogleServicesOAuthInfo(
  googleServicesFile = file("google-services.json"),
  targetPackage = "com.dazzlly.aojarvis"
)

if (packageOAuthInfo.hasMatchingPackageClient) {
  apply(plugin = "com.google.gms.google-services")
  apply(plugin = "com.google.firebase.crashlytics")
} else if (file("google-services.json").exists()) {
  logger.warn(
    "WARNING: app/google-services.json does not contain package 'com.dazzlly.aojarvis' " +
      "(found: ${packageOAuthInfo.foundPackages.ifEmpty { "none" }}). " +
      "Skipping google-services & crashlytics plugins so the build can succeed."
  )
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  // Última versão do pacote antigo (migração, 2027-01-01): com
  // -PlegacyExport=true o MESMO código compila como
  // com.aistudio.openjarvis.vkmqrx, para instalar por cima do app antigo
  // (exige a chave antiga — ver docs/legacy-export-migration.md) e exportar
  // o backup que o app novo importa. Sem a propriedade, nada muda: o CI e
  // o F-Droid seguem gerando com.dazzlly.aojarvis. Propriedade em vez de
  // flavor para não renomear as tasks (assembleDebug etc.) do CI.
  val legacyExport = providers.gradleProperty("legacyExport")
    .map { it.toBoolean() }.getOrElse(false)

  defaultConfig {
    // Pacote atual PRIMEIRO, em linha própria: o Pipeline Unificado
    // (release-fdroid.yml) extrai o applicationId esperado com
    // grep | head -n 1. Se a condicional do legado vier primeiro, o
    // pipeline espera o pacote antigo e rejeita o APK novo (foi o que
    // quebrou a geração do repo F-Droid na 1.15.3b, 2027-01-01).
    applicationId = "com.dazzlly.aojarvis"
    if (legacyExport) {
      applicationId = "com.aistudio.openjarvis.vkmqrx"
    }
    minSdk = 24
    targetSdk = 36
    versionCode = 40
    versionName = "1.15.4b"
    if (legacyExport) {
      // Maior que qualquer versionCode já publicado do pacote antigo
      // (último conhecido: 32), para o Android aceitar como atualização.
      versionCode = 10039
    }
    buildConfigField("boolean", "LEGACY_EXPORT_MODE", "$legacyExport")

    buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${packageOAuthInfo.projectId}\"")
    buildConfigField("String", "GOOGLE_OAUTH_WEB_CLIENT_ID", "\"${packageOAuthInfo.webClientId}\"")
    buildConfigField("String", "GOOGLE_OAUTH_ANDROID_CLIENT_ID", "\"${packageOAuthInfo.androidClientId}\"")
    buildConfigField("String", "FIREBASE_REGISTERED_SHA1", "\"${packageOAuthInfo.registeredSha1}\"")
    buildConfigField("String", "FIREBASE_REGISTERED_SHA1S", "\"${packageOAuthInfo.registeredSha1s}\"")
    buildConfigField("String", "FIREBASE_OTHER_PACKAGE_SHA1S", "\"${packageOAuthInfo.otherPackageSha1s}\"")
    buildConfigField("String", "FIREBASE_FOUND_PACKAGES_IN_JSON", "\"${packageOAuthInfo.foundPackages}\"")
    buildConfigField("boolean", "FIREBASE_HAS_MATCHING_PACKAGE_CLIENT", "${packageOAuthInfo.hasMatchingPackageClient}")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Assinatura release com a chave PRÓPRIA do Lucas (decisão 2026-12-31, ponto 3
  // das regras; ver docs/signing-keystore.md). A chave e as senhas NUNCA ficam
  // no repositório: no CI vêm dos GitHub Secrets ANDROID_KEYSTORE_BASE64,
  // ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS e ANDROID_KEY_PASSWORD
  // (o workflow decodifica o keystore e exporta ANDROID_KEYSTORE_PATH).
  // Nomes antigos (KEYSTORE_PATH/STORE_PASSWORD/KEY_PASSWORD, alias "upload")
  // continuam aceitos como fallback de transição. Sem chave/senhas, o build
  // release cai honestamente para a assinatura debug (build local continua
  // funcionando; APK assim NÃO é release publicável).
  val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
    ?: System.getenv("KEYSTORE_PATH")
    ?: "${rootDir}/my-upload-key.jks"
  val releaseStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
    ?: System.getenv("STORE_PASSWORD")
  val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    ?: "dazzlly"
  val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    ?: System.getenv("KEY_PASSWORD")
  val hasReleaseSigning = file(releaseKeystorePath).exists() &&
    !releaseStorePassword.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()
  val hasDebugKeystore = file("${rootDir}/debug.keystore").exists()
  if (!hasReleaseSigning) {
    logger.warn(
      "WARNING: chave de assinatura release ausente (ANDROID_KEYSTORE_PATH/" +
        "ANDROID_KEYSTORE_PASSWORD/ANDROID_KEY_PASSWORD). Build release usara " +
        "assinatura debug (fallback local, nao publicavel). Ver docs/signing-keystore.md."
    )
  }

  signingConfigs {
    create("release") {
      storeFile = file(releaseKeystorePath)
      storePassword = releaseStorePassword
      keyAlias = releaseKeyAlias
      keyPassword = releaseKeyPassword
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
      signingConfig = if (hasReleaseSigning) {
        signingConfigs.getByName("release")
      } else if (hasDebugKeystore) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
    }
    debug {
      signingConfig = if (hasDebugKeystore) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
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
  // MediaPipe: bibliotecas nativas empacotadas e modelo .task sem compressão
  packaging {
    jniLibs { pickFirsts += "**/*.so" }
  }
  androidResources {
    noCompress += "task"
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
  // LLM offline no aparelho (MediaPipe LLM Inference, biblioteca empacotada no APK)
  implementation(libs.mediapipe.tasks.genai)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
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
  testImplementation(libs.org.json)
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
