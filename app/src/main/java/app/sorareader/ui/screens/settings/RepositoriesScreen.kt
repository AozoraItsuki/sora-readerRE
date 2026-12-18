package app.sorareader.ui.screens.settings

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sorareader.ui.AppViewModelProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepositoriesScreen(onBack: () -> Unit, vm: RepositoriesViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Long?>(null) }

    val repos = when (val current = state) {
        is RepositoriesUiState.Loading -> emptyList<app.sorareader.domain.model.Repository>()
        is RepositoriesUiState.Success -> current.repos
    }
    val error = (state as? RepositoriesUiState.Success)?.error

    Scaffold(
        topBar = { LargeTopAppBar(title = { Text("Repositories") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "Add repository") } },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (repos.isEmpty()) {
                Text("No repositories. Add a JSON source manifest repository URL.", modifier = Modifier.fillMaxWidth().padding(16.dp))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(repos, key = { it.id }) { repo ->
                        ListItem(
                            headlineContent = { Text(repo.url) },
                            supportingContent = { Text(if (repo.enabled) "Enabled" else "Disabled") },
                            trailingContent = {
                                Row {
                                    Switch(
                                        checked = repo.enabled,
                                        onCheckedChange = { vm.toggle(repo.id, it) },
                                        modifier = Modifier.semantics { contentDescription = "Enable or disable ${repo.url}" },
                                    )
                                    IconButton(onClick = { deleteTarget = repo.id }) { Icon(Icons.Default.Delete, "Delete ${repo.url}") }
                                }
                            },
                        )
                    }
                }
            }
            error?.let { msg ->
                Text(msg, modifier = Modifier.padding(16.dp), color = androidx.compose.ui.graphics.Color.Red)
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add repository") },
            text = {
                Column {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Repository URL") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Only HTTPS URLs are accepted. This adds a JSON manifest source repository.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.add(url); url = ""; showAdd = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }

    deleteTarget?.let { id ->
        val repo = repos.firstOrNull { it.id == id }
        repo?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("Delete repository?") },
                text = { Text("Removing ${target.url} will stop sourcing from this repository.") },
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
}
