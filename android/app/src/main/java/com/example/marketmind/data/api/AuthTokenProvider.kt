package com.example.marketmind.data.api

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

interface AuthTokenProvider {
    fun isSignedIn(): Boolean
    suspend fun getIdToken(forceRefresh: Boolean = false): String?
}

class FirebaseAuthTokenProvider(private val context: Context) : AuthTokenProvider {

    private fun getFirebaseAuth(): FirebaseAuth? {
        val app = FirebaseApp.getApps(context)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: return null
        return FirebaseAuth.getInstance(app)
    }

    override fun isSignedIn(): Boolean = getFirebaseAuth()?.currentUser != null

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        val user = getFirebaseAuth()?.currentUser ?: return null
        return suspendCancellableCoroutine { continuation ->
            user.getIdToken(forceRefresh)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result.token)
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
        }
    }
}
