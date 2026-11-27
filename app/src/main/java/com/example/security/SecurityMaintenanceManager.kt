package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.security.NetworkSecurityPolicy
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.VozLibroDatabase
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit

private val Context.securityAuditDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vozlibro_security_audit"
)

enum class PlayUpdateStatus {
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADED,
    PLAY_UNAVAILABLE;

    companion object {
        fun fromRaw(raw: String?): PlayUpdateStatus =
            entries.firstOrNull { it.name == raw } ?: UP_TO_DATE
    }
}

data class SecurityAuditState(
    val lastCheckEpochMs: Long = 0L,
    val nextCheckEpochMs: Long = 0L,
    val integrityOk: Boolean = true,
    val playUpdateStatus: PlayUpdateStatus = PlayUpdateStatus.UP_TO_DATE,
    val cleanedTempFiles: Int = 0,
    val repairedCacheEntries: Int = 0,
    val autoMonthlyUpdateEnabled: Boolean = true,
    val appVersionName: String = "1.0",
    val isChecking: Boolean = false
)

object MonthlyUpdateHelper {
    const val THIRTY_DAYS_MILLIS = 30L * 24L * 60L * 60L * 1000L

    fun isMonthlyCheckDue(lastCheckEpochMs: Long, nowEpochMs: Long): Boolean {
        if (lastCheckEpochMs <= 0L) return true
        return (nowEpochMs - lastCheckEpochMs) >= THIRTY_DAYS_MILLIS
    }

    fun computeNextCheckEpochMs(nowEpochMs: Long): Long = nowEpochMs + THIRTY_DAYS_MILLIS
}

class MonthlySecurityWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            SecurityMaintenanceManager.runAudit(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Monthly security maintenance worker retry", e)
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "MonthlySecurityWorker"
    }
}

object SecurityMaintenanceManager {
    private const val TAG = "SecurityMaintenance"
    private const val UNIQUE_WORK_NAME = "vozlibro_monthly_security_update_check"
    private const val TEMP_SCAN_MAX_AGE_MS = 60L * 60L * 1000L

    private val KEY_LAST_CHECK = longPreferencesKey("last_check_ms")
    private val KEY_NEXT_CHECK = longPreferencesKey("next_check_ms")
    private val KEY_INTEGRITY_OK = booleanPreferencesKey("integrity_ok")
    private val KEY_PLAY_STATUS = stringPreferencesKey("play_update_status")
    private val KEY_CLEANED_TEMP = intPreferencesKey("cleaned_temp_files")
    private val KEY_REPAIRED_CACHE = intPreferencesKey("repaired_cache_entries")
    private val KEY_AUTO_MONTHLY_UPDATE = booleanPreferencesKey("auto_monthly_update_enabled")

    fun resolveAppVersionName(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
        }.getOrDefault("1.0")
    }

    fun observeAuditState(context: Context): Flow<SecurityAuditState> {
        val appContext = context.applicationContext
        val versionName = resolveAppVersionName(appContext)
        return appContext.securityAuditDataStore.data.map { prefs ->
            SecurityAuditState(
                lastCheckEpochMs = prefs[KEY_LAST_CHECK] ?: 0L,
                nextCheckEpochMs = prefs[KEY_NEXT_CHECK] ?: 0L,
                integrityOk = prefs[KEY_INTEGRITY_OK] ?: true,
                playUpdateStatus = PlayUpdateStatus.fromRaw(prefs[KEY_PLAY_STATUS]),
                cleanedTempFiles = prefs[KEY_CLEANED_TEMP] ?: 0,
                repairedCacheEntries = prefs[KEY_REPAIRED_CACHE] ?: 0,
                autoMonthlyUpdateEnabled = prefs[KEY_AUTO_MONTHLY_UPDATE] ?: true,
                appVersionName = versionName,
                isChecking = false
            )
        }
    }

    suspend fun setAutoMonthlyUpdateEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        appContext.securityAuditDataStore.edit { prefs ->
            prefs[KEY_AUTO_MONTHLY_UPDATE] = enabled
        }
        if (enabled) {
            scheduleMonthlyAudit(appContext)
        } else {
            runCatching {
                WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }

    fun scheduleMonthlyAudit(context: Context) {
        val appContext = context.applicationContext
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MonthlySecurityWorker>(30, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()

        runCatching {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Unable to schedule WorkManager monthly audit", err)
        }
    }

    suspend fun runAuditIfDueOrFirstLaunch(context: Context) {
        val appContext = context.applicationContext
        val current = observeAuditState(appContext).first()
        if (!current.autoMonthlyUpdateEnabled) return
        val now = System.currentTimeMillis()
        if (MonthlyUpdateHelper.isMonthlyCheckDue(current.lastCheckEpochMs, now) ||
            now >= current.nextCheckEpochMs
        ) {
            runAudit(appContext)
        }
    }

    suspend fun runAudit(context: Context): SecurityAuditState = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val currentAutoEnabled = observeAuditState(appContext).first().autoMonthlyUpdateEnabled
        val versionName = resolveAppVersionName(appContext)

        // 1. Purge stale temporary OCR camera photos and temporary TTS audio files
        var cleanedFiles = 0
        runCatching {
            appContext.cacheDir.listFiles()?.forEach { file ->
                val isTempScan = file.name.startsWith("book_scan_")
                val isTempAudio = file.name.startsWith("tts_temp_") || file.name.endsWith(".wav.tmp")
                if ((isTempScan || isTempAudio) &&
                    (now - file.lastModified() > TEMP_SCAN_MAX_AGE_MS || file.length() <= 44L)
                ) {
                    if (file.delete()) cleanedFiles += 1
                }
            }
        }

        // 2. Verify local offline cache isolation and repair broken audio entries
        var repairedEntries = 0
        runCatching {
            val dao = VozLibroDatabase.getInstance(appContext).offlineChapterDao()
            val activeUid = Firebase.auth.currentUser?.uid
            if (!activeUid.isNullOrBlank()) {
                repairedEntries += dao.deleteByUserNotEqual(activeUid)
            }
            val entries = dao.getAllEntries()
            val validAudioPaths = HashSet<String>(entries.size)
            entries.forEach { entry ->
                val audioPath = entry.localAudioPath
                if (!audioPath.isNullOrBlank()) {
                    val f = File(audioPath)
                    if (!f.exists() || f.length() <= 44L) {
                        runCatching { f.delete() }
                        dao.upsert(
                            entry.copy(
                                localAudioPath = null,
                                fileSizeBytes = entry.content.toByteArray().size.toLong()
                            )
                        )
                        repairedEntries += 1
                    } else {
                        validAudioPaths.add(f.absolutePath)
                    }
                }
            }

            // Sweep orphaned offline audio files or empty book folders left behind on disk
            val offlineRoot = File(appContext.filesDir, "offline_audio")
            if (offlineRoot.exists() && offlineRoot.isDirectory) {
                offlineRoot.listFiles()?.forEach { bookDir ->
                    if (bookDir.isDirectory) {
                        bookDir.listFiles()?.forEach { audioFile ->
                            if (!validAudioPaths.contains(audioFile.absolutePath)) {
                                if (audioFile.delete()) cleanedFiles += 1
                            }
                        }
                        if (bookDir.listFiles().isNullOrEmpty()) {
                            runCatching { bookDir.delete() }
                        }
                    } else if (!validAudioPaths.contains(bookDir.absolutePath)) {
                        if (bookDir.delete()) cleanedFiles += 1
                    }
                }
            }
        }

        // 3. Verify Firebase Auth session token & Android security posture
        val authHealthy = runCatching {
            val user = Firebase.auth.currentUser ?: return@runCatching true
            val token = withTimeoutOrNull(4500L) { user.getIdToken(false).await() }
            token != null
        }.getOrDefault(false)

        val backupDisabled = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) == 0
        val cleartextBlocked = !NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted
        val integrityOk = authHealthy && backupDisabled && cleartextBlocked

        // 4. Query Google Play In-App Updates for official signed monthly updates
        val playStatus = checkPlayUpdateStatus(appContext)
        val nextCheck = MonthlyUpdateHelper.computeNextCheckEpochMs(now)

        appContext.securityAuditDataStore.edit { prefs ->
            prefs[KEY_LAST_CHECK] = now
            prefs[KEY_NEXT_CHECK] = nextCheck
            prefs[KEY_INTEGRITY_OK] = integrityOk
            prefs[KEY_PLAY_STATUS] = playStatus.name
            prefs[KEY_CLEANED_TEMP] = cleanedFiles
            prefs[KEY_REPAIRED_CACHE] = repairedEntries
            prefs[KEY_AUTO_MONTHLY_UPDATE] = currentAutoEnabled
        }

        SecurityAuditState(
            lastCheckEpochMs = now,
            nextCheckEpochMs = nextCheck,
            integrityOk = integrityOk,
            playUpdateStatus = playStatus,
            cleanedTempFiles = cleanedFiles,
            repairedCacheEntries = repairedEntries,
            autoMonthlyUpdateEnabled = currentAutoEnabled,
            appVersionName = versionName,
            isChecking = false
        )
    }

    private suspend fun checkPlayUpdateStatus(context: Context): PlayUpdateStatus {
        return try {
            val manager = AppUpdateManagerFactory.create(context)
            val info = withTimeoutOrNull(4000L) { manager.appUpdateInfo.await() }
                ?: return PlayUpdateStatus.PLAY_UNAVAILABLE
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> PlayUpdateStatus.DOWNLOADED
                info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> PlayUpdateStatus.UPDATE_AVAILABLE
                info.updateAvailability() == UpdateAvailability.UPDATE_NOT_AVAILABLE -> PlayUpdateStatus.UP_TO_DATE
                else -> PlayUpdateStatus.UP_TO_DATE
            }
        } catch (e: Exception) {
            Log.d(TAG, "Play Store update check unavailable in this environment: ${e.message}")
            PlayUpdateStatus.PLAY_UNAVAILABLE
        }
    }
}
