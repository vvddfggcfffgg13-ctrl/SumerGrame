package com.example

import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.SUMER_EMOJI_CATALOG
import com.example.ui.components.searchEmojiEntries
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SumerGramTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.bidiLtr
import com.example.ui.viewmodel.AuthUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = SumerGramApp::class)
class StartupAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mainActivity_coldLaunch_rendersWithoutOwnerCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val activity = controller.get()
            assertFalse(activity.isFinishing)
            assertFalse(activity.isDestroyed)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun arabicLocale_appNameRemainsSumerGram() {
        val base = ApplicationProvider.getApplicationContext<SumerGramApp>()
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ar"))
            setLayoutDirection(Locale.forLanguageTag("ar"))
        }
        val arCtx = base.createConfigurationContext(config)
        assertEquals("SumerGram", arCtx.getString(R.string.app_name))
        assertTrue(arCtx.getString(R.string.emoji_search_hint).isNotBlank())
        assertTrue(arCtx.getString(R.string.share_via_label).isNotBlank())
    }

    @Test
    fun emojiSearch_matchesEnglishAndArabicKeywords() {
        assertTrue("Catalog should contain curated emojis", SUMER_EMOJI_CATALOG.size >= 150)

        val enHeart = searchEmojiEntries("heart")
        assertTrue("English 'heart' query should return emojis", enHeart.isNotEmpty())

        val arLove = searchEmojiEntries("حب")
        assertTrue("Arabic 'حب' query should return emojis", arLove.isNotEmpty())

        val arCoffee = searchEmojiEntries("قهوة")
        assertTrue("Arabic 'قهوة' query should return coffee emoji", arCoffee.any { it.glyph == "☕" })

        val none = searchEmojiEntries("zzzz_nonexistent_emoji_query")
        assertTrue("Non-matching query should return empty", none.isEmpty())
    }

    @Test
    fun bidiLtr_wrapsHandlesWithUnicodeIsolates() {
        val isolated = bidiLtr("@sumergram")
        assertEquals("\u2066@sumergram\u2069", isolated)
    }

    @Test
    fun authScreen_showsMissingKeyBannerWhenUnconfigured() {
        composeRule.setContent {
            SumerGramTheme(themeMode = ThemeMode.DARK, isArabic = false) {
                AuthScreen(
                    state = AuthUiState(keyConfigured = false),
                    onSignIn = { _, _ -> },
                    onSignUp = { _, _, _, _ -> },
                    onClearFeedback = {},
                )
            }
        }
        composeRule.onNodeWithTag("auth_missing_key_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authScreen_hidesMissingKeyBannerWhenConfigured() {
        composeRule.setContent {
            SumerGramTheme(themeMode = ThemeMode.DARK, isArabic = true) {
                AuthScreen(
                    state = AuthUiState(keyConfigured = true),
                    onSignIn = { _, _ -> },
                    onSignUp = { _, _, _, _ -> },
                    onClearFeedback = {},
                )
            }
        }
        composeRule.onNodeWithTag("auth_missing_key_banner").assertDoesNotExist()
        composeRule.onNodeWithText("SumerGram").assertIsDisplayed()
    }
}
