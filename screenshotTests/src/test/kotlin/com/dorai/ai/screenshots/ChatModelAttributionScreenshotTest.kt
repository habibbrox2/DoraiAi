package com.dorai.ai.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.dorai.ai.theme.data.ThemePresets
import com.dorai.ai.theme.engine.DoraiTheme
import com.dorai.ai.ui.chat.ChatMessageItem
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.setResourceReaderAndroidContext
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI regression for model attribution: with Auto selected in the header pill,
 * the answer must name the model that actually responded beside its feedback actions,
 * and the header / streaming row must not repeat a model or provider name.
 */
@OptIn(ExperimentalResourceApi::class)
class ChatModelAttributionScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_9A.copy(softButtons = false),
        showSystemUi = true,
        maxPercentDifference = 0.1,
    )

    @Before
    fun setup() {
        setResourceReaderAndroidContext(paparazzi.context)
    }

    @Test
    fun autoSelected_answerNamesTheRespondingModelBesideFeedback() {
        paparazzi.unsafeUpdateConfig(theme = "android:Theme.Material.Light.NoActionBar")
        paparazzi.snapshot {
            Box(modifier = Modifier.fillMaxSize()) {
                WithScreenshotTestKoin {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        DoraiTheme(repository = screenshotThemeRepository(ThemePresets.light)) {
                            DoraiChatScreenV2(
                                conversations = emptyList(),
                                // Auto is the selector mode, not a model in the answer header.
                                currentModelName = "Auto (try all)",
                                messages = listOf(
                                    ChatMessageItem(
                                        id = "user-1",
                                        isUser = true,
                                        text = "Which model answered my question?",
                                    ),
                                    ChatMessageItem(
                                        id = "assistant-1",
                                        isUser = false,
                                        text = "I answered after the Auto walk finished.",
                                        // Set by the repository when Auto actually answered.
                                        modelName = "NVIDIA Nemotron 3.5 Lightning",
                                    ),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
