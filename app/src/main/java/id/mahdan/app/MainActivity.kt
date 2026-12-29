package id.mahdan.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.mahdan.app.ui.AppViewModel
import id.mahdan.app.ui.MahdanNavigation
import id.mahdan.app.ui.theme.MahdanTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel(MahdanApp.container(application), applicationContext) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Setelah layar diputar, intent yang sama tidak boleh diproses dua kali.
        if (savedInstanceState == null) handle(intent)
        setContent {
            MahdanTheme { MahdanNavigation(viewModel) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        intent.getStringExtra(EXTRA_SETORAN)?.let { return viewModel.openSetoran(it) }
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(viewModel::openLink)
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(viewModel::openLink)
        }
    }

    companion object {
        const val EXTRA_SETORAN = "setoran"
    }
}
