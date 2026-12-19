package com.example.data

import com.example.auth.awaitFirebaseTask
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

sealed interface CloudWorkspaceSnapshot {
    data object NotCreatedYet : CloudWorkspaceSnapshot
    data class Exists(
        val profile: StudentProfile,
        val academicYears: List<AcademicYearWithSemesters>,
        val calculatorEntries: Map<Long, CalculatorSubjectInput>,
        val timetable: Map<String, List<TimetablePeriod>> = emptyMap(),
        val timetableSettings: TimetableSettings = TimetableSettings(),
        val createdAt: Timestamp? = null
    ) : CloudWorkspaceSnapshot
}

sealed interface ServerFetchResult {
    data class Exists(val snapshot: CloudWorkspaceSnapshot.Exists) : ServerFetchResult
    data object NotFoundOnServer : ServerFetchResult
    data class UnavailableOffline(val error: Exception) : ServerFetchResult
}

class FirestoreWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    @Volatile
    private var cachedCreatedAt: Timestamp? = null

    @Volatile
    private var confirmedServerDocExists: Boolean = false

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun fetchWorkspaceServerFirst(userId: String): ServerFetchResult {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch while fetching workspace." }
            val docRef = db.collection("users").document(uid)

            val serverSnap = try {
                docRef.get(Source.SERVER)
                    .addOnFailureListener { err ->
                        handleFirestoreError(err, OperationType.GET, path)
                    }
                    .awaitFirebaseTask()
            } catch (serverErr: Exception) {
                if (serverErr is CancellationException) throw serverErr
                val cacheSnap = try {
                    docRef.get(Source.CACHE)
                        .addOnFailureListener { err ->
                            handleFirestoreError(err, OperationType.GET, path)
                        }
                        .awaitFirebaseTask()
                } catch (cacheErr: Exception) {
                    if (cacheErr is CancellationException) throw cacheErr
                    null
                }
                if (cacheSnap != null && cacheSnap.exists()) {
                    val parsed = parseWorkspaceSnapshot(cacheSnap)
                    if (parsed is CloudWorkspaceSnapshot.Exists) {
                        confirmedServerDocExists = true
                        parsed.createdAt?.let { cachedCreatedAt = it }
                        return ServerFetchResult.Exists(parsed)
                    }
                }
                return ServerFetchResult.UnavailableOffline(serverErr)
            }

            if (!serverSnap.exists()) {
                confirmedServerDocExists = false
                cachedCreatedAt = null
                ServerFetchResult.NotFoundOnServer
            } else {
                val parsed = parseWorkspaceSnapshot(serverSnap)
                if (parsed is CloudWorkspaceSnapshot.Exists) {
                    confirmedServerDocExists = true
                    parsed.createdAt?.let { cachedCreatedAt = it }
                    ServerFetchResult.Exists(parsed)
                } else {
                    confirmedServerDocExists = false
                    ServerFetchResult.NotFoundOnServer
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            ServerFetchResult.UnavailableOffline(e)
        }
    }

    fun observeWorkspace(userId: String): Flow<CloudWorkspaceSnapshot> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch while observing workspace." }
        val docRef = db.collection("users").document(uid)
        val path = docRef.path

        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    // Do not mistake an empty cold local cache for a missing server document.
                    if (!snapshot.exists() && snapshot.metadata.isFromCache) {
                        null
                    } else {
                        val parsed = parseWorkspaceSnapshot(snapshot)
                        if (parsed is CloudWorkspaceSnapshot.Exists) {
                            confirmedServerDocExists = true
                            parsed.createdAt?.let { cachedCreatedAt = it }
                        }
                        parsed
                    }
                }
                .filterNotNull()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createWorkspace(
        userId: String,
        profile: StudentProfile,
        academicYears: List<AcademicYearWithSemesters>,
        calculatorEntries: Map<Long, CalculatorSubjectInput>,
        timetable: Map<String, List<TimetablePeriod>> = emptyMap(),
        timetableSettings: TimetableSettings = TimetableSettings()
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user workspace write." }
            val docRef = db.collection("users").document(uid)
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "profile" to profileToMap(profile),
                "academicYears" to academicYearsToList(academicYears),
                "calculatorEntries" to calculatorEntriesToMap(calculatorEntries),
                "timetable" to timetableToMap(timetable),
                "timetableSettings" to timetableSettingsToMap(timetableSettings),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload)
                .addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.CREATE, path)
                }
                .awaitFirebaseTask()
            confirmedServerDocExists = true
            runCatching {
                val createdSnap = docRef.get(Source.DEFAULT).awaitFirebaseTask()
                createdSnap.getTimestamp("createdAt")?.let { cachedCreatedAt = it }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveFullWorkspace(
        userId: String,
        profile: StudentProfile,
        academicYears: List<AcademicYearWithSemesters>,
        calculatorEntries: Map<Long, CalculatorSubjectInput>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user workspace save." }
            val docRef = db.collection("users").document(uid)

            var exists = confirmedServerDocExists
            if (!exists) {
                val checkSnap = runCatching {
                    docRef.get(Source.DEFAULT)
                        .addOnFailureListener { err ->
                            handleFirestoreError(err, OperationType.GET, path)
                        }
                        .awaitFirebaseTask()
                }.getOrNull()
                if (checkSnap != null && checkSnap.exists()) {
                    exists = true
                    confirmedServerDocExists = true
                    checkSnap.getTimestamp("createdAt")?.let { cachedCreatedAt = it }
                }
            }

            if (!exists) {
                return createWorkspace(
                    userId = uid,
                    profile = profile,
                    academicYears = academicYears,
                    calculatorEntries = calculatorEntries
                )
            }

            // Use update() on existing documents so timetable, timetableSettings, userId, and createdAt
            // are strictly preserved while deleted academicYears/calculatorEntries keys are cleanly removed.
            val updatePayload = hashMapOf<String, Any>(
                "profile" to profileToMap(profile),
                "academicYears" to academicYearsToList(academicYears),
                "calculatorEntries" to calculatorEntriesToMap(calculatorEntries),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updatePayload)
                .addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, path)
                }
                .awaitFirebaseTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveTimetable(
        userId: String,
        timetable: Map<String, List<TimetablePeriod>>,
        fallbackProfile: StudentProfile = StudentProfile(),
        fallbackYears: List<AcademicYearWithSemesters> = emptyList(),
        fallbackCalc: Map<Long, CalculatorSubjectInput> = emptyMap(),
        fallbackSettings: TimetableSettings = TimetableSettings()
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user timetable write." }
            val normalized = TimetableScheduleHelper.normalizeTimetable(timetable)
            if (!ensureDocExists(uid, fallbackProfile, fallbackYears, fallbackCalc, normalized, fallbackSettings)) {
                return Result.success(Unit)
            }
            val payload = hashMapOf<String, Any>(
                "timetable" to timetableToMap(normalized),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .set(payload, SetOptions.merge())
                .addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, path)
                }
                .awaitFirebaseTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveTimetableSettings(
        userId: String,
        settings: TimetableSettings,
        fallbackProfile: StudentProfile = StudentProfile(),
        fallbackYears: List<AcademicYearWithSemesters> = emptyList(),
        fallbackCalc: Map<Long, CalculatorSubjectInput> = emptyMap(),
        fallbackTimetable: Map<String, List<TimetablePeriod>> = emptyMap()
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user timetableSettings write." }
            if (!ensureDocExists(uid, fallbackProfile, fallbackYears, fallbackCalc, fallbackTimetable, settings)) {
                return Result.success(Unit)
            }
            val payload = hashMapOf<String, Any>(
                "timetableSettings" to timetableSettingsToMap(settings),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .set(payload, SetOptions.merge())
                .addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, path)
                }
                .awaitFirebaseTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Returns true if the document already existed (so caller should merge-update),
     * or false if it was just created with all required fields already included.
     */
    private suspend fun ensureDocExists(
        uid: String,
        profile: StudentProfile,
        years: List<AcademicYearWithSemesters>,
        calc: Map<Long, CalculatorSubjectInput>,
        timetable: Map<String, List<TimetablePeriod>>,
        settings: TimetableSettings
    ): Boolean {
        if (confirmedServerDocExists) return true
        val docRef = db.collection("users").document(uid)
        val snap = runCatching { docRef.get(Source.DEFAULT).awaitFirebaseTask() }.getOrNull()
        if (snap != null && snap.exists()) {
            confirmedServerDocExists = true
            snap.getTimestamp("createdAt")?.let { cachedCreatedAt = it }
            return true
        }
        val createRes = createWorkspace(
            userId = uid,
            profile = profile,
            academicYears = years,
            calculatorEntries = calc,
            timetable = timetable,
            timetableSettings = settings
        )
        if (createRes.isFailure) {
            throw createRes.exceptionOrNull() ?: IllegalStateException("Failed to create workspace")
        }
        return false
    }

    suspend fun updateAcademicYears(
        userId: String,
        academicYears: List<AcademicYearWithSemesters>
    ): Result<Unit> {
        return updateWorkspaceFields(
            userId = userId,
            fields = hashMapOf(
                "academicYears" to academicYearsToList(academicYears),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
    }

    suspend fun updateProfile(
        userId: String,
        profile: StudentProfile
    ): Result<Unit> {
        return updateWorkspaceFields(
            userId = userId,
            fields = hashMapOf(
                "profile" to profileToMap(profile),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
    }

    suspend fun updateCalculatorEntries(
        userId: String,
        calculatorEntries: Map<Long, CalculatorSubjectInput>
    ): Result<Unit> {
        return updateWorkspaceFields(
            userId = userId,
            fields = hashMapOf(
                "calculatorEntries" to calculatorEntriesToMap(calculatorEntries),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
    }

    suspend fun updateAllWorkspaceData(
        userId: String,
        profile: StudentProfile,
        academicYears: List<AcademicYearWithSemesters>,
        calculatorEntries: Map<Long, CalculatorSubjectInput>
    ): Result<Unit> {
        return saveFullWorkspace(
            userId = userId,
            profile = profile,
            academicYears = academicYears,
            calculatorEntries = calculatorEntries
        )
    }

    private suspend fun updateWorkspaceFields(
        userId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user workspace update." }
            db.collection("users").document(uid)
                .set(fields, SetOptions.merge())
                .addOnFailureListener { err ->
                    handleFirestoreError(err, OperationType.UPDATE, path)
                }
                .awaitFirebaseTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun createConfiguredFirestore(databaseId: String): FirebaseFirestore {
            val firestore = FirebaseFirestore.getInstance(databaseId)
            runCatching {
                firestore.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            }
            return firestore
        }

        internal fun parseWorkspaceSnapshot(snapshot: DocumentSnapshot): CloudWorkspaceSnapshot {
            if (!snapshot.exists()) return CloudWorkspaceSnapshot.NotCreatedYet
            val data = snapshot.data ?: return CloudWorkspaceSnapshot.NotCreatedYet
            val profile = parseProfile(data["profile"] as? Map<*, *>)
            val years = parseAcademicYears(data["academicYears"] as? List<*>)
            val calc = parseCalculatorEntries(data["calculatorEntries"] as? Map<*, *>)
            val timetable = parseTimetable(data["timetable"] as? Map<*, *>)
            val timetableSettings = parseTimetableSettings(data["timetableSettings"] as? Map<*, *>)
            val createdAt = snapshot.getTimestamp("createdAt")
            return CloudWorkspaceSnapshot.Exists(
                profile = profile,
                academicYears = years,
                calculatorEntries = calc,
                timetable = timetable,
                timetableSettings = timetableSettings,
                createdAt = createdAt
            )
        }

        internal fun profileToMap(profile: StudentProfile): Map<String, Any> {
            return hashMapOf(
                "name" to profile.name.trim().take(120),
                "studentId" to profile.studentId.trim().take(60),
                "branch" to profile.branch.trim().take(60),
                "email" to profile.email.trim().take(200),
                "autoSendEnabled" to profile.autoSendEnabled
            )
        }

        internal fun academicYearsToList(years: List<AcademicYearWithSemesters>): List<Map<String, Any>> {
            return years.take(40).map { ay ->
                hashMapOf<String, Any>(
                    "id" to ay.year.id,
                    "title" to ay.year.title,
                    "sortOrder" to ay.year.sortOrder,
                    "completed" to ay.year.isCompleted,
                    "sem1" to semesterToMap(ay.sem1),
                    "sem2" to semesterToMap(ay.sem2)
                )
            }
        }

        private fun semesterToMap(sem: SemesterWithSubjects): Map<String, Any> {
            val map = hashMapOf<String, Any?>(
                "id" to sem.semester.id,
                "academicYearId" to sem.semester.academicYearId,
                "semesterNumber" to sem.semester.semesterNumber,
                "sgpaText" to sem.semester.sgpaText,
                "sgpa" to sem.semester.sgpa,
                "completed" to sem.semester.isCompleted,
                "subjects" to sem.subjects.map { subj -> subjectToMap(subj) }
            )
            @Suppress("UNCHECKED_CAST")
            return map.filterValues { it != null } as Map<String, Any>
        }

        private fun subjectToMap(subject: SubjectEntity): Map<String, Any> {
            return hashMapOf(
                "id" to subject.id,
                "semesterId" to subject.semesterId,
                "name" to subject.name,
                "lab" to subject.isLab,
                "sortOrder" to subject.sortOrder,
                "mid1" to subject.mid1,
                "mid2" to subject.mid2,
                "mid3" to subject.mid3,
                "semMarks" to subject.semMarks,
                "grade" to subject.grade
            )
        }

        internal fun calculatorEntriesToMap(
            inputs: Map<Long, CalculatorSubjectInput>
        ): Map<String, Map<String, Any>> {
            val result = linkedMapOf<String, Map<String, Any>>()
            var count = 0
            inputs.forEach { (subjectId, entry) ->
                if (count >= 500) return@forEach
                if (entry.creditsText.isNotBlank() || entry.grade.isNotBlank()) {
                    result[subjectId.toString()] = hashMapOf(
                        "credits" to entry.creditsText,
                        "grade" to entry.grade
                    )
                    count++
                }
            }
            return result
        }

        private fun parseProfile(raw: Map<*, *>?): StudentProfile {
            if (raw == null) return StudentProfile()
            return StudentProfile(
                name = (raw["name"] as? String).orEmpty(),
                studentId = (raw["studentId"] as? String).orEmpty(),
                branch = (raw["branch"] as? String).orEmpty(),
                email = (raw["email"] as? String).orEmpty(),
                autoSendEnabled = raw["autoSendEnabled"] as? Boolean ?: false
            )
        }

        private fun parseAcademicYears(rawList: List<*>?): List<AcademicYearWithSemesters> {
            if (rawList == null) return emptyList()
            return rawList.mapIndexedNotNull { idx, item ->
                val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
                val yearId = (map["id"] as? Number)?.toLong() ?: (idx + 1).toLong()
                val title = (map["title"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                val sortOrder = (map["sortOrder"] as? Number)?.toInt() ?: idx
                val completed = (map["completed"] as? Boolean) ?: (map["isCompleted"] as? Boolean) ?: false

                val sem1 = parseSemester(map["sem1"] as? Map<*, *>, yearId, 1)
                val sem2 = parseSemester(map["sem2"] as? Map<*, *>, yearId, 2)
                AcademicYearWithSemesters(
                    year = AcademicYearEntity(
                        id = yearId,
                        title = title,
                        sortOrder = sortOrder,
                        isCompleted = completed
                    ),
                    sem1 = sem1,
                    sem2 = sem2
                )
            }
        }

        private fun parseSemester(
            raw: Map<*, *>?,
            yearId: Long,
            defaultSemNum: Int
        ): SemesterWithSubjects {
            if (raw == null) {
                return SemesterWithSubjects(
                    semester = SemesterEntity(
                        id = 0L,
                        academicYearId = yearId,
                        semesterNumber = defaultSemNum
                    ),
                    subjects = emptyList()
                )
            }
            val semId = (raw["id"] as? Number)?.toLong() ?: 0L
            val semNum = (raw["semesterNumber"] as? Number)?.toInt() ?: defaultSemNum
            val sgpaText = (raw["sgpaText"] as? String).orEmpty()
            val sgpa = (raw["sgpa"] as? Number)?.toDouble()?.takeIf { it.isFinite() }
            val completed = (raw["completed"] as? Boolean) ?: (raw["isCompleted"] as? Boolean) ?: false

            val rawSubjects = raw["subjects"] as? List<*> ?: emptyList<Any?>()
            val subjects = rawSubjects.mapIndexedNotNull { sIdx, subjItem ->
                val sMap = subjItem as? Map<*, *> ?: return@mapIndexedNotNull null
                val name = (sMap["name"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                SubjectEntity(
                    id = (sMap["id"] as? Number)?.toLong() ?: 0L,
                    semesterId = semId,
                    name = name,
                    isLab = (sMap["lab"] as? Boolean) ?: (sMap["isLab"] as? Boolean) ?: false,
                    sortOrder = (sMap["sortOrder"] as? Number)?.toInt() ?: sIdx,
                    mid1 = (sMap["mid1"] as? String).orEmpty(),
                    mid2 = (sMap["mid2"] as? String).orEmpty(),
                    mid3 = (sMap["mid3"] as? String).orEmpty(),
                    semMarks = (sMap["semMarks"] as? String).orEmpty(),
                    grade = (sMap["grade"] as? String).orEmpty()
                )
            }

            return SemesterWithSubjects(
                semester = SemesterEntity(
                    id = semId,
                    academicYearId = yearId,
                    semesterNumber = semNum,
                    sgpaText = sgpaText,
                    sgpa = sgpa,
                    isCompleted = completed
                ),
                subjects = subjects
            )
        }

        private fun parseCalculatorEntries(raw: Map<*, *>?): Map<Long, CalculatorSubjectInput> {
            if (raw == null) return emptyMap()
            val result = linkedMapOf<Long, CalculatorSubjectInput>()
            raw.forEach { (k, v) ->
                val subjectId = k?.toString()?.toLongOrNull() ?: return@forEach
                val entryMap = v as? Map<*, *> ?: return@forEach
                val credits = (entryMap["credits"] as? String).orEmpty()
                val grade = (entryMap["grade"] as? String).orEmpty()
                if (credits.isNotBlank() || grade.isNotBlank()) {
                    result[subjectId] = CalculatorSubjectInput(
                        creditsText = credits,
                        grade = grade
                    )
                }
            }
            return result
        }

        internal fun timetableToMap(
            timetable: Map<String, List<TimetablePeriod>>
        ): Map<String, List<Map<String, Any>>> {
            val normalized = TimetableScheduleHelper.normalizeTimetable(timetable)
            val result = linkedMapOf<String, List<Map<String, Any>>>()
            TIMETABLE_DAYS.forEach { day ->
                val list = normalized[day].orEmpty().take(24).map { period ->
                    val entry = hashMapOf<String, Any>(
                        "subject" to period.subject.trim().take(80),
                        "startTime" to period.startTime,
                        "endTime" to period.endTime
                    )
                    period.customReminderMinutes?.takeIf { it in 1..180 }?.let {
                        entry["customReminderMinutes"] = it
                    }
                    entry
                }
                result[day] = list
            }
            return result
        }

        internal fun timetableSettingsToMap(
            settings: TimetableSettings
        ): Map<String, Any?> {
            return hashMapOf(
                "globalReminderMinutes" to settings.globalReminderMinutes?.takeIf { it in 1..180 }
            )
        }

        internal fun parseTimetable(raw: Map<*, *>?): Map<String, List<TimetablePeriod>> {
            if (raw == null) return emptyMap()
            val result = linkedMapOf<String, List<TimetablePeriod>>()
            TIMETABLE_DAYS.forEach { day ->
                val rawList = raw[day] as? List<*> ?: emptyList<Any?>()
                val periods = rawList.mapNotNull { item ->
                    val map = item as? Map<*, *> ?: return@mapNotNull null
                    val subject = (map["subject"] as? String).orEmpty().trim()
                    val startTime = TimetableScheduleHelper.normalizeTime(
                        (map["startTime"] as? String).orEmpty()
                    ) ?: return@mapNotNull null
                    val endTime = TimetableScheduleHelper.normalizeTime(
                        (map["endTime"] as? String).orEmpty()
                    ) ?: return@mapNotNull null
                    val custom = (map["customReminderMinutes"] as? Number)?.toInt()?.takeIf { it in 1..180 }
                    TimetablePeriod(
                        subject = subject.ifEmpty { "Free" },
                        startTime = startTime,
                        endTime = endTime,
                        customReminderMinutes = custom
                    )
                }
                result[day] = TimetableScheduleHelper.sortedPeriods(periods)
            }
            return result
        }

        internal fun parseTimetableSettings(raw: Map<*, *>?): TimetableSettings {
            if (raw == null) return TimetableSettings()
            val minutes = (raw["globalReminderMinutes"] as? Number)?.toInt()?.takeIf { it in 1..180 }
            return TimetableSettings(globalReminderMinutes = minutes)
        }
    }
}
