package id.mahdan.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import id.mahdan.app.data.MahdanDatabase
import id.mahdan.app.data.SettingsStore
import id.mahdan.app.drive.DriveApi
import id.mahdan.app.drive.DriveAuth
import id.mahdan.app.drive.DriveSync
import id.mahdan.app.work.Work
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Semua ketergantungan aplikasi, dirakit dengan tangan. */
class Container(context: Context) {
    val db = Room.databaseBuilder(context, MahdanDatabase::class.java, "mahdan.db").build()
    val settings = SettingsStore(context)
    val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).build()
    val auth = DriveAuth(context)
    val drive = DriveApi(http, auth::token)
    val audioDir = File(context.filesDir, "setoran").apply { mkdirs() }
    val sync = DriveSync(db, drive, audioDir, BuildConfig.LINK_BASE)
}

class MahdanApp : Application() {
    lateinit var container: Container
        private set

    override fun onCreate() {
        super.onCreate()
        container = Container(this)
        Work.schedule(this)
    }

    companion object {
        fun container(context: Context) = (context.applicationContext as MahdanApp).container
    }
}
