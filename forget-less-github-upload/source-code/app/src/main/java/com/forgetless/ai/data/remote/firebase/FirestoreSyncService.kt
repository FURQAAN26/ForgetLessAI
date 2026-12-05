package com.forgetless.ai.data.remote.firebase

import android.util.Log
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Lets HabitRepository depend on an interface, so tests can use a no-op fake
 *  instead of touching real Firebase (which needs an Android runtime). */
interface SyncService {
    val isSignedIn: Boolean
    val currentUserEmail: String?
    fun pushHabit(habit: HabitEntity)
    fun deleteHabit(habitId: Long)
    fun pushEvent(habitId: Long, type: EventType, atEpochMillis: Long)
    fun startListeningForRemoteChanges()
    fun signOut()
    /** Exchanges a Google ID token (from the Sign-In button) for a Firebase session. */
    fun signInWithGoogleIdToken(idToken: String, onResult: (success: Boolean, error: String?) -> Unit)
}

/**
 * Cross-device sync (opt-in). Requires the user to sign in (Settings screen).
 * Design: Room is always written first and is what the UI shows immediately.
 * This service mirrors changes to Firestore under /users/{uid}/habits so a second
 * signed-in device receives them via the snapshot listener below.
 *
 * Honest limitation: this uses a live Firestore listener, so sync happens whenever
 * both devices have the app open (or briefly in the background) with network access.
 * True "instant push while the other device is fully closed" needs Cloud Functions +
 * FCM push, which is a backend piece beyond a single Gradle project — flagged in README.
 */
class FirestoreSyncService(
    private val habitDao: HabitDao,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) : SyncService {
    // Firebase throws IllegalStateException if no google-services.json was ever added
    // (FirebaseApp never initializes). We treat that as "sync unavailable" instead of
    // crashing the whole app, so the project runs fine before Firebase setup (README Step 4).
    private val firebaseAvailable: Boolean by lazy {
        try {
            com.google.firebase.FirebaseApp.getInstance(); true
        } catch (e: IllegalStateException) {
            false
        }
    }
    private val auth: FirebaseAuth? by lazy { if (firebaseAvailable) FirebaseAuth.getInstance() else null }
    private val db: FirebaseFirestore? by lazy { if (firebaseAvailable) FirebaseFirestore.getInstance() else null }

    override val isSignedIn: Boolean get() = auth?.currentUser != null
    override val currentUserEmail: String? get() = auth?.currentUser?.email

    private fun habitsCollection() =
        auth?.currentUser?.let { user -> db?.collection("users")?.document(user.uid)?.collection("habits") }

    override fun pushHabit(habit: HabitEntity) {
        val col = habitsCollection() ?: return // not signed in -> local-only, no error
        scope.launch {
            try {
                col.document(habit.id.toString()).set(habit.toRemoteMap())
            } catch (e: Exception) {
                Log.w("FirestoreSync", "pushHabit failed, will retry on next change", e)
            }
        }
    }

    override fun deleteHabit(habitId: Long) {
        val col = habitsCollection() ?: return
        scope.launch {
            try { col.document(habitId.toString()).delete() } catch (e: Exception) {
                Log.w("FirestoreSync", "deleteHabit failed", e)
            }
        }
    }

    override fun pushEvent(habitId: Long, type: EventType, atEpochMillis: Long) {
        val uid = auth?.currentUser?.uid ?: return
        val firestore = db ?: return
        scope.launch {
            try {
                firestore.collection("users").document(uid).collection("events").add(
                    mapOf("habitId" to habitId, "type" to type.name, "timestamp" to atEpochMillis)
                )
            } catch (e: Exception) {
                Log.w("FirestoreSync", "pushEvent failed", e)
            }
        }
    }

    /** Call once after sign-in (or app start if already signed in) to start receiving
     *  changes made on other devices and merge them into the local Room database. */
    override fun startListeningForRemoteChanges() {
        val col = habitsCollection() ?: return
        col.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (change in snapshot.documentChanges) {
                    val data = change.document.data
                    val habit = data.toHabitEntityOrNull() ?: continue
                    // Last-write-wins merge into Room; the UI (a Flow) updates automatically.
                    habitDao.upsert(habit)
                }
            }
        }
    }

    override fun signOut() { auth?.signOut() }

    override fun signInWithGoogleIdToken(idToken: String, onResult: (Boolean, String?) -> Unit) {
        val firebaseAuth = auth
        if (firebaseAuth == null) {
            onResult(false, "Firebase isn't set up yet — add google-services.json (see README Step 4).")
            return
        }
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        firebaseAuth.signInWithCredential(credential)
            .addOnSuccessListener {
                startListeningForRemoteChanges()
                onResult(true, null)
            }
            .addOnFailureListener { e -> onResult(false, e.message ?: "Sign-in failed") }
    }
}

private fun HabitEntity.toRemoteMap(): Map<String, Any?> = mapOf(
    "id" to id,
    "name" to name,
    "category" to category,
    "importance" to importance.name,
    "destination" to destination,
    "usualDayOfWeek" to usualDayOfWeek,
    "usualTimeMinutes" to usualTimeMinutes,
    "reminderTimeMinutes" to reminderTimeMinutes,
    "reminderTime2Minutes" to reminderTime2Minutes,
    "scheduledDaysMask" to scheduledDaysMask,
    "notes" to notes,
    "timesRemembered" to timesRemembered,
    "timesForgotten" to timesForgotten,
    "createdAtEpochMillis" to createdAtEpochMillis,
    "lastUsedAtEpochMillis" to lastUsedAtEpochMillis,
    "isActive" to isActive,
    "isOneOff" to isOneOff,
    "dueAtEpochMillis" to dueAtEpochMillis,
    "recurrenceType" to recurrenceType,
    "customSoundUri" to customSoundUri,
    "isCompleted" to isCompleted,
    "syncUuid" to syncUuid,
    "updatedAtEpochMillis" to updatedAtEpochMillis
)

private fun Map<String, Any?>.toHabitEntityOrNull(): HabitEntity? {
    return try {
        HabitEntity(
            id = (this["id"] as Number).toLong(),
            name = this["name"] as String,
            category = this["category"] as String,
            importance = ImportanceLevel.valueOf(this["importance"] as String),
            destination = this["destination"] as String,
            usualDayOfWeek = (this["usualDayOfWeek"] as? Number)?.toInt(),
            usualTimeMinutes = (this["usualTimeMinutes"] as? Number)?.toInt(),
            reminderTimeMinutes = (this["reminderTimeMinutes"] as? Number)?.toInt(),
            reminderTime2Minutes = (this["reminderTime2Minutes"] as? Number)?.toInt(),
            scheduledDaysMask = (this["scheduledDaysMask"] as? Number)?.toInt() ?: 127,
            notes = this["notes"] as? String,
            timesRemembered = (this["timesRemembered"] as? Number)?.toInt() ?: 0,
            timesForgotten = (this["timesForgotten"] as? Number)?.toInt() ?: 0,
            createdAtEpochMillis = (this["createdAtEpochMillis"] as Number).toLong(),
            lastUsedAtEpochMillis = (this["lastUsedAtEpochMillis"] as? Number)?.toLong(),
            isActive = this["isActive"] as? Boolean ?: true,
            isOneOff = this["isOneOff"] as? Boolean ?: false,
            dueAtEpochMillis = (this["dueAtEpochMillis"] as? Number)?.toLong(),
            recurrenceType = this["recurrenceType"] as? String ?: "WEEKDAYS",
            customSoundUri = this["customSoundUri"] as? String,
            isCompleted = this["isCompleted"] as? Boolean ?: false,
            syncUuid = this["syncUuid"] as? String ?: "",
            updatedAtEpochMillis = (this["updatedAtEpochMillis"] as? Number)?.toLong() ?: 0L
        )
    } catch (e: Exception) {
        null
    }
}
