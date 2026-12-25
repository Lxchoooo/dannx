package com.dannx.walls.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Widgets
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannx.walls.BuildConfig
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.LastCrashStore
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.ui.components.ColorSettingsCard
import com.dannx.walls.ui.components.ExpressiveFilterChip
import com.dannx.walls.ui.components.SettingsCard
import com.dannx.walls.ui.components.SettingsCardHeader
import com.dannx.walls.ui.components.SettingsIcon
import com.dannx.walls.ui.components.SettingsRow
import com.dannx.walls.ui.components.StaggeredAppear
import com.dannx.walls.ui.update.UpdateViewModel
import com.dannx.walls.update.UpdateNotifier
import com.dannx.walls.util.AppLinks
import com.dannx.walls.util.formatFileSize
import com.dannx.walls.util.openUrl
import com.dannx.walls.util.DannXHaptic
import com.dannx.walls.util.perform

/**
 * Ajustes de la app: apariencia, comportamiento, caché y datos generales.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: UiState,
    updateViewModel: UpdateViewModel,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLiteModeChange: (Boolean) -> Unit,
    onLiveMotionChange: (LiveMotion) -> Unit,
    onOpenEditorOnApplyChange: (Boolean) -> Unit,
    onColorSeedChange: (String) -> Unit,
    onPaletteStyleChange: (ColorPaletteStyle) -> Unit,
    onContrastLevelChange: (ColorContrast) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onRefreshCacheSize: () -> Unit,
    onClearCache: () -> Unit,
    onOpenAbout: () -> Unit,
    onResetAppearance: () -> Unit,
    onSignOut: () -> Unit,
    onSyncWithWallpaperChange: (Boolean) -> Unit = {},
    onGreetingPhrasesChange: (Boolean) -> Unit = {},
    rotation: com.dannx.walls.data.RotationSettings = com.dannx.walls.data.RotationSettings(),
    onRotationEnabledChange: (Boolean) -> Unit = {},
    onRotationIntervalChange: (com.dannx.walls.data.RotationInterval) -> Unit = {},
    onRotationSourceChange: (com.dannx.walls.data.RotationSource) -> Unit = {},
    onRotationCollectionIdChange: (String) -> Unit = {},
    onRotationWifiOnlyChange: (Boolean) -> Unit = {},
    onRotationTargetChange: (com.dannx.walls.util.WallpaperTarget) -> Unit = {},
    widgetSource: com.dannx.walls.data.WidgetSource = com.dannx.walls.data.WidgetSource.DAILY,
    onWidgetSourceChange: (com.dannx.walls.data.WidgetSource) -> Unit = {},
    widgetCollectionId: String = "",
    onWidgetCollectionIdChange: (String) -> Unit = {},
    collections: List<com.dannx.walls.data.WallpaperCollection> = emptyList(),
    onExportBackup: (Uri) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
) {
    val context = LocalContext.current
    val darkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val launchPromptEnabled by updateViewModel.launchPromptEnabled
        .collectAsStateWithLifecycle()
    val notificationsEnabled by updateViewModel.notificationsEnabled
        .collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        onRefreshCacheSize()
        updateViewModel.checkInBackground(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    }
    // Las dos acciones destructivas de la pantalla confirman antes: borrar la
    // caché obliga a volver a descargar, y restablecer pierde la apariencia
    // elegida.
    var confirmClearCache by rememberSaveable { mutableStateOf(false) }
    var confirmResetAppearance by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var showCrashReport by rememberSaveable { mutableStateOf(false) }
    // El informe se lee una vez al entrar a Ajustes: vive en almacenamiento
    // privado y solo cambia cuando la app se cierra de forma inesperada.
    val lastCrashReport = remember(context) { LastCrashStore.create(context).load() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) onExportBackup(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportBackup(uri) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            UpdateNotifier.setEnabled(context, true)
        } else {
            updateViewModel.setNotificationsEnabled(false)
            UpdateNotifier.setEnabled(context, false)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val haptics = LocalHapticFeedback.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            staggeredItem(0) { SectionTitle(stringResource(R.string.settings_appearance)) }
            staggeredItem(1) {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        SettingsCardHeader(
                            icon = Icons.Rounded.LightMode,
                            title = stringResource(R.string.settings_theme),
                            hint = stringResource(R.string.settings_theme_hint),
                        )
                        Spacer(Modifier.height(12.dp))
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = state.themeMode == mode,
                                    onClick = {
                                        haptics.perform(DannXHaptic.Tick)
                                        onThemeModeChange(mode)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = ThemeMode.entries.size,
                                    ),
                                    label = { Text(stringResource(mode.labelRes())) },
                                )
                            }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                staggeredItem(2) {
                    SettingsCard {
                        SettingsRow(
                            icon = Icons.Rounded.Language,
                            title = stringResource(R.string.settings_language),
                            hint = stringResource(R.string.settings_language_hint),
                        ) {
                            TextButton(onClick = { openAppLanguageSettings(context) }) {
                                Text(stringResource(R.string.action_change))
                            }
                        }
                    }
                }
            }
            staggeredItem(3) {
                ColorSettingsCard(
                    colorSeed = state.colorSeed,
                    paletteStyle = state.paletteStyle,
                    contrastLevel = state.contrastLevel,
                    amoled = state.amoled,
                    darkTheme = darkTheme,
                    activeWallpaperColor = state.activeWallpaperColor,
                    activeSystemWallpaperId = state.activeSystemWallpaperId,
                    onColorSeedChange = onColorSeedChange,
                    onPaletteStyleChange = onPaletteStyleChange,
                    onContrastLevelChange = onContrastLevelChange,
                    onAmoledChange = {
                        haptics.perform(DannXHaptic.Tick)
                        onAmoledChange(it)
                    },
                )
            }
            staggeredItem(4) { SectionTitle(stringResource(R.string.settings_behavior)) }
            staggeredItem(5) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Speed,
                        title = stringResource(R.string.settings_lite),
                        hint = stringResource(R.string.settings_lite_hint),
                        checked = state.liteMode,
                        onCheckedChange = {
                            haptics.perform(DannXHaptic.Tick)
                            onLiteModeChange(it)
                        },
                    )
                }
            }

            staggeredItem(6) {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIcon(Icons.Rounded.Animation)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.settings_live_motion),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                )
                                Text(
                                    stringResource(R.string.settings_live_motion_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            LiveMotion.entries.forEachIndexed { index, motion ->
                                SegmentedButton(
                                    selected = state.liveMotion == motion,
                                    onClick = {
                                        haptics.perform(DannXHaptic.Tick)
                                        onLiveMotionChange(motion)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = LiveMotion.entries.size,
                                    ),
                                    label = { Text(stringResource(motion.labelRes())) },
                                )
                            }
                        }
                        if (state.liteMode) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.settings_live_motion_lite),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            staggeredItem(7) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.settings_open_editor),
                        hint = stringResource(R.string.settings_open_editor_hint),
                        checked = state.openEditorOnApply,
                        onCheckedChange = {
                            haptics.perform(DannXHaptic.Tick)
                            onOpenEditorOnApplyChange(it)
                        },
                    )
                }
            }

            staggeredItem(8) { SectionTitle(stringResource(R.string.settings_storage)) }
            staggeredItem(9) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.CleaningServices,
                        title = stringResource(R.string.settings_cache),
                        hint = stringResource(R.string.settings_cache_hint),
                        extra = {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.settings_cache_used,
                                    formatFileSize(state.cacheSizeBytes),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailing = {
                            TextButton(onClick = { confirmClearCache = true }) {
                                Text(stringResource(R.string.action_clear))
                            }
                        },
                    )
                }
            }

            staggeredItem(10) { SectionTitle(stringResource(R.string.settings_status)) }
            staggeredItem(11) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Refresh,
                        title = stringResource(R.string.settings_update_prompt),
                        hint = stringResource(R.string.settings_update_prompt_hint),
                        checked = launchPromptEnabled,
                        onCheckedChange = {
                            haptics.perform(DannXHaptic.Tick)
                            updateViewModel.setLaunchPromptEnabled(it)
                        },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(R.string.settings_update_notifications),
                        hint = stringResource(R.string.settings_update_notifications_hint),
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            haptics.perform(DannXHaptic.Tick)
                            updateViewModel.setNotificationsEnabled(enabled)
                            when {
                                !enabled -> UpdateNotifier.setEnabled(context, false)
                                UpdateNotifier.needsNotificationPermission(context) -> {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                }
                                else -> UpdateNotifier.setEnabled(context, true)
                            }
                        },
                    )
                }
            }

            staggeredItem(16) { SectionTitle(stringResource(R.string.settings_rotation)) }
            staggeredItem(17) {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        SettingsRow(
                            icon = Icons.Rounded.Schedule,
                            title = stringResource(R.string.settings_rotation),
                            hint = stringResource(R.string.settings_rotation_hint),
                            checked = rotation.enabled,
                            onCheckedChange = onRotationEnabledChange,
                        )
                        if (rotation.enabled) {
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.settings_rotation_interval), style = MaterialTheme.typography.titleSmallEmphasized)
                            Spacer(Modifier.height(6.dp))
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                com.dannx.walls.data.RotationInterval.entries.forEachIndexed { index, interval ->
                                    SegmentedButton(
                                        selected = rotation.interval == interval,
                                        onClick = { onRotationIntervalChange(interval) },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = com.dannx.walls.data.RotationInterval.entries.size),
                                        label = { Text(stringResource(interval.labelRes())) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.settings_rotation_source), style = MaterialTheme.typography.titleSmallEmphasized)
                            Spacer(Modifier.height(6.dp))
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                com.dannx.walls.data.RotationSource.entries.forEachIndexed { index, source ->
                                    SegmentedButton(
                                        selected = rotation.source == source,
                                        onClick = { onRotationSourceChange(source) },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = com.dannx.walls.data.RotationSource.entries.size),
                                        label = { Text(stringResource(source.labelRes())) },
                                    )
                                }
                            }
                            if (rotation.source == com.dannx.walls.data.RotationSource.COLLECTION) {
                                Spacer(Modifier.height(10.dp))
                                if (collections.isEmpty()) {
                                    Text(
                                        stringResource(R.string.detail_no_collections),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        collections.forEach { col ->
                                            ExpressiveFilterChip(
                                                selected = rotation.collectionId == col.id,
                                                onClick = { onRotationCollectionIdChange(col.id) },
                                                label = { Text(col.name) },
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SettingsRow(
                                icon = Icons.Rounded.Refresh,
                                title = stringResource(R.string.settings_rotation_target),
                                hint = stringResource(R.string.apply_both_hint),
                                checked = rotation.target == com.dannx.walls.util.WallpaperTarget.BOTH,
                                onCheckedChange = { on ->
                                    onRotationTargetChange(
                                        if (on) com.dannx.walls.util.WallpaperTarget.BOTH
                                        else com.dannx.walls.util.WallpaperTarget.SYSTEM,
                                    )
                                },
                            )
                            SettingsRow(
                                icon = Icons.Rounded.Refresh,
                                title = stringResource(R.string.settings_rotation_wifi_only),
                                hint = stringResource(R.string.settings_rotation_wifi_only_hint),
                                checked = rotation.wifiOnly,
                                onCheckedChange = onRotationWifiOnlyChange,
                            )
                        }
                    }
                }
            }
            staggeredItem(18) { SectionTitle(stringResource(R.string.settings_backup)) }
            staggeredItem(19) {
                SettingsCard {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                        Text(
                            stringResource(R.string.settings_backup_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        TextButton(onClick = { exportLauncher.launch("dannx-backup.json") }) {
                            Text(stringResource(R.string.settings_backup_export))
                        }
                        TextButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) {
                            Text(stringResource(R.string.settings_backup_import))
                        }
                    }
                }
            }
            staggeredItem(20) { SectionTitle(stringResource(R.string.settings_widget)) }
            staggeredItem(21) {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        SettingsCardHeader(
                            icon = Icons.Rounded.Widgets,
                            title = stringResource(R.string.settings_widget_default),
                            hint = stringResource(R.string.settings_widget_hint),
                        )
                        Spacer(Modifier.height(12.dp))
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            com.dannx.walls.data.WidgetSource.entries.forEachIndexed { index, source ->
                                SegmentedButton(
                                    selected = widgetSource == source,
                                    onClick = { onWidgetSourceChange(source) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = com.dannx.walls.data.WidgetSource.entries.size),
                                    label = { Text(stringResource(source.labelRes())) },
                                )
                            }
                        }
                        if (widgetSource == com.dannx.walls.data.WidgetSource.COLLECTION) {
                            Spacer(Modifier.height(10.dp))
                            if (collections.isEmpty()) {
                                Text(
                                    stringResource(R.string.widget_no_collections),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    collections.forEach { col ->
                                        ExpressiveFilterChip(
                                            selected = widgetCollectionId == col.id,
                                            onClick = { onWidgetCollectionIdChange(col.id) },
                                            label = { Text(col.name) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            staggeredItem(22) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Image,
                        title = stringResource(R.string.settings_sync_wallpaper),
                        hint = stringResource(R.string.settings_sync_wallpaper_hint),
                        checked = state.syncWithWallpaper,
                        onCheckedChange = onSyncWithWallpaperChange,
                    )
                }
            }
            staggeredItem(23) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.FormatQuote,
                        title = stringResource(R.string.settings_greeting_title),
                        hint = stringResource(R.string.settings_greeting_hint),
                        checked = state.greetingPhrasesEnabled,
                        onCheckedChange = onGreetingPhrasesChange,
                    )
                }
            }

            staggeredItem(12) { SectionTitle(stringResource(R.string.settings_credits)) }
            staggeredItem(13) {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        SettingsCardHeader(
                            icon = Icons.Rounded.Info,
                            title = stringResource(R.string.app_name),
                            hint = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.settings_made_by),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            stringResource(R.string.settings_license),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = {
                                updateViewModel.check(
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE,
                                    force = true,
                                )
                            },
                        ) {
                            Text(stringResource(R.string.settings_check_updates))
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        TextButton(onClick = { openUrl(context, AppLinks.Repo) }) {
                            Text(stringResource(R.string.settings_github))
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        TextButton(onClick = onOpenAbout) {
                            Text(stringResource(R.string.settings_about))
                        }
                        TextButton(onClick = { openUrl(context, AppLinks.privacy) }) {
                            Text(stringResource(R.string.settings_privacy))
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            staggeredItem(14) { SectionTitle(stringResource(R.string.settings_advanced)) }
            staggeredItem(15) {
                SettingsCard {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                        if (lastCrashReport != null) {
                            TextButton(onClick = { showCrashReport = true }) {
                                Text(stringResource(R.string.settings_crash_title))
                            }
                        }
                        TextButton(onClick = { confirmResetAppearance = true }) {
                            Text(stringResource(R.string.settings_reset))
                        }
                        if (state.session != null) {
                            TextButton(
                                onClick = { confirmSignOut = true },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            ) {
                                Text(stringResource(R.string.settings_sign_out))
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text(stringResource(R.string.settings_cache_clear_title), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.settings_cache_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearCache = false
                        onClearCache()
                    },
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmResetAppearance) {
        AlertDialog(
            onDismissRequest = { confirmResetAppearance = false },
            title = { Text(stringResource(R.string.settings_reset), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.settings_reset_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmResetAppearance = false
                        onResetAppearance()
                    },
                ) {
                    Text(stringResource(R.string.settings_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAppearance = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.settings_sign_out_title), modifier = Modifier.semantics { heading() }) },
            text = { Text(stringResource(R.string.settings_sign_out_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    },
                ) {
                    Text(stringResource(R.string.settings_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showCrashReport && lastCrashReport != null) {
        val report = lastCrashReport
        AlertDialog(
            onDismissRequest = { showCrashReport = false },
            title = { Text(stringResource(R.string.settings_crash_title), modifier = Modifier.semantics { heading() }) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.settings_crash_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    SelectionContainer {
                        Text(
                            report,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { shareCrashReport(context, report) }) {
                    Text(stringResource(R.string.settings_crash_share))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCrashReport = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

private fun shareCrashReport(context: Context, report: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, report)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.settings_crash_share)),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 8.dp, start = 4.dp)
            .semantics { heading() },
    )
}

/**
 * Ítem de Ajustes que entra con la misma aparición escalonada de las grillas:
 * los primeros se acomodan apenas se abre la pantalla y el resto aparece
 * directo. El índice es el de la lista, así que conviene renumerarlo al
 * reordenar los ítems.
 */
private fun LazyListScope.staggeredItem(index: Int, content: @Composable () -> Unit) {
    item {
        StaggeredAppear(index = index) { content() }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun openAppLanguageSettings(context: Context) {
    val packageUri = "package:${context.packageName}".toUri()
    val localeIntent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, packageUri)
    if (runCatching { context.startActivity(localeIntent) }.isSuccess) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
    }
}

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun com.dannx.walls.data.RotationInterval.labelRes(): Int = when (this) {
    com.dannx.walls.data.RotationInterval.EVERY_HOUR -> R.string.rotation_interval_hourly
    com.dannx.walls.data.RotationInterval.EVERY_6_HOURS -> R.string.rotation_interval_6h
    com.dannx.walls.data.RotationInterval.EVERY_12_HOURS -> R.string.rotation_interval_12h
    com.dannx.walls.data.RotationInterval.DAILY -> R.string.rotation_interval_daily
}

private fun com.dannx.walls.data.RotationSource.labelRes(): Int = when (this) {
    com.dannx.walls.data.RotationSource.FEED -> R.string.rotation_source_feed
    com.dannx.walls.data.RotationSource.FAVORITES -> R.string.rotation_source_favorites
    com.dannx.walls.data.RotationSource.COLLECTION -> R.string.rotation_source_collection
}

private fun com.dannx.walls.data.WidgetSource.labelRes(): Int = when (this) {
    com.dannx.walls.data.WidgetSource.DAILY -> R.string.widget_source_daily
    com.dannx.walls.data.WidgetSource.RANDOM -> R.string.widget_source_random
    com.dannx.walls.data.WidgetSource.COLLECTION -> R.string.widget_source_collection
}

private fun LiveMotion.labelRes(): Int = when (this) {
    LiveMotion.SUBTLE -> R.string.live_motion_subtle
    LiveMotion.NORMAL -> R.string.live_motion_normal
    LiveMotion.STILL -> R.string.live_motion_still
}
