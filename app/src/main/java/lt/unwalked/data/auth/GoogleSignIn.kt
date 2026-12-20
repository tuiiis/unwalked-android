package lt.unwalked.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import timber.log.Timber

data class GoogleToken(val idToken: String, val email: String)

sealed interface GoogleChoice {
    data class Chosen(val token: GoogleToken) : GoogleChoice
    data object Cancelled : GoogleChoice
    data object Unavailable : GoogleChoice
}

class GoogleSignIn(private val clientId: String) {
    suspend fun choose(context: Context): GoogleChoice = try {
        val request = GetCredentialRequest(listOf(GetSignInWithGoogleOption.Builder(clientId).build()))
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            GoogleChoice.Chosen(GoogleToken(google.idToken, google.id))
        } else {
            GoogleChoice.Unavailable
        }
    } catch (_: GetCredentialCancellationException) {
        GoogleChoice.Cancelled
    } catch (failure: GetCredentialException) {
        Timber.w(failure, "Google sign-in failed")
        GoogleChoice.Unavailable
    } catch (failure: GoogleIdTokenParsingException) {
        Timber.w(failure, "Google sign-in failed")
        GoogleChoice.Unavailable
    }
}
