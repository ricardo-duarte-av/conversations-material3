package eu.siacs.conversations.m3.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.utils.BackupFile
import eu.siacs.conversations.utils.BackupFileHeader
import eu.siacs.conversations.worker.ImportBackupWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WORK_RESTORE = "m3-restore-backup"

private fun readPermissions(context: Context): List<String> {
    val wanted =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                listOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                )
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU ->
                listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    val declared =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet()
        }.getOrNull().orEmpty()
    return if (declared.containsAll(wanted)) wanted else emptyList()
}

private fun backupError(throwable: Throwable): Int =
    when (throwable) {
        is BackupFileHeader.OutdatedBackupFileVersion -> R.string.outdated_backup_file_format
        is SecurityException -> R.string.sharing_application_not_grant_permission
        else -> R.string.not_a_backup_file
    }

/** Restores a Conversations backup: files found in the backup folder, or one the user picks. */
@Composable
fun RestoreRoute(onBack: () -> Unit, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<BackupFile>?>(null) }
    var chosen by remember { mutableStateOf<BackupFile?>(null) }
    var restoring by remember { mutableStateOf(false) }
    val toast = { res: Int -> Toast.makeText(context, res, Toast.LENGTH_LONG).show() }
    val load = {
        scope.launch {
            files = withContext(Dispatchers.IO) { runCatching { BackupFile.listAsync(context.applicationContext).get() }.getOrDefault(emptyList()) }
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { load() }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching { BackupFile.read(context, uri) } }
                    result.onSuccess { chosen = it }.onFailure { toast(backupError(it)) }
                }
            }
        }
    LaunchedEffect(Unit) {
        val wanted = readPermissions(context)
        if (wanted.isEmpty()) load() else permissions.launch(wanted.toTypedArray())
    }
    RestoreScreen(
        files = files,
        restoring = restoring,
        onBack = onBack,
        onPick = { chosen = it },
        onOpenFile = { picker.launch("*/*") },
    )
    chosen?.let { file ->
        RestorePasswordDialog(
            file = file,
            onDismiss = { chosen = null },
            onRestore = { password, includeOmemo ->
                chosen = null
                restoring = true
                val request =
                    OneTimeWorkRequest.Builder(ImportBackupWorker::class.java)
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .setInputData(ImportBackupWorker.data(password, file.uri, includeOmemo))
                        .addTag(ImportBackupWorker.TAG_IMPORT_BACKUP)
                        .build()
                val work = WorkManager.getInstance(context)
                work.enqueueUniqueWork(WORK_RESTORE, ExistingWorkPolicy.REPLACE, request)
                scope.launch {
                    work.getWorkInfoByIdFlow(request.id).collect { info ->
                        when (info?.state) {
                            WorkInfo.State.SUCCEEDED -> {
                                restoring = false
                                onRestored()
                                restartAfterRestore(context)
                            }
                            WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                                restoring = false
                                toast(
                                    when (ImportBackupWorker.Reason.valueOfOrGeneric(info?.outputData?.getString("reason"))) {
                                        ImportBackupWorker.Reason.DECRYPTION_FAILED -> R.string.unable_to_decrypt_backup
                                        ImportBackupWorker.Reason.ACCOUNT_ALREADY_EXISTS -> R.string.account_already_setup
                                        else -> R.string.unable_to_restore_backup
                                    },
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            },
        )
    }
}

@Composable
fun RestoreScreen(
    files: List<BackupFile>?,
    restoring: Boolean,
    onBack: () -> Unit,
    onPick: (BackupFile) -> Unit,
    onOpenFile: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(if (restoring) R.string.restoring_backup else R.string.restore_backup)) },
                navigationIcon = { if (!restoring) BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (!restoring) {
                ExtendedFloatingActionButton(
                    onClick = onOpenFile,
                    icon = { Icon(Icons.Rounded.FolderOpen, null) },
                    text = { Text(stringResource(R.string.open_backup)) },
                )
            }
        },
    ) { padding ->
        if (restoring) {
            Column(
                Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                LoadingIndicator(Modifier.size(96.dp))
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.m3_restore_wait), style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "warning") {
                Text(
                    stringResource(R.string.restore_warning_continued),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                )
            }
            when {
                files == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                files.isEmpty() -> item(key = "none") { NoBackups() }
                else ->
                    itemsIndexed(files, key = { _, f -> f.uri.toString() }) { index, file ->
                        val header = file.header
                        SegmentedListItem(
                            onClick = { onPick(file) },
                            shapes = ListItemDefaults.segmentedShapes(index, files.size),
                            colors = segmentedContainerColors(),
                            leadingContent = {
                                Box(
                                    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie6Sided.toShape()),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Backup, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                            },
                            supportingContent = {
                                Text(
                                    DateUtils.getRelativeTimeSpanString(header.timestamp, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString() +
                                        " · " + header.app,
                                )
                            },
                        ) { Text(header.jid.toString()) }
                    }
            }
        }
    }
}

@Composable
private fun NoBackups() {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Restore, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.m3_restore_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RestorePasswordDialog(file: BackupFile, onDismiss: () -> Unit, onRestore: (String, Boolean) -> Unit) {
    var password by remember { mutableStateOf("") }
    var includeOmemo by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Restore, null) },
        title = { Text(stringResource(R.string.enter_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.enter_password_to_restore, file.header.jid.toString()))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.restore_omemo_key), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Switch(checked = includeOmemo, onCheckedChange = { includeOmemo = it })
                }
                Text(stringResource(R.string.restore_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = { onRestore(password, includeOmemo) }, enabled = password.isNotEmpty()) { Text(stringResource(R.string.restore)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

/** Relaunches the app after a restore, so the service picks up the restored accounts. */
fun restartAfterRestore(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
}
