plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "online.cysmk.buildmonitor"
    compileSdk = 36
    defaultConfig { applicationId = "online.cysmk.buildmonitor"; minSdk = 26; targetSdk = 35; versionCode = 2; versionName = "1.1" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("com.android.tools.build:apksig:8.10.1")
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.80")
}
