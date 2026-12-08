package com.alondra1.app.features.todo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alondra1.app.data.local.ListGroupEntity
import com.alondra1.app.data.local.TaskListEntity
import com.alondra1.app.design.LocalExtra
import com.alondra1.app.design.MenuAction
import com.alondra1.app.design.Radius
import com.alondra1.app.design.Space
import com.alondra1.app.domain.NavPrefs
import com.alondra1.app.domain.Navigation
import com.alondra1.app.domain.SmartView
import kotlinx.coroutines.launch

/**
 * The Lists destination, personal lists first (AL1-SPEC-0024 §4; the web app's sidebar on a phone): the pinned views
 * (My Day, Important and Planned by default), My lists with "add a list" and "add a group" beside the heading, the
 * groups (folder, disclosure chevron, collapse kept on this device), Shared lists, Plan for me, and More views
 * (collapsed by default) with the other views. Every row has a ⋯ menu, also opened by a long press: views can be
 * pinned, moved and hidden; lists and groups renamed, moved up or down and moved into or out of groups. Hidden views
 * come back in Settings → Navigation. Removing a group asks first and keeps its lists.
 */
@Composable
fun ListsScreen(
    viewModel: TodoViewModel,
    onOpen: (TodoSelection) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onCustomize: () -> Unit = onSettings,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val container = com.alondra1.app.ui.LocalContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val nav = settings?.nav ?: NavPrefs()
    val scope = rememberCoroutineScope()
    val snackbar = com.alondra1.app.ui.LocalSnackbar.current
    var creating by remember { mutableStateOf<Creating?>(null) }
    var planning by remember { mutableStateOf(false) }
    var renamingList by remember { mutableStateOf<TaskListEntity?>(null) }
    var renamingGroup by remember { mutableStateOf<ListGroupEntity?>(null) }
    var removingGroup by remember { mutableStateOf<ListGroupEntity?>(null) }
    var choosingGroup by remember { mutableStateOf<TaskListEntity?>(null) }
    val lists = ListScopes(state.lists, state.groups)
    fun setNav(change: (NavPrefs) -> NavPrefs) { scope.launch { container.settings.updateNav(change) } }

    fun LazyListScope.viewRows(views: List<SmartView>, pinned: Boolean) {
        items(views, key = { "view:" + it.name }) { view ->
            val i = nav.pinned.indexOf(view)
            val actions = if (pinned) listOf(
                MenuAction("Move up") { setNav { Navigation.movePinned(it, view, -1) } }.takeIf { i > 0 },
                MenuAction("Move down") { setNav { Navigation.movePinned(it, view, 1) } }.takeIf { i in 0 until nav.pinned.size - 1 },
                MenuAction("Move to More views") { setNav { Navigation.unpin(it, view) } },
                MenuAction("Hide") { setNav { Navigation.hide(it, view) } },
                MenuAction("Customize navigation…", onClick = onCustomize),
            ).filterNotNull() else listOf(
                MenuAction("Pin to top") { setNav { Navigation.pin(it, view) } },
                MenuAction("Hide") { setNav { Navigation.hide(it, view) } },
                MenuAction("Customize navigation…", onClick = onCustomize),
            )
            MenuRow(view.title, actions) { openMenu, menuButton ->
                com.alondra1.app.design.ListRow(
                    view.icon, view.title, if (view == SmartView.COMPLETED) 0 else state.counts[view] ?: 0, onClick = { onOpen(TodoSelection.View(view)) },
                    iconTint = if (view == SmartView.IMPORTANT) LocalExtra.current.star else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("smart:${view.title}"), trailing = menuButton, onLongClick = openMenu, onLongClickLabel = "${view.title} options",
                )
            }
        }
    }

    fun LazyListScope.listRows(rows: List<TaskListEntity>, nested: Boolean) {
        items(rows, key = { it.id }) { list ->
            val actions = buildList {
                if (!list.isDefault) add(MenuAction("Rename") { renamingList = list })
                if (lists.canStep(list, -1)) add(MenuAction("Move up") { viewModel.moveList(list.id, -1) })
                if (lists.canStep(list, 1)) add(MenuAction("Move down") { viewModel.moveList(list.id, 1) })
                if (state.groups.isNotEmpty() || lists.scopeOf(list) != null) add(MenuAction("Move to group…") { choosingGroup = list })
            }
            MenuRow(list.name, actions) { openMenu, menuButton ->
                com.alondra1.app.design.ListRow(
                    Icons.AutoMirrored.Filled.List, list.name, state.listCounts[list.id] ?: 0, onClick = { onOpen(TodoSelection.List(list.id)) },
                    modifier = Modifier.padding(start = if (nested) Indent else 0.dp).testTag("list:${list.name}"),
                    trailing = if (actions.isNotEmpty()) menuButton else NO_MENU, onLongClick = openMenu.takeIf { actions.isNotEmpty() },
                    onLongClickLabel = "${list.name} options",
                )
            }
        }
    }

    fun LazyListScope.myLists() {
        item(key = "my-lists") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = Space.s).testTag("myLists")) {
                Text("My lists", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() })
                IconButton(onClick = { creating = Creating(group = false) }, modifier = Modifier.testTag("newList")) {
                    Icon(Icons.Filled.Add, contentDescription = "Add a list")
                }
                IconButton(onClick = { creating = Creating(group = true) }, modifier = Modifier.testTag("newGroup")) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Add a group")
                }
            }
        }
        listRows(lists.ungrouped, nested = false)
        state.groups.forEachIndexed { index, group ->
            item(key = "group-" + group.id) {
                val inGroup = lists.inGroup(group.id)
                val actions = listOfNotNull(
                    MenuAction("Add a list here") { if (group.collapsed) viewModel.toggleGroup(group.id, false); creating = Creating(group = false, inGroup = group.id) },
                    MenuAction("Rename") { renamingGroup = group },
                    MenuAction("Move up") { viewModel.moveGroup(group.id, -1) }.takeIf { index > 0 },
                    MenuAction("Move down") { viewModel.moveGroup(group.id, 1) }.takeIf { index < state.groups.size - 1 },
                    MenuAction("Remove group (keeps its lists)", destructive = true) { removingGroup = group },
                )
                MenuRow(group.name, actions) { _, menuButton ->
                    GroupRow(group, if (group.collapsed) inGroup.sumOf { state.listCounts[it.id] ?: 0 } else 0, menuButton) {
                        viewModel.toggleGroup(group.id, !group.collapsed)
                    }
                }
            }
            if (!group.collapsed) {
                val inGroup = lists.inGroup(group.id)
                listRows(inGroup, nested = true)
                if (inGroup.isEmpty()) item(key = "empty-" + group.id) {
                    Text("No lists yet. Use a list's ⋯ menu to move it here.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Indent + 4.dp, top = 2.dp, bottom = 2.dp))
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        com.alondra1.app.design.AppHeader(
            title = "Lists", icon = Icons.AutoMirrored.Filled.List, onSearch = onSearch, onAccount = onSettings,
            menu = listOf(
                MenuAction("New list") { creating = Creating(group = false) },
                MenuAction("New group") { creating = Creating(group = true) },
                MenuAction("Plan for me") { planning = true },
                MenuAction("Customize navigation", onClick = onCustomize),
            ),
        )
        val more = Navigation.moreViews(nav)
        LazyColumn(
            contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(Space.s),
            modifier = Modifier.fillMaxSize().testTag("destinations"),
        ) {
            if (nav.listsFirst) { myLists(); viewRows(nav.pinned, pinned = true) } else { viewRows(nav.pinned, pinned = true); myLists() }
            item(key = "shared") {
                // Shared lists live in Lists (no new tab, spec V2.1 §3.7); the entitlements are the sharing service's.
                val signedIn = container.cloud?.session?.state?.collectAsStateWithLifecycle()?.value?.signedIn == true
                com.alondra1.app.features.shared.SharedListsSection(container.sharedLists, signedIn, onSignIn = onSettings)
            }
            item(key = "plan") {
                TextButton(onClick = { planning = true }, modifier = Modifier.testTag("planForMe")) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Plan for me")
                }
            }
            if (more.isNotEmpty()) {
                item(key = "more") {
                    DisclosureRow("More views", open = nav.moreOpen, modifier = Modifier.testTag("moreViews")) { setNav { it.copy(moreOpen = !it.moreOpen) } }
                }
                if (nav.moreOpen) viewRows(more, pinned = false)
            }
        }
    }

    creating?.let { c ->
        NameDialog(title = if (c.group) "New group" else "New list", initial = "", confirm = "Create", onDismiss = { creating = null }) { name ->
            creating = null
            if (c.group) viewModel.createGroup(name)
            else scope.launch { viewModel.createListIn(name, c.inGroup)?.let { onOpen(TodoSelection.List(it.id)) } }
        }
    }
    if (planning) com.alondra1.app.features.planning.PlanForMeSheet(
        container, onDismiss = { planning = false },
        onSaved = { result ->
            planning = false
            onOpen(if (result.myDay) TodoSelection.View(SmartView.MY_DAY) else TodoSelection.List(result.saved.listId))
            // The Lists view model outlives this screen while the saved list is open, so Undo stays available.
            viewModel.launchUndo(snackbar, result.saved)
        },
        onUsage = { planning = false; onSettings() },
    )
    renamingList?.let { l -> NameDialog(title = "Rename list", initial = l.name, confirm = "Rename", onDismiss = { renamingList = null }) { viewModel.renameList(l.id, it); renamingList = null } }
    renamingGroup?.let { g -> NameDialog(title = "Rename group", initial = g.name, confirm = "Rename", onDismiss = { renamingGroup = null }) { viewModel.renameGroup(g.id, it); renamingGroup = null } }
    removingGroup?.let { g ->
        AlertDialog(
            onDismissRequest = { removingGroup = null },
            title = { Text("Remove the group “${g.name}”?") },
            text = { Text("Its lists stay, with their tasks, under My lists.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteGroup(g.id); removingGroup = null }, modifier = Modifier.testTag("confirmRemoveGroup")) { Text("Remove group") } },
            dismissButton = { TextButton(onClick = { removingGroup = null }) { Text("Cancel") } },
        )
    }
    choosingGroup?.let { l ->
        val current = lists.scopeOf(l)
        AlertDialog(
            onDismissRequest = { choosingGroup = null },
            title = { Text("Move “${l.name}” to") },
            text = {
                Column {
                    (listOf<Pair<String?, String>>(null to "No group") + state.groups.map { it.id to it.name }).forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch)
                                .clickable(role = Role.RadioButton) { if (id != current) viewModel.moveListToGroup(l.id, id); choosingGroup = null }
                                .testTag("moveTo:$name")) {
                            RadioButton(selected = id == current, onClick = null)
                            Spacer(Modifier.width(Space.m))
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingGroup = null }) { Text("Cancel") } },
        )
    }
}

/** Keeps the count aligned with the rows that have a ⋯ button (the default list has nothing to move or rename). */
private val NO_MENU: @Composable () -> Unit = { Spacer(Modifier.size(Space.touch)) }

/** Lists inside a group are indented; indentation, not a smaller font, shows the hierarchy (§4.3). */
private val Indent = 24.dp

private data class Creating(val group: Boolean, val inGroup: String? = null)

/**
 * A row with its options: [content] gets the long-press action and the ⋯ button (48 dp, named "<name> options"), both
 * opening the same menu.
 */
@Composable
private fun MenuRow(name: String, actions: List<MenuAction>, content: @Composable (openMenu: () -> Unit, menuButton: @Composable () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    content({ open = true }) {
        Box {
            IconButton(onClick = { open = true }, modifier = Modifier.testTag("options:$name")) { Icon(Icons.Filled.MoreVert, contentDescription = "$name options") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                actions.forEach { a ->
                    DropdownMenuItem(
                        text = { Text(a.label, color = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                        onClick = { open = false; a.onClick() },
                        modifier = Modifier.testTag("action:${a.label}"),
                    )
                }
            }
        }
    }
}

/** A group: chevron and folder, the name, the open count while collapsed, and its ⋯ menu. Tapping it opens or closes it. */
@Composable
private fun GroupRow(group: ListGroupEntity, collapsedCount: Int, menuButton: @Composable () -> Unit, onToggle: () -> Unit) {
    Surface(
        shape = Radius.control,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClickLabel = if (group.collapsed) "Expand group" else "Collapse group", onClick = onToggle)
            .semantics { stateDescription = if (group.collapsed) "Collapsed" else "Expanded" }
            .testTag("group:${group.name}"),
    ) {
        Row(Modifier.padding(start = Space.s, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (group.collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Space.xs))
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(Space.m))
            Text(group.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = Space.l))
            if (collapsedCount > 0) Text(collapsedCount.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Space.s).semantics { contentDescription = "$collapsedCount open" })
            menuButton()
        }
    }
}

/** "More views": a heading that opens and closes the section (kept on this device). */
@Composable
private fun DisclosureRow(label: String, open: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().heightIn(min = Space.touch)
            .clickable(role = Role.Button, onClickLabel = if (open) "Collapse" else "Expand", onClick = onToggle)
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
            .padding(horizontal = 4.dp),
    ) {
        Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Space.s))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { heading() })
    }
}
