package com.discogsimporter.feature.scanner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.discogsimporter.R
import com.discogsimporter.domain.model.ScannerMode

@Composable
fun CameraScannerDialog(
    mode: ScannerMode = ScannerMode.BARCODE,
    onModeChanged: (ScannerMode) -> Unit = {},
    onBarcode: (String) -> Unit,
    onText: (List<String>) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    fun cameraGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(cameraGranted()) }
    var active by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        requested = true
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            active = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (active) granted = cameraGranted()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.camera_scanner), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.scanner_privacy), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == ScannerMode.BARCODE,
                        onClick = { onModeChanged(ScannerMode.BARCODE) },
                        label = { Text(stringResource(R.string.scanner_barcode_mode)) },
                    )
                    FilterChip(
                        selected = mode == ScannerMode.TEXT,
                        onClick = { onModeChanged(ScannerMode.TEXT) },
                        label = { Text(stringResource(R.string.scanner_text_mode)) },
                    )
                }
                if (granted && active) {
                    key(mode) {
                        CameraScannerPreview(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            mode = mode,
                            onBarcode = {
                                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onBarcode(it)
                            },
                            onText = {
                                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onText(it)
                            },
                        )
                    }
                } else if (!granted) {
                    val rationale = context.findActivity()?.let {
                        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
                    } ?: false
                    CameraPermissionHelp(
                        permanentlyDenied = requested && !rationale,
                        onRequest = { launcher.launch(Manifest.permission.CAMERA) },
                        onSettings = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        },
                    )
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.use_manual_entry)) }
            }
        }
    }
}

@Composable
internal fun CameraPermissionHelp(
    permanentlyDenied: Boolean,
    onRequest: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.camera_permission_help))
        if (permanentlyDenied) {
            Text(stringResource(R.string.camera_permission_denied))
        } else {
            Button(onClick = onRequest) { Text(stringResource(R.string.allow_camera)) }
        }
        OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.open_app_settings)) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
