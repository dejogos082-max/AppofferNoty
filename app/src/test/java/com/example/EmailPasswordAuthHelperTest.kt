package com.example.auth

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmailPasswordAuthHelperTest {

    private class FakeEmailAuthBackend(
        var user: AuthenticatedUserSnapshot? = null,
        var errorToThrow: Throwable? = null
    ) : EmailAuthBackend {
        var lastEmail: String? = null
        var lastPassword: String? = null
        var lastDisplayName: String? = null
        var resetEmailRequested: String? = null

        override fun currentUser(): AuthenticatedUserSnapshot? = user

        override suspend fun signInWithEmail(email: String, password: String): AuthenticatedUserSnapshot? {
            lastEmail = email
            lastPassword = password
            errorToThrow?.let { throw it }
            val signedIn = AuthenticatedUserSnapshot(
                uid = "uid_email_001",
                email = email,
                displayName = "Usuário Email"
            )
            user = signedIn
            return signedIn
        }

        override suspend fun createAccountWithEmail(
            displayName: String,
            email: String,
            password: String
        ): AuthenticatedUserSnapshot? {
            lastDisplayName = displayName
            lastEmail = email
            lastPassword = password
            errorToThrow?.let { throw it }
            val created = AuthenticatedUserSnapshot(
                uid = "uid_signup_002",
                email = email,
                displayName = displayName
            )
            user = created
            return created
        }

        override suspend fun sendPasswordResetEmail(email: String) {
            resetEmailRequested = email
            errorToThrow?.let { throw it }
        }
    }

    @Before
    fun setUp() {
        emailAuthTestLogSink = null
    }

    @After
    fun tearDown() {
        emailAuthTestLogSink = null
    }

    @Test
    fun `validators enforce email format, name length, password length, and confirmation match`() {
        assertNotNull(EmailAuthValidator.validateEmail(""))
        assertNotNull(EmailAuthValidator.validateEmail("invalido@"))
        assertNull(EmailAuthValidator.validateEmail("  cliente@lumeofertas.com.br "))

        assertNotNull(EmailAuthValidator.validateSignIn("cliente@lume.com", "123"))
        assertNull(EmailAuthValidator.validateSignIn("cliente@lume.com", "123456"))

        assertNotNull(EmailAuthValidator.validateSignUp("A", "cliente@lume.com", "123456", "123456"))
        assertNotNull(EmailAuthValidator.validateSignUp("Ana Silva", "cliente@lume.com", "123456", "654321"))
        assertNull(EmailAuthValidator.validateSignUp("Ana Silva", "cliente@lume.com", "123456", "123456"))
    }

    @Test
    fun `sign in trims email, returns authenticated user, and never logs password or email`() = runTest {
        val logs = mutableListOf<String>()
        emailAuthTestLogSink = { _, msg -> logs.add(msg) }

        val backend = FakeEmailAuthBackend()
        val result = EmailAuthCoordinator.executeSignIn(
            rawEmail = "  usuario@lumeofertas.com  ",
            password = "MinhaSenhaSecreta99!",
            backend = backend
        )

        assertTrue(result is EmailAuthResult.Success)
        val success = result as EmailAuthResult.Success
        assertEquals("uid_email_001", success.uid)
        assertEquals("usuario@lumeofertas.com", backend.lastEmail)
        assertTrue(logs.none { it.contains("MinhaSenhaSecreta99!") || it.contains("usuario@lumeofertas.com") })
    }

    @Test
    fun `sign up creates account with trimmed display name and email`() = runTest {
        val backend = FakeEmailAuthBackend()
        val result = EmailAuthCoordinator.executeSignUp(
            rawName = "  Maria Oliveira  ",
            rawEmail = "  maria@lumeofertas.com ",
            password = "SenhaForte2026",
            confirmPassword = "SenhaForte2026",
            backend = backend
        )

        assertTrue(result is EmailAuthResult.Success)
        val success = result as EmailAuthResult.Success
        assertEquals("uid_signup_002", success.uid)
        assertEquals("Maria Oliveira", success.displayName)
        assertEquals("Maria Oliveira", backend.lastDisplayName)
        assertEquals("maria@lumeofertas.com", backend.lastEmail)
    }

    @Test
    fun `sign up rejects mismatched passwords before calling backend`() = runTest {
        val backend = FakeEmailAuthBackend()
        val result = EmailAuthCoordinator.executeSignUp(
            rawName = "João Souza",
            rawEmail = "joao@lumeofertas.com",
            password = "password123",
            confirmPassword = "password999",
            backend = backend
        )

        assertTrue(result is EmailAuthResult.Error)
        assertEquals("ValidationError", (result as EmailAuthResult.Error).errorClass)
        assertNull(backend.lastEmail)
    }

    @Test
    fun `password reset validates email and returns non-enumerating confirmation`() = runTest {
        val backend = FakeEmailAuthBackend()

        val invalidResult = EmailAuthCoordinator.executePasswordReset("nao-eh-email", backend)
        assertTrue(invalidResult is PasswordResetResult.Error)
        assertNull(backend.resetEmailRequested)

        val validResult = EmailAuthCoordinator.executePasswordReset("  maria@lumeofertas.com ", backend)
        assertTrue(validResult is PasswordResetResult.Success)
        assertEquals("maria@lumeofertas.com", backend.resetEmailRequested)
        assertTrue((validResult as PasswordResetResult.Success).userMessage.contains("Se houver uma conta", ignoreCase = true))
    }

    @Test
    fun `firebase email auth error codes map to clear user messages`() {
        assertTrue(
            EmailAuthCoordinator.mapEmailFirebaseErrorCode("ERROR_OPERATION_NOT_ALLOWED")
                .contains("E-mail/senha", ignoreCase = true)
        )
        assertTrue(
            EmailAuthCoordinator.mapEmailFirebaseErrorCode("ERROR_EMAIL_ALREADY_IN_USE")
                .contains("em uso", ignoreCase = true)
        )
        assertTrue(
            EmailAuthCoordinator.mapEmailFirebaseErrorCode("ERROR_WRONG_PASSWORD")
                .contains("incorretos", ignoreCase = true)
        )
        assertTrue(
            EmailAuthCoordinator.mapEmailFirebaseErrorCode("ERROR_TOO_MANY_REQUESTS")
                .contains("tentativas", ignoreCase = true)
        )
        assertTrue(
            EmailAuthCoordinator.mapEmailFirebaseErrorCode("ERROR_NETWORK_REQUEST_FAILED")
                .contains("rede", ignoreCase = true)
        )
    }
}
