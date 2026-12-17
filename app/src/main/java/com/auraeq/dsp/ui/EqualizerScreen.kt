package com.auraeq.dsp.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auraeq.dsp.ui.components.EffectsPanel
import com.auraeq.dsp.ui.components.InteractiveEqCanvas
import com.auraeq.dsp.ui.components.SavePresetDialog
import com.auraeq.dsp.ui.components.SettingsSheet
import com.auraeq.dsp.ui.components.SpectrumVisualizerBar
import com.auraeq.dsp.ui.components.TopControlBar
import com.auraeq.dsp.ui.theme.AuraColors
import com.auraeq.dsp.ui.viewmodel.EqualizerViewModel
import com.auraeq.dsp.ui.viewmodel.PortraitTab

@Composable
fun EqualizerScreen(
    viewModel: EqualizerViewModel,
    onRequestRecordAudioPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDspActive = uiState.engine.isEffectivelyEnabled
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onAppForegroundChanged(false)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuraColors.Background)
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopControlBar(
            isEnabled = isDspActive,
            activePresetId = uiState.activePresetId,
            activePresetName = uiState.activePresetName,
            availablePresets = uiState.availablePresets,
            connectedDevice = uiState.connectedDevice,
            onSelectPreset = viewModel::onSelectPreset,
            onOpenSavePresetDialog = { viewModel.onSetSavePresetDialogOpen(true) },
            onDeletePreset = viewModel::onDeleteCustomPreset,
            onOpenSettings = { viewModel.onSetSettingsOpen(true) },
            onTogglePower = viewModel::onTogglePower,
            compact = isLandscape
        )

        SpectrumVisualizerBar(
            style = uiState.visualizerStyle,
            palette = uiState.visualizerPalette,
            status = uiState.visualizerStatus,
            compact = isLandscape,
            copyTargets = viewModel::copyVisualizerTargets,
            onRequestRecordPermission = onRequestRecordAudioPermission,
            onSelectStyle = viewModel::onSelectVisualizerStyle,
            onSelectPalette = viewModel::onSelectVisualizerPalette
        )

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EffectsPanel(
                    effects = uiState.engine.effects,
                    isEnabled = isDspActive,
                    onBassBoostChange = viewModel::onBassBoostChange,
                    onDynamicBoostChange = viewModel::onDynamicBoostChange,
                    onClarityChange = viewModel::onClarityChange,
                    onAmbienceChange = viewModel::onAmbienceChange,
                    onSurroundChange = viewModel::onSurroundChange,
                    onResetEffects = viewModel::onResetEffects,
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                    compact = true
                )

                InteractiveEqCanvas(
                    bandGainsDb = uiState.engine.bandGainsDb,
                    isEnabled = isDspActive,
                    isFineScrollMode = uiState.isFineScrollMode,
                    onBandsDrawn = viewModel::onEqBandsDrawn,
                    onSingleBandChange = viewModel::onBandGainChange,
                    onToggleFineScrollMode = viewModel::onToggleFineScrollMode,
                    onResetFlat = viewModel::onResetEqFlat,
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                )
            }
        } else {
            PortraitTabBar(
                selectedTab = uiState.selectedTab,
                onSelectTab = viewModel::onSelectTab
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (uiState.selectedTab) {
                    PortraitTab.EFFECTS -> {
                        EffectsPanel(
                            effects = uiState.engine.effects,
                            isEnabled = isDspActive,
                            onBassBoostChange = viewModel::onBassBoostChange,
                            onDynamicBoostChange = viewModel::onDynamicBoostChange,
                            onClarityChange = viewModel::onClarityChange,
                            onAmbienceChange = viewModel::onAmbienceChange,
                            onSurroundChange = viewModel::onSurroundChange,
                            onResetEffects = viewModel::onResetEffects,
                            modifier = Modifier.fillMaxSize(),
                            compact = false
                        )
                    }

                    PortraitTab.EQUALIZER -> {
                        InteractiveEqCanvas(
                            bandGainsDb = uiState.engine.bandGainsDb,
                            isEnabled = isDspActive,
                            isFineScrollMode = uiState.isFineScrollMode,
                            onBandsDrawn = viewModel::onEqBandsDrawn,
                            onSingleBandChange = viewModel::onBandGainChange,
                            onToggleFineScrollMode = viewModel::onToggleFineScrollMode,
                            onResetFlat = viewModel::onResetEqFlat,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (uiState.isSettingsOpen) {
        SettingsSheet(
            processingMode = uiState.engine.processingMode,
            autoSwitchByDevice = uiState.autoSwitchByDevice,
            visualizerStyle = uiState.visualizerStyle,
            visualizerPalette = uiState.visualizerPalette,
            activeSessions = uiState.engine.activeSessions,
            engineHealth = uiState.engine.health,
            lastError = uiState.engine.lastError,
            dspRoutingSummary = uiState.engine.dspRoutingSummary,
            onSelectMode = viewModel::onSelectProcessingMode,
            onToggleAutoSwitch = viewModel::onToggleAutoSwitchByDevice,
            onSelectVisualizerStyle = viewModel::onSelectVisualizerStyle,
            onSelectVisualizerPalette = viewModel::onSelectVisualizerPalette,
            onDismiss = { viewModel.onSetSettingsOpen(false) }
        )
    }

    if (uiState.isSavePresetDialogOpen) {
        SavePresetDialog(
            connectedDeviceName = uiState.connectedDevice.name,
            onConfirmSave = viewModel::onSaveCustomPreset,
            onDismiss = { viewModel.onSetSavePresetDialogOpen(false) }
        )
    }
}

@Composable
private fun PortraitTabBar(
    selectedTab: PortraitTab,
    onSelectTab: (PortraitTab) -> Unit
) {
    Surface(
        color = AuraColors.SurfaceCard,
        border = BorderStroke(1.dp, AuraColors.BorderSubtle),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PortraitTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) AuraColors.AccentCrimson else AuraColors.SurfaceCard)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) AuraColors.TextPrimary else AuraColors.TextSecondary
                    )
                }
            }
        }
    }
}
