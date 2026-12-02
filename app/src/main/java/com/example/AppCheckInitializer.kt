package com.example

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.core.model.AppCheckStatusInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// User-managed App Check settings stored synchronously in SharedPreferences
private const val USER_APPCHECK_PREFS = "mk_appcheck_user_prefs"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val KEY_PREFER_PLAY_INTEGRITY = "prefer_play_integrity_on_device"

data class AppCheckDiagnostics(
    val activeProviderName: String,
    val isInitialized: Boolean,
    val isDebugBuild: Boolean,
    val isPhysicalDevice: Boolean,
    val preferPlayIntegrityOnDevice: Boolean,
    val hasCustomDebugToken: Boolean,
    val currentStoredDebugSecret: String,
    val packageName: String
)

sealed interface AppCheckTokenTestResult {
    data class Valid(
        val expiresAtMillis: Long,
        val tokenPreview: String
    ) : AppCheckTokenTestResult

    data class Invalid(
        val message: String,
        val isTokenInvalidError: Boolean
    ) : AppCheckTokenTestResult
}

/**
 * Heuristic check for Android Emulators vs Physical Android phones.
 * Used so debug APKs installed via GitHub Actions onto a physical phone automatically use
 * Play Integrity (or a user-registered debug token) instead of an unregistered random UUID.
 */
fun isRunningOnAndroidEmulator(): Boolean {
    val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
    val model = Build.MODEL.orEmpty().lowercase()
    val product = Build.PRODUCT.orEmpty().lowercase()
    val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
    val brand = Build.BRAND.orEmpty().lowercase()
    val device = Build.DEVICE.orEmpty().lowercase()
    val hardware = Build.HARDWARE.orEmpty().lowercase()

    return fingerprint.startsWith("generic") ||
        fingerprint.startsWith("unknown") ||
        fingerprint.contains("emulator") ||
        fingerprint.contains("sdk_gphone") ||
        model.contains("google_sdk") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        manufacturer.contains("genymotion") ||
        (brand.startsWith("generic") && device.startsWith("generic")) ||
        product.contains("sdk_gphone") ||
        product.contains("sdk_x86") ||
        product.contains("vbox86p") ||
        product.contains("emulator") ||
        hardware.contains("goldfish") ||
        hardware.contains("ranchu")
}

private fun writeFirebaseDebugSecretSync(context: Context, token: String) {
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    // CRITICAL: Use synchronous commit() so the secret is stored
    // before DebugAppCheckProviderFactory initializes.
    prefs.edit()
        .putString(DEBUG_SECRET_KEY, token.trim())
        .commit()
}

private fun readFirebaseDebugSecret(context: Context): String {
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, "").orEmpty()
    } catch (_: Exception) {
        ""
    }
}

/**
 * Ensures there is a deterministic debug UUID stored for the device so the user can copy
 * and register it inside Firebase Console -> App Check -> Manage debug tokens.
 */
fun ensureAndReadDeviceDebugSecret(context: Context): String {
    val existing = readFirebaseDebugSecret(context)
    if (existing.isNotBlank()) return existing
    val generated = UUID.randomUUID().toString()
    runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        writeFirebaseDebugSecretSync(context, generated)
    }
    return generated
}

fun readAppCheckDiagnostics(context: Context): AppCheckDiagnostics {
    val userPrefs = context.getSharedPreferences(USER_APPCHECK_PREFS, Context.MODE_PRIVATE)
    val customToken = userPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, "").orEmpty().trim()
    val preferPlayIntegrity = userPrefs.getBoolean(KEY_PREFER_PLAY_INTEGRITY, true)
    val status = LumeOfertasApp.appCheckStatus.value
    val storedSecret = readFirebaseDebugSecret(context)
    return AppCheckDiagnostics(
        activeProviderName = status.providerName,
        isInitialized = status.initialized,
        isDebugBuild = BuildConfig.DEBUG,
        isPhysicalDevice = !isRunningOnAndroidEmulator(),
        preferPlayIntegrityOnDevice = preferPlayIntegrity,
        hasCustomDebugToken = customToken.isNotBlank(),
        currentStoredDebugSecret = storedSecret,
        packageName = context.packageName
    )
}

/**
 * Saves a registered Firebase Console debug token synchronously (.commit()) and switches
 * App Check immediately to DebugAppCheckProviderFactory so Gemini works without reinstall.
 */
fun saveCustomAppCheckDebugToken(context: Context, rawToken: String): Boolean {
    val clean = rawToken.trim()
    if (clean.length < 8) return false
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val userPrefs = context.getSharedPreferences(USER_APPCHECK_PREFS, Context.MODE_PRIVATE)
        userPrefs.edit()
            .putString(KEY_CUSTOM_DEBUG_TOKEN, clean)
            .commit()
        writeFirebaseDebugSecretSync(context, clean)
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        LumeOfertasApp.updateAppCheckStatus(
            AppCheckStatusInfo(
                providerName = "Debug Token Registrado (Configurações)",
                isDebugProvider = true,
                initialized = true
            )
        )
        true
    } catch (e: Exception) {
        Log.e(TAG, "Failed saving custom App Check debug token", e)
        false
    }
}

/**
 * Clears the custom debug token and re-applies the automatic provider (Play Integrity on phone).
 */
fun clearCustomAppCheckDebugToken(context: Context) {
    val userPrefs = context.getSharedPreferences(USER_APPCHECK_PREFS, Context.MODE_PRIVATE)
    userPrefs.edit().remove(KEY_CUSTOM_DEBUG_TOKEN).commit()
    configureAppCheck(context, intent = null)
}

/**
 * Updates whether debug builds on physical Android phones prefer Play Integrity over Debug Provider.
 */
fun setPreferPlayIntegrityOnDevice(context: Context, enabled: Boolean) {
    val userPrefs = context.getSharedPreferences(USER_APPCHECK_PREFS, Context.MODE_PRIVATE)
    userPrefs.edit().putBoolean(KEY_PREFER_PLAY_INTEGRITY, enabled).commit()
    configureAppCheck(context, intent = null)
}

/**
 * Runs a real live App Check token fetch (`getAppCheckToken(forceRefresh)`) to verify
 * that Firebase accepts this device's attestation or debug token.
 */
suspend fun verifyAppCheckTokenLive(forceRefresh: Boolean = true): AppCheckTokenTestResult =
    suspendCancellableCoroutine { cont ->
        try {
            FirebaseAppCheck.getInstance()
                .getAppCheckToken(forceRefresh)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val preview = if (result.token.length > 16) {
                        "${result.token.take(8)}…${result.token.takeLast(6)}"
                    } else {
                        "token-ativo"
                    }
                    cont.resume(
                        AppCheckTokenTestResult.Valid(
                            expiresAtMillis = result.expireTimeMillis,
                            tokenPreview = preview
                        )
                    )
                }
                .addOnFailureListener { err ->
                    if (!cont.isActive) return@addOnFailureListener
                    val msg = err.localizedMessage.orEmpty()
                    val isInvalid = msg.contains("invalid", ignoreCase = true) ||
                        msg.contains("403", ignoreCase = true) ||
                        msg.contains("attestation", ignoreCase = true) ||
                        msg.contains("app check", ignoreCase = true)
                    cont.resume(
                        AppCheckTokenTestResult.Invalid(
                            message = msg.ifBlank { err.javaClass.simpleName },
                            isTokenInvalidError = isInvalid
                        )
                    )
                }
        } catch (e: Exception) {
            if (cont.isActive) {
                cont.resume(
                    AppCheckTokenTestResult.Invalid(
                        message = e.localizedMessage ?: e.javaClass.simpleName,
                        isTokenInvalidError = true
                    )
                )
            }
        }
    }

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase AI Logic call.
 * Must be invoked inside MainActivity.onCreate() with the launch Intent.
 *
 * Strategy:
 * 1. If launch Intent supplies `FIREBASE_APPCHECK_DEBUG_TOKEN` (AI Studio harness) → write with
 *    synchronous `.commit()` and install `DebugAppCheckProviderFactory`.
 * 2. If user saved a registered custom Debug Token in Settings → write with `.commit()` and
 *    install `DebugAppCheckProviderFactory`.
 * 3. On a physical Android phone running a Debug APK without a debug token → automatically install
 *    `PlayIntegrityAppCheckProviderFactory` (if enabled, default true) to prevent "App Check token invalid".
 * 4. On an emulator running a Debug APK without Intent extra → install `DebugAppCheckProviderFactory`.
 * 5. On Release builds → install `RecaptchaAppCheckProviderFactory` if `recaptcha_site_key` is set,
 *    otherwise fall back to `PlayIntegrityAppCheckProviderFactory`.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val userPrefs = context.getSharedPreferences(USER_APPCHECK_PREFS, Context.MODE_PRIVATE)
        val savedCustomToken = userPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, "").orEmpty().trim()
        val preferPlayIntegrityOnDevice = userPrefs.getBoolean(KEY_PREFER_PLAY_INTEGRITY, true)
        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA).orEmpty().trim()
        val isPhysicalDevice = !isRunningOnAndroidEmulator()

        if (BuildConfig.DEBUG) {
            when {
                intentDebugToken.isNotBlank() -> {
                    writeFirebaseDebugSecretSync(context, intentDebugToken)
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    LumeOfertasApp.updateAppCheckStatus(
                        AppCheckStatusInfo(
                            providerName = "Debug Provider (AI Studio Token)",
                            isDebugProvider = true,
                            initialized = true
                        )
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed via launch Intent token.")
                }

                savedCustomToken.isNotBlank() -> {
                    writeFirebaseDebugSecretSync(context, savedCustomToken)
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    LumeOfertasApp.updateAppCheckStatus(
                        AppCheckStatusInfo(
                            providerName = "Debug Token Registrado (Configurações)",
                            isDebugProvider = true,
                            initialized = true
                        )
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed via saved custom debug token.")
                }

                isPhysicalDevice && preferPlayIntegrityOnDevice -> {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        PlayIntegrityAppCheckProviderFactory.getInstance()
                    )
                    LumeOfertasApp.updateAppCheckStatus(
                        AppCheckStatusInfo(
                            providerName = "Play Integrity (Celular Físico)",
                            isDebugProvider = false,
                            initialized = true
                        )
                    )
                    Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed on physical device.")
                }

                else -> {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    LumeOfertasApp.updateAppCheckStatus(
                        AppCheckStatusInfo(
                            providerName = if (isPhysicalDevice) {
                                "Debug Provider (Token Local no Celular)"
                            } else {
                                "Debug Provider (Emulador)"
                            },
                            isDebugProvider = true,
                            initialized = true
                        )
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed.")
                }
            }
        } else {
            // Release build: prefer reCAPTCHA site key if configured, otherwise Play Integrity
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            val siteKey = if (resId != 0) context.getString(resId).trim() else ""
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                LumeOfertasApp.updateAppCheckStatus(
                    AppCheckStatusInfo(
                        providerName = "reCAPTCHA Enterprise (Produção)",
                        isDebugProvider = false,
                        initialized = true
                    )
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
                LumeOfertasApp.updateAppCheckStatus(
                    AppCheckStatusInfo(
                        providerName = "Play Integrity (Produção)",
                        isDebugProvider = false,
                        initialized = true
                    )
                )
                Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed (Release fallback).")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        LumeOfertasApp.updateAppCheckStatus(
            AppCheckStatusInfo(
                providerName = "Erro App Check (${e.javaClass.simpleName})",
                isDebugProvider = BuildConfig.DEBUG,
                initialized = false
            )
        )
    }
}
