package com.zenkit.manager.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.ui.screen.AppDetailScreen
import com.zenkit.manager.ui.screen.AppsScreen
import com.zenkit.manager.ui.screen.CategoryDetailScreen
import com.zenkit.manager.ui.screen.FileDetailScreen
import com.zenkit.manager.ui.screen.HomeScreen
import com.zenkit.manager.ui.screen.SettingsScreen
import com.zenkit.manager.ui.screen.StorageScreen
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerMotion
import com.zenkit.manager.ui.theme.ManagerTheme
import com.zenkit.manager.ui.theme.pressClickable

@Composable
fun ManagerApp(viewModel: ManagerViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val darkTheme = when (state.settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
    }

    ManagerTheme(darkTheme = darkTheme) {
        val palette = LocalManagerColors.current
        val snackbarHostState = remember { SnackbarHostState() }
        val message = state.message
        LaunchedEffect(message?.id) {
            if (message != null) {
                snackbarHostState.showSnackbar(message = message.text)
                viewModel.dismissMessage(message.id)
            }
        }
        BackHandler(enabled = state.route != null) { viewModel.closeRoute() }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = if (message?.isError == true) palette.danger else MaterialTheme.colorScheme.inverseSurface,
                        contentColor = Color.White,
                    )
                }
            },
            bottomBar = {
                if (state.route == null) {
                    ManagerBottomBar(
                        current = state.tab,
                        onSelect = viewModel::selectTab,
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val route = state.route
                if (route == null) {
                    AnimatedContent(
                        targetState = state.tab,
                        transitionSpec = {
                            val forward = targetState.ordinal > initialState.ordinal
                            if (forward) {
                                (slideInHorizontally(ManagerMotion.contentTween()) { it / 10 } + fadeIn(ManagerMotion.contentTween())) togetherWith
                                    (slideOutHorizontally(ManagerMotion.contentTween()) { -it / 10 } + fadeOut(ManagerMotion.contentTween()))
                            } else {
                                (slideInHorizontally(ManagerMotion.contentTween()) { -it / 10 } + fadeIn(ManagerMotion.contentTween())) togetherWith
                                    (slideOutHorizontally(ManagerMotion.contentTween()) { it / 10 } + fadeOut(ManagerMotion.contentTween()))
                            }
                        },
                        label = "tab-content",
                    ) { tab ->
                        when (tab) {
                            ManagerTab.HOME -> HomeScreen(state = state, viewModel = viewModel)
                            ManagerTab.STORAGE -> StorageScreen(state = state, viewModel = viewModel)
                            ManagerTab.APPS -> AppsScreen(state = state, viewModel = viewModel)
                            ManagerTab.SETTINGS -> SettingsScreen(state = state, viewModel = viewModel)
                        }
                    }
                } else {
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            (slideInHorizontally(ManagerMotion.contentTween()) { it / 6 } + fadeIn(ManagerMotion.contentTween())) togetherWith
                                (slideOutHorizontally(ManagerMotion.contentTween()) { it / 12 } + fadeOut(ManagerMotion.fastTween()))
                        },
                        label = "route-content",
                    ) { current ->
                        when (current) {
                            is ManagerRoute.CategoryDetail -> CategoryDetailScreen(
                                state = state,
                                viewModel = viewModel,
                                category = current.category,
                            )
                            is ManagerRoute.FileDetail -> FileDetailScreen(
                                state = state,
                                viewModel = viewModel,
                                record = current.record,
                            )
                            is ManagerRoute.AppDetail -> AppDetailScreen(
                                state = state,
                                viewModel = viewModel,
                                packageName = current.packageName,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManagerBottomBar(
    current: ManagerTab,
    onSelect: (ManagerTab) -> Unit,
) {
    val palette = LocalManagerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceHigh)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.hairline),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManagerTab.entries.forEach { tab ->
                val selected = tab == current
                val tint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else palette.muted,
                    animationSpec = ManagerMotion.fastTween(),
                    label = "tab-tint",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                    animationSpec = ManagerMotion.fastTween(),
                    label = "tab-pill",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = ManagerMotion.ContentSpring,
                    label = "tab-scale",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(pillColor)
                        .pressClickable(onClick = { onSelect(tab) })
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ManagerIcon(
                        glyph = tab.glyph,
                        size = 22.dp,
                        tint = tint,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
