package id.mahdan.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import id.mahdan.app.MahdanApp
import id.mahdan.app.ui.detail.DetailRoute
import id.mahdan.app.ui.detail.DetailViewModel
import id.mahdan.app.ui.home.HomeRoute
import id.mahdan.app.ui.home.HomeViewModel
import id.mahdan.app.ui.record.RecordRoute
import id.mahdan.app.ui.record.RecordViewModel
import id.mahdan.app.ui.settings.SettingsRoute
import id.mahdan.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private object Home

@Serializable
private object Settings

@Serializable
private data class Record(val revisionOf: String? = null)

@Serializable
private data class Detail(val id: String)

@Composable
fun MahdanNavigation(app: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current.applicationContext
    val container = MahdanApp.container(context)
    val busy by app.busy.collectAsStateWithLifecycle()
    val resolver = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        app.onResolved(it.data.takeIf { _ -> it.resultCode == Activity.RESULT_OK })
    }

    LaunchedEffect(app) {
        app.event.collect { event ->
            when (event) {
                is AppEvent.Resolve -> resolver.launch(IntentSenderRequest.Builder(event.intent).build())
                is AppEvent.Open -> nav.navigate(Detail(event.setoranId)) { launchSingleTop = true }
                is AppEvent.Message -> launch { snackbar.showSnackbar(event.text) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Home) {
            composable<Home> {
                HomeRoute(
                    viewModel = viewModel { HomeViewModel(container, context) },
                    busy = busy,
                    onRecord = { nav.navigate(Record()) },
                    onOpen = { nav.navigate(Detail(it)) },
                    onSettings = { nav.navigate(Settings) },
                    onOpenLink = app::openLink,
                    onConnectDrive = app::connectDrive,
                )
            }
            composable<Record> { entry ->
                val route = entry.toRoute<Record>()
                RecordRoute(
                    viewModel = viewModel { RecordViewModel(container, context, route.revisionOf) },
                    onBack = { nav.popBackStack() },
                    onSaved = { id ->
                        nav.navigate(Detail(id)) { popUpTo<Record> { inclusive = true } }
                    },
                )
            }
            composable<Detail> { entry ->
                val route = entry.toRoute<Detail>()
                DetailRoute(
                    viewModel = viewModel { DetailViewModel(container, context, route.id) },
                    onBack = { nav.popBackStack() },
                    onRecordRevision = { nav.navigate(Record(it)) },
                    onOpen = { nav.navigate(Detail(it)) },
                    onConnectDrive = app::connectDrive,
                )
            }
            composable<Settings> {
                SettingsRoute(
                    viewModel = viewModel { SettingsViewModel(container) },
                    busy = busy,
                    onBack = { nav.popBackStack() },
                    onConnectDrive = app::connectDrive,
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}
