/* SPDX-License-Identifier: GPL-3.0-only */
package com.parallelc.micts.ui.activity

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.parallelc.micts.BuildConfig
import com.parallelc.micts.LaunchTileService
import com.parallelc.micts.R
import com.parallelc.micts.permission.ShizukuGrant
import com.parallelc.micts.samsung.SamsungSetup
import com.parallelc.micts.ui.theme.MiCTSTheme
import java.text.DateFormat
import java.util.Date

class SettingsActivity : ComponentActivity() {
    private var refreshVersion by mutableIntStateOf(0)
    private lateinit var shizuku: ShizukuGrant
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        shizuku = ShizukuGrant(this) { refreshVersion++ }
        enableEdgeToEdge()
        setContent {
            MiCTSTheme {
                SetupScreen(refreshVersion, intent.getBooleanExtra("trigger_error", false), shizuku) { refreshVersion++ }
            }
        }
    }
    override fun onResume() { super.onResume(); refreshVersion++ }
    override fun onDestroy() { shizuku.close(); super.onDestroy() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(refreshVersion: Int, triggerError: Boolean, shizuku: ShizukuGrant, refresh: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val permission = remember(refreshVersion) { SamsungSetup.authorized(context) }
    val google = remember(refreshVersion) { SamsungSetup.packagePresent(context, SamsungSetup.GOOGLE_PACKAGE) }
    val background = remember(refreshVersion) { SamsungSetup.backgroundAllowed(context) }
    val configured = remember(refreshVersion) { SamsungSetup.configured(context) }
    val enabled = remember(refreshVersion) { SamsungSetup.enabled(context) }
    val hasBackup = remember(refreshVersion) { SamsungSetup.hasBackup(context) }
    val lastBoot = remember(refreshVersion) { SamsungSetup.lastBoot(context) }
    val lastError = remember(refreshVersion) { SamsungSetup.lastError(context) }
    val legacy = remember(refreshVersion) { SamsungSetup.packagePresent(context, "dev.oscopex.searchgesture") }
    var feedback by rememberSaveable { mutableStateOf("") }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    var showAdb by rememberSaveable { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    val shizukuRunning = remember(refreshVersion) { shizuku.running() }
    val command = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { feedback = resources.getString(R.string.open_failed) }
    }
    fun openNavigationSettings() {
        runCatching {
            context.startActivity(Intent("com.samsung.settings.NAVIGATION_BAR_SETTING").setPackage("com.android.settings"))
        }.onFailure { open(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
        Toast.makeText(context, R.string.navigation_setting_hint, Toast.LENGTH_SHORT).show()
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
            TextButton(onClick = { showMore = true }) { Text(stringResource(R.string.more_settings)) }
        })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ElevatedCard(shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(if (configured) R.string.status_configured else R.string.status_not_configured),
                        style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.gesture_hint))
                    if (!SamsungSetup.isSamsung()) Text(stringResource(R.string.setup_samsung_only))
                    if (!google) Text(stringResource(R.string.setup_google_missing))
                    if (SamsungSetup.isSamsung() && google && permission && (!configured || !enabled)) {
                        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = {
                            val result = SamsungSetup.enable(context)
                            feedback = result.exceptionOrNull()?.message.orEmpty()
                            refresh()
                            if (result.isSuccess && !enabled) openNavigationSettings()
                        }) { Text(stringResource(if (enabled) R.string.reenable_gesture else R.string.enable_gesture)) }
                    }
                    if (google) {
                        OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            onClick = { open(Intent(context, MainActivity::class.java)) }) {
                            Text(stringResource(R.string.search_now))
                        }
                    }
                    if (configured && SamsungSetup.isSamsung()) {
                        TextButton(onClick = { openNavigationSettings() }) { Text(stringResource(R.string.navigation_settings)) }
                    }
                }
            }
            if (triggerError) Text(stringResource(R.string.trigger_failed_help), color = MaterialTheme.colorScheme.error)
            if (feedback.isNotEmpty()) Text(feedback, style = MaterialTheme.typography.bodyMedium)
            if (lastError.isNotEmpty() && lastError != feedback) Text(lastError, color = MaterialTheme.colorScheme.error)
            if (SamsungSetup.isSamsung() && !permission) {
                SetupCard(R.string.permission_title) {
                    val grantHint = when {
                        shizuku.message.isNotEmpty() -> shizuku.message
                        !shizukuRunning -> stringResource(R.string.shizuku_not_running)
                        else -> ""
                    }
                    if (grantHint.isNotEmpty()) Text(grantHint)
                    if (shizukuRunning) {
                        Button(onClick = { shizuku.request() }, enabled = !shizuku.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(if (shizuku.busy) R.string.shizuku_working else R.string.shizuku_authorize))
                        }
                    } else {
                        OutlinedButton(onClick = {
                            val manager = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                            if (manager != null) open(manager) else feedback = resources.getString(R.string.shizuku_install)
                        }) { Text(stringResource(R.string.shizuku_open)) }
                    }
                    TextButton(onClick = { showAdb = !showAdb }) { Text(stringResource(R.string.adb_alternative)) }
                    if (showAdb) {
                        Text(command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ADB", command))
                            feedback = resources.getString(R.string.command_copied)
                        }) { Text(stringResource(R.string.copy_command)) }
                    }
                }
            }
            if (enabled && !background) {
                SetupCard(R.string.background_title) {
                    Text(stringResource(R.string.background_body))
                    TextButton(onClick = { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"))) }) { Text(stringResource(R.string.open_app_settings)) }
                }
            }
            if (legacy && !enabled) {
                SetupCard(R.string.migration_title) {
                    Text(stringResource(R.string.migration_body))
                    TextButton(onClick = {
                        context.packageManager.getLaunchIntentForPackage("dev.oscopex.searchgesture")?.let { open(it) }
                    }) { Text(stringResource(R.string.open_previous_helper)) }
                }
            }
        }
    }
    if (showMore) ModalBottomSheet(onDismissRequest = { showMore = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.more_settings), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }) {
                Text(stringResource(R.string.assistant_settings))
            }
            TextButton(onClick = {
                context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(context, LaunchTileService::class.java), resources.getString(R.string.tile_label),
                    Icon.createWithResource(context, R.drawable.ic_tile_service), context.mainExecutor) { }
            }) { Text(stringResource(R.string.add_tile)) }
            if (hasBackup) TextButton(enabled = permission, onClick = {
                showMore = false
                confirmRestore = true
            }) { Text(stringResource(R.string.restore_original)) }
            HorizontalDivider()
            StatusRow(R.string.status_google, google)
            StatusRow(R.string.status_permission, permission)
            StatusRow(R.string.status_background, background)
            StatusRow(R.string.status_boot, enabled)
            if (lastBoot > 0) Text(stringResource(R.string.last_boot,
                DateFormat.getDateTimeInstance().format(Date(lastBoot))),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${Build.MODEL} · Android ${Build.VERSION.RELEASE} · SamsungCTS ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.attribution), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ValoHalo/SamsungCTS"))) }) {
                Text(stringResource(R.string.source_code))
            }
        }
    }
    if (confirmRestore) AlertDialog(onDismissRequest = { confirmRestore = false },
        title = { Text(stringResource(R.string.restore_original)) },
        text = { Text(stringResource(R.string.restore_body)) },
        confirmButton = { TextButton(onClick = {
            val result = SamsungSetup.restore(context)
            feedback = result.exceptionOrNull()?.message ?: resources.getString(R.string.restored)
            confirmRestore = false
            refresh()
        }) { Text(stringResource(R.string.restore_original)) } },
        dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
private fun StatusRow(label: Int, ready: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(if (ready) R.string.ready else R.string.needs_setup),
            style = MaterialTheme.typography.labelLarge,
            color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SetupCard(title: Int, actions: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            actions()
        }
    }
}
