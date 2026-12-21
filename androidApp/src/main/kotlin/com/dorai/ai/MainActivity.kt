package com.dorai.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.dorai.ai.data.AppSettings
import com.dorai.ai.data.DataRepository
import com.dorai.ai.theme.data.ThemeSettingsRepository
import com.dorai.ai.theme.data.resolve
import com.dorai.ai.updater.AndroidUpdateAutoUpdate
import com.dorai.ai.updater.AndroidUpdateSettingsSection
import com.google.firebase.Firebase
import com.google.firebase.appdistribution.FirebaseAppDistribution
import com.google.firebase.appdistribution.InterruptionLevel
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import kotlinx.coroutines.launch
import nl.marc_apps.tts.TextToSpeechEngine
import nl.marc_apps.tts.TextToSpeechFactory
import nl.marc_apps.tts.TextToSpeechInstance
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {

    private val requestFeedbackNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) showAppDistributionFeedbackNotification()
        }

    override fun attachBaseContext(newBase: Context) {
        // Resolves from LocaleManager on API 33+ (the system applies those locales to Resources
        // before this call) and falls back to the persisted preference on older devices.
        val languageCode = resolveAndroidColdStartLanguage(newBase)
        val wrapped = if (languageCode != null) {
            // Belt-and-braces wrap for the pre-API-33 path and for upgrades where LocaleManager
            // has not been populated yet. On API 33+ the system already applied the app locale.
            val config = android.content.res.Configuration(newBase.resources.configuration)
            config.setLocale(java.util.Locale.forLanguageTag(languageCode))
            newBase.createConfigurationContext(config)
        } else {
            newBase
        }
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DoraiLocaleActivityHolder.activity = this
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Existing installs may only have the legacy preference. Publish it to LocaleManager so
        // the next cold start (and the current Resources) resolve every string in one language.
        syncAndroidAppLocale(this)
        FileKit.init(this)
        handleDeepLinkIntent(intent)
        initAppDistributionTesterFeatures()

        // Firebase Remote Config: set in-app defaults and fetch+activate in background.
        lifecycleScope.launch {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            val configSettings = FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(3600)
                .build()
            remoteConfig.setConfigSettingsAsync(configSettings)
            remoteConfig.setDefaultsAsync(R.xml.remote_config_defaults)
            remoteConfig.fetchAndActivate()
        }

        val themeSettingsRepository: ThemeSettingsRepository = get()
        val appSettings: AppSettings = get()
        AndroidUpdateAutoUpdate.start(this, appSettings)
        setContent {
            val themeState by themeSettingsRepository.state.collectAsStateWithLifecycle()
            val systemInDark = isSystemInDarkTheme()
            val isDarkTheme = themeState.resolve(systemInDark).isDark
            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }
            val navController = rememberNavController()
            // Defer TTS initialization until after the first frame
            var ttsReady by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { ttsReady = true }
            val textToSpeech = if (ttsReady) {
                rememberSystemTextToSpeechOrNull()
            } else {
                null
            }
            App(
                navController = navController,
                textToSpeech = textToSpeech,
                isKoinStarted = true,
                onAppOpens = { appOpens ->
                    if (appOpens % 5 == 0) {
                        requestReview(this@MainActivity)
                    }
                },
                androidUpdateContent = {
                    AndroidUpdateSettingsSection(appSettings = appSettings)
                },
            )
        }
    }

    /**
     * App Distribution tester features only make sense in FOSS builds, which are the
     * APKs uploaded to Firebase. The Play Store flavor ships the API-only stubs.
     * Enabled for both debug and release FOSS builds for local testing.
     */
    private fun initAppDistributionTesterFeatures() {
        // Enable for FOSS flavor in both debug and release builds
        if (BuildConfig.FLAVOR != "foss") return
        val distribution = FirebaseAppDistribution.getInstance()
        // Basic in-app alerts: prompts the tester to sign in once, then offers the
        // pre-built update dialog when a newer App Distribution release is available.
        distribution.updateIfNewReleaseAvailable().addOnFailureListener { failure ->
            android.util.Log.d("DoraiAppDistribution", "Update check unavailable: ${failure.message}")
        }
        // The feedback notification (and its permission request) must stay silent until
        // a tester has actually signed in. Showing it on every cold start made the SDK's
        // "Enable testing features" dialog block the home screen for every user,
        // including accounts that have no App Distribution access at all.
        if (!distribution.isTesterSignedIn()) return
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestFeedbackNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showAppDistributionFeedbackNotification()
        }
    }

    private fun showAppDistributionFeedbackNotification() {
        if (!FirebaseAppDistribution.getInstance().isTesterSignedIn()) return
        FirebaseAppDistribution.getInstance().showFeedbackNotification(
            getString(R.string.appdistribution_feedback_notice),
            InterruptionLevel.LOW,
        )
    }

    override fun onDestroy() {
        if (DoraiLocaleActivityHolder.activity === this) {
            DoraiLocaleActivityHolder.activity = null
        }
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        // Re-assert the daemon every time the activity is brought to the foreground.
        // `onCreate`-only is not enough: aggressive OEM battery managers (MIUI,
        // EMUI/Huawei) sometimes kill the foreground service while the activity
        // is still alive in the background — without this, the user has to fully
        // close and reopen the app for scheduling to resume. `startForegroundService`
        // is idempotent when the service is already up.
        autoStartDaemon()
    }

    private fun autoStartDaemon() {
        val daemonController: DaemonController = get()
        if (daemonController is AndroidDaemonController && daemonController.shouldAutoStart()) {
            daemonController.start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_HEARTBEAT, false) == true) {
            val dataRepository: DataRepository = get()
            dataRepository.requestOpenHeartbeat()
            // Drop the extra so a configuration change (screen rotation) doesn't re-trigger
            // the deep-link after ChatViewModel has already consumed it.
            intent.removeExtra(EXTRA_OPEN_HEARTBEAT)
        }
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme == DeepLinks.SCHEME) {
            // The MCP OAuth hand-off page links back into the app. The link carries no
            // credential: the authorization code went through the loopback listener, this
            // only asks the app to show the connector list.
            val dataRepository: DataRepository = get()
            when (intent.data?.host) {
                DeepLinks.OAUTH_HOST -> dataRepository.requestOpenMcpSettings()
                DeepLinks.WORKSPACE_HOST -> dataRepository.requestOpenGitHubSettings()
                DeepLinks.CLOUD_HOST -> intent.data?.toString()?.let(dataRepository::requestCloudAuthCallback)
            }
            // Clear the data so a rotation does not re-apply the deep link.
            intent.data = null
        }
        if (intent?.action == Intent.ACTION_ASSIST) {
            val dataRepository: DataRepository = get()
            dataRepository.requestOpenAssist()
            // Clear the action so a configuration change doesn't re-trigger a fresh
            // chat after ChatViewModel has already consumed the request.
            intent.action = null
        }
        if (intent?.action == Intent.ACTION_SEND) {
            val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                ?.toString()
                ?.trim()
                .orEmpty()
            if (sharedText.isNotEmpty()) {
                val dataRepository: DataRepository = get()
                dataRepository.requestOpenShare(sharedText)
            }
            // Drop the action and extra so rotation doesn't re-apply the share after
            // ChatViewModel has already consumed the request.
            intent.action = null
            intent.removeExtra(Intent.EXTRA_TEXT)
        }
    }
}

/**
 * Speaks with the engine the user selected in the system text-to-speech settings, so a
 * third-party engine (Sherpa, RHVoice, eSpeak, ...) is honoured instead of being overridden.
 * Google's engine is only used when the system default fails to initialise, which happens on
 * devices where no default engine is configured.
 */
@Composable
private fun rememberSystemTextToSpeechOrNull(): TextToSpeechInstance? {
    val context = LocalContext.current.applicationContext
    var textToSpeech by remember { mutableStateOf<TextToSpeechInstance?>(null) }

    LaunchedEffect(Unit) {
        textToSpeech = TextToSpeechFactory(context, TextToSpeechEngine.SystemDefault).createOrNull()
            ?: TextToSpeechFactory(context, TextToSpeechEngine.Google).createOrNull()
    }

    DisposableEffect(Unit) {
        onDispose {
            textToSpeech?.close()
            textToSpeech = null
        }
    }

    return textToSpeech
}

@Preview
@Composable
fun AppAndroidPreview() {
    App(navController = rememberNavController())
}
