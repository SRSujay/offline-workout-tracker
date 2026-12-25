package com.example.workouts.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.data.Exercise
import com.example.workouts.data.LoadKind
import com.example.workouts.data.SetEntry
import com.example.workouts.domain.SetNotes
import com.example.workouts.ui.app
import com.example.workouts.ui.components.BrightPill
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.FloatingBar
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.GlassTextButton
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.components.SetPill
import com.example.workouts.ui.components.SetPillState
import com.example.workouts.ui.components.TrashZone
import com.example.workouts.ui.components.dragToTrash
import com.example.workouts.ui.components.rememberTrashState
import com.example.workouts.ui.components.relativeDay
import com.example.workouts.ui.components.setLabel
import com.example.workouts.ui.components.weight
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass
import com.example.workouts.ui.theme.well

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionScreen(groupId: Long, date: Long?, exerciseId: Long?, onBack: () -> Unit, onDone: () -> Unit, onHistory: (Long) -> Unit) {
    val application = app()
    val vm: SessionViewModel = viewModel(key = "session-$groupId-${date ?: 0}") { SessionViewModel(application.repository, application.autoBackup, groupId, date, exerciseId) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    var showOptions by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<SetEntry?>(null) }
    val trash = rememberTrashState()

    LitSurface(ui.light) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 130.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                Row(
                    Modifier.height(34.dp).glass(17.dp, p).padding(start = 14.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val dayTag = ui.session?.date?.takeIf { it != java.time.LocalDate.now().toEpochDay() }?.let { " · " + com.example.workouts.ui.components.shortDay(it) } ?: ""
                    Text((ui.groupName + dayTag).uppercase(), style = MaterialTheme.typography.labelMedium, color = p.text, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        val bars = ui.totalCount.coerceIn(0, 8)
                        val lit = if (ui.totalCount == 0) 0 else (ui.doneCount * bars) / ui.totalCount
                        repeat(bars) { i ->
                            Box(Modifier.width(10.dp).height(4.dp).background(if (i < lit) p.text else p.text.copy(alpha = 0.25f), CircleShape))
                        }
                    }
                }
                GlassTextButton("Done", onClick = { vm.finish(onDone) })
            }

            val cur = ui.current
            val set = ui.editingSet
            Spacer(Modifier.height(44.dp))
            if (cur == null) {
                Text("Nothing here yet.", style = MaterialTheme.typography.displaySmall, color = p.text)
                Spacer(Modifier.height(8.dp))
                Text("Add an exercise to start.", style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
            } else {
                val kind = cur.exercise.loadKind
                val setNumber = (set?.setIndex ?: (cur.sets.size - 1)) + 1
                Eyebrow(
                    when {
                        set != null && set.done -> "Set $setNumber of ${cur.sets.size} · logged"
                        ui.allDone -> "All sets done"
                        else -> "Set $setNumber of ${cur.sets.size}"
                    },
                    color = ui.light.tint,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    cur.exercise.name,
                    style = MaterialTheme.typography.displaySmall,
                    color = p.text,
                    modifier = Modifier.clickable { showOptions = true },
                )
                Spacer(Modifier.height(6.dp))
                val prevText = cur.previous.takeIf { it.isNotEmpty() }?.let { prev ->
                    val match = set?.let { s -> prev.getOrNull(s.setIndex) }
                    (match?.let { "Last time ${setLabel(kind, it.weightLb, it.reps)}" } ?: "Last time ${prev.joinToString(" · ") { setLabel(kind, it.weightLb, it.reps) }}") +
                        (match?.note?.let { SetNotes.display(it) }?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                } ?: "First time. Find your numbers."
                // Tap the line for every earlier week, with what each set felt like.
                Row(
                    Modifier.then(if (cur.previous.isNotEmpty()) Modifier.clickable { showHistory = true } else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(prevText, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, modifier = Modifier.weight(1f, fill = false))
                    if (cur.previous.isNotEmpty()) {
                        Icon(Icons.Outlined.KeyboardArrowRight, contentDescription = "Every week", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.height(26.dp))
                if (set != null) {
                    NumberBlock(vm, set, kind, onUnit = { showOptions = true })
                    Spacer(Modifier.height(12.dp))
                    FeelRow(
                        set = set, accent = ui.light.tint,
                        onFeel = { vm.setFeel(set, it) }, onDrop = { vm.toggleDrop(set) }, onNote = { noteFor = set },
                    )
                    if (set.done) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Changes save as you type. Unlog this set",
                            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { vm.undoSet(set) }.padding(6.dp),
                        )
                    }
                } else {
                    GlassPanel(radius = 36.dp, padding = 24.dp) {
                        Text("Every set logged.", style = MaterialTheme.typography.titleLarge, color = p.text)
                        Spacer(Modifier.height(4.dp))
                        Text("Add one more, or tap Done.", style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
                    }
                }

                Spacer(Modifier.height(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cur.sets.forEach { s ->
                        key(s.id) {
                            val label = setLabel(kind, s.weightLb, s.reps)
                            val editing = s.id == set?.id
                            Box(Modifier.dragToTrash(s.id, enabled = true, state = trash) { pointer -> trash.hit(pointer).also { if (it) vm.deleteSet(s) } }) {
                                when {
                                    s.done -> SetPill(label, SetPillState.DONE, ui.light.tint, selected = editing) { vm.selectSet(s) }
                                    editing -> SetPill(label, SetPillState.CURRENT, ui.light.tint)
                                    else -> SetPill(label, SetPillState.PENDING, ui.light.tint) { vm.selectSet(s) }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.size(44.dp).glass(22.dp, p).clickable { vm.addSet(cur) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Add, contentDescription = "Add a set", tint = p.textSecondary, modifier = Modifier.size(18.dp)) }
                }

                ui.next?.let { nx ->
                    Spacer(Modifier.height(22.dp))
                    GlassPanel(radius = 24.dp, padding = 0.dp) {
                        Row(
                            Modifier.fillMaxWidth().height(64.dp).clickable { vm.focusExercise(nx.exercise.id) }.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Eyebrow("Up next")
                                Text(nx.exercise.name, style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                nx.previous.takeIf { it.isNotEmpty() }?.let { prev -> prev.take(3).joinToString(" · ") { setLabel(nx.exercise.loadKind, it.weightLb, it.reps) } + if (prev.size > 3) " …" else "" } ?: "new",
                                style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1,
                            )
                        }
                    }
                }
                // Every other exercise of the day, so nothing on the day is ever out of reach.
                val others = ui.exercises.filterIndexed { i, st -> i != ui.currentIndex && st.exercise.id != ui.next?.exercise?.id }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    GlassPanel(radius = 24.dp, padding = 0.dp) {
                        others.forEachIndexed { i, st ->
                            if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                            val logged = st.sets.count { it.done }
                            Row(
                                Modifier.fillMaxWidth().height(56.dp).clickable { vm.focusExercise(st.exercise.id) }.padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(st.exercise.name, style = MaterialTheme.typography.titleMedium, color = p.textSecondary, maxLines = 1, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    when {
                                        logged == 0 -> "not logged"
                                        logged < st.sets.size -> "$logged of ${st.sets.size} logged"
                                        else -> st.sets.take(4).joinToString(" · ") { setLabel(st.exercise.loadKind, it.weightLb, it.reps) }
                                    },
                                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "+ exercise",
                style = MaterialTheme.typography.bodyMedium,
                color = p.textSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally).clickable { showAdd = true }.padding(8.dp),
            )
            ui.session?.note?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text("Note: $it", style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }

        FloatingBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp)) {
            if (trash.drag != null) {
                TrashZone(trash, "Drop here to delete the set")
                return@FloatingBar
            }
            Box(Modifier.size(48.dp).clickable { showNote = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Edit, contentDescription = "Note for next time", tint = p.text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            val set = ui.editingSet
            val cur = ui.current
            if (set != null && cur != null && set.done) {
                BrightPill("Save", onClick = { vm.clearSelection() }, modifier = Modifier.weight(1f), glow = ui.light.primary)
            } else if (set != null && cur != null) {
                BrightPill(
                    "Log set ${set.setIndex + 1}",
                    onClick = { vm.logSet(set) },
                    modifier = Modifier.weight(1f),
                    glow = ui.light.primary,
                    // Reps make a set; the load may be 0 (a body-weight pull-up on an exercise usually done weighted).
                    enabled = set.reps > 0,
                )
            } else {
                BrightPill("Finish", onClick = { vm.finish(onDone) }, modifier = Modifier.weight(1f), glow = ui.light.primary)
            }
        }
    }

    if (showNote) {
        NoteDialog(
            title = "Note for next time", initial = ui.session?.note.orEmpty(), placeholder = "Do the same, pull down was hard…",
            onDismiss = { showNote = false }, onSave = { vm.setSessionNote(it); showNote = false },
        )
    }
    noteFor?.let { target ->
        NoteDialog(
            title = "Note on set ${target.setIndex + 1}",
            initial = SetNotes.parse(ui.current?.sets?.firstOrNull { it.id == target.id }?.note ?: target.note).text,
            placeholder = "Left side gave out first…",
            onDismiss = { noteFor = null },
            onSave = { vm.setSetText(target, it); noteFor = null },
        )
    }
    if (showHistory && ui.current != null) {
        val ex = ui.current!!.exercise
        HistorySheet(
            exercise = ex, excludeSession = ui.session?.id,
            accent = ui.light.tint,
            onDismiss = { showHistory = false },
            onProgress = { showHistory = false; onHistory(ex.id) },
        )
    }
    if (showAdd) {
        AddExerciseSheet(
            catalog = ui.catalog.filter { c -> ui.exercises.none { it.exercise.id == c.id } },
            accent = ui.light.tint,
            onDismiss = { showAdd = false },
            onPick = { vm.addExercise(it); showAdd = false },
        )
    }
    val cur = ui.current
    if (showOptions && cur != null) {
        ExerciseOptionsSheet(
            state = cur, groupName = ui.groupName, catalog = ui.catalog, accent = ui.light.tint,
            onDismiss = { showOptions = false },
            onRename = { vm.rename(cur.exercise, it) },
            onLoadKind = { vm.setLoadKind(cur.exercise, it) },
            onReplace = { vm.replace(cur.exercise, it); showOptions = false },
            onDay = ui.exercises.map { it.exercise.id }.toSet(),
            onHistory = { showOptions = false; onHistory(cur.exercise.id) },
            onRemove = { vm.removeFromToday(cur.exercise); showOptions = false },
        )
    }
}

/**
 * What the set felt like, as a quiet line of words under the numbers: easy · hard · drop set · + note.
 * The chosen words light up in the day's tint; nothing else is drawn, so the screen stays empty.
 */
@Composable
private fun FeelRow(set: SetEntry, accent: androidx.compose.ui.graphics.Color, onFeel: (SetNotes.Feel?) -> Unit, onDrop: () -> Unit, onNote: () -> Unit) {
    val n = SetNotes.parse(set.note)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeelWord("easy", n.feel == SetNotes.Feel.EASY, accent) { onFeel(if (n.feel == SetNotes.Feel.EASY) null else SetNotes.Feel.EASY) }
        FeelWord("hard", n.feel == SetNotes.Feel.HARD, accent) { onFeel(if (n.feel == SetNotes.Feel.HARD) null else SetNotes.Feel.HARD) }
        FeelWord("drop set", n.drop, accent, onClick = onDrop)
        FeelWord(n.text.ifBlank { "+ note" }, n.text.isNotBlank(), accent, modifier = Modifier.weight(1f, fill = false), onClick = onNote)
    }
}

@Composable
private fun FeelWord(label: String, on: Boolean, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier
            .height(32.dp)
            .background(if (on) accent.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
            .then(if (on) Modifier.border(1.dp, accent.copy(alpha = 0.7f), CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            color = if (on) p.text else p.textSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoteDialog(title: String, initial: String, placeholder: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it.take(500) }, placeholder = { Text(placeholder) }, modifier = Modifier.fillMaxWidth(), minLines = 2) },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "This week", "Last week", "3 weeks ago" by calendar week (Monday start). */
private fun weeksAgo(epochDay: Long, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    fun monday(d: java.time.LocalDate) = d.minusDays((d.dayOfWeek.value - 1).toLong())
    val w = java.time.temporal.ChronoUnit.WEEKS.between(monday(java.time.LocalDate.ofEpochDay(epochDay)), monday(today))
    return when { w <= 0L -> "This week"; w == 1L -> "Last week"; else -> "$w weeks ago" }
}

/** Every earlier session of this exercise, newest first, with what each set felt like and the note left that day. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(exercise: Exercise, excludeSession: Long?, accent: androidx.compose.ui.graphics.Color, onDismiss: () -> Unit, onProgress: () -> Unit) {
    val p = LocalPalette.current
    val repo = app().repository
    val rows by remember(exercise.id) { repo.observeHistory(exercise.id) }.collectAsStateWithLifecycle(emptyList())
    val days = rows.filter { it.sessionId != excludeSession }.groupBy { it.sessionId }.values
        .map { s -> Triple(s.first().date, s.sortedBy { it.setIndex }, s.first().sessionNote) }
        .sortedByDescending { it.first }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (p.dark) androidx.compose.ui.graphics.Color(0xFF15151A) else androidx.compose.ui.graphics.Color.White,
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 4.dp).background(p.textFaint, CircleShape)) },
    ) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text(exercise.name, style = MaterialTheme.typography.titleLarge, color = p.text)
            Text(
                if (days.isEmpty()) "No earlier sessions." else "${days.size} earlier sessions, newest first.",
                style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            days.forEach { (date, sets, note) ->
                Hairline()
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(com.example.workouts.ui.components.fullDay(date), style = MaterialTheme.typography.titleMedium, color = p.text)
                        Text(weeksAgo(date), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    Spacer(Modifier.height(4.dp))
                    com.example.workouts.ui.progress.SetsLine(sets, exercise.loadKind)
                    if (note.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(note, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, fontStyle = FontStyle.Italic)
                    }
                }
            }
            if (days.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Progress chart",
                    style = MaterialTheme.typography.titleMedium, color = accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onProgress).padding(8.dp),
                )
            }
        }
    }
}

@Composable
private fun NumberBlock(vm: SessionViewModel, set: SetEntry, kind: String, onUnit: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(236.dp).glass(36.dp, p).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxSize().well(28.dp, p),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            // The unit is the switch: tap "Pounds" to make this a machine-level or body-weight exercise.
            Row(
                Modifier.clickable(onClick = onUnit).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Eyebrow(if (kind == LoadKind.LEVEL) "Level" else if (kind == LoadKind.BODYWEIGHT) "Body weight" else "Pounds")
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Change how this is measured", tint = p.textSecondary, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(4.dp))
            if (kind == LoadKind.BODYWEIGHT) {
                Text("BW", style = MaterialTheme.typography.displayMedium, color = p.text)
                Spacer(Modifier.height(16.dp))
            } else {
                // What is typed is the truth while typing; the stored value only replaces it when
                // it changes to something we did not type ourselves (− / +). Resetting on every
                // round trip wiped the first digit and put the cursor at the front ("40" became "04").
                var text by remember(set.id) { mutableStateOf(vm.loadText(set)) }
                fun num(s: String) = s.replace(',', '.').toDoubleOrNull() ?: 0.0
                var typed by remember(set.id) { mutableStateOf(num(text)) }
                val stored = vm.loadText(set)
                LaunchedEffect(stored) { if (num(stored) != typed) { text = stored; typed = num(stored) } }
                // Only what will be stored is accepted, so the screen never shows a number the log
                // does not have: up to four digits, one decimal place (plates come in halves).
                fun ok(t: String) = Regex("""\d{0,4}([.,]\d?)?""").matches(t)
                BigNumberField(text, { t -> if (ok(t)) { text = t; typed = num(t); vm.setWeightText(set, t) } }, KeyboardType.Decimal)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallGlassButton("−") { vm.adjustWeight(set, kind, -1) }
                    SmallGlassButton("+") { vm.adjustWeight(set, kind, +1) }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxSize().well(28.dp, p),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Eyebrow("Reps")
            Spacer(Modifier.height(8.dp))
            var text by remember(set.id) { mutableStateOf(vm.repsText(set)) }
            var typed by remember(set.id) { mutableStateOf(text.toIntOrNull() ?: 0) }
            val stored = vm.repsText(set)
            LaunchedEffect(stored) { if ((stored.toIntOrNull() ?: 0) != typed) { text = stored; typed = stored.toIntOrNull() ?: 0 } }
            BigNumberField(text, { t -> if (t.length <= 3 && t.all { it.isDigit() }) { text = t; typed = t.toIntOrNull() ?: 0; vm.setRepsText(set, t) } }, KeyboardType.Number)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallGlassButton("−") { vm.adjustReps(set, -1) }
                SmallGlassButton("+") { vm.adjustReps(set, +1) }
            }
        }
    }
}

/**
 * The big number. Owns the cursor: when the text is set from outside (− / +, or a new set), the
 * cursor goes to the end, so the next digit typed always lands on the right ("5" then "0" is 50).
 */
@Composable
private fun BigNumberField(value: String, onChange: (String) -> Unit, type: KeyboardType) {
    val p = LocalPalette.current
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = field,
        onValueChange = { v -> if (v.text == field.text) field = v else onChange(v.text).also { field = v } },
        singleLine = true,
        textStyle = MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp, lineHeight = 80.sp, textAlign = TextAlign.Center, color = p.text),
        keyboardOptions = KeyboardOptions(keyboardType = type),
        cursorBrush = SolidColor(p.text),
        modifier = Modifier.width(130.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center) {
                if (value.isEmpty()) Text("0", style = MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp), color = p.textFaint)
                inner()
            }
        },
    )
}

@Composable
private fun SmallGlassButton(label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(width = 44.dp, height = 36.dp).glass(18.dp, p).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleLarge, color = p.text) }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "+ exercise": everything this muscle has done before (not already on today), or a new name. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AddExerciseSheet(
    catalog: List<com.example.workouts.data.ExerciseSummary>,
    accent: androidx.compose.ui.graphics.Color,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (p.dark) androidx.compose.ui.graphics.Color(0xFF15151A) else androidx.compose.ui.graphics.Color.White,
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 4.dp).background(p.textFaint, CircleShape)) },
    ) {
        Column(Modifier.padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Text("Add an exercise", style = MaterialTheme.typography.titleLarge, color = p.text)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(60) }, singleLine = true,
                placeholder = { Text("New exercise name") }, modifier = Modifier.fillMaxWidth(),
            )
            val q = query.trim()
            val matches = catalog.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            if (q.isNotEmpty() && catalog.none { it.name.equals(q, ignoreCase = true) }) {
                Row(Modifier.fillMaxWidth().height(50.dp).clickable { onPick(q) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Create \"$q\"", style = MaterialTheme.typography.titleMedium, color = accent)
                }
            }
            if (matches.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Eyebrow(if (q.isEmpty()) "Done before" else "Matches")
                Spacer(Modifier.height(4.dp))
            }
            matches.forEach { e ->
                Hairline()
                Row(
                    Modifier.fillMaxWidth().height(50.dp).clickable { onPick(e.name) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium, color = p.text)
                    Text(
                        e.lastDate?.let { "${e.sessions}× · last ${relativeDay(it).lowercase()}" } ?: "never done",
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseOptionsSheet(
    state: ExerciseState,
    groupName: String,
    catalog: List<com.example.workouts.data.ExerciseSummary>,
    accent: androidx.compose.ui.graphics.Color,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onLoadKind: (String) -> Unit,
    onReplace: (String) -> Unit,
    onHistory: () -> Unit,
    onRemove: () -> Unit,
    /** Exercises already on the day: not offered as a swap, you cannot swap one for itself or its neighbour. */
    onDay: Set<Long> = emptySet(),
) {
    val p = LocalPalette.current
    var renaming by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (p.dark) androidx.compose.ui.graphics.Color(0xFF15151A) else androidx.compose.ui.graphics.Color.White,
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 4.dp).background(p.textFaint, CircleShape)) },
    ) {
        Column(Modifier.padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 32.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(state.exercise.name, style = MaterialTheme.typography.titleLarge, color = p.text)
                    Text(
                        catalog.firstOrNull { it.id == state.exercise.id }?.let { com.example.workouts.ui.components.sessions(it.sessions) + (it.lastDate?.let { d -> " · last ${relativeDay(d).lowercase()}" } ?: "") } ?: "",
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                    )
                }
                GlassIconButton(Icons.Outlined.Edit, "Rename", onClick = { renaming = true })
            }

            Spacer(Modifier.height(22.dp))
            Eyebrow("Measured in")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().glass(14.dp, p).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(LoadKind.LB to "Pounds", LoadKind.LEVEL to "Machine level", LoadKind.BODYWEIGHT to "Body weight").forEach { (k, label) ->
                    val selected = state.exercise.loadKind == k
                    Box(
                        Modifier.weight(1f).height(38.dp).background(if (selected) p.pill else androidx.compose.ui.graphics.Color.Transparent, CircleShape).clickable { onLoadKind(k) },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = MaterialTheme.typography.bodySmall, color = if (selected) p.onPill else p.text) }
                }
            }

            Spacer(Modifier.height(22.dp))
            Eyebrow("Swap for")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(60) }, singleLine = true,
                placeholder = { Text("Find or add an exercise") }, modifier = Modifier.fillMaxWidth(),
            )
            val q = query.trim()
            val matches = catalog.filter { it.id !in onDay && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
            if (q.isNotEmpty() && matches.none { it.name.equals(q, ignoreCase = true) }) {
                Row(Modifier.fillMaxWidth().height(50.dp).clickable { onReplace(q) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Create \"$q\"", style = MaterialTheme.typography.titleMedium, color = accent)
                }
            }
            matches.take(8).forEach { e ->
                Hairline()
                Row(
                    Modifier.fillMaxWidth().height(50.dp).clickable { onReplace(e.name) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium, color = p.text)
                    Text(e.lastDate?.let { relativeDay(it) } ?: "new", style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                }
            }

            Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("History", style = MaterialTheme.typography.titleMedium, color = p.text, modifier = Modifier.clickable(onClick = onHistory).padding(8.dp))
                Text("Remove from $groupName", style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color(0xFFFF6B5B), modifier = Modifier.clickable(onClick = onRemove).padding(8.dp))
            }
            Text(
                (if (state.sets.any { it.done }) "Today's logged sets stay. " else "Off today's list. ") + "It leaves the $groupName plan for next time; history stays, and + exercise brings it back.",
                style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
    if (renaming) {
        NameDialog("Rename", state.exercise.name, "Save", onDismiss = { renaming = false }) { onRename(it); renaming = false }
    }
}
