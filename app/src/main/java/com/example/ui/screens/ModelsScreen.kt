package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.CuratedModelSpec
import com.example.ai.DownloadState
import com.example.ai.EngineStatus
import com.example.ai.InstalledModelFile
import com.example.ai.ModelCatalog
import com.example.data.knowledge.EncyclopediaRepository
import com.example.data.knowledge.KnowledgePack
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.UserInterestEntity
import com.example.data.preferences.AppPreferences
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.ModelCompatibility
import com.example.data.telemetry.ResourceBudgetRules
import com.example.ui.components.SegmentedStorageBudgetBar

@Composable
fun ModelsScreen(
    telemetry: DeviceResourceSnapshot,
    preferences: AppPreferences,
    installedModels: List<InstalledModelFile>,
    knowledgeArticles: List<KnowledgeArticleEntity>,
    learnedInterests: List<UserInterestEntity>,
    isSyncingKnowledge: Boolean,
    isSyncingInterests: Boolean,
    lastAutoSyncNote: String?,
    downloadState: DownloadState,
    engineStatus: EngineStatus,
    isWifiConnected: Boolean,
    onDownloadCurated: (CuratedModelSpec) -> Unit,
    onDownloadCustomUrl: (String, String) -> Unit,
    onImportLocalUri: (Uri) -> Unit,
    onCancelTransfer: () -> Unit,
    onDismissTransferBanner: () -> Unit,
    onLoadModel: (InstalledModelFile) -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: (InstalledModelFile) -> Unit,
    onFetchKnowledgeTopic: (String) -> Unit,
    onDownloadKnowledgePack: (KnowledgePack) -> Unit,
    onAddCustomOfflineNote: (String, String, String) -> Unit,
    onDeleteKnowledgeArticle: (Long) -> Unit,
    onToggleAutoLearnInterests: (Boolean) -> Unit,
    onToggleAutoDownloadWifiOnly: (Boolean) -> Unit,
    onAddFavoriteTopic: (String) -> Unit,
    onSyncFavoritesNow: () -> Unit,
    onDeleteLearnedInterest: (Long) -> Unit,
    onClearLearnedInterests: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomUrlDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var pendingCellularConfirmSpec by remember { mutableStateOf<CuratedModelSpec?>(null) }
    var topicQuery by remember { mutableStateOf("") }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportLocalUri(uri)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Storage Budget Overview Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "1–2 GB Storage Envelope",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${ResourceBudgetRules.formatBytes(telemetry.totalAppStorageBytes)} used of ${ResourceBudgetRules.formatBytes(telemetry.storageBudgetBytes)} cap",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (telemetry.isWithinStorageBudget) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (telemetry.isWithinStorageBudget) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                        ) {
                            Text(
                                text = if (telemetry.isWithinStorageBudget) "IN BUDGET" else "OVER CAP",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = if (telemetry.isWithinStorageBudget) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                    }

                    SegmentedStorageBudgetBar(snapshot = telemetry)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_litertlm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .litertlm", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showCustomUrlDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Custom URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 2. Active Transfer Progress / Result Banner
        item {
            AnimatedVisibility(visible = downloadState !is DownloadState.Idle) {
                TransferStatusCard(
                    state = downloadState,
                    onCancel = onCancelTransfer,
                    onDismiss = onDismissTransferBanner
                )
            }
        }

        // 3. Installed On-Device Models
        item {
            Text(
                text = "Installed on Device (${installedModels.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (installedModels.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No .litertlm models stored yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Download Qwen3 0.6B (~614 MB weights, ~1.0 GB total with cache) below or import a local .litertlm package.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(installedModels, key = { it.absolutePath }) { model ->
                val isLoaded = engineStatus.loadedModelPath == model.absolutePath && engineStatus.isReady
                val isLoadingThis = engineStatus.loadedModelPath == model.absolutePath && engineStatus.isLoading

                InstalledModelCard(
                    model = model,
                    isLoaded = isLoaded,
                    isLoading = isLoadingThis,
                    onLoad = { onLoadModel(model) },
                    onUnload = onUnloadModel,
                    onDelete = { onDeleteModel(model) }
                )
            }
        }

        // 4. Curated litert-community Models
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Curated LiteRT-LM Catalog",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(ModelCatalog.curatedModels, key = { it.id }) { spec ->
            val alreadyInstalled = installedModels.any {
                it.fileName.equals(spec.fileName, ignoreCase = true)
            }
            val transferBusy = downloadState is DownloadState.InProgress || downloadState is DownloadState.Importing

            CuratedModelCard(
                spec = spec,
                alreadyInstalled = alreadyInstalled,
                transferBusy = transferBusy,
                ramGuardEnabled = preferences.ramSafetyGuardEnabled,
                onDownloadClick = {
                    if (!isWifiConnected) {
                        pendingCellularConfirmSpec = spec
                    } else {
                        onDownloadCurated(spec)
                    }
                }
            )
        }

        // 5. Learned Favorites & Internet Auto-Downloader
        item {
            Spacer(modifier = Modifier.height(6.dp))
            LearnedInterestsCard(
                interests = learnedInterests,
                preferences = preferences,
                isSyncingInterests = isSyncingInterests,
                lastAutoSyncNote = lastAutoSyncNote,
                onToggleAutoLearn = onToggleAutoLearnInterests,
                onToggleWifiOnly = onToggleAutoDownloadWifiOnly,
                onAddFavoriteTopic = onAddFavoriteTopic,
                onSyncFavoritesNow = onSyncFavoritesNow,
                onDeleteInterest = onDeleteLearnedInterest,
                onClearAllInterests = onClearLearnedInterests
            )
        }

        // 6. Offline Knowledge Vault (Encyclopedic Grounding inside 1-2 GB Cap)
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Offline Knowledge Vault (${knowledgeArticles.size} Articles)",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Pre-cache encyclopedia topics so Deep Think answers accurately even offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = topicQuery,
                            onValueChange = { topicQuery = it },
                            label = { Text("Cache any Wikipedia topic") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onFetchKnowledgeTopic(topicQuery)
                                topicQuery = ""
                            },
                            enabled = topicQuery.isNotBlank() && !isSyncingKnowledge,
                            modifier = Modifier.testTag("cache_topic_button")
                        ) {
                            if (isSyncingKnowledge) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cache")
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddNoteDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_offline_note_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Custom Offline Reference Note")
                    }

                    Text("1-Tap Subject Packs", style = MaterialTheme.typography.labelLarge)
                    EncyclopediaRepository.topicPacks.forEach { pack ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        pack.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { onDownloadKnowledgePack(pack) },
                                    enabled = !isSyncingKnowledge
                                ) {
                                    Text("Sync")
                                }
                            }
                        }
                    }
                }
            }
        }

        items(knowledgeArticles.take(12), key = { it.id }) { article ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(article.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${article.category} • ${article.summary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!article.isPreseeded) {
                        IconButton(
                            onClick = { onDeleteKnowledgeArticle(article.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove cached article")
                        }
                    }
                }
            }
        }
    }

    if (showCustomUrlDialog) {
        CustomUrlDownloadDialog(
            onDismiss = { showCustomUrlDialog = false },
            onStartDownload = { url, fileName ->
                showCustomUrlDialog = false
                onDownloadCustomUrl(url, fileName)
            }
        )
    }

    if (showAddNoteDialog) {
        AddOfflineNoteDialog(
            onDismiss = { showAddNoteDialog = false },
            onSave = { title, category, content ->
                showAddNoteDialog = false
                onAddCustomOfflineNote(title, category, content)
            }
        )
    }

    pendingCellularConfirmSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { pendingCellularConfirmSpec = null },
            title = { Text("Metered Connection Warning") },
            text = {
                Text(
                    "Wi-Fi is not active. Downloading ${spec.displayName} (${ResourceBudgetRules.formatBytes(spec.approximateWeightsBytes)}) may use mobile data."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCellularConfirmSpec = null
                        onDownloadCurated(spec)
                    }
                ) {
                    Text("Download Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCellularConfirmSpec = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TransferStatusCard(
    state: DownloadState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (state is DownloadState.Failed) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            if (state is DownloadState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                is DownloadState.InProgress -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Downloading ${state.modelName}", style = MaterialTheme.typography.titleSmall)
                            val speed = if (state.speedBytesPerSec > 0) {
                                " • ${ResourceBudgetRules.formatBytes(state.speedBytesPerSec)}/s"
                            } else ""
                            val totalLabel = if (state.totalBytes > 0) {
                                " / ${ResourceBudgetRules.formatBytes(state.totalBytes)}"
                            } else ""
                            Text(
                                "${ResourceBudgetRules.formatBytes(state.bytesDownloaded)}$totalLabel$speed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel download")
                        }
                    }
                    val progress = state.progress
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                is DownloadState.Importing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Importing ${state.fileName}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${ResourceBudgetRules.formatBytes(state.bytesCopied)} copied into local sandbox",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel import")
                        }
                    }
                    val progress = state.progress
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                is DownloadState.Completed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("${state.fileName} ready on device", style = MaterialTheme.typography.titleSmall)
                        }
                        TextButton(onClick = onDismiss) { Text("Dismiss") }
                    }
                }

                is DownloadState.Failed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismiss) { Text("Dismiss") }
                    }
                }

                DownloadState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun InstalledModelCard(
    model: InstalledModelFile,
    isLoaded: Boolean,
    isLoading: Boolean,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isLoaded) 1.5.dp else 1.dp,
            color = if (isLoaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(model.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${model.fileName} • ${ResourceBudgetRules.formatBytes(model.sizeBytes)} • ${model.sourceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CompatibilityBadge(model.compatibility)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoaded) {
                    OutlinedButton(
                        onClick = onUnload,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unload RAM")
                    }
                } else {
                    Button(
                        onClick = onLoad,
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isLoading) "Loading…" else "Load Engine")
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete model",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun CuratedModelCard(
    spec: CuratedModelSpec,
    alreadyInstalled: Boolean,
    transferBusy: Boolean,
    ramGuardEnabled: Boolean,
    onDownloadClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${spec.quantizationSummary} • ${ResourceBudgetRules.formatBytes(spec.approximateWeightsBytes)} weights (~${ResourceBudgetRules.formatBytes(spec.estimatedTotalDiskBytes)} total)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (spec.recommendedForFourGbRam) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (spec.recommendedForFourGbRam) "4 GB RAM FIT" else "6+ GB RAM",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = if (spec.recommendedForFourGbRam) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
            }

            Text(
                text = spec.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Peak RAM ~${ResourceBudgetRules.formatBytes(spec.estimatedPeakRamBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onDownloadClick,
                    enabled = !alreadyInstalled && !transferBusy && (spec.recommendedForFourGbRam || !ramGuardEnabled),
                    modifier = Modifier.testTag("download_${spec.id}_button")
                ) {
                    Icon(
                        imageVector = if (alreadyInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        when {
                            alreadyInstalled -> "Installed"
                            !spec.recommendedForFourGbRam && ramGuardEnabled -> "Blocked by Cap"
                            else -> "Download"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompatibilityBadge(compatibility: ModelCompatibility) {
    val (label, bg, fg) = when (compatibility) {
        ModelCompatibility.OPTIMAL_4GB -> Triple(
            "4 GB OPTIMAL",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        ModelCompatibility.TIGHT_4GB -> Triple(
            "4 GB TIGHT",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        ModelCompatibility.EXCEEDS_4GB_OR_BUDGET -> Triple(
            "HEAVY / OVER CAP",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (compatibility == ModelCompatibility.EXCEEDS_4GB_OR_BUDGET) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(12.dp), tint = fg)
            }
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg)
        }
    }
}

@Composable
private fun CustomUrlDownloadDialog(
    onDismiss: () -> Unit,
    onStartDownload: (String, String) -> Unit
) {
    var url by remember { mutableStateOf("https://huggingface.co/litert-community/") }
    var fileName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download Custom .litertlm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Provide a direct HTTPS link to a quantized .litertlm model file. Transfers stop automatically if they exceed your 1–2 GB storage cap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Model HTTPS URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Save As (optional .litertlm name)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartDownload(url, fileName) },
                enabled = url.startsWith("https://")
            ) {
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AddOfflineNoteDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("My Offline Notes") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Offline Reference Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Save facts, study notes, or documentation into the local Knowledge Vault so the AI can cite them 100% offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Topic Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Facts / Reference Content") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, category, content) },
                enabled = title.isNotBlank() && content.isNotBlank()
            ) {
                Text("Save Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
