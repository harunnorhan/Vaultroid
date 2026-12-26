package io.github.harunnorhan.vaultroid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidBottomSheet
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavItem
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationBar
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidPasswordField
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidTextField
import io.github.harunnorhan.vaultroid.core.designsystem.preview.VaultroidComponentsPreview
import io.github.harunnorhan.vaultroid.core.designsystem.preview.VaultroidSheetPreview
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DesignSystemComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun secureFieldExposesErrorsAndDoesNotOfferClipboardExport() {
        val field = TextFieldState()
        compose.setContent {
            VaultroidTheme {
                VaultroidPasswordField(
                    state = field,
                    label = "Password",
                    visible = false,
                    visibilityActionLabel = "Show password",
                    onToggleVisibility = {},
                    onDone = {},
                    modifier = Modifier.testTag("secure"),
                    error = "Password required",
                )
            }
        }
        compose.onNodeWithTag("secure")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Password required"))
            .assert(SemanticsMatcher.keyNotDefined(androidx.compose.ui.semantics.SemanticsActions.CopyText))
            .assert(SemanticsMatcher.keyNotDefined(androidx.compose.ui.semantics.SemanticsActions.CutText))
    }

    @Test
    fun buttonAcceptsOnlyEnabledIdleClicks() {
        var clicks = 0
        compose.setContent {
            VaultroidTheme {
                Column {
                    VaultroidButton("Continue", onClick = { clicks++ })
                    VaultroidButton("Unavailable", onClick = { clicks++ }, enabled = false)
                    VaultroidButton("Save", onClick = { clicks++ }, loading = true, loadingLabel = "Saving")
                }
            }
        }

        compose.onNodeWithText("Continue").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Unavailable").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithText("Save")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Saving"))
            .assertIsNotEnabled()
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun fieldsAndStateActionsRemainUsableAtCompactWidthAndDoubleTextSize() {
        val value = mutableStateOf("")
        var attempts = 0
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 700.dp)) then
                    DeviceConfigurationOverride.FontScale(2f),
            ) {
                VaultroidTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        VaultroidCard {
                            VaultroidTextField(
                                value = value.value,
                                onValueChange = { value.value = it },
                                label = "Display name",
                                error = "Enter a name",
                            )
                        }
                        VaultroidState(
                            "Offline",
                            "Some information may be out of date.",
                            action = "Retry",
                            onAction = { attempts++ },
                        )
                    }
                }
            }
        }

        compose.onNode(hasSetTextAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Enter a name"))
            .assertHeightIsAtLeast(48.dp)
            .performTextReplacement("Example")
        compose.onNode(hasSetTextAction()).assertTextContains("Example")
        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, attempts) }
    }

    @Test
    fun navigationReportsSelectionToTheHost() {
        val selected = mutableStateOf(0)
        compose.setContent {
            VaultroidTheme {
                val items = listOf("Home", "Activity", "Profile").map { label ->
                    VaultroidNavItem(label) { Box(Modifier.width(24.dp).height(24.dp)) }
                }
                VaultroidNavigationBar(items, selected.value, { selected.value = it })
            }
        }

        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("Activity").performClick().assertIsSelected()
    }

    @Test
    fun sheetDismissesOnBack() {
        val open = mutableStateOf(false)
        compose.setContent {
            VaultroidTheme {
                VaultroidButton("Open sheet", { open.value = true })
                if (open.value) {
                    VaultroidBottomSheet({ open.value = false }) { Text("Sheet content") }
                }
            }
        }

        compose.onNodeWithText("Open sheet").performClick()
        compose.onNodeWithText("Sheet content").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Sheet content").assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun componentPreviewStartsKeyboardTraversalAtHeading() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                VaultroidComponentsPreview()
            }
        }

        val field = compose.onNode(hasSetTextAction())
        field.assertIsNotFocused()
        compose.onRoot().performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithText("Design system").assertIsFocused()
        field.assertIsNotFocused().performClick().assertIsFocused()
    }

    @Test
    fun componentPreviewScrollsToNavigationAtDoubleTextSize() {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 620.dp)) then
                    DeviceConfigurationOverride.FontScale(2f),
            ) {
                VaultroidComponentsPreview()
            }
        }

        val settings = compose.onNodeWithText("Settings")
        settings.assertIsNotDisplayed()
        // Bring the bar into the vertical viewport before scrolling within the bar.
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .performScrollTo()
        settings.performScrollTo()
            .assertIsDisplayed()
            .performClick()
            .assertIsSelected()
    }

    @Test
    fun sheetPreviewCanCloseAndReopen() {
        compose.setContent { VaultroidSheetPreview() }

        val trigger = compose.onNodeWithText("Open sheet")
        val close = compose.onNodeWithText("Close")
        trigger.performClick()
        close.assertIsDisplayed().performClick()
        close.assertDoesNotExist()
        trigger.performClick()
        close.assertIsDisplayed()
        pressBack()
        close.assertDoesNotExist()
    }

    @Test
    fun reducedMotionSkeletonStaysStatic() {
        compose.setContent {
            VaultroidTheme {
                VaultroidSkeleton(Modifier.width(120.dp).height(24.dp).testTag("skeleton"), reduceMotion = true)
            }
        }

        compose.mainClock.autoAdvance = false
        val before = compose.skeletonColor()
        compose.mainClock.advanceTimeBy(550)
        assertEquals(before, compose.skeletonColor())
    }

    @Test
    fun themeAlwaysUsesApprovedDarkSurfaces() {
        var background = Color.Unspecified
        var surface = Color.Unspecified
        var foreground = Color.Unspecified
        compose.setContent {
            VaultroidTheme {
                val colors = MaterialTheme.colorScheme
                val contentColor = LocalContentColor.current
                SideEffect {
                    background = colors.background
                    surface = colors.surface
                    foreground = contentColor
                }
            }
        }

        compose.runOnIdle {
            assertEquals(Color(0xFF090909), background)
            assertEquals(Color(0xFF171717), surface)
            assertEquals(Color.White, foreground)
        }
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DesignSystemMotionTest {
    private val durationScale = mutableFloatStateOf(1f)

    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor: Float get() = durationScale.floatValue
    })

    @Test
    fun indicatorAnimatesUntilSystemDisablesMotion() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VaultroidTheme {
                VaultroidSkeleton(Modifier.width(120.dp).height(24.dp).testTag("skeleton"))
            }
        }

        compose.mainClock.advanceTimeByFrame()
        val animatedStart = compose.skeletonColor()
        compose.mainClock.advanceTimeBy(550)
        assertNotEquals(animatedStart, compose.skeletonColor())

        compose.runOnIdle { durationScale.floatValue = 0f }
        compose.mainClock.advanceTimeByFrame()
        val staticColor = compose.skeletonColor()
        compose.mainClock.advanceTimeBy(550)
        assertEquals(staticColor, compose.skeletonColor())
    }
}

private fun ComposeContentTestRule.skeletonColor(): Color {
    val pixels = onNodeWithTag("skeleton").captureToImage().toPixelMap()
    return pixels[pixels.width / 2, pixels.height / 2]
}
