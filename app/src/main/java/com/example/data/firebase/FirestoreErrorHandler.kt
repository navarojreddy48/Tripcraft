package com.example.data.firebase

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
    WRITE
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val auth = Firebase.auth
    val user = auth.currentUser

    val providerArray = JSONArray()
    user?.providerData?.forEach { info ->
        providerArray.put(
            JSONObject().apply {
                put("providerId", info.providerId)
                put("displayName", info.displayName)
                put("email", info.email)
                put("photoUrl", info.photoUrl?.toString())
            }
        )
    }

    val firestoreException = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()

    val errInfo = JSONObject().apply {
        put("error", error.message ?: "Unknown Firestore error")
        put("code", firestoreException?.code?.name ?: error::class.java.simpleName)
        put("operationType", operationType.name.lowercase())
        put("path", path ?: "")
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid)
                put("email", user?.email)
                put("emailVerified", user?.isEmailVerified)
                put("isAnonymous", user?.isAnonymous)
                put("providerInfo", providerArray)
            }
        )
    }

    Log.e("FirestoreError", errInfo.toString(), error)

    return when (firestoreException?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            contextualPermissionMessage(path, operationType)
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Cloud database is temporarily unavailable. Check your internet connection."
        FirebaseFirestoreException.Code.NOT_FOUND ->
            "The requested record could not be found."
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "Your session expired. Please sign in with Google again."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Could not complete cloud request."
    }
}

private fun contextualPermissionMessage(path: String?, operationType: OperationType): String {
    val normalized = path.orEmpty().lowercase()
    val isWrite = operationType != OperationType.GET && operationType != OperationType.LIST
    if (!isWrite) {
        return "You don't have access to view this group data. Verify your group membership."
    }
    return when {
        normalized.contains("/budgets") ->
            "Only the group Admin can set or edit trip budgets."
        normalized.contains("/emergencycontacts") ->
            "Only the group Admin can manage emergency contacts."
        normalized.contains("/itinerary") ->
            "Only the group Admin or Co-admin can modify itinerary items."
        normalized.contains("/announcements") ->
            "Only the group Admin or Co-admin can manage announcements."
        normalized.contains("/tasks") ->
            "Only the Admin, Co-admin, or assigned member can update this task."
        normalized.contains("/movements") ->
            "Only the group Admin or Co-admin can start or end group movements."
        normalized.contains("/expenses") ->
            "You do not have permission to modify this expense. Verify your role and expense status."
        normalized.contains("/settlements") ->
            "Only the recipient, Admin, or Co-admin can confirm this settlement."
        else ->
            "You do not have permission to perform this action."
    }
}
