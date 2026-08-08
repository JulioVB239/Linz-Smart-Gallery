package com.linz.smartgallery.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linz.smartgallery.R
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.model.MediaLibraryStats
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import com.linz.smartgallery.ui.library.MediaLibraryUiState
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.theme.LinzSmartGalleryTheme
import java.text.NumberFormat

@Composable
fun LinzSmartGalleryApp(
    viewModel: MediaLibraryViewModel,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MediaLibraryScreen(
        uiState = uiState,
        onRequestPermissions = onRequestPermissions,
        onOpenAppSettings = onOpenAppSettings,
        onRefresh = viewModel::refreshLibrary,
        modifier = modifier,
    )
}

@Composable
private fun MediaLibraryScreen(
    uiState: MediaLibraryUiState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.technical_preview),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(32.dp))

            when (uiState) {
                MediaLibraryUiState.Unknown,
                MediaLibraryUiState.RequestingPermission,
                is MediaLibraryUiState.Loading,
                -> LoadingContent(
                    message = if (uiState is MediaLibraryUiState.Loading) {
                        stringResource(R.string.analyzing_library)
                    } else {
                        stringResource(R.string.checking_access)
                    },
                )

                MediaLibraryUiState.PermissionRequired -> PermissionContent(
                    denied = false,
                    openSettingsSuggested = false,
                    onRequestPermissions = onRequestPermissions,
                    onOpenAppSettings = onOpenAppSettings,
                )

                is MediaLibraryUiState.PermissionDenied -> PermissionContent(
                    denied = true,
                    openSettingsSuggested = uiState.openSettingsSuggested,
                    onRequestPermissions = onRequestPermissions,
                    onOpenAppSettings = onOpenAppSettings,
                )

                is MediaLibraryUiState.Success -> LibraryContent(
                    permissionStatus = uiState.permissionStatus,
                    snapshot = uiState.snapshot,
                    empty = false,
                    onRefresh = onRefresh,
                    onManagePartialAccess = onRequestPermissions,
                )

                is MediaLibraryUiState.Empty -> LibraryContent(
                    permissionStatus = uiState.permissionStatus,
                    snapshot = uiState.snapshot,
                    empty = true,
                    onRefresh = onRefresh,
                    onManagePartialAccess = onRequestPermissions,
                )

                is MediaLibraryUiState.Error -> ErrorContent(
                    message = uiState.message,
                    onRefresh = onRefresh,
                )
            }
        }
    }
}

@Composable
private fun LoadingContent(message: String) {
    CircularProgressIndicator()
    Spacer(Modifier.height(16.dp))
    Text(
        text = message,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PermissionContent(
    denied: Boolean,
    openSettingsSuggested: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Text(
        text = stringResource(if (denied) R.string.access_denied_title else R.string.permission_title),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(
            if (denied) R.string.access_denied_description else R.string.permission_description,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(24.dp))
    if (openSettingsSuggested) {
        Button(onClick = onOpenAppSettings) {
            Text(stringResource(R.string.open_app_settings))
        }
    } else {
        Button(onClick = onRequestPermissions) {
            Text(
                stringResource(
                    if (denied) R.string.try_permission_again else R.string.allow_library_access,
                ),
            )
        }
    }
}

@Composable
private fun LibraryContent(
    permissionStatus: MediaPermissionStatus,
    snapshot: MediaLibrarySnapshot,
    empty: Boolean,
    onRefresh: () -> Unit,
    onManagePartialAccess: () -> Unit,
) {
    val stats = snapshot.stats
    Text(
        text = stringResource(R.string.library_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    AccessStatusCard(permissionStatus)
    Spacer(Modifier.height(16.dp))

    if (empty) {
        Text(
            text = stringResource(R.string.empty_library),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }

    StatsCard(stats)
    Spacer(Modifier.height(16.dp))
    DiagnosticCard(snapshot)
    Spacer(Modifier.height(20.dp))

    Button(
        onClick = onRefresh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.refresh_library))
    }
    if (permissionStatus.level == MediaAccessLevel.PARTIAL) {
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onManagePartialAccess,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.manage_available_media))
        }
    }
}

@Composable
private fun AccessStatusCard(permissionStatus: MediaPermissionStatus) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.library_access),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when (permissionStatus.level) {
                    MediaAccessLevel.FULL -> stringResource(R.string.access_full)
                    MediaAccessLevel.PARTIAL -> stringResource(R.string.access_partial)
                    MediaAccessLevel.DENIED -> stringResource(R.string.access_denied)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun StatsCard(stats: MediaLibraryStats) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            StatRow(
                label = stringResource(R.string.images),
                count = formatCount(stats.imageCount),
                size = formatBytes(stats.imageSizeBytes),
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            StatRow(
                label = stringResource(R.string.videos),
                count = formatCount(stats.videoCount),
                size = formatBytes(stats.videoSizeBytes),
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            StatRow(
                label = stringResource(R.string.total),
                count = formatCount(stats.totalCount),
                size = formatBytes(stats.totalSizeBytes),
                emphasized = true,
            )
        }
    }
}

@Composable
private fun StatRow(
    label: String,
    count: String,
    size: String,
    emphasized: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            )
            Text(
                text = count,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = size,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun DiagnosticCard(snapshot: MediaLibrarySnapshot) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.diagnostics),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.scan_duration, snapshot.scanDurationMillis),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (snapshot.stats.unknownSizeCount > 0L) {
                Text(
                    text = stringResource(
                        R.string.unknown_size_items,
                        formatCount(snapshot.stats.unknownSizeCount),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRefresh: () -> Unit) {
    Text(
        text = stringResource(R.string.error_title),
        style = MaterialTheme.typography.titleLarge,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = message,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(20.dp))
    Button(onClick = onRefresh) {
        Text(stringResource(R.string.try_again))
    }
}

private fun formatCount(count: Long): String = NumberFormat.getIntegerInstance().format(count)

@Preview(showBackground = true)
@Composable
private fun MediaLibraryScreenPreview() {
    LinzSmartGalleryTheme {
        MediaLibraryScreen(
            uiState = MediaLibraryUiState.Success(
                permissionStatus = MediaPermissionStatus(
                    level = MediaAccessLevel.FULL,
                    canReadImages = true,
                    canReadVideos = true,
                ),
                snapshot = MediaLibrarySnapshot(
                    items = emptyList(),
                    stats = MediaLibraryStats(
                        imageCount = 12_483,
                        videoCount = 1_847,
                        imageSizeBytes = 47_029_728_051,
                        videoSizeBytes = 76_450_168_832,
                        unknownSizeCount = 0,
                        totalVideoDurationMs = 0,
                    ),
                    scanDurationMillis = 187,
                ),
            ),
            onRequestPermissions = {},
            onOpenAppSettings = {},
            onRefresh = {},
        )
    }
}

