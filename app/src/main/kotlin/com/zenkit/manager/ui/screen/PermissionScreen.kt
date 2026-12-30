package com.zenkit.manager.ui.screen

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zenkit.manager.BuildConfig
import com.zenkit.manager.R
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun PermissionScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val palette = LocalManagerColors.current
    val accentTone = ManagerTone(palette.accentSoft, palette.onAccentSoft)
    val needsAllFiles = state.requiredMode == StorageAccessMode.ALL_FILES
    val legacyPermissions = remember {
        // 传统路径（Android 8–10）删除共享存储文件需要写入权限，与读取一并申请。
        arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
    }
    // 拒绝状态需要跨旋转等配置变更保留，否则提示与手动授权按钮会消失。
    var legacyDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        legacyDenied = grants.isEmpty() || grants.values.any { !it }
        viewModel.onResume()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(title = stringResource(R.string.perm_title), subtitle = stringResource(R.string.perm_subtitle), large = true)

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .staggeredEntrance(0),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .background(palette.accentSoft.copy(alpha = 0.42f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .background(
                                Brush.linearGradient(listOf(palette.accentSoft, palette.accentSoftEnd)),
                                CircleShape,
                            )
                            .border(1.dp, palette.onAccentSoft.copy(alpha = 0.10f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        ManagerIcon(glyph = ManagerGlyph.SHIELD, size = 38.dp, tint = palette.onAccentSoft)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.home_grant_storage),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (needsAllFiles) {
                        stringResource(R.string.perm_enable_title)
                    } else {
                        stringResource(R.string.perm_all_files_description)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }

            ManagerCard(modifier = Modifier.staggeredEntrance(1)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.INFO,
                            tone = accentTone,
                            size = 34.dp,
                            iconSize = 18.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.perm_legacy_description),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PermissionReason(stringResource(R.string.perm_purpose_title))
                    PermissionReason(stringResource(R.string.perm_purpose_categories))
                    PermissionReason(stringResource(R.string.perm_purpose_large))
                    PermissionReason(stringResource(R.string.perm_purpose_cache))
                }
            }

            ManagerCard(modifier = Modifier.staggeredEntrance(2)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.CHECK,
                            tone = accentTone,
                            size = 34.dp,
                            iconSize = 18.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.perm_purpose_offline),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (needsAllFiles) {
                        PermissionStep(1, stringResource(R.string.perm_steps_title))
                        PermissionStep(2, stringResource(R.string.perm_step_all_files_1))
                        PermissionStep(3, stringResource(R.string.perm_step_all_files_2))
                    } else {
                        PermissionStep(1, stringResource(R.string.perm_step_all_files_3))
                        PermissionStep(2, stringResource(R.string.perm_step_legacy_1))
                        PermissionStep(3, stringResource(R.string.perm_step_all_files_2))
                    }
                }
            }

            Column(
                modifier = Modifier.staggeredEntrance(3),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton(
                    text = if (needsAllFiles) stringResource(R.string.perm_step_legacy_2) else stringResource(R.string.perm_step_legacy_3),
                    onClick = {
                        if (needsAllFiles) viewModel.openAllFilesSettings() else permissionLauncher.launch(legacyPermissions)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    glyph = ManagerGlyph.SHIELD,
                )
                SecondaryButton(
                    text = stringResource(R.string.perm_open_settings),
                    onClick = viewModel::onResume,
                    modifier = Modifier.fillMaxWidth(),
                    glyph = ManagerGlyph.REFRESH,
                )
                if (!needsAllFiles && legacyDenied) {
                    // 传统权限被拒绝后可能不再弹出系统授权框，提供应用详情入口便于手动开启。
                    SecondaryButton(
                        text = stringResource(R.string.perm_grant_storage),
                        onClick = { viewModel.openAppDetails(BuildConfig.APPLICATION_ID) },
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.SETTINGS,
                    )
                }
            }

            if (!needsAllFiles && legacyDenied) {
                InlineNotice(
                    text = stringResource(R.string.perm_check_again),
                    glyph = ManagerGlyph.WARNING,
                    tint = palette.warning,
                    modifier = Modifier.staggeredEntrance(4),
                )
            }

            InlineNotice(
                text = stringResource(R.string.perm_open_app_settings),
                glyph = ManagerGlyph.LOCK,
                tint = palette.success,
                modifier = Modifier.staggeredEntrance(5),
            )
        }
    }
}

@Composable
private fun PermissionReason(text: String) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ManagerIcon(
            glyph = ManagerGlyph.CHECK,
            size = 16.dp,
            tint = palette.success,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.body,
        )
    }
}

@Composable
private fun PermissionStep(index: Int, text: String) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(palette.accentSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$index",
                style = MaterialTheme.typography.labelMedium,
                color = palette.onAccentSoft,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.body,
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp),
        )
    }
}
