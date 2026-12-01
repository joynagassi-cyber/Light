package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LightTouchTarget
import com.example.ui.theme.LocalLightGradient

data class BottomNavTabUi(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isExplorer: Boolean = false
)

/**
 * Two-tier bottom navigation architecture:
 * - Lower bar: displays the active primary tabs (up to 4), the concise Explorer button,
 *   and a trailing 3-dots overflow button (`bottom_nav_more_dots`).
 * - Upper bar (`upper_bottom_nav`): expands right above the lower bar when the 3-dots
 *   button is clicked, revealing all excess active pages in a horizontal strip.
 */
@Composable
fun DualBottomNavigationBar(
    lowerTabs: List<BottomNavTabUi>,
    excessTabs: List<BottomNavTabUi>,
    activeRoute: String,
    upperExpanded: Boolean,
    onSelectLowerTab: (String) -> Unit,
    onSelectExcessTab: (String) -> Unit,
    onToggleUpperNav: () -> Unit,
    onOpenNavigationEditor: () -> Unit,
    explorerDropdownContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradient = LocalLightGradient.current
    val isExcessRouteActive = excessTabs.any { it.route == activeRoute }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = upperExpanded,
            enter = expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = tween(180, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(140))
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, gradient.accentColor.copy(alpha = 0.24f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upper_bottom_nav")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (excessTabs.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Aucune page excédentaire active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = onOpenNavigationEditor,
                                shape = RoundedCornerShape(14.dp),
                                color = gradient.softContainer,
                                border = BorderStroke(0.8.dp, gradient.accentColor.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = LightTouchTarget.minimum)
                                    .testTag("upper_nav_manage_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = gradient.accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Organiser",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = gradient.accentColor
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            excessTabs.forEach { tab ->
                                val selected = activeRoute == tab.route
                                Surface(
                                    onClick = { onSelectExcessTab(tab.route) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) {
                                        gradient.softContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                                    },
                                    border = if (selected) {
                                        BorderStroke(1.dp, gradient.accentColor.copy(alpha = 0.45f))
                                    } else {
                                        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 72.dp, minHeight = 54.dp)
                                        .testTag("upper_nav_tab_${tab.route}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                            tint = if (selected) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Surface(
                                onClick = onOpenNavigationEditor,
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                border = BorderStroke(0.8.dp, gradient.accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 64.dp, minHeight = 54.dp)
                                    .testTag("upper_nav_manage_button")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Organiser la barre de navigation",
                                        tint = gradient.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Organiser",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = gradient.accentColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lower_bottom_nav")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    tonalElevation = 0.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    lowerTabs.forEach { tab ->
                        val selected = activeRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectLowerTab(tab.route) },
                            icon = {
                                Box {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    if (tab.isExplorer) {
                                        explorerDropdownContent()
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = gradient.accentColor,
                                selectedTextColor = gradient.accentColor,
                                indicatorColor = gradient.softContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.route}")
                        )
                    }
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(30.dp)
                        .width(1.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                val dotsActive = upperExpanded || isExcessRouteActive
                Surface(
                    onClick = onToggleUpperNav,
                    shape = RoundedCornerShape(16.dp),
                    color = if (dotsActive) gradient.softContainer else Color.Transparent,
                    border = if (upperExpanded) {
                        BorderStroke(1.dp, gradient.accentColor.copy(alpha = 0.35f))
                    } else null,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(width = LightTouchTarget.minimum, height = 52.dp)
                        .semantics {
                            contentDescription = if (upperExpanded) {
                                "Masquer les pages excédentes"
                            } else {
                                "Afficher les pages excédentes"
                            }
                        }
                        .testTag("bottom_nav_more_dots")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = if (dotsActive) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        if (excessTabs.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp, end = 8.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (dotsActive) gradient.accentColor
                                        else gradient.accentColor.copy(alpha = 0.65f)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
