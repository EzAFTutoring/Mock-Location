@file:OptIn(ExperimentalMaterial3Api::class)

package com.gpssimlab.ui.saved

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gpssimlab.domain.SavedLocation
import com.gpssimlab.ui.AppViewModelProvider
import com.gpssimlab.ui.components.ConfirmDialog
import com.gpssimlab.ui.components.EmptyState
import com.gpssimlab.ui.components.TextInputDialog
import com.gpssimlab.ui.theme.MonoStyle

@Composable
fun SavedScreen(
    onOpen: (SavedLocation) -> Unit,
    onSimulate: (SavedLocation) -> Unit,
    vm: SavedViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val locations by vm.locations.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<SavedLocation?>(null) }
    var deleting by remember { mutableStateOf<SavedLocation?>(null) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = { LargeTopAppBar(title = { Text("Saved locations") }, scrollBehavior = scroll) },
    ) { padding ->
        val list = locations
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> EmptyState(
                Icons.Filled.Bookmarks,
                "Nothing saved yet",
                "Pick a point on the Map tab and tap Save to keep it here for one-tap simulation.",
                Modifier.padding(padding),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.id }) { loc ->
                    var menu by remember { mutableStateOf(false) }
                    ElevatedCard(Modifier.clickable { onOpen(loc) }, shape = MaterialTheme.shapes.large) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(loc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(loc.position.format(6), style = MonoStyle) },
                            trailingContent = {
                                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilledTonalIconButton(onClick = { onSimulate(loc) }) {
                                        Icon(Icons.Filled.PlayArrow, "Simulate here")
                                    }
                                    Box {
                                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Rename") },
                                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                                onClick = { menu = false; renaming = loc },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete") },
                                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                                onClick = { menu = false; deleting = loc },
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    renaming?.let { l ->
        TextInputDialog(
            title = "Rename location", label = "Name", initial = l.name,
            onConfirm = { vm.rename(l.id, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { l ->
        ConfirmDialog(
            title = "Delete location?",
            body = "\"${l.name}\" will be removed.",
            confirmText = "Delete",
            onConfirm = { vm.delete(l.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}
