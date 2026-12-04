package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApiNotAvailableException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val LOG_TAG = "GOOGLE_LOGIN"
private const val TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL =
    "com.google.android.libraries.identity.googleid.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL"

internal var authTestLogSink: ((level: Char, message: String) -> Unit)? = null

private fun safeLog(level: Char, message: String) {
    authTestLogSink?.invoke(level, message)
    try {
        when (level) {
            'I' -> Log.i(LOG_TAG, message)
            'W' -> Log.w(LOG_TAG, message)
            'E' -> Log.e(LOG_TAG, message)
            else -> Log.d(LOG_TAG, message)
        }
    } catch (_: RuntimeException) {
        // Pure JVM unit tests where android.util.Log is a stub
    }
}

/**
 * Outcome of an interactive or silent Google Sign-In flow.
 */
sealed interface GoogleAuthResult {
    data class Success(
        val uid: String,
        val email: String?,
        val displayName: String?
    ) : GoogleAuthResult

    data class Cancelled(
        val userMessage: String
    ) : GoogleAuthResult

    data class Error(
        val userMessage: String,
        val stage: String,
        val errorClass: String
    ) : GoogleAuthResult
}

/**
 * Lightweight user snapshot used to decouple Firebase Auth verification for unit testing.
 */
internal data class AuthenticatedUserSnapshot(
    val uid: String,
    val email: String?,
    val displayName: String?
)

/**
 * Lightweight wrapper around a Credential Manager result so token validation and error
 * classification can be unit-tested on the JVM without mocking Android Bundle.
 */
internal data class CredentialEnvelope(
    val type: String,
    val isCustomCredential: Boolean,
    val extractIdToken: () -> String
) {
    companion object {
        fun fromAndroidCredential(credential: Credential): CredentialEnvelope {
            return CredentialEnvelope(
                type = credential.type,
                isCustomCredential = credential is CustomCredential,
                extractIdToken = {
                    val custom = credential as? CustomCredential
                        ?: throw IllegalStateException("Tipo de credencial inesperado: ${credential.type}")
                    GoogleIdTokenCredential.createFrom(custom.data).idToken
                }
            )
        }
    }
}

/**
 * Injectable backend adapter so the full Google -> Credential Manager -> Firebase pipeline
 * can be verified deterministically in JVM tests without altering production Firebase.
 */
internal interface GoogleAuthBackend {
    fun currentUser(): AuthenticatedUserSnapshot?
    suspend fun signInWithGoogleIdToken(idToken: String): AuthenticatedUserSnapshot?
}

internal class FirebaseGoogleAuthBackend(
    private val firebaseAuth: FirebaseAuth = Firebase.auth
) : GoogleAuthBackend {
    override fun currentUser(): AuthenticatedUserSnapshot? {
        val user = firebaseAuth.currentUser ?: return null
        return AuthenticatedUserSnapshot(
            uid = user.uid,
            email = user.email,
            displayName = user.displayName
        )
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthenticatedUserSnapshot? {
        val credential: AuthCredential = GoogleAuthProvider.getCredential(idToken, null)
        val result = firebaseAuth.signInWithCredential(credential).await()
        val signedInUser = result.user ?: firebaseAuth.currentUser ?: return null
        return AuthenticatedUserSnapshot(
            uid = signedInUser.uid,
            email = signedInUser.email,
            displayName = signedInUser.displayName
        )
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Resolves and validates the Web OAuth Client ID generated at build time by the
 * Google Services Gradle plugin from app/google-services.json.
 */
internal fun resolveGoogleWebClientId(context: Context): String? {
    return try {
        val clientId = context.getString(R.string.default_web_client_id).trim()
        if (!isValidWebClientIdFormat(clientId)) {
            safeLog('E', "Web Client ID inválido ou malformado em default_web_client_id")
            null
        } else {
            clientId
        }
    } catch (e: Exception) {
        safeLog('E', "Falha ao ler R.string.default_web_client_id (${e.javaClass.simpleName})")
        null
    }
}

internal fun isValidWebClientIdFormat(clientId: String?): Boolean {
    val trimmed = clientId?.trim().orEmpty()
    return trimmed.length >= 20 && trimmed.contains("-") && !trimmed.contains(" ")
}

/**
 * Single-flight coordinator for Google Sign-In via Jetpack Credential Manager + Firebase Auth.
 * Guarantees no concurrent Credential Manager collisions, safe non-cancellable Firebase token
 * exchange, explicit error classification, and token-free diagnostic logging.
 */
internal object GoogleAuthCoordinator {
    private val interactiveInFlight = AtomicBoolean(false)
    @Volatile
    private var activeAutoSignInJob: Job? = null

    fun resetForTest() {
        interactiveInFlight.set(false)
        activeAutoSignInJob?.cancel()
        activeAutoSignInJob = null
        authTestLogSink = null
    }

    fun registerAutoSignInJob(job: Job) {
        activeAutoSignInJob = job
    }

    fun cancelPendingAutoSignIn() {
        val job = activeAutoSignInJob
        if (job != null && job.isActive) {
            safeLog('D', "cancelando auto-login silencioso em andamento para priorizar clique do usuário")
            job.cancel()
        }
        activeAutoSignInJob = null
    }

    fun tryAcquireInteractiveLock(): Boolean = interactiveInFlight.compareAndSet(false, true)

    fun releaseInteractiveLock() {
        interactiveInFlight.set(false)
    }

    suspend fun executeSignInPipeline(
        clientId: String?,
        requestCredential: suspend () -> CredentialEnvelope,
        backend: GoogleAuthBackend,
        isSilentAutoSignIn: Boolean = false
    ): GoogleAuthResult {
        // 1. Short-circuit if Firebase already has an active authenticated session
        backend.currentUser()?.let { existing ->
            safeLog('I', "usuário já autenticado (sessão ativa)")
            return GoogleAuthResult.Success(
                uid = existing.uid,
                email = existing.email,
                displayName = existing.displayName
            )
        }

        // 2. Validate Web Client ID before opening Credential Manager
        if (!isValidWebClientIdFormat(clientId)) {
            safeLog('E', "falha no estágio [oauth_config]: default_web_client_id ausente ou inválido")
            return GoogleAuthResult.Error(
                userMessage = "Configuração OAuth do Google ausente ou inválida (Web Client ID). Verifique o google-services.json e o Firebase Console.",
                stage = "oauth_config",
                errorClass = "MissingWebClientId"
            )
        }

        // 3. Open Credential Manager and receive credential
        val credential: CredentialEnvelope = try {
            safeLog(if (isSilentAutoSignIn) 'D' else 'I', "iniciando Credential Manager")
            requestCredential()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return classifyAuthException(
                stage = "credential_manager",
                throwable = e,
                isSilentAutoSignIn = isSilentAutoSignIn
            )
        }

        safeLog('I', "credencial recebida (tipo=${credential.type})")

        // 4. Validate credential type and extract Google ID Token
        val idToken: String = try {
            extractValidatedGoogleIdToken(credential)
        } catch (e: Exception) {
            return classifyAuthException(stage = "token_extraction", throwable = e)
        }

        safeLog('I', "Google ID Token recebido")

        // 5. Exchange Google ID Token with Firebase Authentication (NonCancellable so UI
        // recomposition or bottom-sheet dismissal cannot abort Firebase auth mid-flight)
        val authenticatedUser: AuthenticatedUserSnapshot? = try {
            safeLog('I', "iniciando Firebase Authentication")
            withContext(NonCancellable) {
                backend.signInWithGoogleIdToken(idToken)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return classifyAuthException(stage = "firebase_auth", throwable = e)
        }

        safeLog('I', "Firebase Authentication concluído")

        // 6. Verify FirebaseAuth.currentUser is non-null after signInWithCredential
        val verifiedUser = authenticatedUser ?: backend.currentUser()
        if (verifiedUser == null || verifiedUser.uid.isBlank()) {
            safeLog('E', "falha no estágio [firebase_verify]: FirebaseAuth.currentUser permaneceu nulo após signInWithCredential")
            return GoogleAuthResult.Error(
                userMessage = "O Firebase concluiu a chamada mas não retornou uma sessão de usuário válida. Tente novamente.",
                stage = "firebase_verify",
                errorClass = "NullFirebaseUser"
            )
        }

        safeLog('I', "usuário autenticado")
        return GoogleAuthResult.Success(
            uid = verifiedUser.uid,
            email = verifiedUser.email,
            displayName = verifiedUser.displayName
        )
    }

    internal fun extractValidatedGoogleIdToken(credential: CredentialEnvelope): String {
        if (!credential.isCustomCredential) {
            throw IllegalStateException("Tipo de credencial inesperado: ${credential.type}")
        }
        val isGoogleIdType = credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
            credential.type == TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
        if (!isGoogleIdType) {
            throw IllegalStateException("Credencial recebida não é um Google ID Token (${credential.type})")
        }
        val idToken = credential.extractIdToken().trim()
        if (idToken.isBlank()) {
            throw IllegalArgumentException("Google ID Token vazio")
        }
        return idToken
    }

    internal fun classifyAuthException(
        stage: String,
        throwable: Throwable,
        isSilentAutoSignIn: Boolean = false
    ): GoogleAuthResult {
        val errorClass = throwable.javaClass.simpleName
        val safeMsg = sanitizeErrorMessage(throwable.message)
        val lowerMsg = safeMsg.lowercase(Locale.US)

        // Distinguish true user dismissal from Play Services / SHA-1 / OAuth config failures
        // that credentials-play-services-auth sometimes surfaces inside GetCredentialCancellationException
        if (throwable is GetCredentialCancellationException) {
            val isConfigurationOrReauthFailure =
                lowerMsg.contains("reauth") ||
                    lowerMsg.contains("[16]") ||
                    lowerMsg.contains("developer") ||
                    lowerMsg.contains("10:") ||
                    lowerMsg.contains("sha") ||
                    lowerMsg.contains("blocked") ||
                    lowerMsg.contains("not whitelisted") ||
                    lowerMsg.contains("configuration") ||
                    lowerMsg.contains("client_id") ||
                    lowerMsg.contains("cannot find")

            if (isConfigurationOrReauthFailure) {
                safeLog(if (isSilentAutoSignIn) 'D' else 'E', "falha no estágio [$stage] ($errorClass): $safeMsg")
                return GoogleAuthResult.Error(
                    userMessage = "O Google recusou a autenticação deste APK (verifique se o SHA-1 e SHA-256 estão nas Configurações do Projeto do Firebase — não apenas no App Check — e com google-services.json atualizado). Detalhe: $safeMsg",
                    stage = stage,
                    errorClass = errorClass
                )
            }

            safeLog(if (isSilentAutoSignIn) 'D' else 'W', "fluxo cancelado pelo usuário no estágio [$stage] ($errorClass): $safeMsg")
            return GoogleAuthResult.Cancelled(
                userMessage = "Seleção de conta Google cancelada. Toque em Entrar com Google para tentar novamente."
            )
        }

        val logLevel = when {
            isSilentAutoSignIn && (
                throwable is NoCredentialException ||
                    throwable is GetCredentialUnsupportedException ||
                    throwable is GetCredentialProviderConfigurationException
                ) -> 'D'
            throwable is NoCredentialException -> 'W'
            else -> 'E'
        }
        safeLog(logLevel, "falha no estágio [$stage] ($errorClass): $safeMsg")

        val userMessage = when (throwable) {
            is NoCredentialException -> {
                if (lowerMsg.contains("cannot find a matching credential") || lowerMsg.contains("no credentials available")) {
                    "Nenhuma conta Google elegível encontrada neste aparelho. Verifique se há uma conta Google ativa nas Configurações do Android."
                } else {
                    "Nenhuma credencial Google disponível. Verifique sua conta Google no dispositivo e o SHA-1 configurado no Firebase."
                }
            }

            is GetCredentialProviderConfigurationException ->
                "Google Play Services ou Credential Manager não configurado/desatualizado neste dispositivo."

            is GetCredentialUnsupportedException ->
                "Este dispositivo não oferece suporte ao provedor Google Credential Manager."

            is GetCredentialInterruptedException ->
                "A autenticação Google foi interrompida temporariamente. Tente novamente."

            is GetCredentialCustomException -> {
                if (lowerMsg.contains("developer") || lowerMsg.contains("10") || lowerMsg.contains("sha")) {
                    "Erro de configuração OAuth/SHA-1 (DEVELOPER_ERROR). Confira a assinatura do APK e o Web Client ID no Firebase."
                } else {
                    "O provedor Google retornou um erro (${throwable.type}). Tente novamente."
                }
            }

            is GoogleIdTokenParsingException ->
                "Não foi possível ler o Google ID Token retornado pelo dispositivo. Tente novamente."

            is ApiException -> mapPlayServicesApiException(throwable.statusCode, safeMsg)

            is FirebaseNetworkException ->
                "Sem conexão com a internet para autenticar no Firebase. Verifique sua rede e tente novamente."

            is FirebaseApiNotAvailableException ->
                "Serviço Firebase Authentication indisponível neste dispositivo."

            is FirebaseAuthInvalidCredentialsException ->
                "Credencial Google recusada pelo Firebase (token expirado ou Web Client ID incompatível)."

            is FirebaseAuthInvalidUserException ->
                "Esta conta Google está desativada ou indisponível no Firebase Authentication."

            is FirebaseAuthException -> mapFirebaseAuthErrorCode(throwable.errorCode, safeMsg)

            is GetCredentialException -> {
                if (lowerMsg.contains("developer") || lowerMsg.contains("10") || lowerMsg.contains("reauth")) {
                    "Erro de configuração Google/SHA-1 ($errorClass). Verifique a chave de assinatura e o cliente OAuth no Firebase."
                } else if (lowerMsg.contains("network") || lowerMsg.contains("connection")) {
                    "Erro de rede ao conectar aos serviços do Google. Verifique sua internet."
                } else {
                    "Não foi possível concluir o login Google ($errorClass). Tente novamente."
                }
            }

            is IllegalArgumentException ->
                "Google ID Token ausente ou vazio retornado pelo dispositivo. Tente novamente."

            is IllegalStateException ->
                "Credencial incompatível retornada pelo seletor de contas. Tente novamente."

            else -> {
                when {
                    lowerMsg.contains("developer_error") || lowerMsg.contains("statuscode=10") ->
                        "Erro DEVELOPER_ERROR: verifique o SHA-1/SHA-256 do APK e o OAuth Client no Firebase Console."
                    lowerMsg.contains("network") || lowerMsg.contains("unable to resolve host") ->
                        "Erro de conexão durante o login Google. Verifique sua internet e tente novamente."
                    else ->
                        "Falha ao autenticar com o Google ($errorClass). Tente novamente."
                }
            }
        }

        return GoogleAuthResult.Error(
            userMessage = userMessage,
            stage = stage,
            errorClass = errorClass
        )
    }

    internal fun mapPlayServicesApiException(statusCode: Int, safeMsg: String): String = when (statusCode) {
        10 -> "Erro DEVELOPER_ERROR (código 10): o SHA-1/SHA-256 do APK ou o Web Client ID não está registrado nas Configurações do Projeto no Firebase/Google Cloud."
        7 -> "Erro de rede do Google Play Services (código 7). Verifique sua conexão com a internet."
        8 -> "Erro interno temporário do Google Play Services (código 8). Tente novamente em instantes."
        16 -> "Autenticação cancelada ou recusada pelo Google Play Services (código 16). Verifique o SHA-1 e a conta Google no aparelho."
        12500 -> "Falha no Google Sign-In (código 12500): verifique o SHA-1, nome do pacote e tela de consentimento OAuth no Google Cloud."
        12501 -> "Login Google cancelado (código 12501)."
        12502 -> "Já existe um login Google em andamento (código 12502). Aguarde um instante."
        else -> "Erro do Google Play Services (código $statusCode): ${safeMsg.ifBlank { "tente novamente." }}"
    }

    internal fun mapFirebaseAuthErrorCode(errorCode: String, safeMsg: String): String = when (errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "O provedor de login Google está desativado no Firebase Authentication. Ative-o no Firebase Console."
        "ERROR_APP_NOT_AUTHORIZED", "ERROR_INVALID_API_KEY" ->
            "Este aplicativo não está autorizado no Firebase (verifique google-services.json, package name e API Key)."
        "ERROR_USER_DISABLED" ->
            "Esta conta de usuário foi desativada no Firebase Authentication."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Erro de rede ao falar com o Firebase Authentication. Verifique sua internet."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "Já existe uma conta cadastrada com este e-mail usando outro método de login."
        "ERROR_INVALID_CREDENTIAL" ->
            "Credencial Google inválida ou expirada ao autenticar no Firebase."
        else ->
            "Erro do Firebase Authentication ($errorCode). ${safeMsg.ifBlank { "Tente novamente." }}"
    }

    /**
     * Strips any accidental JWT-like segments so logs never leak tokens or secrets.
     */
    private fun sanitizeErrorMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return "sem detalhes adicionais"
        return raw
            .replace(Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"), "[REDACTED_TOKEN]")
            .replace(Regex("AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_KEY]")
            .take(180)
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    val backend = FirebaseGoogleAuthBackend()
    if (backend.currentUser() != null) {
        safeLog('I', "auto-login: sessão Firebase já restaurada")
        onAuthSuccess()
        return
    }
    val clientId = resolveGoogleWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    val activityContext = context.findActivity() ?: context
    val hostScope = (activityContext as? ComponentActivity)?.lifecycleScope ?: scope

    val job = hostScope.launch {
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = clientId,
            requestCredential = {
                CredentialEnvelope.fromAndroidCredential(
                    credentialManager.getCredential(activityContext, request).credential
                )
            },
            backend = backend,
            isSilentAutoSignIn = true
        )
        withContext(Dispatchers.Main.immediate) {
            when (result) {
                is GoogleAuthResult.Success -> onAuthSuccess()
                is GoogleAuthResult.Cancelled,
                is GoogleAuthResult.Error -> {
                    safeLog('D', "auto-login silencioso não aplicável; mantendo modo visitante")
                    onUnauthenticated()
                }
            }
        }
    }
    GoogleAuthCoordinator.registerAutoSignInJob(job)
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String) -> Unit
) {
    safeLog('I', "botão acionado")

    val backend = FirebaseGoogleAuthBackend()
    if (backend.currentUser() != null) {
        safeLog('I', "usuário já autenticado; pulando seletor de contas")
        onAuthSuccess()
        return
    }

    // Cancel any silent startup auto-sign-in so it cannot collide with user tap
    GoogleAuthCoordinator.cancelPendingAutoSignIn()

    if (!GoogleAuthCoordinator.tryAcquireInteractiveLock()) {
        safeLog('W', "clique ignorado: autenticação Google já está em andamento")
        return
    }

    val activity = context.findActivity()
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
        GoogleAuthCoordinator.releaseInteractiveLock()
        safeLog('E', "falha no estágio [activity_check]: Activity indisponível ou finalizada")
        onAuthError("Atividade indisponível para abrir o seletor de contas Google. Reabra a tela e tente novamente.")
        return
    }

    val clientId = resolveGoogleWebClientId(activity)
    if (clientId == null) {
        GoogleAuthCoordinator.releaseInteractiveLock()
        onAuthError("Configuração Google Sign-In ausente (default_web_client_id). Verifique o google-services.json.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    // Use Activity lifecycleScope when available so BottomSheet dismissal or recomposition
    // cannot cancel the Credential Manager -> Firebase signInWithCredential exchange
    val executionScope = (activity as? ComponentActivity)?.lifecycleScope ?: scope

    executionScope.launch {
        try {
            val result = GoogleAuthCoordinator.executeSignInPipeline(
                clientId = clientId,
                requestCredential = {
                    CredentialEnvelope.fromAndroidCredential(
                        credentialManager.getCredential(activity, request).credential
                    )
                },
                backend = backend
            )
            withContext(Dispatchers.Main.immediate) {
                when (result) {
                    is GoogleAuthResult.Success -> onAuthSuccess()
                    is GoogleAuthResult.Cancelled -> onAuthCancelled(result.userMessage)
                    is GoogleAuthResult.Error -> onAuthError(result.userMessage)
                }
            }
        } catch (e: CancellationException) {
            safeLog('W', "fluxo interrompido pelo ciclo de vida (${e.javaClass.simpleName})")
            throw e
        } finally {
            GoogleAuthCoordinator.releaseInteractiveLock()
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                safeLog('W', "falha ao limpar estado do Credential Manager (${e.javaClass.simpleName})")
            } finally {
                Firebase.auth.signOut()
                safeLog('I', "logout concluído")
                withContext(Dispatchers.Main.immediate) {
                    onSignOutComplete()
                }
            }
        }
    }
}
