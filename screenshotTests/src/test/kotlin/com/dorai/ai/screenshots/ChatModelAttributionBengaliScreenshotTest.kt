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
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * Bengali-mode counterpart of [ChatModelAttributionScreenshotTest]: with Auto selected,
 * the responding model is attributed beside the feedback actions with the localized
 * "Answered by" label, while the header and Thinking row stay free of model names.
 */
@OptIn(ExperimentalResourceApi::class)
class ChatModelAttributionBengaliScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_9A.copy(softButtons = false),
    )

    private lateinit var originalLocale: Locale

    @Before
    fun setup() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale("bn"))
        paparazzi.unsafeUpdateConfig(
            deviceConfig = DeviceConfig.PIXEL_9A.copy(softButtons = false, locale = "bn"),
            theme = "android:Theme.Material.Light.NoActionBar",
        )
        setResourceReaderAndroidContext(paparazzi.context)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun autoAnswerBengali() {
        paparazzi.snapshot(name = "auto_answer_bn") {
            Box(modifier = Modifier.fillMaxSize()) {
                WithScreenshotTestKoin {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        DoraiTheme(repository = screenshotThemeRepository(ThemePresets.light)) {
                            DoraiChatScreenV2(
                                conversations = emptyList(),
                                currentModelName = "অটো (সব মডেল চেষ্টা করবে)",
                                messages = listOf(
                                    ChatMessageItem(
                                        id = "user-1",
                                        isUser = true,
                                        text = "কোন মডেল উত্তর দিল?",
                                    ),
                                    ChatMessageItem(
                                        id = "assistant-1",
                                        isUser = false,
                                        text = "অটো তালিকা ঘুরে আমি উত্তর দিয়েছি।",
                                        // Model ids are technical identifiers and stay untranslated.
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
