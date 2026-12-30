package com.zenkit.manager.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.manager.R
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.ui.screen.AppDetailScreen
import com.zenkit.manager.ui.screen.AppsScreen
import com.zenkit.manager.ui.screen.CategoryDetailScreen
import com.zenkit.manager.ui.screen.FileDetailScreen
import com.zenkit.manager.ui.screen.HomeScreen
import com.zenkit.manager.ui.screen.SettingsScreen
import com.zenkit.manager.ui.screen.StorageScreen
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerBackdrop
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerMotion
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTheme
import com.zenkit.manager.ui.theme.detailPushTransition
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.tabSwitchTransition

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
        val messageText = message?.let { current ->
            val resourceId = current.resourceId
            if (resourceId != null) {
                val base = stringResource(resourceId, *current.args.toTypedArray())
                val reasonResId = current.reasonResId
                if (reasonResId != null) {
                    base + stringResource(R.string.msg_reason_suffix, stringResource(reasonResId))
                } else {
                    base
                }
            } else {
                current.text
            }
        }
        // 消息关闭后 Snackbar 仍有退场动画，保留上一条消息的错误标记避免配色提前跳变。
        var lastMessageWasError by remember { mutableStateOf(false) }
        LaunchedEffect(message?.id, messageText) {
            if (message != null && messageText != null) {
                lastMessageWasError = message.isError
                snackbarHostState.showSnackbar(message = messageText)
                viewModel.dismissMessage(message.id)
            }
        }
        BackHandler(enabled = state.route != null) { viewModel.closeRoute() }

        ManagerBackdrop {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = palette.text,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) { data ->
                        val isError = message?.isError ?: lastMessageWasError
                        Snackbar(
                            snackbarData = data,
                            shape = ManagerShapes.Control,
                            containerColor = if (isError) palette.danger else palette.snackbar,
                            contentColor = if (isError) {
                                if (palette.isDark) palette.background else Color.White
                            } else {
                                palette.onSnackbar
                            },
                            actionColor = palette.snackbarAction,
                            dismissActionContentColor = palette.onSnackbar.copy(alpha = 0.72f),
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
                            transitionSpec = { tabSwitchTransition() },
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
                            transitionSpec = { detailPushTransition() },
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
}

/** 悬浮胶囊底部导航：圆角面板 + 发丝描边，选中项为品牌色实心胶囊。 */
@Composable
private fun ManagerBottomBar(
    current: ManagerTab,
    onSelect: (ManagerTab) -> Unit,
) {
    val palette = LocalManagerColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = ManagerShapes.Panel,
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.18f),
                )
                .clip(ManagerShapes.Panel)
                .background(palette.surfaceHigh)
                .border(1.dp, palette.hairline, ManagerShapes.Panel)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManagerTab.entries.forEach { tab ->
                val selected = tab == current
                val tint by animateColorAsState(
                    targetValue = if (selected) palette.onAccent else palette.muted,
                    animationSpec = ManagerMotion.fastTween(),
                    label = "tab-tint",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) palette.accent else Color.Transparent,
                    animationSpec = ManagerMotion.fastTween(),
                    label = "tab-pill",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = ManagerMotion.ContentSpring,
                    label = "tab-scale",
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(ManagerShapes.Pill)
                        .background(pillColor)
                        .pressClickable(role = Role.Tab, pressedScale = 0.92f, onClick = { onSelect(tab) })
                        .semantics { this.selected = selected }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ManagerIcon(
                        glyph = tab.glyph,
                        size = 20.dp,
                        tint = tint,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = tabLabel(tab),
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
