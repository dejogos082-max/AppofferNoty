plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "online.cysmk.buildmonitor"
    compileSdk = 36
    defaultConfig { applicationId = "online.cysmk.buildmonitor"; minSdk = 26; targetSdk = 35; versionCode = 4; versionName = "1.2.1" }

    signingConfigs {
        create("release") {
            val storePath = System.getenv("MK_RELEASE_STORE_FILE")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                storePassword = System.getenv("MK_RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("MK_RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("MK_RELEASE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    // Keep Java and Kotlin bytecode targets aligned for the CI build.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
}
