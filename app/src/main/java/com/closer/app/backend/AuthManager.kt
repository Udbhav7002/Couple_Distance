package com.closer.app.backend

import android.app.Activity
import android.content.Context
import android.util.Patterns
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

enum class AuthProviderKind(val label: String) {
    GOOGLE("Google"),
    EMAIL("Email"),
    GUEST_RELAY("Local relay"),
}

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val emailVerified: Boolean,
    val provider: AuthProviderKind,
)

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
    data object GuestRelay : AuthState
}

/** Pure validation and friendly error mapping for sign-in / sign-up forms. */
object AuthValidator {
    private val FALLBACK_EMAIL_REGEX =
        Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean {
        val clean = email.trim()
        if (clean.isEmpty()) return false
        return runCatching { Patterns.EMAIL_ADDRESS?.matcher(clean)?.matches() }.getOrNull()
            ?: FALLBACK_EMAIL_REGEX.matches(clean)
    }

    fun validateEmail(email: String): String? = when {
        email.trim().isEmpty() -> "Enter your email address"
        !isValidEmail(email) -> "That email doesn't look quite right"
        else -> null
    }

    fun validatePassword(password: String, isSignUp: Boolean): String? = when {
        password.isEmpty() -> "Enter your password"
        isSignUp && password.length < 6 -> "Use at least 6 characters"
        else -> null
    }

    fun validateSignUp(name: String, email: String, password: String, confirmPassword: String): String? =
        when {
            name.trim().isEmpty() -> "Tell us what to call you"
            validateEmail(email) != null -> validateEmail(email)
            validatePassword(password, isSignUp = true) != null -> validatePassword(password, isSignUp = true)
            password != confirmPassword -> "Passwords don't match yet"
            else -> null
        }

    fun friendlyAuthError(error: Throwable): String = when (error) {
        is GetCredentialCancellationException -> "Google sign-in canceled"
        is NoCredentialException -> "No Google account found on this phone. Add one in Settings or use email."
        is FirebaseAuthWeakPasswordException -> "Choose a stronger password (6+ characters)"
        is FirebaseAuthInvalidCredentialsException -> when (error.errorCode) {
            "ERROR_INVALID_EMAIL" -> "That email doesn't look valid"
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password"
            else -> "Check your email and password and try again"
        }
        is FirebaseAuthInvalidUserException -> "No account found for that email"
        is FirebaseAuthUserCollisionException -> "An account already exists for that email — try signing in"
        is FirebaseAuthRecentLoginRequiredException -> "For your security, sign out and sign back in before deleting your account"
        is FirebaseAuthException -> when (error.errorCode) {
            "ERROR_NETWORK_REQUEST_FAILED" -> "No internet connection — check your signal and try again"
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts — wait a moment and try again"
            "ERROR_OPERATION_NOT_ALLOWED" -> "This sign-in method isn't enabled in Firebase yet"
            else -> error.localizedMessage ?: "Sign-in didn't go through. Please try again."
        }
        else -> error.message?.takeIf(String::isNotBlank) ?: "Something went wrong. Please try again."
    }
}

/**
 * Coordinates Google Sign-In (Credential Manager + Gmail), Email/Password auth,
 * sign-out, password reset, and account deletion over Firebase Auth — with a
 * clear, non-blocking Guest Relay state while `google-services.json` is absent.
 */
class AuthManager(
    private val context: Context,
) {
    val firebaseAvailable: Boolean
        get() = runCatching { FirebaseApp.getApps(context.applicationContext).isNotEmpty() }
            .getOrDefault(false)

    private val auth: FirebaseAuth?
        get() = if (firebaseAvailable) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    @Volatile
    private var pendingDisplayName: String? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        _state.value = if (user != null) {
            val base = user.toAuthUser()
            val pending = pendingDisplayName
            AuthState.SignedIn(if (base.displayName.isNullOrBlank() && !pending.isNullOrBlank()) base.copy(displayName = pending) else base)
        } else if (_state.value != AuthState.GuestRelay) {
            AuthState.SignedOut
        } else {
            AuthState.GuestRelay
        }
    }

    init {
        val fb = auth
        if (fb != null) {
            val current = fb.currentUser
            _state.value = if (current != null) AuthState.SignedIn(current.toAuthUser()) else AuthState.SignedOut
            fb.addAuthStateListener(authListener)
        } else {
            _state.value = AuthState.SignedOut
        }
    }

    fun restoreGuestRelay() {
        if (!firebaseAvailable) {
            _state.value = AuthState.GuestRelay
        }
    }

    fun enterGuestRelay() {
        _state.value = AuthState.GuestRelay
    }

    fun leaveGuestRelay() {
        val user = auth?.currentUser
        _state.value = if (user != null) {
            AuthState.SignedIn(user.toAuthUser())
        } else {
            AuthState.SignedOut
        }
    }

    fun currentUser(): AuthUser? = (state.value as? AuthState.SignedIn)?.user

    /** Returns true if Firebase will likely reject account deletion without fresh sign-in. */
    fun requiresRecentLogin(maxAgeMs: Long = 4 * 60_000L): Boolean {
        val lastSignIn = auth?.currentUser?.metadata?.lastSignInTimestamp ?: return true
        return System.currentTimeMillis() - lastSignIn > maxAgeMs
    }

    /** Launches native Google Credential Manager with automatic Sign-In-With-Google fallback. */
    suspend fun signInWithGoogle(activity: Activity): Result<AuthUser> = suspendRunCatching {
        val fb = auth ?: error("Add app/google-services.json to enable Google Sign-In, or try the local relay below.")
        val webClientId = resolveWebClientId()
            ?: error("Missing default_web_client_id. Add your Firebase SHA-1 fingerprint and re-download google-services.json.")

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val credentialManager = CredentialManager.create(activity)
        val result = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .setNonce(hashedNonce)
                .build()
            credentialManager.getCredential(
                activity,
                GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build(),
            )
        } catch (_: NoCredentialException) {
            // Fallback to explicit Google account picker when One Tap reports no saved credential.
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(hashedNonce)
                .build()
            credentialManager.getCredential(
                activity,
                GetCredentialRequest.Builder().addCredentialOption(signInOption).build(),
            )
        }
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = fb.signInWithCredential(firebaseCred).await()
            val user = authResult.user ?: error("Google sign-in returned no user")
            user.toAuthUser().also { _state.value = AuthState.SignedIn(it) }
        } else {
            error("Unexpected credential type received from Google")
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthUser> = suspendRunCatching {
        val fb = auth ?: error("Add app/google-services.json to enable Email sign-in, or try the local relay below.")
        val cleanEmail = email.trim()
        AuthValidator.validateEmail(cleanEmail)?.let { error(it) }
        AuthValidator.validatePassword(password, isSignUp = false)?.let { error(it) }
        val user = fb.signInWithEmailAndPassword(cleanEmail, password).await().user
            ?: error("Could not sign in. Please try again.")
        user.toAuthUser().also { _state.value = AuthState.SignedIn(it) }
    }

    suspend fun signUpWithEmail(name: String, email: String, password: String, confirm: String): Result<AuthUser> =
        suspendRunCatching {
            val fb = auth ?: error("Add app/google-services.json to enable Email sign-up, or try the local relay below.")
            val cleanName = name.trim()
            val cleanEmail = email.trim()
            AuthValidator.validateSignUp(cleanName, cleanEmail, password, confirm)?.let { error(it) }
            pendingDisplayName = cleanName
            try {
                val user = fb.createUserWithEmailAndPassword(cleanEmail, password).await().user
                    ?: error("Could not create account. Please try again.")
                suspendRunCatching {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
                }
                suspendRunCatching { user.sendEmailVerification().await() }
                user.toAuthUser().copy(displayName = cleanName).also { _state.value = AuthState.SignedIn(it) }
            } finally {
                pendingDisplayName = null
            }
        }

    suspend fun sendPasswordReset(email: String): Result<Unit> = suspendRunCatching {
        val fb = auth ?: error("Add app/google-services.json to enable password resets.")
        val cleanEmail = email.trim()
        AuthValidator.validateEmail(cleanEmail)?.let { error(it) }
        fb.sendPasswordResetEmail(cleanEmail).await()
    }

    suspend fun signOut() {
        val fb = auth
        if (fb != null) {
            fb.signOut()
            suspendRunCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }
        _state.value = AuthState.SignedOut
    }

    suspend fun deleteAccount(): Result<Unit> = suspendRunCatching {
        val fb = auth
        if (fb != null) {
            val user = fb.currentUser ?: error("No active account to delete")
            user.delete().await()
            suspendRunCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }
        _state.value = AuthState.SignedOut
    }

    fun release() {
        auth?.removeAuthStateListener(authListener)
    }

    @Suppress("DiscouragedApi")
    private fun resolveWebClientId(): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id != 0) context.getString(id).takeIf(String::isNotBlank) else null
    }

    private fun FirebaseUser.toAuthUser(): AuthUser {
        val hasGoogle = providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        return AuthUser(
            uid = uid,
            email = email,
            displayName = displayName,
            emailVerified = isEmailVerified,
            provider = if (hasGoogle) AuthProviderKind.GOOGLE else AuthProviderKind.EMAIL,
        )
    }
}
