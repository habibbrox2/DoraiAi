package com.dorai.ai.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.dorai.ai.Version
import com.dorai.ai.data.AppSettings
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.settings_android_update_allow_source_auto
import dorai.composeapp.generated.resources.settings_android_update_allow_source_install
import dorai.composeapp.generated.resources.settings_android_update_auto
import dorai.composeapp.generated.resources.settings_android_update_auto_off
import dorai.composeapp.generated.resources.settings_android_update_build_meta
import dorai.composeapp.generated.resources.settings_android_update_bytes_of
import dorai.composeapp.generated.resources.settings_android_update_cancel
import dorai.composeapp.generated.resources.settings_android_update_check_failed
import dorai.composeapp.generated.resources.settings_android_update_check_hint
import dorai.composeapp.generated.resources.settings_android_update_check_now
import dorai.composeapp.generated.resources.settings_android_update_checking_release
import dorai.composeapp.generated.resources.settings_android_update_connecting
import dorai.composeapp.generated.resources.settings_android_update_description
import dorai.composeapp.generated.resources.settings_android_update_download
import dorai.composeapp.generated.resources.settings_android_update_download_cancelled
import dorai.composeapp.generated.resources.settings_android_update_download_complete_staging
import dorai.composeapp.generated.resources.settings_android_update_download_complete_verify
import dorai.composeapp.generated.resources.settings_android_update_download_failed
import dorai.composeapp.generated.resources.settings_android_update_downloading_progress
import dorai.composeapp.generated.resources.settings_android_update_installed_version
import dorai.composeapp.generated.resources.settings_android_update_installing
import dorai.composeapp.generated.resources.settings_android_update_metadata_invalid
import dorai.composeapp.generated.resources.settings_android_update_new_release
import dorai.composeapp.generated.resources.settings_android_update_open_confirm
import dorai.composeapp.generated.resources.settings_android_update_permission_denied
import dorai.composeapp.generated.resources.settings_android_update_permission_granted
import dorai.composeapp.generated.resources.settings_android_update_permission_required
import dorai.composeapp.generated.resources.settings_android_update_staged
import dorai.composeapp.generated.resources.settings_android_update_staging_confirm
import dorai.composeapp.generated.resources.settings_android_update_status_checking
import dorai.composeapp.generated.resources.settings_android_update_status_downloading
import dorai.composeapp.generated.resources.settings_android_update_status_not_checked
import dorai.composeapp.generated.resources.settings_android_update_status_up_to_date
import dorai.composeapp.generated.resources.settings_android_update_status_update_available
import dorai.composeapp.generated.resources.settings_android_update_success
import dorai.composeapp.generated.resources.settings_android_update_successfully_updated
import dorai.composeapp.generated.resources.settings_android_update_title
import dorai.composeapp.generated.resources.settings_android_update_up_to_date_body
import dorai.composeapp.generated.resources.settings_android_update_verification_failed
import dorai.composeapp.generated.resources.settings_android_update_verify_install
import dorai.composeapp.generated.resources.settings_android_update_version_available
import dorai.composeapp.generated.resources.settings_android_update_version_available_downloading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.io.File

/**
 * FOSS Android update controls rendered inside Settings > General.
 *
 * Uses Android PackageInstaller sessions instead of generic ACTION_VIEW intents, ensuring
 * deterministic system confirmation prompts without resolver ambiguity.
 */
@Composable
internal fun AndroidUpdateSettingsSection(appSettings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workManager = remember(context) { WorkManager.getInstance(context.applicationContext) }
    val workInfos by workManager
        .getWorkInfosForUniqueWorkFlow(AndroidUpdateDownloadWorker.WORK_NAME)
        .collectAsState(initial = emptyList())
    val sessionState by AndroidUpdateSessionState.state.collectAsState()

    val initialDiscovery = stringResource(Res.string.settings_android_update_check_hint)
    val checkingReleaseMessage = stringResource(Res.string.settings_android_update_checking_release)
    val permissionDeniedMessage = stringResource(Res.string.settings_android_update_permission_denied)
    val stagedMessage = stringResource(Res.string.settings_android_update_staged)
    val permissionStillRequiredMessage = stringResource(Res.string.settings_android_update_permission_required)
    val permissionGrantedMessage = stringResource(Res.string.settings_android_update_permission_granted)
    val stagingConfirmMessage = stringResource(Res.string.settings_android_update_staging_confirm)
    val allowSourceInstallMessage = stringResource(Res.string.settings_android_update_allow_source_install)
    val allowSourceAutoMessage = stringResource(Res.string.settings_android_update_allow_source_auto)
    val autoOffMessage = stringResource(Res.string.settings_android_update_auto_off)

    var checking by remember { mutableStateOf(false) }
    var autoUpdateEnabled by remember { mutableStateOf(appSettings.isAutoUpdateEnabled()) }
    var discoveryMessage by rememberSaveable { mutableStateOf(initialDiscovery) }
    val manifestSaver = remember {
        listSaver<AndroidUpdateManifest?, Any>(
            save = { value ->
                value?.let {
                    listOf(
                        it.schemaVersion,
                        it.packageName,
                        it.versionName,
                        it.versionCode,
                        it.assetName,
                        it.downloadUrl,
                        it.sha256,
                        it.signerCertificateSha256,
                    )
                } ?: emptyList()
            },
            restore = { saved ->
                if (saved.size != 8) {
                    null
                } else {
                    runCatching {
                        AndroidUpdateManifest(
                            schemaVersion = saved[0] as Int,
                            packageName = saved[1] as String,
                            versionName = saved[2] as String,
                            versionCode = saved[3] as Long,
                            assetName = saved[4] as String,
                            downloadUrl = saved[5] as String,
                            sha256 = saved[6] as String,
                            signerCertificateSha256 = saved[7] as String,
                        )
                    }.getOrNull()
                }
            },
        )
    }
    var manifest by rememberSaveable(stateSaver = manifestSaver) { mutableStateOf<AndroidUpdateManifest?>(null) }
    var downloadedApkPath by rememberSaveable { mutableStateOf<String?>(null) }
    // 0 = not checked yet, 1 = checked successfully, 2 = check failed.
    var checkSucceeded by rememberSaveable { mutableStateOf(0) }
    val downloadedApk = remember(downloadedApkPath) { downloadedApkPath?.let(::File) }
    var installerMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val activeWork = workInfos.firstOrNull {
        it.state == WorkInfo.State.ENQUEUED ||
            it.state == WorkInfo.State.RUNNING ||
            it.state == WorkInfo.State.BLOCKED
    }
    val progress = activeWork?.progress
    val bytes = progress?.getLong(AndroidUpdateDownloadWorker.KEY_BYTES_DOWNLOADED, 0L) ?: 0L
    val total = progress?.getLong(AndroidUpdateDownloadWorker.KEY_TOTAL_BYTES, -1L) ?: -1L
    val isDownloading = activeWork != null

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val currentManifest = manifest
        val apk = downloadedApk
        if (!context.packageManager.canRequestPackageInstalls()) {
            installerMessage = permissionDeniedMessage
        } else if (currentManifest != null && apk != null) {
            scope.launch(Dispatchers.IO) {
                when (val result = AndroidUpdateInstaller(context).prepareInstall(currentManifest, apk)) {
                    is AndroidUpdateInstaller.InstallPreparation.Staged -> {
                        withContext(Dispatchers.Main) {
                            installerMessage = stagedMessage
                        }
                    }

                    is AndroidUpdateInstaller.InstallPreparation.PermissionRequired -> {
                        withContext(Dispatchers.Main) {
                            installerMessage = permissionStillRequiredMessage
                        }
                    }

                    is AndroidUpdateInstaller.InstallPreparation.Unsupported -> {
                        withContext(Dispatchers.Main) {
                            installerMessage = result.reason
                        }
                    }

                    is AndroidUpdateInstaller.InstallPreparation.Invalid -> {
                        val message = getString(
                            Res.string.settings_android_update_verification_failed,
                            result.reason,
                        )
                        withContext(Dispatchers.Main) {
                            installerMessage = message
                        }
                    }
                }
            }
        } else {
            installerMessage = permissionGrantedMessage
        }
    }

    fun launchVerifiedInstall() {
        val currentManifest = manifest ?: return
        val apk = downloadedApk ?: return
        scope.launch(Dispatchers.IO) {
            when (val result = AndroidUpdateInstaller(context).prepareInstall(currentManifest, apk)) {
                is AndroidUpdateInstaller.InstallPreparation.Staged -> {
                    withContext(Dispatchers.Main) {
                        installerMessage = stagingConfirmMessage
                    }
                }

                is AndroidUpdateInstaller.InstallPreparation.PermissionRequired -> {
                    withContext(Dispatchers.Main) {
                        installerMessage = allowSourceInstallMessage
                        permissionLauncher.launch(result.settingsIntent)
                    }
                }

                is AndroidUpdateInstaller.InstallPreparation.Unsupported -> {
                    withContext(Dispatchers.Main) {
                        installerMessage = result.reason
                    }
                }

                is AndroidUpdateInstaller.InstallPreparation.Invalid -> {
                    val message = getString(
                        Res.string.settings_android_update_verification_failed,
                        result.reason,
                    )
                    withContext(Dispatchers.Main) {
                        installerMessage = message
                    }
                }
            }
        }
    }

    fun runCheck(auto: Boolean, force: Boolean) {
        if (checking) return
        if (auto && !force &&
            System.currentTimeMillis() - appSettings.getLastAutoUpdateCheckMs() < AndroidUpdateAutoUpdate.CHECK_INTERVAL_MS
        ) {
            return
        }
        checking = true
        discoveryMessage = checkingReleaseMessage
        manifest = null
        downloadedApkPath = null
        installerMessage = null
        scope.launch {
            val result = runCatching {
                if (auto) {
                    AndroidUpdateAutoUpdate.checkAndDownload(context)
                } else {
                    AndroidUpdateDiscovery.check(context.installedVersionCode())
                }
            }
            checking = false
            if (auto) appSettings.setLastAutoUpdateCheckMs(System.currentTimeMillis())
            result.fold(
                onSuccess = { update ->
                    checkSucceeded = if (update is AndroidUpdateDiscovery.Result.InvalidRelease) 2 else 1
                    when (update) {
                        AndroidUpdateDiscovery.Result.UpToDate -> {
                            discoveryMessage = getString(Res.string.settings_android_update_up_to_date_body)
                        }

                        is AndroidUpdateDiscovery.Result.InvalidRelease -> {
                            discoveryMessage = getString(
                                Res.string.settings_android_update_metadata_invalid,
                                update.reason,
                            )
                        }

                        is AndroidUpdateDiscovery.Result.UpdateAvailable -> {
                            manifest = update.manifest
                            discoveryMessage = if (auto) {
                                getString(
                                    Res.string.settings_android_update_version_available_downloading,
                                    update.manifest.versionName,
                                )
                            } else {
                                getString(
                                    Res.string.settings_android_update_version_available,
                                    update.manifest.versionName,
                                )
                            }
                        }
                    }
                },
                onFailure = {
                    checkSucceeded = 2
                    discoveryMessage = getString(Res.string.settings_android_update_check_failed)
                },
            )
        }
    }

    LaunchedEffect(Unit, manifest) {
        // Detect if an update just completed across process recreation.
        // Only re-run when manifest actually changes, not on every composition.
        val targetVersionCode = AndroidUpdateSessionState.getTargetVersionCode(context)
        val currentCode = context.installedVersionCode()
        if (targetVersionCode > 0L && currentCode >= targetVersionCode) {
            val targetName = AndroidUpdateSessionState.getTargetVersionName(context) ?: ""
            installerMessage = getString(
                Res.string.settings_android_update_successfully_updated,
                targetName,
            )
            AndroidUpdateSessionState.clearActiveSession(context)
            AndroidUpdateAutoUpdate.clearPendingManifest(context)
        } else {
            AndroidUpdateSessionState.getLastFailure(context)?.let { (_, failureMsg) ->
                installerMessage = failureMsg
            }
        }

        if (manifest == null) {
            manifest = AndroidUpdateAutoUpdate.readPendingManifest(context)
            manifest?.let { pending ->
                discoveryMessage = getString(
                    Res.string.settings_android_update_version_available,
                    pending.versionName,
                )
            }
        }
    }

    LaunchedEffect(workInfos, manifest) {
        val completed = workInfos.firstOrNull { it.state == WorkInfo.State.SUCCEEDED } ?: return@LaunchedEffect
        val path = completed.outputData.getString(AndroidUpdateDownloadWorker.KEY_FILE_PATH) ?: return@LaunchedEffect
        val currentManifest = manifest ?: return@LaunchedEffect
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return@LaunchedEffect
        if (file.name == currentManifest.assetName && file.isFile && file.length() > 0L) {
            downloadedApkPath = file.absolutePath
            installerMessage = if (autoUpdateEnabled) {
                getString(Res.string.settings_android_update_download_complete_staging)
            } else {
                getString(Res.string.settings_android_update_download_complete_verify)
            }
        }
    }

    val colors = LocalDesignColorTokens.current
    val doraiColors = LocalDoraiColors.current
    val cardShape = RoundedCornerShape(16.dp)
    val subCardShape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceRaised)
            .border(1.dp, colors.borderSubtle, cardShape)
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header Row: Title + Auto-update Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.settings_android_update_title),
                        style = DoraiTypography.titleMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(Res.string.settings_android_update_description),
                        style = DoraiTypography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.settings_android_update_auto),
                        style = DoraiTypography.labelMedium,
                        color = if (autoUpdateEnabled) colors.primary else colors.textSecondary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = { enabled ->
                            autoUpdateEnabled = enabled
                            appSettings.setAutoUpdateEnabled(enabled)
                            if (enabled) {
                                if (!context.packageManager.canRequestPackageInstalls()) {
                                    installerMessage = allowSourceAutoMessage
                                    runCatching {
                                        permissionLauncher.launch(
                                            Intent(
                                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                Uri.parse("package:${context.packageName}"),
                                            ),
                                        )
                                    }
                                }
                                runCheck(auto = true, force = true)
                            } else {
                                installerMessage = autoOffMessage
                            }
                        },
                    )
                }
            }

            // Version Information & Status Row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(subCardShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSubtle, subCardShape)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.settings_android_update_installed_version,
                                    Version.appVersion,
                                ),
                                style = DoraiTypography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                            // Status badge
                            val (badgeText, badgeBg, badgeColor) = when {
                                checking -> Triple(
                                    stringResource(Res.string.settings_android_update_status_checking),
                                    colors.warning.copy(alpha = 0.15f),
                                    colors.warning,
                                )

                                isDownloading -> Triple(
                                    stringResource(Res.string.settings_android_update_status_downloading),
                                    colors.primary.copy(alpha = 0.15f),
                                    colors.primary,
                                )

                                manifest != null -> Triple(
                                    stringResource(Res.string.settings_android_update_status_update_available),
                                    colors.primary.copy(alpha = 0.2f),
                                    colors.primary,
                                )

                                checkSucceeded == 1 -> Triple(
                                    stringResource(Res.string.settings_android_update_status_up_to_date),
                                    colors.success.copy(alpha = 0.15f),
                                    colors.success,
                                )

                                else -> Triple(
                                    stringResource(Res.string.settings_android_update_status_not_checked),
                                    colors.textSecondary.copy(alpha = 0.15f),
                                    colors.textSecondary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(badgeBg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeColor,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = discoveryMessage,
                            style = DoraiTypography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }

                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = { runCheck(auto = autoUpdateEnabled, force = true) },
                        enabled = !checking && !isDownloading,
                        modifier = Modifier.handCursor(),
                    ) {
                        Text(
                            if (checking) {
                                stringResource(Res.string.settings_android_update_status_checking)
                            } else {
                                stringResource(Res.string.settings_android_update_check_now)
                            },
                        )
                    }
                }
            }

            // Available Release Card (Distinct Grouping)
            manifest?.let { available ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(subCardShape)
                        .background(colors.primary.copy(alpha = 0.08f))
                        .border(1.dp, colors.primary.copy(alpha = 0.35f), subCardShape)
                        .padding(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        Res.string.settings_android_update_new_release,
                                        available.versionName,
                                    ),
                                    style = DoraiTypography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(
                                        Res.string.settings_android_update_build_meta,
                                        available.versionCode.toString(),
                                        available.assetName,
                                    ),
                                    style = DoraiTypography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            if (downloadedApk == null) {
                                Button(
                                    onClick = {
                                        installerMessage = null
                                        AndroidUpdateDownloadScheduler.enqueue(
                                            context = context,
                                            downloadUrl = available.downloadUrl,
                                            sha256 = available.sha256,
                                            assetName = available.assetName,
                                        )
                                    },
                                    enabled = !isDownloading,
                                    modifier = Modifier.handCursor(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = doraiColors.onPrimary,
                                    ),
                                ) {
                                    Text(
                                        stringResource(Res.string.settings_android_update_download),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            } else {
                                Button(
                                    onClick = { launchVerifiedInstall() },
                                    modifier = Modifier.handCursor(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.success,
                                        contentColor = doraiColors.onPrimary,
                                    ),
                                ) {
                                    Text(
                                        stringResource(Res.string.settings_android_update_verify_install),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Download Progress Container (Strong Visual Hierarchy)
            if (isDownloading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(subCardShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, subCardShape)
                        .padding(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val pct = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.settings_android_update_downloading_progress),
                                style = DoraiTypography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                            if (total > 0L) {
                                Text(
                                    text = "${(pct * 100).toInt()}%",
                                    style = DoraiTypography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                )
                            }
                        }

                        if (total > 0L) {
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = colors.primary,
                                trackColor = colors.borderSubtle,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = colors.primary,
                                trackColor = colors.borderSubtle,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (total > 0L) {
                                    stringResource(
                                        Res.string.settings_android_update_bytes_of,
                                        formatBytes(bytes),
                                        formatBytes(total),
                                    )
                                } else {
                                    stringResource(Res.string.settings_android_update_connecting)
                                },
                                style = DoraiTypography.bodySmall,
                                color = colors.textSecondary,
                            )
                            OutlinedButton(
                                onClick = { AndroidUpdateDownloadScheduler.cancel(context) },
                                modifier = Modifier.handCursor(),
                            ) {
                                Text(stringResource(Res.string.settings_android_update_cancel))
                            }
                        }
                    }
                }
            }

            // Session State Actions (e.g. Awaiting Confirmation fallback)
            when (val currentSession = sessionState) {
                is AndroidUpdateSessionState.InstallState.AwaitingConfirmation -> {
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(currentSession.confirmationIntent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().handCursor(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = doraiColors.onPrimary,
                        ),
                    ) {
                        Text(stringResource(Res.string.settings_android_update_open_confirm))
                    }
                }

                is AndroidUpdateSessionState.InstallState.Installing -> {
                    Text(
                        text = stringResource(Res.string.settings_android_update_installing),
                        style = DoraiTypography.bodySmall,
                        color = colors.primary,
                    )
                }

                is AndroidUpdateSessionState.InstallState.Success -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.success.copy(alpha = 0.12f))
                            .border(1.dp, colors.success.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = stringResource(
                                Res.string.settings_android_update_success,
                                currentSession.versionName,
                            ),
                            color = colors.success,
                            fontWeight = FontWeight.SemiBold,
                            style = DoraiTypography.bodySmall,
                        )
                    }
                }

                is AndroidUpdateSessionState.InstallState.Failed -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.error.copy(alpha = 0.12f))
                            .border(1.dp, colors.error.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = currentSession.reason,
                            color = colors.error,
                            style = DoraiTypography.bodySmall,
                        )
                    }
                }

                else -> Unit
            }

            // Error or status messages
            workInfos.firstOrNull { it.state == WorkInfo.State.FAILED }?.let { failed ->
                val error = failed.outputData.getString(AndroidUpdateDownloadWorker.KEY_ERROR)
                Text(
                    text = error ?: stringResource(Res.string.settings_android_update_download_failed),
                    color = colors.error,
                    style = DoraiTypography.bodySmall,
                )
            }
            if (!isDownloading && workInfos.any { it.state == WorkInfo.State.CANCELLED }) {
                Text(
                    text = stringResource(Res.string.settings_android_update_download_cancelled),
                    style = DoraiTypography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            installerMessage?.let {
                Text(
                    text = it,
                    style = DoraiTypography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

private fun formatBytes(value: Long): String {
    if (value < 1024L) return "$value B"
    val kib = value / 1024.0
    if (kib < 1024.0) return "${"%.1f".format(kib)} KB"
    return "${"%.1f".format(kib / 1024.0)} MB"
}
