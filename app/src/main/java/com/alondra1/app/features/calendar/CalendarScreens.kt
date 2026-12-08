package com.alondra1.app.features.calendar

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.CalendarViewMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.alondra1.app.design.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.alpha
import com.alondra1.app.design.Space
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.alondra1.app.AppContainer
import com.alondra1.app.core.Ids
import com.alondra1.app.data.local.EventEntity
import com.alondra1.app.data.local.TaskEntity
import com.alondra1.app.data.repository.InvalidEventException
import com.alondra1.app.data.repository.InvalidTitleException
import com.alondra1.app.design.LocalExtra
import com.alondra1.app.domain.CalendarFilter
import com.alondra1.app.domain.EventRules
import com.alondra1.app.ui.DatePickerDialogFor
import com.alondra1.app.ui.EmptyState
import com.alondra1.app.ui.Format
import com.alondra1.app.ui.LocalSnackbar
import com.alondra1.app.ui.TimePickerDialogFor
import com.alondra1.app.ui.is24Hour
import com.alondra1.app.ui.showUndo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

enum class CalendarMode { MONTH, AGENDA }

data class DayItems(val events: List<EventEntity>, val tasks: List<TaskEntity>) {
    val isEmpty get() = events.isEmpty() && tasks.isEmpty()
}

data class CalendarState(
    val month: YearMonth,
    val selected: LocalDate,
    val today: LocalDate,
    val filter: CalendarFilter = CalendarFilter.BOTH,
    val mode: CalendarMode = CalendarMode.MONTH,
    val firstDay: DayOfWeek,
    val events: List<EventEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val zone: ZoneId,
    /** Tag names per task id and list names per list id, for color tags and the list shown on agenda rows. */
    val taskTags: Map<String, List<String>> = emptyMap(),
    val listNames: Map<String, String> = emptyMap(),
) {
    /**
     * Events and dated tasks on [date] (the task's due date is the Planned date; a repeating task shows at its next
     * occurrence), respecting the filter. Tasks are shown, never copied as events. Open tasks first, then all-day
     * before timed, timed by time, then the task's position and id, so the order is the same on every client.
     */
    fun itemsOn(date: LocalDate): DayItems = DayItems(
        events = if (filter == CalendarFilter.TASKS) emptyList()
        else events.filter { EventRules.occursOn(it, date, zone) }.sortedBy { EventRules.sortKey(it, zone) },
        tasks = if (filter == CalendarFilter.EVENTS) emptyList()
        else tasks.filter { it.deletedUtc == null && it.dueDate == date }
            .sortedWith(compareBy<TaskEntity>({ it.completed }, { it.dueTime }, { it.position }, { it.id })),
    )

    /** The task's effective color tag and that tag's name (AL1-SPEC-0023 §6), or null. */
    fun colorOf(task: TaskEntity): Pair<com.alondra1.app.domain.ColorTag, String>? {
        val names = taskTags[task.id] ?: return null
        val color = com.alondra1.app.domain.ColorTags.effective(names) ?: return null
        return color to names.first { com.alondra1.app.domain.ColorTags.colorOf(it) == color }
    }
}

class CalendarViewModel(private val container: AppContainer) : ViewModel() {
    private val today = container.time.today()
    private val month = MutableStateFlow(YearMonth.from(today))
    private val selected = MutableStateFlow(today)
    private val filter = MutableStateFlow(CalendarFilter.BOTH)

    /** Tag names per task and list names per list. */
    private val labels = combine(container.tags.observeTags(), container.tags.observeLinks(), container.todo.observeLists()) { tags, links, lists ->
        val names = tags.associate { it.id to it.name }
        val taskTags = links.filter { it.objectType == com.alondra1.app.domain.TagRules.TASK && it.tagId in names }
            .groupBy({ it.objectRef }, { names.getValue(it.tagId) })
        taskTags to lists.associate { it.id to it.name }
    }

    val state: StateFlow<CalendarState> = combine(
        container.calendar.observeEvents(),
        container.todo.observeTasks(),
        combine(month, selected) { m, s -> m to s },
        combine(filter, labels) { f, l -> f to l },
        container.settings.settings,
    ) { events, tasks, (m, s), (f, l), settings ->
        CalendarState(
            month = m, selected = s, today = container.time.today(), filter = f,
            // The last mode is kept on this device (AL1-SPEC-0023 §5.1).
            mode = if (settings.calendarAgenda) CalendarMode.AGENDA else CalendarMode.MONTH,
            firstDay = settings.firstDayOfWeek ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek,
            events = events, tasks = tasks, zone = container.time.zone(), taskTags = l.first, listNames = l.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000),
        CalendarState(YearMonth.from(today), today, today, firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek, zone = container.time.zone()))

    fun select(date: LocalDate) { selected.value = date; month.value = YearMonth.from(date) }
    fun shiftMonth(delta: Long) { month.value = month.value.plusMonths(delta) }
    fun goToday() = select(container.time.today())
    fun setFilter(f: CalendarFilter) { filter.value = f }
    fun setMode(m: CalendarMode) { viewModelScope.launch { container.settings.setCalendarAgenda(m == CalendarMode.AGENDA) } }
    suspend fun addTask(title: String, date: LocalDate): String? = try { container.todo.addTask(title, dueDate = date); null } catch (e: InvalidTitleException) { e.message }
    fun toggleTask(task: TaskEntity) { viewModelScope.launch { container.todo.setCompleted(task.id, !task.completed) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onOpenEvent: (String) -> Unit,
    onNewEvent: (LocalDate) -> Unit,
    onOpenTask: (String) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    /** Inside Planned: the screen header is Planned's, so only the month controls are shown here. */
    embedded: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var addingTask by remember { mutableStateOf(false) }
    val wide = LocalConfiguration.current.screenWidthDp >= 840

    Column(Modifier.fillMaxSize()) {
        // With a large font the month gets its own line (beside the controls it broke inside the word: "Novem-ber").
        if (embedded && largeFont()) Text(Format.monthTitle(state.month.year, state.month.month), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp).testTag("monthTitle"))
        if (embedded) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp)) {
            if (largeFont()) Spacer(Modifier.weight(1f))
            else Text(Format.monthTitle(state.month.year, state.month.month), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).testTag("monthTitle"))
            IconButton(onClick = { viewModel.shiftMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month") }
            TextButton(onClick = { viewModel.goToday() }) { Text("Today") }
            IconButton(onClick = { viewModel.shiftMonth(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month") }
            if (wide) IconButton(onClick = { viewModel.setMode(if (state.mode == CalendarMode.MONTH) CalendarMode.AGENDA else CalendarMode.MONTH) }) {
                Icon(if (state.mode == CalendarMode.MONTH) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.CalendarViewMonth,
                    contentDescription = if (state.mode == CalendarMode.MONTH) "Agenda view" else "Month view")
            } else ViewOptions(state, viewModel)
        } else TopAppBar(
            title = { Text(Format.monthTitle(state.month.year, state.month.month), modifier = Modifier.testTag("monthTitle")) },
            actions = {
                IconButton(onClick = { viewModel.shiftMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month") }
                TextButton(onClick = { viewModel.goToday() }) { Text("Today") }
                IconButton(onClick = { viewModel.shiftMonth(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month") }
                IconButton(onClick = { viewModel.setMode(if (state.mode == CalendarMode.MONTH) CalendarMode.AGENDA else CalendarMode.MONTH) }) {
                    Icon(if (state.mode == CalendarMode.MONTH) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.CalendarViewMonth,
                        contentDescription = if (state.mode == CalendarMode.MONTH) "Agenda view" else "Month view")
                }
                IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "Search") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
            },
        )
        // Inside Planned on a phone the filter is in View options (review spec U3: the height goes to the day's items).
        if (!embedded || wide) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalendarFilter.entries.forEach { f ->
                FilterChip(selected = state.filter == f, onClick = { viewModel.setFilter(f) }, label = { Text(f.label) })
            }
        }
        if (state.mode == CalendarMode.AGENDA) {
            Agenda(state, onOpenEvent, onOpenTask, viewModel::toggleTask, Modifier.weight(1f))
        } else if (wide) {
            Row(Modifier.weight(1f)) {
                MonthGrid(state, viewModel::select, Modifier.weight(1.2f).verticalScroll(rememberScrollState()).padding(12.dp), capacity = cellCapacity(wide = true))
                DayPanel(state, onOpenEvent, onOpenTask, viewModel::toggleTask, { onNewEvent(state.selected) }, { addingTask = true }, Modifier.weight(1f))
            }
        } else {
            CompactMonth(state, viewModel::select, onOpenEvent, onOpenTask, viewModel::toggleTask, { onNewEvent(state.selected) }, { addingTask = true },
                Modifier.weight(1f))
        }
    }
    if (addingTask) {
        val scope = rememberCoroutineScope()
        var title by rememberSaveable { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { addingTask = false },
            title = { Text("Task due " + Format.relativeDate(state.selected, state.today)) },
            text = {
                OutlinedTextField(value = title, onValueChange = { title = it; error = null }, label = { Text("Title") }, singleLine = true,
                    isError = error != null, supportingText = { error?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.testTag("calendarTaskTitle"))
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    scope.launch { error = viewModel.addTask(title, state.selected); if (error == null) { title = ""; addingTask = false } }
                }) { Text("Add task") }
            },
            dismissButton = { TextButton(onClick = { addingTask = false }) { Text("Cancel") } },
        )
    }
}

/** Month or agenda, and which items to show, in one menu (Planned's calendar on phones). */
@Composable
private fun ViewOptions(state: CalendarState, viewModel: CalendarViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("calendarOptions")) {
            Icon(Icons.Filled.Tune, contentDescription = "View options")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            CalendarMode.entries.forEach { m ->
                DropdownMenuItem(
                    text = { Text(if (m == CalendarMode.MONTH) "Month view" else "Agenda view") },
                    leadingIcon = { RadioButton(selected = state.mode == m, onClick = null) },
                    onClick = { viewModel.setMode(m); open = false },
                    modifier = Modifier.testTag("calendarMode:${m.name}"),
                )
            }
            HorizontalDivider()
            CalendarFilter.entries.forEach { f ->
                DropdownMenuItem(
                    text = { Text(f.label) },
                    leadingIcon = { RadioButton(selected = state.filter == f, onClick = null) },
                    onClick = { viewModel.setFilter(f); open = false },
                    modifier = Modifier.testTag("calendarFilter:${f.name}"),
                )
            }
        }
    }
}

/**
 * Phones (review spec U3): the grid, the day heading and the day's items scroll as one list, so the items are never
 * squeezed out. When the whole month and three items cannot fit, the grid starts as the selected week only; the
 * toggle under it shows the whole month (or one week again).
 */
@Composable
private fun CompactMonth(
    state: CalendarState,
    onSelect: (LocalDate) -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onAddEvent: () -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val capacity = cellCapacity(wide = false)
    val cell = cellHeight(capacity).coerceAtLeast(Space.touch)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val weeks = weeksIn(state)
        val month = 20.dp + cell * weeks + 8.dp
        val roomy = maxHeight >= month + DAY_HEADER + ITEM * 3
        var choice by rememberSaveable { mutableStateOf<Boolean?>(null) }
        val wholeMonth = choice ?: roomy
        val items = state.itemsOn(state.selected)
        LazyColumn(Modifier.fillMaxSize().testTag("calendarList"), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "grid") {
                MonthGrid(state, onSelect, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), weekOnly = !wholeMonth, capacity = capacity)
            }
            // A slim full-width bar, so the week stays close to the day's items.
            if (!roomy || choice != null) item(key = "gridToggle") {
                val label = if (wholeMonth) "Show one week" else "Show whole month"
                Row(
                    Modifier.fillMaxWidth().height(32.dp).clickable(onClickLabel = label) { choice = !wholeMonth }
                        .semantics(mergeDescendants = true) { role = Role.Button }.testTag("gridToggle"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (wholeMonth) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "dayHeader") { DayHeader(state, onAddEvent, onAddTask) }
            if (items.isEmpty) item(key = "nothing") {
                Text("Nothing on this day.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            items(items.events, key = { "e" + it.id }) { Box(Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) { EventRow(it, state, onOpenEvent) } }
            items(items.tasks, key = { "t" + it.id }) { Box(Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) { TaskLine(it, state, onOpenTask, onToggleTask) } }
        }
    }
}

private val DAY_HEADER = 57.dp
private val ITEM = 66.dp

private fun weeksIn(state: CalendarState): Int {
    val first = state.month.atDay(1)
    val offset = ((first.dayOfWeek.value - state.firstDay.value) + 7) % 7
    return ((offset + state.month.lengthOfMonth()) + 6) / 7
}

/**
 * How many item labels a month cell shows (AL1-SPEC-0023 §5.2): two on phones, four on wide screens, one with a large
 * font (text is never made smaller to fit more). The rest is counted as "+N".
 */
@Composable
private fun cellCapacity(wide: Boolean): Int = when {
    largeFont() -> 1
    wide -> 4
    else -> 2
}

/** The height of one month cell for [capacity] labels: the date, the labels and a small margin. */
@Composable
private fun cellHeight(capacity: Int): androidx.compose.ui.unit.Dp = with(androidx.compose.ui.platform.LocalDensity.current) {
    MaterialTheme.typography.bodyMedium.lineHeight.toDp() + (MaterialTheme.typography.labelSmall.lineHeight.toDp() + 2.dp) * capacity + 10.dp
}

/**
 * The compact month (AL1-SPEC-0023 §5.2, AL1-SPEC-0024 §6.1): seven columns from the locale's (or the chosen) first day,
 * 4–6 weeks, with short single-line labels of the day's events and tasks in each cell (a color tag paints its task's
 * label, never the whole day; completed tasks are dimmed and struck through) and "+N" when more do not fit. Today is
 * outlined and bold, the selection filled, weekends and other months' dates muted; each cell says its date and counts.
 */
@Composable
private fun MonthGrid(state: CalendarState, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier, weekOnly: Boolean = false, capacity: Int = 2) {
    val first = state.month.atDay(1)
    val offset = ((first.dayOfWeek.value - state.firstDay.value) + 7) % 7
    val start = first.minusDays(offset.toLong())
    val weeks = weeksIn(state)
    // One week: the selected day's when it is in the shown month, else the month's first.
    val selectedWeek = if (YearMonth.from(state.selected) == state.month) (offset + state.selected.dayOfMonth - 1) / 7 else 0
    val rows = if (weekOnly) selectedWeek..selectedWeek else 0 until weeks
    val height = cellHeight(capacity).coerceAtLeast(Space.touch)
    Column(modifier.testTag("monthGrid")) {
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                val day = state.firstDay.plus(i.toLong())
                Text(day.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        rows.forEach { w ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { d ->
                    val date = start.plusDays((w * 7 + d).toLong())
                    MonthCell(state, date, capacity, onSelect, Modifier.weight(1f).height(height))
                }
            }
        }
    }
}

@Composable
private fun MonthCell(state: CalendarState, date: LocalDate, capacity: Int, onSelect: (LocalDate) -> Unit, modifier: Modifier) {
    val inMonth = date.month == state.month.month
    val items = state.itemsOn(date)
    val selected = date == state.selected
    val isToday = date == state.today
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    val total = items.events.size + items.tasks.size
    // Labels: events first (their time order), then tasks (open first); "+N" when a label would not fit.
    val shown = labelsShown(total, capacity)
    val labels: List<@Composable () -> Unit> = items.events.map { e -> @Composable { EventLabel(e) } } + items.tasks.map { t -> @Composable { TaskLabel(t, state) } }
    Box(
        modifier.padding(1.dp)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, MaterialTheme.shapes.small)
            .then(if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier)
            .clickable { onSelect(date) }
            .testTag("day:$date")
            // One stop for screen readers: the date and its counts (the labels' titles are read in the day's list below).
            .clearAndSetSemantics {
                role = Role.Button
                onClick(label = "Show this day") { onSelect(date); true }
                contentDescription = buildString {
                    append(date.format(Format.longDate))
                    if (isToday) append(", today")
                    if (items.events.isNotEmpty()) append(", ${items.events.size} ${if (items.events.size == 1) "event" else "events"}")
                    if (items.tasks.isNotEmpty()) append(", ${items.tasks.size} ${if (items.tasks.size == 1) "task" else "tasks"}")
                }
                if (selected) stateDescription = "Selected"
            },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = when {
                    !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    weekend -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                })
            labels.take(shown).forEach { it() }
            if (total > shown) Text("+${total - shown}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, modifier = Modifier.padding(start = 2.dp).testTag("more:$date"))
        }
    }
}

/** How many labels a cell with [total] items shows when [capacity] fit: all, or one fewer to leave room for "+N". */
internal fun labelsShown(total: Int, capacity: Int): Int = if (total > capacity) (capacity - 1).coerceAtLeast(0) else total

/** A task's one-line label in a month cell: its color tag's subtle color, or neutral; completed dimmed and struck. */
@Composable
private fun TaskLabel(task: TaskEntity, state: CalendarState) {
    val color = state.colorOf(task)?.first
    val label = color?.let { com.alondra1.app.features.tags.colorTagLabel(it) }
    Text(
        task.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Clip, softWrap = false,
        color = label?.text ?: MaterialTheme.colorScheme.onSurface,
        textDecoration = if (task.completed) TextDecoration.LineThrough else null,
        modifier = Modifier.fillMaxWidth().alpha(if (task.completed) 0.6f else 1f)
            .background(label?.background ?: MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 3.dp),
    )
}

/** An event's one-line label in a month cell: a mark in the event color, then the title. */
@Composable
private fun EventLabel(event: EventEntity) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(width = 3.dp, height = 10.dp).background(LocalExtra.current.event, MaterialTheme.shapes.extraSmall))
        Spacer(Modifier.width(2.dp))
        Text(event.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Clip, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DayPanel(
    state: CalendarState,
    onOpenEvent: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onAddEvent: () -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = state.itemsOn(state.selected)
    Column(modifier.fillMaxWidth()) {
        DayHeader(state, onAddEvent, onAddTask)
        if (items.isEmpty) {
            Text("Nothing on this day.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items.events, key = { "e" + it.id }) { EventRow(it, state, onOpenEvent) }
                items(items.tasks, key = { "t" + it.id }) { TaskLine(it, state, onOpenTask, onToggleTask) }
            }
        }
    }
}

@Composable
private fun DayHeader(state: CalendarState, onAddEvent: () -> Unit, onAddTask: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider()
        // With a large font the day gets its own line above the buttons (beside them "Today" broke into "To-day").
        if (largeFont()) Text(Format.relativeDate(state.selected, state.today), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("dayHeading"))
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (largeFont()) Spacer(Modifier.weight(1f))
            else Text(Format.relativeDate(state.selected, state.today), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).testTag("dayHeading"))
            OutlinedButton(onClick = onAddTask, modifier = Modifier.testTag("addTaskOnDay")) { Icon(Icons.Filled.AddTask, null); Spacer(Modifier.width(4.dp)); Text("Task") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onAddEvent, modifier = Modifier.testTag("addEventOnDay")) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("Event") }
        }
    }
}

@Composable
private fun EventRow(event: EventEntity, state: CalendarState, onOpen: (String) -> Unit) {
    val is24 = is24Hour()
    val time = if (event.allDay) "All day" else {
        val start = event.startUtc!!.atZone(state.zone).toLocalDateTime()
        val end = event.endUtc!!.atZone(state.zone).toLocalDateTime()
        Format.time(start.toLocalTime(), is24) + " – " + Format.time(end.toLocalTime(), is24) +
            if (end.toLocalDate() != start.toLocalDate()) " (" + Format.relativeDate(end.toLocalDate(), state.today) + ")" else ""
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open event") { onOpen(event.id) }.testTag("event:${event.title}")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 36.dp).background(LocalExtra.current.event, MaterialTheme.shapes.small))
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Filled.Event, contentDescription = "Event", tint = LocalExtra.current.event, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(event.title, style = MaterialTheme.typography.bodyLarge)
                Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TaskLine(task: TaskEntity, state: CalendarState, onOpen: (String) -> Unit, onToggle: (TaskEntity) -> Unit) {
    val is24 = is24Hour()
    val color = state.colorOf(task)
    val list = state.listNames[task.listId]
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open task") { onOpen(task.id) }.testTag("calTask:${task.title}")) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onToggle(task) }) {
                Icon(if (task.completed) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    contentDescription = if (task.completed) "Mark ${task.title} as not completed" else "Complete ${task.title}",
                    tint = LocalExtra.current.task)
            }
            Column(Modifier.weight(1f).alpha(if (task.completed) 0.7f else 1f)) {
                Text(task.title, style = MaterialTheme.typography.bodyLarge, textDecoration = if (task.completed) TextDecoration.LineThrough else null)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    color?.let { (c, name) -> com.alondra1.app.design.ColorTagChip(c, name) }
                    Text("Task" + (task.dueTime?.let { " · due " + Format.time(it, is24) } ?: " · due this day") + (list?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * The agenda (AL1-SPEC-0023 §5.3, AL1-SPEC-0024 §6.2): events and dated tasks in date order from the selected day,
 * grouped by day with empty days left out, two months at first and more on request (up to a year), from the data
 * already on this device. Rows complete and open tasks with the same rules as the task screens.
 */
@Composable
private fun Agenda(state: CalendarState, onOpenEvent: (String) -> Unit, onOpenTask: (String) -> Unit, onToggle: (TaskEntity) -> Unit, modifier: Modifier) {
    var span by rememberSaveable(state.selected) { mutableStateOf(AGENDA_STEP) }
    val days = (0L until span.toLong()).map { state.selected.plusDays(it) }.map { it to state.itemsOn(it) }.filter { !it.second.isEmpty }
    val end = state.selected.plusDays(span.toLong() - 1)
    val more: @Composable () -> Unit = {
        if (span < AGENDA_MAX) TextButton(onClick = { span = (span + AGENDA_STEP).coerceAtMost(AGENDA_MAX) }, modifier = Modifier.testTag("agendaMore")) {
            Text("Show more, after " + end.format(Format.longDate))
        }
    }
    if (days.isEmpty()) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            EmptyState(Icons.Outlined.EventNote, "Nothing until " + end.format(Format.longDate), "Add an event, or give a task a due date.", Modifier.weight(1f))
            more()
        }
        return
    }
    LazyColumn(modifier.fillMaxSize().testTag("agenda"), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { (date, items) ->
            item(key = "h$date") {
                Text(Format.relativeDate(date, state.today) + if (date == state.selected && date != state.today) " · selected" else "",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp).semantics { heading() }.testTag("agendaDay:$date"))
            }
            items(items.events, key = { "e$date" + it.id }) { EventRow(it, state, onOpenEvent) }
            items(items.tasks, key = { "t$date" + it.id }) { TaskLine(it, state, onOpenTask, onToggle) }
        }
        item(key = "more") { more() }
    }
}

private const val AGENDA_STEP = 60
private const val AGENDA_MAX = 366

// ------------------------------------------------------------------------------------------------ Event editor

val REMINDER_CHOICES = listOf<Pair<Int?, String>>(
    null to "No reminder", 0 to "At start", 10 to "10 minutes before", 30 to "30 minutes before", 60 to "1 hour before", 1440 to "1 day before",
)

class EventEditorViewModel(private val container: AppContainer, requestedId: String?, date: LocalDate?) : ViewModel() {
    val zone: ZoneId = container.time.zone()
    var isNew by mutableStateOf(requestedId == null)
        private set
    var id by mutableStateOf(requestedId ?: Ids.newId())
        private set
    var title by mutableStateOf("")
    var description by mutableStateOf("")
    var allDay by mutableStateOf(false)
    private val day = date ?: container.time.today()
    /** Today: the next full hour (at most 23:00). Another day: 09:00. One hour long by default. */
    private val defaultStart: LocalDateTime = run {
        val now = container.time.zonedNow().toLocalDateTime()
        if (day == now.toLocalDate()) {
            val next = now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
            if (next.toLocalDate() == day) next else day.atTime(23, 0)
        } else day.atTime(9, 0)
    }
    private val defaultEnd = defaultStart.plusHours(1)
    var startDate by mutableStateOf(defaultStart.toLocalDate())
    var startTime by mutableStateOf(defaultStart.toLocalTime())
    var endDate by mutableStateOf(defaultEnd.toLocalDate())
    var endTime by mutableStateOf(defaultEnd.toLocalTime())
    var reminderMinutes by mutableStateOf<Int?>(null)
    var error by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(requestedId == null)
        private set
    var createdTimeZone: String = zone.id
        private set

    init {
        if (requestedId != null) viewModelScope.launch {
            container.calendar.getEvent(requestedId)?.takeIf { it.deletedUtc == null }?.let { e ->
                title = e.title; description = e.description; allDay = e.allDay; reminderMinutes = e.reminderMinutes; createdTimeZone = e.timeZoneId
                if (e.allDay) {
                    startDate = e.startDate!!; endDate = e.endDate ?: e.startDate
                } else {
                    val s = e.startUtc!!.atZone(zone).toLocalDateTime(); val en = e.endUtc!!.atZone(zone).toLocalDateTime()
                    startDate = s.toLocalDate(); startTime = s.toLocalTime(); endDate = en.toLocalDate(); endTime = en.toLocalTime()
                }
            }
            loaded = true
        }
    }

    /** Keeps the duration when the start moves past the end. */
    fun moveStart(date: LocalDate = startDate, time: LocalTime = startTime) {
        val oldStart = LocalDateTime.of(startDate, startTime)
        val oldEnd = LocalDateTime.of(endDate, endTime)
        val duration = java.time.Duration.between(oldStart, oldEnd).let { if (it.isNegative) java.time.Duration.ofHours(1) else it }
        startDate = date; startTime = time
        val newEnd = LocalDateTime.of(date, time).plus(duration)
        if (newEnd.isAfter(LocalDateTime.of(endDate, endTime)) || allDay && endDate.isBefore(date)) {
            endDate = if (allDay) maxOf(endDate, date) else newEnd.toLocalDate(); if (!allDay) endTime = newEnd.toLocalTime()
        }
        error = null
    }

    suspend fun save(): Boolean {
        val draft = EventEntity(
            id = id, title = title, description = description, allDay = allDay,
            startUtc = if (allDay) null else LocalDateTime.of(startDate, startTime).atZone(zone).toInstant(),
            endUtc = if (allDay) null else LocalDateTime.of(endDate, endTime).atZone(zone).toInstant(),
            startDate = if (allDay) startDate else null, endDate = if (allDay) endDate else null,
            timeZoneId = zone.id, reminderMinutes = reminderMinutes,
            createdUtc = java.time.Instant.EPOCH, modifiedUtc = java.time.Instant.EPOCH,
        )
        return try {
            container.calendar.save(draft); error = null; isNew = false; true
        } catch (e: InvalidEventException) {
            error = e.error.message; false
        }
    }

    suspend fun delete(): EventEntity? = container.calendar.delete(id)
    suspend fun restore(e: EventEntity) = container.calendar.restore(e)

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorScreen(viewModel: EventEditorViewModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val is24 = is24Hour()
    val today = LocalDate.now()
    var pick by remember { mutableStateOf<String?>(null) }
    var reminderMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (viewModel.isNew) "New event" else "Edit event") },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without saving") } },
            actions = {
                if (!viewModel.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete event") }
                TextButton(onClick = { scope.launch(Dispatchers.Main) { if (viewModel.save()) onClose() } }, modifier = Modifier.testTag("saveEvent")) { Text("Save") }
            },
        )
        if (!viewModel.loaded) return@Column
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = viewModel.title, onValueChange = { viewModel.title = it.take(500); viewModel.error = null }, label = { Text("Title") },
                singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("eventTitle"))
            if (!viewModel.isNew) com.alondra1.app.features.tags.TagSection(com.alondra1.app.domain.TagRules.EVENT, viewModel.id)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    ListItem(headlineContent = { Text("All day") }, trailingContent = { AppSwitch(checked = viewModel.allDay, onCheckedChange = null) },
                        modifier = Modifier.testTag("allDay").toggleable(viewModel.allDay, role = Role.Switch) { viewModel.allDay = it; viewModel.error = null })
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text("Starts") },
                        trailingContent = {
                            Row {
                                TextButton(onClick = { pick = "startDate" }) { Text(Format.relativeDate(viewModel.startDate, today)) }
                                if (!viewModel.allDay) TextButton(onClick = { pick = "startTime" }) { Text(Format.time(viewModel.startTime, is24)) }
                            }
                        },
                    )
                    ListItem(
                        headlineContent = { Text("Ends") },
                        trailingContent = {
                            Row {
                                TextButton(onClick = { pick = "endDate" }, modifier = Modifier.testTag("endDate")) { Text(Format.relativeDate(viewModel.endDate, today)) }
                                if (!viewModel.allDay) TextButton(onClick = { pick = "endTime" }) { Text(Format.time(viewModel.endTime, is24)) }
                            }
                        },
                    )
                    HorizontalDivider()
                    ListItem(headlineContent = { Text("Time zone") }, supportingContent = {
                        Text(if (viewModel.allDay) "All-day events keep their dates in every time zone" else viewModel.zone.id)
                    })
                    HorizontalDivider()
                    Box {
                        ListItem(headlineContent = { Text("Reminder") },
                            supportingContent = { Text(REMINDER_CHOICES.first { it.first == viewModel.reminderMinutes }.second + if (viewModel.allDay && viewModel.reminderMinutes != null) " (from 9:00 on the start day)" else "") },
                            modifier = Modifier.clickable { reminderMenu = true })
                        DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                            REMINDER_CHOICES.forEach { (minutes, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { viewModel.reminderMinutes = minutes; reminderMenu = false })
                            }
                        }
                    }
                }
            }
            viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("eventError")) }
            OutlinedTextField(value = viewModel.description, onValueChange = { viewModel.description = it }, label = { Text("Description") }, minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            Text("Events are stored on this device only. Hey Genda does not read or change your phone's system calendar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        }
    }
    when (pick) {
        "startDate" -> DatePickerDialogFor(viewModel.startDate, { pick = null }, { viewModel.moveStart(date = it) }, "Start date")
        "endDate" -> DatePickerDialogFor(viewModel.endDate, { pick = null }, { viewModel.endDate = it; viewModel.error = null }, "End date")
        "startTime" -> TimePickerDialogFor(viewModel.startTime, { pick = null }, { viewModel.moveStart(time = it) })
        "endTime" -> TimePickerDialogFor(viewModel.endTime, { pick = null }, { viewModel.endTime = it; viewModel.error = null })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete event?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch(Dispatchers.Main) { val snap = viewModel.delete(); onClose(); if (snap != null) snackbar.showUndo("Event deleted") { viewModel.restore(snap) } }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** The person's font size is large (above 130 %): headers put their title on its own line. */
@Composable
private fun largeFont(): Boolean = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
