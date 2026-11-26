package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val EMAIL_LOG_TAG = "EMAIL_AUTH"
private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

internal var emailAuthTestLogSink: ((level: Char, message: String) -> Unit)? = null

private fun safeEmailLog(level: Char, message: String) {
    emailAuthTestLogSink?.invoke(level, message)
    try {
        when (level) {
            'I' -> Log.i(EMAIL_LOG_TAG, message)
            'W' -> Log.w(EMAIL_LOG_TAG, message)
            'E' -> Log.e(EMAIL_LOG_TAG, message)
            else -> Log.d(EMAIL_LOG_TAG, message)
        }
    } catch (_: RuntimeException) {
        // Pure JVM unit tests where android.util.Log is a stub
    }
}

sealed interface EmailAuthResult {
    data class Success(
        val uid: String,
        val email: String?,
        val displayName: String?
    ) : EmailAuthResult

    data class Error(
        val userMessage: String,
        val errorClass: String
    ) : EmailAuthResult
}

sealed interface PasswordResetResult {
    data class Success(val userMessage: String) : PasswordResetResult
    data class Error(val userMessage: String) : PasswordResetResult
}

internal interface EmailAuthBackend {
    fun currentUser(): AuthenticatedUserSnapshot?
    suspend fun signInWithEmail(email: String, password: String): AuthenticatedUserSnapshot?
    suspend fun createAccountWithEmail(
        displayName: String,
        email: String,
        password: String
    ): AuthenticatedUserSnapshot?
    suspend fun sendPasswordResetEmail(email: String)
}

internal class FirebaseEmailAuthBackend(
    private val firebaseAuth: FirebaseAuth = Firebase.auth
) : EmailAuthBackend {
    override fun currentUser(): AuthenticatedUserSnapshot? {
        val user = firebaseAuth.currentUser ?: return null
        return AuthenticatedUserSnapshot(
            uid = user.uid,
            email = user.email,
            displayName = user.displayName
        )
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthenticatedUserSnapshot? {
        val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()
        val user = result.user ?: firebaseAuth.currentUser ?: return null
        return AuthenticatedUserSnapshot(
            uid = user.uid,
            email = user.email,
            displayName = user.displayName
        )
    }

    override suspend fun createAccountWithEmail(
        displayName: String,
        email: String,
        password: String
    ): AuthenticatedUserSnapshot? {
        val result = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
        val user = result.user ?: firebaseAuth.currentUser ?: return null
        val trimmedName = displayName.trim().take(100)
        if (trimmedName.isNotBlank()) {
            try {
                user.updateProfile(
                    userProfileChangeRequest {
                        this.displayName = trimmedName
                    }
                ).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                safeEmailLog('W', "conta criada, mas falha ao atualizar nome do perfil (${e.javaClass.simpleName})")
            }
        }
        return AuthenticatedUserSnapshot(
            uid = user.uid,
            email = user.email ?: email,
            displayName = user.displayName?.takeIf { it.isNotBlank() } ?: trimmedName.ifBlank { null }
        )
    }

    override suspend fun sendPasswordResetEmail(email: String) {
        firebaseAuth.sendPasswordResetEmail(email).await()
    }
}

internal object EmailAuthValidator {
    fun validateEmail(rawEmail: String): String? {
        val email = rawEmail.trim()
        if (email.isBlank()) return "Informe seu e-mail."
        if (email.length > 200 || !EMAIL_REGEX.matches(email)) {
            return "Informe um endereço de e-mail válido."
        }
        return null
    }

    fun validateSignIn(rawEmail: String, password: String): String? {
        validateEmail(rawEmail)?.let { return it }
        if (password.isBlank()) return "Informe sua senha."
        if (password.length < 6) return "A senha deve ter pelo menos 6 caracteres."
        return null
    }

    fun validateSignUp(
        rawName: String,
        rawEmail: String,
        password: String,
        confirmPassword: String
    ): String? {
        val name = rawName.trim()
        if (name.length < 2) return "Informe seu nome (mínimo de 2 caracteres)."
        if (name.length > 100) return "O nome deve ter no máximo 100 caracteres."
        validateEmail(rawEmail)?.let { return it }
        if (password.length < 6) return "A senha deve ter pelo menos 6 caracteres."
        if (password.length > 128) return "A senha excede o tamanho máximo permitido."
        if (password != confirmPassword) return "As senhas informadas não conferem."
        return null
    }
}

internal object EmailAuthCoordinator {
    suspend fun executeSignIn(
        rawEmail: String,
        password: String,
        backend: EmailAuthBackend
    ): EmailAuthResult {
        backend.currentUser()?.let { existing ->
            safeEmailLog('I', "sessão já ativa no Firebase")
            return EmailAuthResult.Success(existing.uid, existing.email, existing.displayName)
        }

        EmailAuthValidator.validateSignIn(rawEmail, password)?.let { validationError ->
            return EmailAuthResult.Error(validationError, "ValidationError")
        }

        val normalizedEmail = rawEmail.trim()
        val user = try {
            safeEmailLog('I', "iniciando login com e-mail e senha")
            withContext(NonCancellable) {
                backend.signInWithEmail(normalizedEmail, password)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return classifyEmailAuthException("sign_in", e)
        }

        val verified = user ?: backend.currentUser()
        if (verified == null || verified.uid.isBlank()) {
            safeEmailLog('E', "login concluído mas currentUser permaneceu nulo")
            return EmailAuthResult.Error(
                userMessage = "Não foi possível confirmar sua sessão no Firebase. Tente novamente.",
                errorClass = "NullFirebaseUser"
            )
        }

        safeEmailLog('I', "login com e-mail concluído")
        return EmailAuthResult.Success(verified.uid, verified.email, verified.displayName)
    }

    suspend fun executeSignUp(
        rawName: String,
        rawEmail: String,
        password: String,
        confirmPassword: String,
        backend: EmailAuthBackend
    ): EmailAuthResult {
        EmailAuthValidator.validateSignUp(rawName, rawEmail, password, confirmPassword)?.let { validationError ->
            return EmailAuthResult.Error(validationError, "ValidationError")
        }

        val normalizedName = rawName.trim()
        val normalizedEmail = rawEmail.trim()
        val user = try {
            safeEmailLog('I', "criando nova conta com e-mail e senha")
            withContext(NonCancellable) {
                backend.createAccountWithEmail(normalizedName, normalizedEmail, password)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return classifyEmailAuthException("sign_up", e)
        }

        val verified = user ?: backend.currentUser()
        if (verified == null || verified.uid.isBlank()) {
            safeEmailLog('E', "criação de conta concluída mas currentUser permaneceu nulo")
            return EmailAuthResult.Error(
                userMessage = "A conta foi processada, mas a sessão não foi iniciada. Tente entrar com seu e-mail e senha.",
                errorClass = "NullFirebaseUser"
            )
        }

        safeEmailLog('I', "conta criada e autenticada com sucesso")
        return EmailAuthResult.Success(verified.uid, verified.email, verified.displayName)
    }

    suspend fun executePasswordReset(
        rawEmail: String,
        backend: EmailAuthBackend
    ): PasswordResetResult {
        EmailAuthValidator.validateEmail(rawEmail)?.let { validationError ->
            return PasswordResetResult.Error(validationError)
        }
        val normalizedEmail = rawEmail.trim()
        return try {
            safeEmailLog('I', "solicitando redefinição de senha")
            withContext(NonCancellable) {
                backend.sendPasswordResetEmail(normalizedEmail)
            }
            PasswordResetResult.Success(
                "Se houver uma conta cadastrada com este e-mail, enviamos um link de redefinição de senha."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = classifyEmailAuthException("password_reset", e)
            PasswordResetResult.Error(mapped.userMessage)
        }
    }

    internal fun classifyEmailAuthException(stage: String, throwable: Throwable): EmailAuthResult.Error {
        val errorClass = throwable.javaClass.simpleName
        safeEmailLog('E', "falha em [$stage] ($errorClass)")

        val userMessage = when (throwable) {
            is FirebaseAuthWeakPasswordException ->
                "Senha muito fraca. Escolha uma senha com pelo menos 6 caracteres."

            is FirebaseAuthUserCollisionException ->
                "Já existe uma conta cadastrada com este e-mail. Tente entrar ou usar o login com Google."

            is FirebaseAuthInvalidCredentialsException ->
                "E-mail ou senha incorretos. Verifique os dados informados e tente novamente."

            is FirebaseAuthInvalidUserException ->
                "Conta não encontrada ou desativada. Verifique o e-mail ou crie uma nova conta."

            is FirebaseNetworkException ->
                "Sem conexão com a internet. Verifique sua rede e tente novamente."

            is FirebaseTooManyRequestsException ->
                "Muitas tentativas seguidas. Aguarde alguns instantes antes de tentar novamente."

            is FirebaseAuthException -> mapEmailFirebaseErrorCode(throwable.errorCode)

            else -> {
                val lower = throwable.message.orEmpty().lowercase()
                when {
                    lower.contains("network") || lower.contains("unable to resolve host") ->
                        "Erro de conexão com a internet. Verifique sua rede e tente novamente."
                    else ->
                        "Não foi possível concluir a autenticação ($errorClass). Tente novamente."
                }
            }
        }

        return EmailAuthResult.Error(userMessage = userMessage, errorClass = errorClass)
    }

    internal fun mapEmailFirebaseErrorCode(errorCode: String): String = when (errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "O login por E-mail e Senha ainda está desativado no Firebase Authentication. Ative o provedor 'E-mail/senha' no Firebase Console."
        "ERROR_INVALID_EMAIL" ->
            "O endereço de e-mail informado não é válido."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
            "E-mail ou senha incorretos. Confira seus dados e tente novamente."
        "ERROR_USER_NOT_FOUND" ->
            "Nenhuma conta encontrada com este e-mail. Crie uma conta para continuar."
        "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "Este e-mail já está em uso. Entre na sua conta existente ou use o login com Google."
        "ERROR_WEAK_PASSWORD" ->
            "Senha muito fraca. Use pelo menos 6 caracteres."
        "ERROR_USER_DISABLED" ->
            "Esta conta foi desativada no Firebase Authentication."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Muitas tentativas consecutivas. Aguarde alguns minutos e tente novamente."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            "Erro de rede ao conectar ao Firebase. Verifique sua internet."
        else ->
            "Erro de autenticação ($errorCode). Tente novamente."
    }
}

private fun Context.findHostActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

fun onEmailSignInSubmitted(
    context: Context,
    scope: CoroutineScope,
    email: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    GoogleAuthCoordinator.cancelPendingAutoSignIn()
    if (!GoogleAuthCoordinator.tryAcquireInteractiveLock()) {
        safeEmailLog('W', "login ignorado: já existe uma autenticação em andamento")
        return
    }

    val hostScope = (context.findHostActivity() as? ComponentActivity)?.lifecycleScope ?: scope
    val backend = FirebaseEmailAuthBackend()

    hostScope.launch {
        try {
            val result = EmailAuthCoordinator.executeSignIn(
                rawEmail = email,
                password = password,
                backend = backend
            )
            withContext(Dispatchers.Main.immediate) {
                when (result) {
                    is EmailAuthResult.Success -> onAuthSuccess()
                    is EmailAuthResult.Error -> onAuthError(result.userMessage)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            GoogleAuthCoordinator.releaseInteractiveLock()
        }
    }
}

fun onEmailSignUpSubmitted(
    context: Context,
    scope: CoroutineScope,
    displayName: String,
    email: String,
    password: String,
    confirmPassword: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    GoogleAuthCoordinator.cancelPendingAutoSignIn()
    if (!GoogleAuthCoordinator.tryAcquireInteractiveLock()) {
        safeEmailLog('W', "cadastro ignorado: já existe uma autenticação em andamento")
        return
    }

    val hostScope = (context.findHostActivity() as? ComponentActivity)?.lifecycleScope ?: scope
    val backend = FirebaseEmailAuthBackend()

    hostScope.launch {
        try {
            val result = EmailAuthCoordinator.executeSignUp(
                rawName = displayName,
                rawEmail = email,
                password = password,
                confirmPassword = confirmPassword,
                backend = backend
            )
            withContext(Dispatchers.Main.immediate) {
                when (result) {
                    is EmailAuthResult.Success -> onAuthSuccess()
                    is EmailAuthResult.Error -> onAuthError(result.userMessage)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            GoogleAuthCoordinator.releaseInteractiveLock()
        }
    }
}

fun onPasswordResetRequested(
    context: Context,
    scope: CoroutineScope,
    email: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val hostScope = (context.findHostActivity() as? ComponentActivity)?.lifecycleScope ?: scope
    val backend = FirebaseEmailAuthBackend()

    hostScope.launch {
        val result = EmailAuthCoordinator.executePasswordReset(
            rawEmail = email,
            backend = backend
        )
        withContext(Dispatchers.Main.immediate) {
            when (result) {
                is PasswordResetResult.Success -> onSuccess(result.userMessage)
                is PasswordResetResult.Error -> onError(result.userMessage)
            }
        }
    }
}
