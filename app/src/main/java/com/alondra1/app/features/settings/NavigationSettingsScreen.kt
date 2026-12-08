package com.alondra1.app.features.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alondra1.app.design.AppSwitch
import com.alondra1.app.domain.NavPrefs
import com.alondra1.app.domain.Navigation
import com.alondra1.app.domain.SmartView
import com.alondra1.app.ui.LocalContainer
import kotlinx.coroutines.launch

private fun NavPrefs.Place.label() = when (this) {
    NavPrefs.Place.TOP -> "Top of Lists"
    NavPrefs.Place.MORE -> "More views"
    NavPrefs.Place.HIDDEN -> "Hidden"
}

/**
 * Settings → Navigation (AL1-SPEC-0024 §4.2), the web app's Settings → Navigation: where each view appears (top of
 * Lists, More views or hidden), the order of the top views, lists before views, and a reset. Hidden views always come
 * back here. Kept on this device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigationSettingsScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val nav = settings?.nav ?: NavPrefs()
    var confirmReset by remember { mutableStateOf(false) }
    fun setNav(change: (NavPrefs) -> NavPrefs) { scope.launch { container.settings.updateNav(change) } }
    val ordered = nav.pinned + SmartView.entries.filter { it !in nav.pinned }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Navigation") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp).testTag("navigationSettingsScreen")) {
            Text("Choose which views sit at the top of Lists, which wait under More views, and which are hidden. Reorder your lists and groups " +
                "from their ⋯ menu. Kept on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
            Section("Views") {
                ordered.forEachIndexed { index, view ->
                    if (index > 0) HorizontalDivider()
                    ViewPlace(view, nav, onPlace = { to -> setNav { Navigation.place(it, view, to) } }, onMove = { d -> setNav { Navigation.movePinned(it, view, d) } })
                }
            }
            Section("Order") {
                ListItem(
                    headlineContent = { Text("Show my lists above the views") },
                    trailingContent = { AppSwitch(checked = nav.listsFirst, onCheckedChange = null) },
                    modifier = Modifier.toggleable(nav.listsFirst, role = Role.Switch) { v -> setNav { it.copy(listsFirst = v) } }.testTag("listsFirst"),
                )
            }
            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.padding(top = 20.dp).testTag("resetNavigation")) { Text("Reset navigation") }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset navigation?") },
        text = { Text("My Day, Important and Planned go back to the top, the other views to More views, and hidden views come back. Your lists and groups do not change.") },
        confirmButton = { TextButton(onClick = { confirmReset = false; setNav { Navigation.reset() } }, modifier = Modifier.testTag("confirmReset")) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ViewPlace(view: SmartView, nav: NavPrefs, onPlace: (NavPrefs.Place) -> Unit, onMove: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val place = nav.placeOf(view)
    val at = nav.pinned.indexOf(view)
    Box {
        ListItem(
            headlineContent = { Text(view.title) },
            supportingContent = { Text(place.label()) },
            trailingContent = if (at < 0) null else ({
                Row {
                    IconButton(onClick = { onMove(-1) }, enabled = at > 0, modifier = Modifier.testTag("up:${view.title}")) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${view.title} up")
                    }
                    IconButton(onClick = { onMove(1) }, enabled = at < nav.pinned.size - 1, modifier = Modifier.testTag("down:${view.title}")) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${view.title} down")
                    }
                }
            }),
            modifier = Modifier.clickable(onClickLabel = "Choose where ${view.title} appears") { open = true }.testTag("place:${view.title}"),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            NavPrefs.Place.entries.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.label()) },
                    leadingIcon = { RadioButton(selected = p == place, onClick = null) },
                    onClick = { open = false; onPlace(p) },
                    modifier = Modifier.testTag("placeChoice:${p.name}"),
                )
            }
        }
    }
}
