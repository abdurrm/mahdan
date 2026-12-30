package id.mahdan.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import id.mahdan.app.MainActivity
import id.mahdan.app.MahdanApp
import id.mahdan.app.R
import id.mahdan.app.ai.MuaalemAnalyzer
import id.mahdan.app.audio.AudioDecoder
import id.mahdan.app.domain.AiState
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.Status
import id.mahdan.app.drive.ConsentRequired
import id.mahdan.app.drive.DriveException
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

object Work {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // APPEND: perubahan yang dibuat saat sinkronisasi berjalan tetap kebagian giliran.
        WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(online).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("sync-periodic", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun analyze(context: Context, setoranId: String) {
        val request = OneTimeWorkRequestBuilder<AnalyzeWorker>()
            .setConstraints(online)
            .setInputData(workDataOf(AnalyzeWorker.ID to setoranId))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("analyze-$setoranId", ExistingWorkPolicy.KEEP, request)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = MahdanApp.container(applicationContext)
        if (!container.settings.settings.first().driveConnected) return Result.success()
        return try {
            container.sync.syncAll().forEach { Notifications.feedback(applicationContext, it) }
            Result.success()
        } catch (_: ConsentRequired) {
            container.settings.setDriveConnected(false)
            Result.success()
        } catch (e: DriveException) {
            if (e.isRetryable) Result.retry() else Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }
}

class AnalyzeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ID) ?: return Result.failure()
        val container = MahdanApp.container(applicationContext)
        val dao = container.db.setoran()
        suspend fun mark(state: AiState, message: String?) =
            dao.change(id) { it.copy(aiState = state, aiMessage = message) }

        // Diperiksa lagi di sini: pengguna bisa mematikan AI setelah pekerjaan diantrekan.
        val settings = container.settings.settings.first()
        val url = MuaalemAnalyzer.parseUrl(settings.aiServerUrl)
        if (!settings.aiEnabled || url == null) {
            mark(AiState.NONE, null)
            return Result.success()
        }
        try {
            mark(AiState.RUNNING, "Menyiapkan rekaman")
            val file = container.sync.ensureAudio(id)
            val analyzer = MuaalemAnalyzer(url, container.http, settings.aiApiKey)
            val analysis = analyzer.analyze(AudioDecoder.decode(file)) { done, total ->
                mark(AiState.RUNNING, "Memeriksa ruas ${done + 1} dari $total")
            }
            val now = System.currentTimeMillis()
            container.db.notes().replaceAi(
                id,
                analysis.findings.map {
                    Note(
                        id = UUID.randomUUID().toString(),
                        setoranId = id,
                        author = NoteAuthor.AI,
                        startMs = it.startMs,
                        endMs = it.endMs,
                        kind = it.kind,
                        text = it.text,
                        createdAt = now,
                    )
                },
            )
            val message = when {
                analysis.totalSegments == 0 -> "Tidak terdengar bacaan di rekaman ini"
                analysis.unmatchedSegments > 0 ->
                    "${analysis.unmatchedSegments} dari ${analysis.totalSegments} ruas tidak dikenali dan tidak dinilai"
                else -> null
            }
            mark(AiState.DONE, message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mark(AiState.FAILED, e.message ?: "Server AI tidak bisa dihubungi")
        }
        return Result.success()
    }

    companion object {
        const val ID = "id"
    }
}

object Notifications {
    private const val CHANNEL = "feedback"

    fun feedback(context: Context, setoran: Setoran) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Masukan pembimbing", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            setoran.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SETORAN, setoran.id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = when (setoran.status) {
            Status.ACCEPTED -> "Setoran diterima"
            Status.NEEDS_FIX -> "Ada bagian yang perlu diperbaiki"
            else -> "Ada catatan baru"
        }
        NotificationManagerCompat.from(context).notify(
            setoran.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_mark)
                .setContentTitle(setoran.title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
