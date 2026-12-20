package lt.unwalked.data.auth

import java.time.OffsetDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.map
import lt.unwalked.core.network.CredentialsRequest
import lt.unwalked.core.network.GoogleLoginRequest
import lt.unwalked.core.network.LoginResponse
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.network.UnwalkedApi
import lt.unwalked.core.session.AccessToken
import lt.unwalked.core.session.TokenStore
import retrofit2.HttpException

interface AuthRepository {
    val session: StateFlow<AccessToken?>
    suspend fun signIn(email: String, password: String): Outcome<Unit>
    suspend fun register(email: String, password: String): Outcome<Unit>
    suspend fun signInWithGoogle(token: GoogleToken): Outcome<Unit>
    suspend fun deleteAccount(): Outcome<Unit>
    fun signOut()
}

class RemoteAuthRepository(
    private val api: UnwalkedApi,
    private val call: SafeApiCall,
    private val tokens: TokenStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val onSignedIn: (String) -> Unit = {},
) : AuthRepository {
    private val mutableSession = MutableStateFlow(tokens.read()?.takeUnless { it.isExpired(now()) })
    override val session: StateFlow<AccessToken?> = mutableSession.asStateFlow()

    override suspend fun signIn(email: String, password: String): Outcome<Unit> {
        val normalized = email.trim().lowercase()
        return call { api.login(CredentialsRequest(normalized, password)) }.map { start(it, normalized) }
    }

    override suspend fun signInWithGoogle(token: GoogleToken): Outcome<Unit> =
        call { api.loginWithGoogle(GoogleLoginRequest(token.idToken)) }.map { start(it, token.email.trim().lowercase()) }

    private fun start(response: LoginResponse, email: String) {
        val token = AccessToken(response.accessToken, OffsetDateTime.parse(response.expiresAt).toInstant().toEpochMilli(), email)
        tokens.write(token)
        onSignedIn(email)
        mutableSession.value = token
    }

    override suspend fun register(email: String, password: String): Outcome<Unit> =
        when (val created = call { api.register(CredentialsRequest(email.trim().lowercase(), password)) }) {
            is Outcome.Success -> signIn(email, password)
            is Outcome.Failure -> created
        }

    override suspend fun deleteAccount(): Outcome<Unit> = call {
        val response = api.deleteAccount()
        if (!response.isSuccessful) throw HttpException(response)
    }

    override fun signOut() {
        tokens.clear()
        mutableSession.value = null
    }
}
