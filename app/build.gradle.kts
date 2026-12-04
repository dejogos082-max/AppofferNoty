plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  alias(libs.plugins.hilt.android)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.frontmk.appoffer"
    minSdk = 24
    targetSdk = 36
    versionCode = 5
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Public client-side Ads SDK identifiers (non-secret; testMode is driven by BuildConfig.DEBUG)
    buildConfigField("String", "FRONTMK_AD_PROJECT_ID", "\"cdea3df7-d716-46ba-a00c-e2c3aed5a0a2\"")
    buildConfigField("String", "FRONTMK_AD_GAME_ID", "\"6238657\"")
    buildConfigField("String", "FRONTMK_AD_BANNER_ID", "\"Banner_Android\"")
    buildConfigField("String", "FRONTMK_AD_INTERSTITIAL_ID", "\"Interstitial_Android\"")
    buildConfigField("String", "FRONTMK_AD_REWARDED_ID", "\"Rewarded_Android\"")
  }

  // Conditionally wire C++ NDK/CMake native build when NDK & CMake are installed in ANDROID_SDK_ROOT
  val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
  if (sdkRoot != null && file("$sdkRoot/ndk").exists() && file("$sdkRoot/cmake").exists()) {
    externalNativeBuild {
      cmake {
        path = file("src/main/cpp/CMakeLists.txt")
      }
    }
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
      isMinifyEnabled = true
      isShrinkResources = true
      ndk {
        debugSymbolLevel = "FULL"
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      // Release bundle is intentionally unsigned in CI. Attach a release
      // signing config only when explicit credentials and the keystore exist.
      val releaseKeystore = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      if (System.getenv("STORE_PASSWORD") != null &&
          System.getenv("KEY_PASSWORD") != null &&
          file(releaseKeystore).exists()
      ) {
        signingConfig = signingConfigs.getByName("release")
      } else {
        signingConfig = null
      }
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

// Fail early in Android Studio and CI if any Firebase config other than the
// single committed app/google-services.json is present or selected.
val verifySingleFirebaseConfig by tasks.registering {
  val configFile = layout.projectDirectory.file("google-services.json")
  val rootDirFile = rootProject.projectDir
  inputs.file(configFile)

  doLast {
    require(configFile.asFile.isFile) {
      "Missing app/google-services.json. This is the only supported Firebase configuration."
    }

    @Suppress("UNCHECKED_CAST")
    val config = groovy.json.JsonSlurper().parse(configFile.asFile) as Map<String, Any?>
    val projectInfo = config["project_info"] as? Map<*, *>
      ?: error("Firebase project_info is missing")
    require(projectInfo["project_id"] == "appatualizacao-7216a") {
      "Unexpected Firebase project_id. Use the committed FrontMK Offers Firebase JSON."
    }

    val clients = config["client"] as? List<*> ?: error("Firebase client list is missing")
    val matchingClients = clients.filterIsInstance<Map<*, *>>().filter { client ->
      val clientInfo = client["client_info"] as? Map<*, *>
      val androidInfo = clientInfo?.get("android_client_info") as? Map<*, *>
      androidInfo?.get("package_name") == "com.frontmk.appoffer"
    }
    require(matchingClients.size == 1) {
      "Expected exactly one Firebase client for com.frontmk.appoffer; found ${matchingClients.size}"
    }

    val appClient = matchingClients.single()
    val clientInfo = appClient["client_info"] as? Map<*, *>
    val mobileAppId = clientInfo?.get("mobilesdk_app_id") as? String
    require(!mobileAppId.isNullOrBlank()) {
      "Firebase mobilesdk_app_id is missing for com.frontmk.appoffer"
    }
    val apiKeys = appClient["api_key"] as? List<*>
    val apiKey = (apiKeys?.firstOrNull() as? Map<*, *>)?.get("current_key") as? String
    require(!apiKey.isNullOrBlank()) {
      "Firebase API key is missing for com.frontmk.appoffer"
    }

    val excludedDirs = setOf("build", ".git", ".gradle")
    val configs = rootDirFile
      .walkTopDown()
      .onEnter { dir -> dir.name !in excludedDirs }
      .filter { it.isFile && it.name == "google-services.json" }
      .toList()
    require(configs.size == 1 && configs.single().canonicalFile == configFile.asFile.canonicalFile) {
      "Only app/google-services.json may exist as a Firebase config. Found: ${configs.joinToString()}"
    }

    logger.lifecycle("Firebase config verified: app/google-services.json -> com.frontmk.appoffer")
  }
}

tasks.named("preBuild") {
  dependsOn(verifySingleFirebaseConfig)
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.addAll(
    listOf(
      "FIREBASE_APPCHECK_DEBUG_TOKEN",
      "CLOUDFLARE_API_TOKEN",
      "R2_ACCOUNT_ID",
      "R2_BUCKET_NAME",
      "R2_ENDPOINT",
      "R2_REGION",
      "R2_MEDIA_WORKER_TOKEN"
    )
  )
}


// Align kotlin-metadata-jvm with the project Kotlin version so Hilt's annotation processor reads 2.4 metadata.
configurations.configureEach {
  resolutionStrategy {
    force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
  }
}

// Unused dependencies are commented out to keep APK size and build times optimized.
dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:database"))
  implementation(project(":core:designsystem"))
  implementation(project(":domain"))
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.browser)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material3.adaptive)
  implementation(libs.androidx.compose.material3.adaptive.layout)
  implementation(libs.androidx.compose.material3.adaptive.navigation)
  implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.hilt.navigation.compose)
  implementation(libs.androidx.hilt.work)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.paging.runtime)
  implementation(libs.androidx.paging.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.paging)
  implementation(libs.androidx.startup.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.converter.kotlinx.serialization)
  // implementation(libs.firebase.ai) // Removido: MK Intelligence usa exclusivamente Cloudflare Workers AI
  implementation(libs.firebase.config)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.firebase.appcheck.playintegrity)
  implementation(libs.hilt.android)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  implementation(libs.mlkit.subject.segmentation)
  implementation(libs.frontmk.ads.sdk)
  // implementation(libs.litertlm.android) // Removido: MK Intelligence usa exclusivamente Cloudflare Workers AI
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
  "ksp"(libs.androidx.hilt.compiler)
  "ksp"(libs.hilt.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
