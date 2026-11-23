package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class RecallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "memories"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSharedLists(userId: String): Flow<List<SharedList>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "shared_lists"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SharedList::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /** Persists per-user preferences. Uses merge so it also works before the profile doc exists. */
    suspend fun updatePreferences(
        userId: String,
        aiAutoOrganize: Boolean? = null,
        alarmSound: String? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            aiAutoOrganize?.let { updates["aiAutoOrganize"] = it }
            alarmSound?.let { updates["alarmSound"] = it.take(40) }
            db.collection("users").document(userId)
                .set(updates, com.google.firebase.firestore.SetOptions.merge())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String? = null,
        avatarUri: String? = null,
        youtubeChannel: String? = null,
        savedVideos: List<String>? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(userId)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            ).apply {
                displayName?.trim()?.takeIf { it.isNotBlank() }?.let { put("displayName", it.take(80)) }
                avatarUri?.trim()?.let { put("avatarUri", it.take(2000)) }
                youtubeChannel?.trim()?.let { put("youtubeChannel", it.take(200)) }
                savedVideos?.let { list ->
                    put("savedVideos", list.map { it.trim().take(500) }.filter { it.isNotBlank() }.distinct().take(30))
                }
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureUserProfileAndSeedSamples(
        userId: String,
        displayName: String
    ): Result<Unit> {
        val userPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(uid)
            val snapshot = userRef.get().await()
            val alreadySeeded = snapshot.exists() && snapshot.getBoolean("samplesSeeded") == true
            if (alreadySeeded) {
                return Result.success(Unit)
            }

            val safeName = displayName.trim().ifBlank { "Recall User" }.take(80)
            val batch = db.batch()

            if (!snapshot.exists()) {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "samplesSeeded" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to safeName,
                        "samplesSeeded" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Seed two collaboration-ready spaces
            val personalListRef = db.collection("shared_lists").document()
            val workListRef = db.collection("shared_lists").document()
            batch.set(
                personalListRef,
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Personal",
                    "description" to "Daily thoughts, errands, and personal reminders",
                    "accentKey" to SpaceAccent.FOREST.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                workListRef,
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Work & Study",
                    "description" to "Project sprints, deadlines, and shared notes",
                    "accentKey" to SpaceAccent.SLATE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val now = System.currentTimeMillis()
            val samples = listOf(
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Submit quarterly design review notes",
                    content = "Send final accessibility checklist and prototype feedback to Maya before EOD.",
                    category = MemoryCategory.URGENT,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = true,
                    tags = listOf("design", "deadline", "review"),
                    subtasks = listOf("Export contrast audit", "Attach screen recordings", "Ping Maya"),
                    completedSubtasks = listOf("Export contrast audit"),
                    sharedListId = workListRef.id,
                    sharedListName = "Work & Study",
                    reminderAtMillis = now - TimeUnit.HOURS.toMillis(2),
                    snoozedUntilMillis = null,
                    aiOrganized = true,
                    aiNote = "Flagged Urgent due to deadline language; extracted 3 steps."
                ),
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Pick up oat milk & fresh sourdough",
                    content = "Stop by the corner bakery on the way home around 5:30 PM.",
                    category = MemoryCategory.REMINDERS,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = true,
                    tags = listOf("groceries", "errands"),
                    subtasks = listOf("Oat milk", "Sourdough loaf", "Sparkling water"),
                    completedSubtasks = emptyList(),
                    sharedListId = personalListRef.id,
                    sharedListName = "Personal",
                    reminderAtMillis = now + TimeUnit.HOURS.toMillis(4),
                    snoozedUntilMillis = null,
                    aiOrganized = true,
                    aiNote = "Scheduled reminder for later today based on 5:30 PM cue."
                ),
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Book dental checkup for next week",
                    content = "Call Dr. Patel's clinic tomorrow morning to confirm Thursday slot.",
                    category = MemoryCategory.PERSONAL,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = true,
                    tags = listOf("health", "call"),
                    subtasks = listOf("Check insurance card", "Confirm Thursday 10 AM"),
                    completedSubtasks = emptyList(),
                    sharedListId = personalListRef.id,
                    sharedListName = "Personal",
                    reminderAtMillis = now + TimeUnit.DAYS.toMillis(1),
                    snoozedUntilMillis = null,
                    aiOrganized = true,
                    aiNote = "Detected follow-up phone call scheduled for tomorrow."
                ),
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Weekend cabin packing & recipe idea",
                    content = "Try making rosemary focaccia in cast iron. Bring wool blankets, pour-over dripper, and offline trail map.",
                    category = MemoryCategory.IDEAS,
                    status = MemoryStatus.ACTIVE,
                    actionableTask = false,
                    tags = listOf("weekend", "cooking", "travel"),
                    subtasks = listOf("Download offline map", "Pack pour-over kit"),
                    completedSubtasks = emptyList(),
                    sharedListId = personalListRef.id,
                    sharedListName = "Personal",
                    reminderAtMillis = null,
                    snoozedUntilMillis = null,
                    aiOrganized = true,
                    aiNote = "Saved under Ideas with 2 prep reminders extracted."
                ),
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Renew cloud domain & SSL cert",
                    content = "Verify auto-renewal billing card on registrar before month-end.",
                    category = MemoryCategory.WORK,
                    status = MemoryStatus.SNOOZED,
                    actionableTask = true,
                    tags = listOf("infra", "billing"),
                    subtasks = listOf("Check registrar billing"),
                    completedSubtasks = emptyList(),
                    sharedListId = workListRef.id,
                    sharedListName = "Work & Study",
                    reminderAtMillis = now + TimeUnit.DAYS.toMillis(3),
                    snoozedUntilMillis = now + TimeUnit.DAYS.toMillis(2),
                    aiOrganized = true,
                    aiNote = "Snoozed until later this week."
                ),
                buildMemoryCreateMap(
                    ownerId = uid,
                    memberUids = listOf(uid),
                    title = "Read Chapter 4 on distributed caches",
                    content = "Finished summarizing write-behind vs write-through trade-offs for study group.",
                    category = MemoryCategory.WORK,
                    status = MemoryStatus.COMPLETED,
                    actionableTask = true,
                    tags = listOf("study", "reading"),
                    subtasks = listOf("Highlight key diagrams", "Post summary"),
                    completedSubtasks = listOf("Highlight key diagrams", "Post summary"),
                    sharedListId = workListRef.id,
                    sharedListName = "Work & Study",
                    reminderAtMillis = null,
                    snoozedUntilMillis = null,
                    aiOrganized = true,
                    aiNote = "All study steps completed."
                )
            )

            samples.forEach { payload ->
                val memRef = db.collection("memories").document()
                batch.set(memRef, payload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun createMemory(
        title: String,
        content: String,
        category: MemoryCategory,
        status: MemoryStatus = MemoryStatus.ACTIVE,
        actionableTask: Boolean = false,
        tags: List<String> = emptyList(),
        subtasks: List<String> = emptyList(),
        sharedListId: String? = null,
        sharedListName: String = "Personal",
        memberUids: List<String>? = null,
        reminderAtMillis: Long? = null,
        photoUri: String? = null,
        youtubeUrl: String? = null,
        aiOrganized: Boolean = false,
        aiNote: String? = null
    ): Result<String> {
        var docPath = "memories"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("memories").document()
            docPath = docRef.path
            val finalMembers = ((memberUids ?: emptyList()) + uid).distinct().take(10)
            val payload = buildMemoryCreateMap(
                ownerId = uid,
                memberUids = finalMembers,
                title = title,
                content = content,
                category = category,
                status = status,
                actionableTask = actionableTask,
                tags = tags,
                subtasks = subtasks,
                completedSubtasks = emptyList(),
                sharedListId = sharedListId,
                sharedListName = sharedListName,
                reminderAtMillis = reminderAtMillis,
                snoozedUntilMillis = null,
                photoUri = photoUri,
                youtubeUrl = youtubeUrl,
                aiOrganized = aiOrganized,
                aiNote = aiNote
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memory: MemoryItem,
        title: String = memory.title,
        content: String = memory.content,
        category: MemoryCategory = memory.categoryEnum,
        status: MemoryStatus = memory.statusEnum,
        actionableTask: Boolean = memory.actionableTask,
        tags: List<String> = memory.tags,
        subtasks: List<String> = memory.subtasks,
        completedSubtasks: List<String> = memory.completedSubtasks,
        sharedListId: String? = memory.sharedListId,
        sharedListName: String = memory.sharedListName,
        memberUids: List<String> = memory.memberUids,
        reminderAtMillis: Long? = memory.reminderAtMillis,
        snoozedUntilMillis: Long? = memory.snoozedUntilMillis,
        photoUri: String? = memory.photoUri,
        youtubeUrl: String? = memory.youtubeUrl,
        aiOrganized: Boolean = memory.aiOrganized,
        aiNote: String? = memory.aiNote
    ): Result<Unit> {
        val docPath = "memories/${memory.id}"
        return try {
            val uid = requireUserId()
            require(memory.id.isNotBlank()) { "Memory ID must not be blank" }
            val docRef = db.collection("memories").document(memory.id)
            val isOwner = memory.ownerId == uid

            val updates = if (isOwner) {
                val safeTitle = title.trim().ifBlank { content.trim().take(60) }.take(160)
                val safeContent = content.trim().ifBlank { safeTitle }.take(2500)
                val safeTags = tags.map { it.trim().take(24) }.filter { it.isNotBlank() }.distinct().take(8)
                val safeSubtasks = subtasks.map { it.trim().take(120) }.filter { it.isNotBlank() }.distinct().take(10)
                val safeCompleted = completedSubtasks.filter { it in safeSubtasks }.distinct().take(10)
                val safeMembers = (listOf(memory.ownerId) + memberUids).distinct().take(10)

                mutableMapOf<String, Any>(
                    "title" to safeTitle,
                    "content" to safeContent,
                    "category" to category.name,
                    "status" to status.name,
                    "actionableTask" to actionableTask,
                    "tags" to safeTags,
                    "subtasks" to safeSubtasks,
                    "completedSubtasks" to safeCompleted,
                    "sharedListName" to sharedListName.trim().ifBlank { "Personal" }.take(60),
                    "memberUids" to safeMembers,
                    "aiOrganized" to aiOrganized,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).apply {
                    if (!sharedListId.isNullOrBlank()) {
                        put("sharedListId", sharedListId.trim().take(128))
                    } else if (memory.sharedListId != null) {
                        put("sharedListId", FieldValue.delete())
                    }
                    if (reminderAtMillis != null && reminderAtMillis >= 0L) {
                        put("reminderAtMillis", reminderAtMillis)
                    } else if (memory.reminderAtMillis != null) {
                        put("reminderAtMillis", FieldValue.delete())
                    }
                    if (snoozedUntilMillis != null && snoozedUntilMillis >= 0L) {
                        put("snoozedUntilMillis", snoozedUntilMillis)
                    } else if (memory.snoozedUntilMillis != null) {
                        put("snoozedUntilMillis", FieldValue.delete())
                    }
                    photoUri?.trim()?.takeIf { it.isNotBlank() }?.let { put("photoUri", it.take(2000)) }
                        ?: if (memory.photoUri != null) put("photoUri", FieldValue.delete()) else Unit
                    youtubeUrl?.trim()?.takeIf { it.isNotBlank() }?.let { put("youtubeUrl", it.take(500)) }
                        ?: if (memory.youtubeUrl != null) put("youtubeUrl", FieldValue.delete()) else Unit
                    val trimmedNote = aiNote?.trim()?.take(400)
                    if (!trimmedNote.isNullOrBlank()) {
                        put("aiNote", trimmedNote)
                    } else if (memory.aiNote != null) {
                        put("aiNote", FieldValue.delete())
                    }
                }
            } else {
                // Tier 2 collaborator update: only status, subtasks, completedSubtasks, reminder, snooze
                val safeSubtasks = subtasks.map { it.trim().take(120) }.filter { it.isNotBlank() }.distinct().take(10)
                val safeCompleted = completedSubtasks.filter { it in safeSubtasks }.distinct().take(10)
                mutableMapOf<String, Any>(
                    "status" to status.name,
                    "subtasks" to safeSubtasks,
                    "completedSubtasks" to safeCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).apply {
                    if (reminderAtMillis != null && reminderAtMillis >= 0L) {
                        put("reminderAtMillis", reminderAtMillis)
                    } else if (memory.reminderAtMillis != null) {
                        put("reminderAtMillis", FieldValue.delete())
                    }
                    if (snoozedUntilMillis != null && snoozedUntilMillis >= 0L) {
                        put("snoozedUntilMillis", snoozedUntilMillis)
                    } else if (memory.snoozedUntilMillis != null) {
                        put("snoozedUntilMillis", FieldValue.delete())
                    }
                }
            }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        val docPath = "memories/$memoryId"
        return try {
            requireUserId()
            require(memoryId.isNotBlank()) { "Memory ID must not be blank" }
            db.collection("memories").document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createSharedList(
        name: String,
        description: String,
        accent: SpaceAccent,
        category: com.example.model.SpaceCategory = com.example.model.SpaceCategory.PROJECTS,
        initialCollaboratorUid: String? = null
    ): Result<String> {
        var docPath = "shared_lists"
        return try {
            val uid = requireUserId()
            val safeName = name.trim().take(60)
            require(safeName.isNotBlank()) { "Space name cannot be empty" }
            val docRef = db.collection("shared_lists").document()
            docPath = docRef.path
            val members = buildList {
                add(uid)
                val extra = initialCollaboratorUid?.trim()
                if (!extra.isNullOrBlank() && extra != uid) add(extra.take(128))
            }
            docRef.set(
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to members,
                    "name" to safeName,
                    "description" to description.trim().take(200),
                    "accentKey" to accent.name,
                    "category" to category.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCollaboratorToSharedList(
        list: SharedList,
        collaboratorUid: String
    ): Result<Unit> {
        val docPath = "shared_lists/${list.id}"
        return try {
            requireUserId()
            val cleanUid = collaboratorUid.trim().take(128)
            require(cleanUid.isNotBlank()) { "Collaborator ID cannot be empty" }
            val updatedMembers = (listOf(list.ownerId) + list.memberUids + cleanUid).distinct().take(10)
            db.collection("shared_lists").document(list.id)
                .update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun buildMemoryCreateMap(
        ownerId: String,
        memberUids: List<String>,
        title: String,
        content: String,
        category: MemoryCategory,
        status: MemoryStatus,
        actionableTask: Boolean,
        tags: List<String>,
        subtasks: List<String>,
        completedSubtasks: List<String>,
        sharedListId: String?,
        sharedListName: String,
        reminderAtMillis: Long?,
        snoozedUntilMillis: Long?,
        photoUri: String? = null,
        youtubeUrl: String? = null,
        aiOrganized: Boolean,
        aiNote: String?
    ): Map<String, Any> {
        val safeContent = content.trim().ifBlank { title.trim() }.take(2500)
        val safeTitle = title.trim().ifBlank { safeContent.take(64) }.take(160)
        val safeMembers = (listOf(ownerId) + memberUids).distinct().take(10)
        val safeTags = tags.map { it.trim().take(24) }.filter { it.isNotBlank() }.distinct().take(8)
        val safeSubtasks = subtasks.map { it.trim().take(120) }.filter { it.isNotBlank() }.distinct().take(10)
        val safeCompleted = completedSubtasks.filter { it in safeSubtasks }.distinct().take(10)
        val safeListName = sharedListName.trim().ifBlank { "Personal" }.take(60)

        val rawMap = mutableMapOf<String, Any?>(
            "ownerId" to ownerId,
            "memberUids" to safeMembers,
            "title" to safeTitle,
            "content" to safeContent,
            "category" to category.name,
            "status" to status.name,
            "actionableTask" to actionableTask,
            "tags" to safeTags,
            "subtasks" to safeSubtasks,
            "completedSubtasks" to safeCompleted,
            "sharedListId" to sharedListId?.trim()?.take(128)?.ifBlank { null },
            "sharedListName" to safeListName,
            "reminderAtMillis" to reminderAtMillis?.takeIf { it >= 0L },
            "snoozedUntilMillis" to snoozedUntilMillis?.takeIf { it >= 0L },
            "photoUri" to photoUri?.trim()?.take(2000)?.ifBlank { null },
            "youtubeUrl" to youtubeUrl?.trim()?.take(500)?.ifBlank { null },
            "aiOrganized" to aiOrganized,
            "aiNote" to aiNote?.trim()?.take(400)?.ifBlank { null },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return rawMap.filterValues { it != null } as Map<String, Any>
    }
}
