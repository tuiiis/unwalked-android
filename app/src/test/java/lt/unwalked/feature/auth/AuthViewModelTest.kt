package lt.unwalked.feature.auth

import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.auth.GoogleChoice
import lt.unwalked.data.auth.GoogleToken
import lt.unwalked.testing.FakeAuthRepository
import lt.unwalked.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeAuthRepository()
    private val reporter = ErrorReporter(log = { _, _ -> })

    private fun viewModel(mode: AuthMode = AuthMode.SignIn) = AuthViewModel(mode, repository, reporter)

    @Test
    fun invalidFormIsNotSubmitted() {
        val vm = viewModel(AuthMode.Register)
        vm.onEmail("ona")
        vm.onPassword("short")
        vm.submit()
        assertEquals("Enter an email like name@example.com.", vm.state.value.errors.email)
        assertEquals("Use at least 10 characters.", vm.state.value.errors.password)
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun errorsUpdateWhileTypingAfterFirstSubmit() {
        val vm = viewModel()
        vm.submit()
        assertEquals("Enter your email.", vm.state.value.errors.email)
        vm.onEmail("ona@example.test")
        assertNull(vm.state.value.errors.email)
    }

    @Test
    fun validFormCallsRepository() {
        val vm = viewModel()
        vm.onEmail("ona@example.test")
        vm.onPassword("a-long-password")
        vm.submit()
        assertEquals(listOf("ona@example.test" to "a-long-password"), repository.calls)
        assertFalse(vm.state.value.submitting)
    }

    @Test
    fun wrongCredentialsShowFormError() {
        repository.result = Outcome.Failure(AppError.Unauthorized("Email or password is incorrect."))
        val vm = viewModel()
        vm.onEmail("ona@example.test")
        vm.onPassword("wrong")
        vm.submit()
        assertEquals("Email or password is incorrect.", vm.state.value.formError)
    }

    @Test
    fun takenEmailIsShownOnTheEmailField() {
        repository.result = Outcome.Failure(AppError.Conflict("An account with this email already exists."))
        val vm = viewModel(AuthMode.Register)
        vm.onEmail("ona@example.test")
        vm.onPassword("long enough password")
        vm.onConfirmation("long enough password")
        vm.submit()
        assertEquals("An account with this email already exists. Sign in instead.", vm.state.value.errors.email)
    }

    @Test
    fun serverValidationIsMappedToFields() {
        repository.result = Outcome.Failure(AppError.Validation(mapOf("password" to listOf("Password must be 10-128 characters long.")), "invalid"))
        val vm = viewModel(AuthMode.Register)
        vm.onEmail("ona@example.test")
        vm.onPassword("long enough password")
        vm.onConfirmation("long enough password")
        vm.submit()
        assertEquals("Password must be 10-128 characters long.", vm.state.value.errors.password)
    }

    @Test
    fun networkFailureShowsMessage() {
        repository.result = Outcome.Failure(AppError.Network("timeout"))
        val vm = viewModel()
        vm.onEmail("ona@example.test")
        vm.onPassword("x")
        vm.submit()
        assertEquals("No connection to the server. Check the internet and try again.", vm.state.value.formError)
    }

    @Test
    fun crashInTheRepositoryShowsAnErrorInsteadOfClosingTheApp() {
        repository.crash = IllegalStateException("keystore is broken")
        val vm = viewModel()
        vm.onEmail("ona@example.test")
        vm.onPassword("a-long-password")
        vm.submit()
        assertFalse(vm.state.value.submitting)
        assertEquals("Something went wrong. Try again.", vm.state.value.formError)
    }

    @Test
    fun googleTokenIsExchanged() {
        val token = GoogleToken("id-token", "ona@example.test")
        val vm = viewModel()
        vm.signInWithGoogle { GoogleChoice.Chosen(token) }
        assertEquals(listOf(token), repository.googleTokens)
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.formError)
    }

    @Test
    fun cancelledGoogleSignInShowsNothing() {
        val vm = viewModel()
        vm.signInWithGoogle { GoogleChoice.Cancelled }
        assertTrue(repository.googleTokens.isEmpty())
        assertNull(vm.state.value.formError)
        assertFalse(vm.state.value.submitting)
    }

    @Test
    fun googleFailuresAreExplained() {
        val vm = viewModel()
        vm.signInWithGoogle { GoogleChoice.Unavailable }
        assertEquals("Google sign-in is not available on this phone.", vm.state.value.formError)
        repository.result = Outcome.Failure(AppError.Unauthorized("The Google token is not valid."))
        vm.signInWithGoogle { GoogleChoice.Chosen(GoogleToken("forged", "ona@example.test")) }
        assertEquals("Google sign-in failed. Try again.", vm.state.value.formError)
        repository.result = Outcome.Failure(AppError.Conflict("An account with this email already exists. Sign in with the password."))
        vm.signInWithGoogle { GoogleChoice.Chosen(GoogleToken("id-token", "ona@example.test")) }
        assertEquals("An account with this email already exists. Sign in with the password.", vm.state.value.formError)
    }
}
