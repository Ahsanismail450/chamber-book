package com.example.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun formatMessage(error: Exception, operationType: OperationType, path: String?): String {
        val code = (error as? FirebaseFirestoreException)?.code?.name ?: error.javaClass.simpleName
        val friendly = when ((error as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Access denied by security rules for $path."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Cloud database temporarily unavailable. Your offline diary stays safe."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Please sign in with Google to sync with the cloud."
            else -> error.message ?: "Cloud operation failed ($code)."
        }
        Log.e(TAG, buildJsonPayload(error, operationType, path))
        return friendly
    }

    fun handleFirestoreError(error: Exception, operationType: OperationType, path: String?) {
        val json = buildJsonPayload(error, operationType, path)
        Log.e(TAG, json, error)
    }

    private fun buildJsonPayload(error: Exception, operationType: OperationType, path: String?): String {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providers = JSONArray().apply {
            user?.providerData?.forEach { info ->
                put(
                    JSONObject()
                        .put("providerId", info.providerId)
                        .put("displayName", info.displayName)
                        .put("email", info.email),
                )
            }
        }
        val authObj = JSONObject()
            .put("userId", user?.uid)
            .put("email", user?.email)
            .put("emailVerified", user?.isEmailVerified ?: false)
            .put("isAnonymous", user?.isAnonymous ?: false)
            .put("providerInfo", providers)

        return JSONObject()
            .put("error", error.message ?: error.toString())
            .put("operationType", operationType.name)
            .put("path", path ?: "")
            .put("authInfo", authObj)
            .toString()
    }
}
