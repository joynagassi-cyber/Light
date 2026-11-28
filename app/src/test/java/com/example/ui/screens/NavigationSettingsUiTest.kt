package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import com.example.data.model.NavigationLayout
import com.example.data.model.NavigationOptions
import com.example.ui.components.BottomNavTabUi
import com.example.ui.components.DualBottomNavigationBar
import com.example.ui.theme.LightThemeProvider
import com.example.ui.theme.LightTouchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class NavigationSettingsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reorderChooseIconAndHideWithoutLosingHomeOrTheLastOptionalFeature() {
        var result: NavigationLayout? = null
        compose.setContent {
            LightThemeProvider(appearanceModeKey = "oled") {
                NavigationSettingsScreen(NavigationLayout(), NavigationOptions.features.associateWith { it },
                    NavigationOptions.features.associateWith { Icons.Rounded.Home }, onSave = { result = it }, onBack = {})
            }
        }
        compose.onNodeWithTag("navigation_settings_page").assertIsDisplayed()
        compose.onNodeWithTag("nav_visible_home").assertIsNotEnabled()
        compose.onNodeWithTag("nav_up_planner").performScrollTo().performClick()
        compose.onNodeWithTag("nav_icon_planner").performScrollTo().performClick()
        compose.onNodeWithText("Étoile").performClick()
        compose.onNodeWithTag("nav_visible_focus").performScrollTo().performClick()
        compose.onNodeWithTag("nav_visible_matrix").performScrollTo().performClick()
        compose.onNodeWithTag("save_navigation_layout").performScrollTo().performClick()
        compose.runOnIdle {
            // Expanded nav: 13 items, maxVisible 4, hiding focus/matrix leaves next items to fill
            assertEquals(listOf("planner", "home", "library", "agent"), result?.visible)
            assertEquals(mapOf("planner" to "star"), result?.icons)
        }
    }

    @Test
    fun navigationSettings_dragAndDropHandleReordersPages() {
        var result: NavigationLayout? = null
        compose.setContent {
            LightThemeProvider {
                NavigationSettingsScreen(
                    layout = NavigationLayout(),
                    labels = NavigationOptions.features.associateWith { it },
                    defaultIcons = NavigationOptions.features.associateWith { Icons.Rounded.Home },
                    onSave = { result = it },
                    onBack = {}
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("nav_live_preview_card").assertIsDisplayed()
        compose.onNodeWithTag("nav_drag_handle_home")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
            .performTouchInput {
                down(center)
                moveBy(Offset(0f, 340f))
                up()
            }
        compose.waitForIdle()

        compose.onNodeWithTag("save_navigation_layout").performScrollTo().performClick()
        compose.runOnIdle {
            // Dragging "home" down moves it out of index 0
            val savedOrder = result?.order.orEmpty()
            assertTrue("Expected home to move below index 0, got $savedOrder", savedOrder.indexOf("home") > 0)
        }
    }

    @Test
    fun dualBottomNavigationBar_threeDotsTogglesUpperBarAboveLowerBar() {
        var upperExpanded by mutableStateOf(false)
        var selectedRoute by mutableStateOf("home")
        var manageClicked = false

        val lowerTabs = listOf(
            BottomNavTabUi("home", "Accueil", Icons.Rounded.Home, Icons.Rounded.Home),
            BottomNavTabUi("planner", "Calendrier", Icons.Rounded.CalendarMonth, Icons.Rounded.CalendarMonth),
            BottomNavTabUi("focus", "Focus", Icons.Rounded.Timer, Icons.Rounded.Timer),
            BottomNavTabUi("matrix", "Matrice", Icons.Rounded.GridView, Icons.Rounded.GridView),
            BottomNavTabUi("more", "Explorer", Icons.Rounded.Explore, Icons.Rounded.Explore, isExplorer = true)
        )
        val excessTabs = listOf(
            BottomNavTabUi("library", "Bibliothèque", Icons.Rounded.Description, Icons.Rounded.Description),
            BottomNavTabUi("agent", "Agent IA", Icons.Rounded.AutoAwesome, Icons.Rounded.AutoAwesome)
        )

        compose.setContent {
            LightThemeProvider {
                Scaffold(
                    bottomBar = {
                        DualBottomNavigationBar(
                            lowerTabs = lowerTabs,
                            excessTabs = excessTabs,
                            activeRoute = selectedRoute,
                            upperExpanded = upperExpanded,
                            onSelectLowerTab = { selectedRoute = it },
                            onSelectExcessTab = {
                                selectedRoute = it
                                upperExpanded = false
                            },
                            onToggleUpperNav = { upperExpanded = !upperExpanded },
                            onOpenNavigationEditor = { manageClicked = true },
                            explorerDropdownContent = {}
                        )
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding))
                }
            }
        }

        compose.waitForIdle()
        compose.onAllNodesWithTag("upper_bottom_nav").assertCountEquals(0)
        compose.onNodeWithTag("lower_bottom_nav").assertIsDisplayed()
        compose.onNodeWithTag("bottom_nav_more_dots")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
            .performClick()

        compose.waitForIdle()
        compose.onNodeWithTag("upper_bottom_nav").assertIsDisplayed()
        compose.onNodeWithTag("upper_nav_tab_library").assertIsDisplayed()
        compose.onNodeWithTag("upper_nav_tab_agent").assertIsDisplayed()

        // Verify upper bottom bar is rendered directly ABOVE the lower bottom bar
        val upperBounds = compose.onNodeWithTag("upper_bottom_nav").getUnclippedBoundsInRoot()
        val lowerBounds = compose.onNodeWithTag("lower_bottom_nav").getUnclippedBoundsInRoot()
        assertTrue(
            "Upper bar bottom (${upperBounds.bottom}) should sit above lower bar top (${lowerBounds.top})",
            upperBounds.bottom <= lowerBounds.top + 1.dp
        )

        // Tap excess page -> switches activeRoute and closes upper bar
        compose.onNodeWithTag("upper_nav_tab_library").performClick()
        compose.waitForIdle()
        assertEquals("library", selectedRoute)
        compose.onAllNodesWithTag("upper_bottom_nav").assertCountEquals(0)

        // Re-open upper bar and tap "Organiser"
        compose.onNodeWithTag("bottom_nav_more_dots").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("upper_nav_manage_button").performScrollTo().performClick()
        assertTrue(manageClicked)
    }

    @Test
    fun moreHubScreen_exposesNavEditorAndHiddenPrimaryPages() {
        var editorOpened = false
        var openedPrimary: String? = null

        compose.setContent {
            LightThemeProvider {
                MoreHubScreen(
                    habitsCount = 1,
                    countdownsCount = 1,
                    pendingTasksCount = 2,
                    navigationLayout = NavigationLayout(hidden = listOf("focus")),
                    onOpenNavigationEditor = { editorOpened = true },
                    onOpenPrimaryRoute = { openedPrimary = it },
                    onOpenPage = {},
                    onOpenGradientPicker = {}
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("more_open_nav_editor").assertIsDisplayed().performClick()
        assertTrue(editorOpened)

        compose.onNodeWithTag("more_hidden_primary_focus").assertIsDisplayed().performClick()
        assertEquals("focus", openedPrimary)
    }
}
