package io.github.kolod.dcimorganizer

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kolod.dcimorganizer.ui.DcimOrganizerTheme
import io.github.kolod.dcimorganizer.ui.OrganizeScreen

class MainActivity : ComponentActivity() {
    private val viewModel: OrganizerViewModel by viewModels { OrganizerViewModel.factory(application) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DcimOrganizerTheme {
                val state = viewModel.state.collectAsStateWithLifecycle().value

                // The system dialog granting write access to files owned by other apps.
                val writeDialog = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartIntentSenderForResult(),
                ) { viewModel.onWriteRequestResult(it.resultCode == Activity.RESULT_OK) }

                val readPermissions = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { granted ->
                    if (granted.values.all { it }) viewModel.organize() else viewModel.onReadPermissionDenied()
                }

                LaunchedEffect(state.writeRequest) {
                    val uris = state.writeRequest ?: return@LaunchedEffect
                    viewModel.writeRequestShown()
                    try {
                        val pendingIntent = MediaStore.createWriteRequest(contentResolver, uris)
                        writeDialog.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    } catch (_: Exception) {
                        // The system refused the request: those files simply stay where they are.
                        viewModel.onWriteRequestResult(granted = false)
                    }
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    OrganizeScreen(
                        status = state.status,
                        onOrganize = {
                            if (hasReadPermissions()) viewModel.organize() else readPermissions.launch(READ_PERMISSIONS)
                        },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }

    private fun hasReadPermissions(): Boolean = READ_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        val READ_PERMISSIONS = arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    }
}
