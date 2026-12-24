package com.dorai.ai.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.DeepLinks
import com.dorai.ai.cloud.DoraiCloudClient
import com.dorai.ai.cloud.DoraiCloudOAuthPending
import com.dorai.ai.cloud.DoraiCloudProfileDto
import com.dorai.ai.cloud.DoraiCloudSession
import com.dorai.ai.cloud.DoraiCloudUsageDto
import com.dorai.ai.cloud.DoraiFirebaseAuth
import com.dorai.ai.data.AppSettings
import com.dorai.ai.data.DataRepository
import com.dorai.ai.data.sync.DoraiAutoSyncService
import com.dorai.ai.data.sync.SyncOutcome
import com.dorai.ai.httpClient
import com.dorai.ai.openUrl
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.facebook_mark
import dorai.composeapp.generated.resources.github_mark
import dorai.composeapp.generated.resources.google_mark
import dorai.composeapp.generated.resources.settings_dorai_cloud_confirm_password_label
import dorai.composeapp.generated.resources.settings_dorai_cloud_create_account
import dorai.composeapp.generated.resources.settings_dorai_cloud_description
import dorai.composeapp.generated.resources.settings_dorai_cloud_email_label
import dorai.composeapp.generated.resources.settings_dorai_cloud_oauth_failed
import dorai.composeapp.generated.resources.settings_dorai_cloud_or_email
import dorai.composeapp.generated.resources.settings_dorai_cloud_password_label
import dorai.composeapp.generated.resources.settings_dorai_cloud_password_min_length
import dorai.composeapp.generated.resources.settings_dorai_cloud_password_mismatch
import dorai.composeapp.generated.resources.settings_dorai_cloud_profile
import dorai.composeapp.generated.resources.settings_dorai_cloud_provider_facebook
import dorai.composeapp.generated.resources.settings_dorai_cloud_provider_github
import dorai.composeapp.generated.resources.settings_dorai_cloud_provider_google
import dorai.composeapp.generated.resources.settings_dorai_cloud_provider_sign_in_failed
import dorai.composeapp.generated.resources.settings_dorai_cloud_register
import dorai.composeapp.generated.resources.settings_dorai_cloud_sign_in
import dorai.composeapp.generated.resources.settings_dorai_cloud_sign_in_failed
import dorai.composeapp.generated.resources.settings_dorai_cloud_sign_in_with_email
import dorai.composeapp.generated.resources.settings_dorai_cloud_sign_out
import dorai.composeapp.generated.resources.settings_dorai_cloud_signed_in_as
import dorai.composeapp.generated.resources.settings_dorai_cloud_social_title
import dorai.composeapp.generated.resources.settings_dorai_cloud_switch_to_register
import dorai.composeapp.generated.resources.settings_dorai_cloud_switch_to_sign_in
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_conflict
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_description
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_disabled
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_enabled
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_passphrase
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_passphrase_min
import dorai.composeapp.generated.resources.settings_dorai_cloud_sync_title
import dorai.composeapp.generated.resources.settings_dorai_cloud_title
import dorai.composeapp.generated.resources.settings_dorai_cloud_usage
import dorai.composeapp.generated.resources.sp_hide_password
import dorai.composeapp.generated.resources.sp_show_password
import dorai.composeapp.generated.resources.status_checking
import dorai.composeapp.generated.resources.status_connected
import dorai.composeapp.generated.resources.status_needs_attention
import dorai.composeapp.generated.resources.status_not_set_up
import io.ktor.http.Url
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private enum class CloudSocialProvider(val id: String) {
    Google("google"),
    Facebook("facebook"),
    GitHub("github"),
}

/**
 * Settings card for the first-party Dorai Cloud account.
 *
 * Firebase Auth owns the user session. The resulting ID token is forwarded to the
 * Dorai Cloud worker and Supabase; RLS is the only isolation boundary and the app
 * never holds a service-role key.
 *
 * Social sign-in uses the Firebase Auth redirect handler: the app opens the
 * provider's consent screen in the system browser and finishes the flow through
 * the `dorai://cloud/auth` deep link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoraiCloudSection(
    modifier: Modifier = Modifier,
    /** Routes Local-only-storage changes through Settings state so the top Account switch stays in sync. */
    onLocalOnlyStorageChange: ((Boolean) -> Unit)? = null,
) {
    val appSettings: AppSettings = koinInject()
    val inspectionMode = LocalInspectionMode.current
    // Screenshot tests run without a DataRepository in their Koin graph, so the
    // OAuth callback listener is only wired in real app composition.
    val dataRepository: DataRepository? = if (inspectionMode) null else koinInject()
    val scope = rememberCoroutineScope()
    val tokens = LocalDesignColorTokens.current

    var session by remember { mutableStateOf(appSettings.getDoraiCloudSession()) }
    var email by remember { mutableStateOf(session?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var usage by remember { mutableStateOf(DoraiCloudUsageDto()) }
    var profile by remember { mutableStateOf<DoraiCloudProfileDto?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    // Screenshot/Paparazzi tests render in inspection mode. Avoid an async restore race
    // there so the not-signed-in state is deterministic across local and CI rendering.
    var isRestoringSession by remember { mutableStateOf(!inspectionMode) }
    var isRefreshingUsage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // A social sign-in error can be retried by reopening the same provider relay.
    var socialRetryProvider by remember { mutableStateOf<String?>(null) }
    var showEmailSignIn by remember { mutableStateOf(false) }
    var showEmailSignUp by remember { mutableStateOf(false) }
    var confirmPassword by remember { mutableStateOf("") }
    var syncPassphrase by remember { mutableStateOf("") }
    var showSyncPassphrase by remember { mutableStateOf(false) }
    var syncPassphraseError by remember { mutableStateOf(false) }
    var syncEnabled by remember { mutableStateOf(!appSettings.isLocalOnlyStorage()) }
    var syncStatus by remember { mutableStateOf<SyncOutcome?>(null) }
    val updateLocalOnlyStorage: (Boolean) -> Unit = onLocalOnlyStorageChange ?: { appSettings.setLocalOnlyStorage(it) }

    val httpClient = remember { httpClient { } }
    val authClient = remember { DoraiFirebaseAuth() }
    val cloudClient = remember {
        DoraiCloudClient(
            httpClient = httpClient,
            baseUrl = appSettings.getDoraiCloudUrl(),
            tokenRefresher = {
                authClient.getSession(forceRefresh = true).getOrNull()?.let { refreshed ->
                    appSettings.setDoraiCloudSession(refreshed)
                    session = refreshed
                    email = refreshed.email.orEmpty()
                    refreshed.accessToken
                }
            },
        )
    }
    val autoSync = remember(cloudClient, dataRepository) { DoraiAutoSyncService(appSettings, dataRepository, cloudClient) }

    val oauthFailedMessage = stringResource(Res.string.settings_dorai_cloud_oauth_failed)
    val signInFailedMessage = stringResource(Res.string.settings_dorai_cloud_sign_in_failed)
    val mismatchMessage = stringResource(Res.string.settings_dorai_cloud_password_mismatch)
    val providerSignInFailedMessage = stringResource(Res.string.settings_dorai_cloud_provider_sign_in_failed)

    fun clearError() {
        errorMessage = null
        socialRetryProvider = null
    }

    fun showError(message: String, retryProvider: String? = null) {
        errorMessage = message
        socialRetryProvider = retryProvider
    }

    fun refreshUsage(active: DoraiCloudSession) {
        scope.launch {
            isRefreshingUsage = true
            cloudClient.usage(active.accessToken).onSuccess { usage = it.usage }
            cloudClient.me(active.accessToken).onSuccess { profile = it }
            isRefreshingUsage = false
        }
    }

    fun syncIfEnabled(active: DoraiCloudSession) {
        if (!syncEnabled || syncPassphrase.length < 8) return
        scope.launch { syncStatus = autoSync.sync(active.accessToken, active.userId).getOrNull() }
    }

    fun signOut() {
        scope.launch {
            isBusy = true
            clearError()
            authClient.signOut()
            appSettings.setDoraiCloudSession(null)
            session = null
            profile = null
            syncEnabled = false
            syncPassphrase = ""
            email = ""
            password = ""
            showPassword = false
            usage = DoraiCloudUsageDto()
            isBusy = false
        }
    }

    LaunchedEffect(Unit) {
        if (inspectionMode) {
            isRestoringSession = false
            return@LaunchedEffect
        }
        authClient.getSession(forceRefresh = false)
            .onSuccess { refreshed ->
                if (refreshed != null) {
                    appSettings.setDoraiCloudSession(refreshed)
                    session = refreshed
                    email = refreshed.email.orEmpty()
                    refreshUsage(refreshed)
                    syncPassphrase = appSettings.getDoraiCloudSyncPassphrase(refreshed.userId).orEmpty()
                    syncEnabled = !appSettings.isLocalOnlyStorage() && syncPassphrase.length >= 8
                    syncIfEnabled(refreshed)
                } else if (session != null && session?.isExpired() == true) {
                    appSettings.setDoraiCloudSession(null)
                    session = null
                }
            }
            .onFailure { showError(signInFailedMessage) }
        isRestoringSession = false
    }

    fun startSocialSignIn(providerId: String) {
        isBusy = true
        clearError()
        scope.launch {
            val authUri = runCatching { buildFirebaseProviderAuthUri(providerId) }
                .getOrElse {
                    showError(oauthFailedMessage)
                    isBusy = false
                    return@launch
                }
            val pendingSaved = runCatching {
                appSettings.setDoraiCloudOAuthPending(
                    DoraiCloudOAuthPending(
                        codeVerifier = providerId,
                        state = providerId,
                        redirectTo = DeepLinks.CLOUD_AUTH_RETURN_URI,
                    ),
                )
            }.isSuccess
            if (!pendingSaved || !openUrl(authUri)) {
                // Only a browser/persistent-state failure gets the old "could not open"
                // message; a failed callback is a different, retryable problem.
                showError(oauthFailedMessage, providerId)
                isBusy = false
                return@launch
            }
            isBusy = false
        }
    }

    val pendingAuthUriState = if (dataRepository != null) {
        dataRepository.pendingCloudAuthUri.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(null) }
    }
    val pendingAuthUri = pendingAuthUriState.value

    LaunchedEffect(pendingAuthUri) {
        val uri = pendingAuthUri ?: return@LaunchedEffect
        dataRepository?.consumeCloudAuthCallback()
        val pending = appSettings.getDoraiCloudOAuthPending()
        appSettings.setDoraiCloudOAuthPending(null)
        val pendingProvider = pending?.state
        val parsed = runCatching { Url(uri) }.getOrElse {
            showError(providerSignInFailedMessage, pendingProvider)
            return@LaunchedEffect
        }
        val fragmentParams = parseUrlFragmentParams(parsed.fragment)
        val providerError = parsed.parameters["error_description"]
            ?: parsed.parameters["error"]
            ?: fragmentParams["error_description"]
            ?: fragmentParams["error"]
        if (providerError != null) {
            showError(providerSignInFailedMessage, pendingProvider)
            return@LaunchedEffect
        }
        val idToken = parsed.parameters["id_token"] ?: fragmentParams["id_token"]
        val accessToken = parsed.parameters["access_token"] ?: fragmentParams["access_token"]
        val provider = pendingProvider ?: parsed.parameters["provider"]
        if (provider.isNullOrBlank()) {
            showError(providerSignInFailedMessage)
            return@LaunchedEffect
        }
        isBusy = true
        clearError()
        val signInResult = when (provider) {
            "google" -> {
                if (idToken.isNullOrBlank()) {
                    Result.failure(IllegalStateException("Google sign-in missing id_token"))
                } else {
                    authClient.signInWithGoogle(idToken, accessToken)
                }
            }

            "facebook" -> {
                if (accessToken.isNullOrBlank()) {
                    Result.failure(IllegalStateException("Facebook sign-in missing access_token"))
                } else {
                    authClient.signInWithFacebook(accessToken)
                }
            }

            "github" -> {
                if (accessToken.isNullOrBlank()) {
                    Result.failure(IllegalStateException("GitHub sign-in missing access_token"))
                } else {
                    authClient.signInWithGitHub(accessToken)
                }
            }

            else -> Result.failure(IllegalStateException("Unsupported provider: $provider"))
        }
        signInResult
            .onSuccess { signedIn ->
                appSettings.setDoraiCloudSession(signedIn)
                session = signedIn
                email = signedIn.email.orEmpty()
                refreshUsage(signedIn)
                syncPassphrase = appSettings.getDoraiCloudSyncPassphrase(signedIn.userId).orEmpty()
                syncEnabled = !appSettings.isLocalOnlyStorage() && syncPassphrase.length >= 8
                syncIfEnabled(signedIn)
            }
            .onFailure { showError(providerSignInFailedMessage, provider) }
        isBusy = false
    }

    val activeSession = session
    val status = when {
        isBusy || isRestoringSession -> stringResource(Res.string.status_checking) to tokens.warning
        errorMessage != null -> stringResource(Res.string.status_needs_attention) to tokens.error
        activeSession != null -> stringResource(Res.string.status_connected) to tokens.success
        else -> stringResource(Res.string.status_not_set_up) to tokens.textSecondary
    }

    SettingsSectionCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (activeSession != null) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                contentDescription = null,
                tint = tokens.textPrimary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(SettingsSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.settings_dorai_cloud_title),
                    style = DoraiTypography.titleMedium,
                    color = tokens.textPrimary,
                )
                Text(
                    text = stringResource(Res.string.settings_dorai_cloud_description),
                    style = DoraiTypography.bodySmall,
                    color = tokens.textSecondary,
                )
            }
            AuthStatusChip(label = status.first, color = status.second)
        }

        Spacer(Modifier.height(SettingsSpacing.md))

        if (!errorMessage.isNullOrBlank()) {
            SettingsErrorState(
                message = errorMessage.orEmpty(),
                onRetry = {
                    val retryProvider = socialRetryProvider
                    clearError()
                    if (retryProvider != null) startSocialSignIn(retryProvider)
                },
            )
            Spacer(Modifier.height(SettingsSpacing.sm))
        }

        when {
            isRestoringSession -> {
                SettingsLoadingState(message = stringResource(Res.string.status_checking))
            }

            activeSession == null -> {
                Text(
                    text = stringResource(Res.string.settings_dorai_cloud_social_title),
                    style = DoraiTypography.bodyMedium,
                    color = tokens.textPrimary,
                )
                Spacer(Modifier.height(SettingsSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SettingsSpacing.sm),
                ) {
                    SocialSignInIconButton(
                        icon = Res.drawable.google_mark,
                        label = stringResource(Res.string.settings_dorai_cloud_provider_google),
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onClick = { startSocialSignIn(CloudSocialProvider.Google.id) },
                    )
                    SocialSignInIconButton(
                        icon = Res.drawable.facebook_mark,
                        label = stringResource(Res.string.settings_dorai_cloud_provider_facebook),
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onClick = { startSocialSignIn(CloudSocialProvider.Facebook.id) },
                    )
                    SocialSignInIconButton(
                        icon = Res.drawable.github_mark,
                        label = stringResource(Res.string.settings_dorai_cloud_provider_github),
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        // The upstream mark is dark; tint it so it stays visible in both themes.
                        iconTint = tokens.textPrimary,
                        onClick = { startSocialSignIn(CloudSocialProvider.GitHub.id) },
                    )
                }

                Spacer(Modifier.height(SettingsSpacing.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = tokens.line)
                    Text(
                        text = stringResource(Res.string.settings_dorai_cloud_or_email),
                        style = DoraiTypography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.padding(horizontal = SettingsSpacing.sm),
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = tokens.line)
                }
                Spacer(Modifier.height(SettingsSpacing.sm))
                OutlinedButton(
                    onClick = { showEmailSignIn = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SettingsSpacing.minTouchTarget)
                        .handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_dorai_cloud_sign_in_with_email))
                }
                Spacer(Modifier.height(SettingsSpacing.sm))
                OutlinedButton(
                    onClick = { showEmailSignUp = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SettingsSpacing.minTouchTarget)
                        .handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_dorai_cloud_create_account))
                }
            }

            else -> {
                SettingsStatusBanner(
                    message = stringResource(
                        Res.string.settings_dorai_cloud_signed_in_as,
                        activeSession.email.orElseIfBlank { activeSession.userId },
                    ),
                    severity = SettingsBannerSeverity.Info,
                )
                Spacer(Modifier.height(SettingsSpacing.sm))
                SettingsSectionCard {
                    Text(
                        text = stringResource(Res.string.settings_dorai_cloud_profile),
                        style = DoraiTypography.titleSmall,
                        color = tokens.textPrimary,
                    )
                    Spacer(Modifier.height(SettingsSpacing.xxs))
                    Text(
                        text = profile?.displayName?.takeUnless { it.isNullOrBlank() }
                            ?: activeSession.email.orElseIfBlank { activeSession.userId },
                        style = DoraiTypography.bodyMedium,
                        color = tokens.textPrimary,
                    )
                    profile?.plan?.let { plan ->
                        Text(plan, style = DoraiTypography.bodySmall, color = tokens.textSecondary)
                    }
                }
                Spacer(Modifier.height(SettingsSpacing.sm))
                SettingsSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.settings_dorai_cloud_sync_title), style = DoraiTypography.titleSmall, color = tokens.textPrimary)
                            Text(
                                stringResource(
                                    if (syncEnabled) {
                                        Res.string.settings_dorai_cloud_sync_enabled
                                    } else {
                                        Res.string.settings_dorai_cloud_sync_disabled
                                    },
                                ),
                                style = DoraiTypography.bodySmall,
                                color = tokens.textSecondary,
                            )
                        }
                        Switch(
                            checked = syncEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    syncEnabled = false
                                    updateLocalOnlyStorage(true)
                                } else if (syncPassphrase.length >= 8) {
                                    syncPassphraseError = false
                                    appSettings.setDoraiCloudSyncPassphrase(activeSession.userId, syncPassphrase)
                                    syncEnabled = true
                                    updateLocalOnlyStorage(false)
                                    syncIfEnabled(activeSession)
                                } else {
                                    // Inline next to the field instead of a card-top banner with a dead Retry.
                                    syncPassphraseError = true
                                }
                            },
                        )
                    }
                    Text(
                        stringResource(Res.string.settings_dorai_cloud_sync_description),
                        style = DoraiTypography.bodySmall,
                        color = tokens.textSecondary,
                    )
                    Spacer(Modifier.height(SettingsSpacing.sm))
                    OutlinedTextField(
                        value = syncPassphrase,
                        onValueChange = {
                            syncPassphrase = it
                            if (it.length >= 8) syncPassphraseError = false
                        },
                        label = { Text(stringResource(Res.string.settings_dorai_cloud_sync_passphrase)) },
                        singleLine = true,
                        isError = syncPassphraseError,
                        supportingText = if (syncPassphraseError) {
                            { Text(stringResource(Res.string.settings_dorai_cloud_sync_passphrase_min)) }
                        } else {
                            null
                        },
                        visualTransformation = if (showSyncPassphrase) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(
                                onClick = { showSyncPassphrase = !showSyncPassphrase },
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SettingsSpacing.minTouchTarget,
                                    minHeight = SettingsSpacing.minTouchTarget,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (showSyncPassphrase) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = stringResource(
                                        if (showSyncPassphrase) {
                                            Res.string.sp_hide_password
                                        } else {
                                            Res.string.sp_show_password
                                        },
                                    ),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                // Persist on focus loss (or when sync is enabled), not on every keystroke.
                                if (!focusState.isFocused && syncPassphrase.length >= 8) {
                                    appSettings.setDoraiCloudSyncPassphrase(activeSession.userId, syncPassphrase)
                                }
                            },
                    )
                    if (syncStatus == SyncOutcome.Conflict || appSettings.isDoraiCloudSyncNeedsResolution(activeSession.userId)) {
                        Spacer(Modifier.height(SettingsSpacing.xxs))
                        Text(stringResource(Res.string.settings_dorai_cloud_sync_conflict), style = DoraiTypography.bodySmall, color = tokens.error)
                    }
                }
                Spacer(Modifier.height(SettingsSpacing.sm))
                SettingsStatusBanner(
                    message = stringResource(
                        Res.string.settings_dorai_cloud_usage,
                        usage.embedding,
                        usage.memory_write,
                        usage.vault_write,
                    ),
                    severity = if (isRefreshingUsage) SettingsBannerSeverity.Progress else SettingsBannerSeverity.Info,
                )
                Spacer(Modifier.height(SettingsSpacing.md))
                OutlinedButton(
                    onClick = ::signOut,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SettingsSpacing.minTouchTarget)
                        .handCursor(),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(stringResource(Res.string.settings_dorai_cloud_sign_out))
                    }
                }
            }
        }
    }

    if (showEmailSignIn || showEmailSignUp) {
        val registrationMode = showEmailSignUp
        val dismissEmailSheet = {
            showEmailSignIn = false
            showEmailSignUp = false
            password = ""
            confirmPassword = ""
            showPassword = false
            clearError()
        }
        ModalBottomSheet(
            onDismissRequest = dismissEmailSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .settingsSheetKeys(dismissEmailSheet)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = SettingsSpacing.lg, vertical = SettingsSpacing.md),
                verticalArrangement = Arrangement.spacedBy(SettingsSpacing.md),
            ) {
                Text(
                    text = stringResource(if (registrationMode) Res.string.settings_dorai_cloud_register else Res.string.settings_dorai_cloud_sign_in_with_email),
                    style = DoraiTypography.titleMedium,
                    color = tokens.textPrimary,
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(Res.string.settings_dorai_cloud_email_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                val passwordTooShort = registrationMode && password.isNotEmpty() && password.length < 6
                val passwordsMismatch = registrationMode && confirmPassword.isNotEmpty() && password != confirmPassword
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(Res.string.settings_dorai_cloud_password_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    isError = passwordTooShort,
                    supportingText = if (passwordTooShort) {
                        { Text(stringResource(Res.string.settings_dorai_cloud_password_min_length)) }
                    } else {
                        null
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.defaultMinSize(
                                minWidth = SettingsSpacing.minTouchTarget,
                                minHeight = SettingsSpacing.minTouchTarget,
                            ),
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(
                                    if (showPassword) Res.string.sp_hide_password else Res.string.sp_show_password,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (registrationMode) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(stringResource(Res.string.settings_dorai_cloud_confirm_password_label)) },
                        singleLine = true,
                        enabled = !isBusy,
                        isError = passwordsMismatch,
                        supportingText = if (passwordsMismatch) {
                            { Text(stringResource(Res.string.settings_dorai_cloud_password_mismatch)) }
                        } else {
                            null
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    // Validation failures have no retry; only network/auth failures do.
                    SettingsErrorState(
                        message = errorMessage.orEmpty(),
                        onRetry = if (registrationMode) null else ::clearError,
                    )
                }
                Button(
                    onClick = {
                        isBusy = true
                        clearError()
                        scope.launch {
                            if (registrationMode && password != confirmPassword) {
                                showError(mismatchMessage)
                                isBusy = false
                                return@launch
                            }
                            val authResult = if (registrationMode) {
                                authClient.signUpWithEmail(email.trim(), password)
                            } else {
                                authClient.signInWithEmail(email.trim(), password)
                            }
                            authResult
                                .onSuccess { signedIn ->
                                    appSettings.setDoraiCloudSession(signedIn)
                                    session = signedIn
                                    email = signedIn.email.orEmpty()
                                    password = ""
                                    showPassword = false
                                    refreshUsage(signedIn)
                                    syncPassphrase = appSettings.getDoraiCloudSyncPassphrase(signedIn.userId).orEmpty()
                                    syncEnabled = !appSettings.isLocalOnlyStorage() && syncPassphrase.length >= 8
                                    showEmailSignIn = false
                                    showEmailSignUp = false
                                }
                                .onFailure { showError(signInFailedMessage) }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy && email.contains('@') && password.length >= 6 &&
                        (!registrationMode || password == confirmPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SettingsSpacing.minTouchTarget)
                        .handCursor(),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(stringResource(if (registrationMode) Res.string.settings_dorai_cloud_register else Res.string.settings_dorai_cloud_sign_in))
                    }
                }
                TextButton(
                    onClick = {
                        clearError()
                        password = ""
                        confirmPassword = ""
                        showPassword = false
                        showEmailSignIn = registrationMode
                        showEmailSignUp = !registrationMode
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SettingsSpacing.minTouchTarget)
                        .handCursor(),
                ) {
                    Text(
                        text = stringResource(
                            if (registrationMode) {
                                Res.string.settings_dorai_cloud_switch_to_sign_in
                            } else {
                                Res.string.settings_dorai_cloud_switch_to_register
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthStatusChip(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(SettingsShapes.pill)
            .background(color.copy(alpha = 0.14f), SettingsShapes.pill),
    ) {
        Text(
            text = label,
            style = DoraiTypography.labelSmall,
            color = color,
            modifier = Modifier.padding(
                horizontal = SettingsSpacing.sm,
                vertical = SettingsSpacing.xxs,
            ),
        )
    }
}

@Composable
private fun SocialSignInIconButton(
    icon: DrawableResource,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = SettingsShapes.button,
        contentPadding = PaddingValues(SettingsSpacing.sm),
        modifier = modifier
            .defaultMinSize(
                minWidth = SettingsSpacing.minTouchTarget,
                minHeight = SettingsSpacing.minTouchTarget,
            )
            .handCursor(),
    ) {
        Image(
            painter = painterResource(icon),
            // Logo-only buttons still need a localized name for screen readers.
            contentDescription = label,
            colorFilter = iconTint?.let { ColorFilter.tint(it) },
            modifier = Modifier.size(24.dp),
        )
    }
}

private fun String?.orElseIfBlank(fallback: () -> String): String = takeUnless { it.isNullOrBlank() } ?: fallback()

private fun parseUrlFragmentParams(fragment: String): Map<String, String> {
    if (fragment.isBlank()) return emptyMap()
    return fragment.split('&').mapNotNull { part ->
        val idx = part.indexOf('=')
        if (idx <= 0) null else part.substring(0, idx) to part.substring(idx + 1)
    }.toMap()
}

/**
 * The hosted relay page runs the Firebase Web SDK on the project's own auth
 * domain. It completes sign-in with a user-initiated popup (the redirect-result
 * flow can return null and leave the page stuck) and forwards the ID/access
 * token to the app's `dorai://cloud/auth` deep link.
 */
private fun buildFirebaseProviderAuthUri(providerId: String): String {
    val provider = when (providerId) {
        "google" -> "google"
        "facebook" -> "facebook"
        "github" -> "github"
        else -> error("Unsupported provider: $providerId")
    }
    return "https://dorai-ai-app.firebaseapp.com/cloud-auth-callback.html" +
        "?action=start&provider=$provider"
}
