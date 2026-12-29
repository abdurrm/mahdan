package id.mahdan.app.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.IOException
import kotlinx.coroutines.tasks.await

/** Pengguna harus menyetujui akses di layar Google; tidak bisa diselesaikan di latar belakang. */
class ConsentRequired(val intent: PendingIntent) : IOException("Hubungkan Google Drive dulu")

/**
 * Izin Google Drive lewat AuthorizationClient. Hanya drive.file (scope non-sensitif): aplikasi
 * cuma melihat berkas yang dibuatnya atau yang dipilih pengguna lewat Google Picker.
 */
class DriveAuth(context: Context) {
    private val client = Identity.getAuthorizationClient(context)
    private val scopes = listOf(Scope("https://www.googleapis.com/auth/drive.file"))

    suspend fun token(): String {
        val request = AuthorizationRequest.builder().setRequestedScopes(scopes).build()
        return tokenFrom(client.authorize(request).await())
    }

    /**
     * Layar Google Picker yang hanya menampilkan [fileId]. Sekali dipilih, drive.file memberi
     * aplikasi ini akses tetap ke berkas yang dibagikan santri.
     */
    suspend fun pickerIntent(fileId: String): PendingIntent? {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .setOptOutIncludingGrantedScopes(true)
            .setPrompt(AuthorizationRequest.Prompt.CONSENT)
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER, "true")
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_FILE_IDS, fileId)
            .build()
        return client.authorize(request).await().pendingIntent
    }

    /** Menyelesaikan alur persetujuan atau Picker dari hasil Activity. */
    fun finish(data: Intent?): String = tokenFrom(client.getAuthorizationResultFromIntent(data))

    private fun tokenFrom(result: AuthorizationResult): String {
        result.pendingIntent?.takeIf { result.hasResolution() }?.let { throw ConsentRequired(it) }
        return result.accessToken ?: throw IOException("Google tidak memberi token akses")
    }
}
