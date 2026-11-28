package com.example.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class GoogleAuthHelperTest {

    private val expectedWebClientId =
        "449222916834-olv37b05vu6rlupfdn6ui5gsmj4rggll.apps.googleusercontent.com"

    private class FakeGoogleAuthBackend(
        var user: AuthenticatedUserSnapshot? = null,
        var signInError: Throwable? = null
    ) : GoogleAuthBackend {
        var receivedToken: String? = null
        var signInCalls: Int = 0

        override fun currentUser(): AuthenticatedUserSnapshot? = user

        override suspend fun signInWithGoogleIdToken(idToken: String): AuthenticatedUserSnapshot? {
            signInCalls++
            receivedToken = idToken
            signInError?.let { throw it }
            val authenticated = AuthenticatedUserSnapshot(
                uid = "uid_lume_123",
                email = "usuario@lumeofertas.app",
                displayName = "Usuário Lume"
            )
            user = authenticated
            return authenticated
        }
    }

    private fun googleEnvelope(
        idToken: String,
        type: String = TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
        isCustom: Boolean = true
    ): CredentialEnvelope = CredentialEnvelope(
        type = type,
        isCustomCredential = isCustom,
        extractIdToken = { idToken }
    )

    @Before
    fun setUp() {
        GoogleAuthCoordinator.resetForTest()
    }

    @After
    fun tearDown() {
        GoogleAuthCoordinator.resetForTest()
    }

    @Test
    fun `generated google-services values xml matches project id and web client id`() {
        val candidates = listOf(
            File("build/generated/res/processDebugGoogleServices/values/values.xml"),
            File("app/build/generated/res/processDebugGoogleServices/values/values.xml")
        )
        val generatedValues = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected processDebugGoogleServices values.xml to exist", generatedValues)
        val xml = generatedValues!!.readText()
        assertTrue(xml.contains("<string name=\"project_id\" translatable=\"false\">appatualizacao-7216a</string>"))
        assertTrue(xml.contains("<string name=\"default_web_client_id\" translatable=\"false\">$expectedWebClientId</string>"))
        assertTrue(isValidWebClientIdFormat(expectedWebClientId))
        assertFalse(isValidWebClientIdFormat(""))
        assertFalse(isValidWebClientIdFormat("short"))
    }

    @Test
    fun `valid google id token authenticates in firebase, logs milestones, and never logs token`() = runTest {
        val logs = mutableListOf<String>()
        authTestLogSink = { _, msg -> logs.add(msg) }

        val secretJwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.secretSignatureTokenValue"
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { googleEnvelope(secretJwt) },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Success)
        val success = result as GoogleAuthResult.Success
        assertEquals("uid_lume_123", success.uid)
        assertEquals(secretJwt, backend.receivedToken)
        assertNotNull(backend.currentUser())
        assertEquals(1, backend.signInCalls)

        assertTrue(logs.any { it.contains("iniciando Credential Manager") })
        assertTrue(logs.any { it.contains("credencial recebida") })
        assertTrue(logs.any { it.contains("Google ID Token recebido") })
        assertTrue(logs.any { it.contains("iniciando Firebase Authentication") })
        assertTrue(logs.any { it.contains("Firebase Authentication concluído") })
        assertTrue(logs.any { it.contains("usuário autenticado") })
        assertTrue(logs.none { it.contains(secretJwt) })
    }

    @Test
    fun `siwg google id credential type is also accepted`() = runTest {
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = {
                googleEnvelope(
                    idToken = "header.payload.signature",
                    type = "com.google.android.libraries.identity.googleid.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL"
                )
            },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Success)
        assertEquals(1, backend.signInCalls)
    }

    @Test
    fun `already authenticated user skips credential manager`() = runTest {
        val existing = AuthenticatedUserSnapshot("uid_existing", "ja@logado.com", "Logado")
        val backend = FakeGoogleAuthBackend(user = existing)
        var pickerCalled = false

        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = {
                pickerCalled = true
                googleEnvelope("should_not_be_called")
            },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Success)
        assertEquals("uid_existing", (result as GoogleAuthResult.Success).uid)
        assertFalse(pickerCalled)
        assertEquals(0, backend.signInCalls)
    }

    @Test
    fun `empty google id token fails validation before calling firebase`() = runTest {
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { googleEnvelope("   ") },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Error)
        assertEquals("token_extraction", (result as GoogleAuthResult.Error).stage)
        assertEquals(0, backend.signInCalls)
    }

    @Test
    fun `non google credential type returns explicit error`() = runTest {
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = {
                googleEnvelope(
                    idToken = "ignored",
                    type = "androidx.credentials.TYPE_PASSWORD_CREDENTIAL",
                    isCustom = false
                )
            },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Error)
        assertEquals("token_extraction", (result as GoogleAuthResult.Error).stage)
        assertEquals(0, backend.signInCalls)
    }

    @Test
    fun `user cancelling picker returns cancelled state with clear message`() = runTest {
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = {
                throw GetCredentialCancellationException("activity is cancelled by the user.")
            },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Cancelled)
        assertTrue((result as GoogleAuthResult.Cancelled).userMessage.contains("cancelada", ignoreCase = true))
    }

    @Test
    fun `play services reauth or sha1 failure inside cancellation exception surfaces as error`() = runTest {
        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = {
                throw GetCredentialCancellationException("[16] Account reauth failed.")
            },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Error)
        val err = result as GoogleAuthResult.Error
        assertTrue(err.userMessage.contains("SHA-1", ignoreCase = true))
    }

    @Test
    fun `no credential exception returns understandable error without error-level log`() = runTest {
        val logLevels = mutableListOf<Char>()
        authTestLogSink = { level, _ -> logLevels.add(level) }

        val backend = FakeGoogleAuthBackend()
        val result = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { throw NoCredentialException("No credentials available") },
            backend = backend
        )

        assertTrue(result is GoogleAuthResult.Error)
        assertTrue((result as GoogleAuthResult.Error).userMessage.contains("conta Google", ignoreCase = true))
        assertFalse(logLevels.contains('E'))

        logLevels.clear()
        val silentResult = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { throw NoCredentialException("No credentials available") },
            backend = backend,
            isSilentAutoSignIn = true
        )
        assertTrue(silentResult is GoogleAuthResult.Error)
        assertFalse(logLevels.contains('E'))
        assertFalse(logLevels.contains('W'))
    }

    @Test
    fun `developer error api exception and disabled firebase google provider map cleanly`() = runTest {
        val devErrBackend = FakeGoogleAuthBackend()
        val devResult = GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { throw ApiException(Status(10, "DEVELOPER_ERROR")) },
            backend = devErrBackend
        )
        assertTrue(devResult is GoogleAuthResult.Error)
        assertTrue((devResult as GoogleAuthResult.Error).userMessage.contains("DEVELOPER_ERROR"))

        val disabledMsg = GoogleAuthCoordinator.mapFirebaseAuthErrorCode(
            errorCode = "ERROR_OPERATION_NOT_ALLOWED",
            safeMsg = "Google provider disabled"
        )
        assertTrue(disabledMsg.contains("desativado", ignoreCase = true))

        val unauthorizedMsg = GoogleAuthCoordinator.mapFirebaseAuthErrorCode(
            errorCode = "ERROR_APP_NOT_AUTHORIZED",
            safeMsg = "App not authorized"
        )
        assertTrue(unauthorizedMsg.contains("google-services.json", ignoreCase = true))

        val networkMsg = GoogleAuthCoordinator.mapFirebaseAuthErrorCode(
            errorCode = "ERROR_NETWORK_REQUEST_FAILED",
            safeMsg = "Network error"
        )
        assertTrue(networkMsg.contains("rede", ignoreCase = true))
    }

    @Test
    fun `error logs redact accidental jwt tokens and api keys`() = runTest {
        val logs = mutableListOf<String>()
        authTestLogSink = { _, msg -> logs.add(msg) }

        val leakedJwt = "eyJhbGciOiJIUzI1NiJ9.eyJ1aWQiOiIxIn0.superSecretSignature"
        val leakedKey = "AIzaSySecretKey12345678901234567890"
        val backend = FakeGoogleAuthBackend()
        GoogleAuthCoordinator.executeSignInPipeline(
            clientId = expectedWebClientId,
            requestCredential = { throw IllegalStateException("Failure with $leakedJwt and $leakedKey") },
            backend = backend
        )

        assertTrue(logs.none { it.contains(leakedJwt) || it.contains(leakedKey) })
        assertTrue(logs.any { it.contains("[REDACTED_TOKEN]") && it.contains("[REDACTED_KEY]") })
    }

    @Test
    fun `single-flight lock blocks concurrent taps and cancels pending auto sign-in`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val autoJob = launch { gate.await() }
        GoogleAuthCoordinator.registerAutoSignInJob(autoJob)
        assertTrue(autoJob.isActive)

        GoogleAuthCoordinator.cancelPendingAutoSignIn()
        assertTrue(autoJob.isCancelled)

        assertTrue(GoogleAuthCoordinator.tryAcquireInteractiveLock())
        assertFalse(GoogleAuthCoordinator.tryAcquireInteractiveLock())
        GoogleAuthCoordinator.releaseInteractiveLock()
        assertTrue(GoogleAuthCoordinator.tryAcquireInteractiveLock())
        GoogleAuthCoordinator.releaseInteractiveLock()
    }
}
