package app.sorareader.ui.screens.reader

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sorareader.ui.AppViewModelProvider
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    novelId: Long,
    chapterId: Long,
    onBack: () -> Unit,
    vm: ReaderViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    LaunchedEffect(novelId, chapterId) { vm.load(novelId, chapterId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val content = state.content
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(content?.chapterId) {
        if (content == null) return@LaunchedEffect
        snapshotFlow {
            val total = content.paragraphs.size + 1
            if (total <= 1) 1f else {
                (listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset / 240f)
                    .div((total - 1).toFloat()).coerceIn(0f, 1f)
            }
        }.map { (it * 100f).toInt() / 100f }.distinctUntilChanged().collect { vm.onProgress(it) }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(state.chapter?.title ?: "Reader", maxLines = 1) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { message ->
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                    state.verificationUrl?.let { url ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                vm.verificationHandled()
                            }) { Text("Verify in browser") }
                            Button(onClick = { vm.retry(novelId, chapterId) }) { Text("Retry") }
                        }
                    }
                }
            }
            if (content != null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item { Text(content.title, style = MaterialTheme.typography.headlineSmall) }
                    itemsIndexed(content.paragraphs) { _, paragraph ->
                        Text(paragraph, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}
