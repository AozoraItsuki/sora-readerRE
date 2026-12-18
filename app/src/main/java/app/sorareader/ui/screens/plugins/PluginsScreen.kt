package app.sorareader.ui.screens.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sorareader.ui.AppViewModelProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginsScreen(onBack: () -> Unit, vm: PluginsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("Plugins") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = vm::refreshAvailable) { Icon(Icons.Default.Refresh, "Refresh manifests") } },
            )
        },
    ) { inner ->
        when (val current = state) {
            is PluginsUiState.Loading -> LoadingOrEmpty(inner, current.message)
            is PluginsUiState.Error -> EmptyState(inner, current.message, onRetry = vm::refreshAvailable)
            is PluginsUiState.Success -> {
                val installed = current.plugins.filter { it.installed }
                val available = current.plugins.filterNot { it.installed }
                LazyColumn(
                    Modifier.fillMaxSize().padding(inner),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Text("JSON manifest registry only. Legacy JavaScript plugin runtime is unsupported; no plugin JavaScript is executed.", modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
                    item { Text("Installed", modifier = Modifier.padding(vertical = 8.dp)) }
                    if (installed.isEmpty()) item { Text("No installed JSON manifests. Install one from available manifests below.") }
                    items(installed, key = { "installed-${it.manifest.id}" }) { entry ->
                        PluginRow(
                            entry,
                            onToggle = { vm.setEnabled(entry.manifest.id, it) },
                            onDelete = { deleteTarget = entry.manifest.id },
                        )
                    }
                    item { Text("Available JSON manifests", modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) }
                    if (available.isEmpty()) item { Text("No available manifests from enabled repositories. Refresh or add a repository URL in Settings.") }
                    items(available, key = { "available-${it.manifest.id}" }) { entry ->
                        ListItem(
                            headlineContent = { Text(entry.manifest.name) },
                            supportingContent = { Text("${entry.manifest.lang} · v${entry.manifest.version}\n${entry.manifest.url}") },
                            trailingContent = { TextButton(onClick = { vm.install(entry.manifest) }) { Text("Install") } },
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete manifest?") },
            text = { Text("Deleting removes the installed JSON manifest from the registry. Sources from repositories remain usable.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(id)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PluginRow(
    entry: PluginEntry,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(entry.manifest.name) },
        supportingContent = {
            Column {
                Text("${entry.manifest.lang} · v${entry.manifest.version}")
                Text("JSON manifest · JS runtime unsupported")
            }
        },
        trailingContent = {
            Row {
                Switch(checked = entry.manifest.enabled, onCheckedChange = onToggle, modifier = Modifier.semantics { contentDescription = "Enable or disable ${entry.manifest.name}" })
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete ${entry.manifest.name}") }
            }
        },
    )
}

@Composable
private fun LoadingOrEmpty(inner: androidx.compose.foundation.layout.PaddingValues, message: String) {
    Column(
        Modifier.fillMaxSize().padding(inner).padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { Text(message) }
}

@Composable
private fun EmptyState(inner: androidx.compose.foundation.layout.PaddingValues, message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(inner).padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, textAlign = TextAlign.Center)
        TextButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) { Text("Retry") }
    }
}
