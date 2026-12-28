package com.example.gym.ui

import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.runtime.key
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gym.data.Flag
import com.example.gym.data.WeightConfig
import com.example.gym.data.WeightMode
import com.example.gym.data.WeightRoundMode
import com.example.gym.data.seed.Exporter
import com.example.gym.currentDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TreeScreen(
    onOpenHistory: (Long) -> Unit,
    onOpenBodyWeight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: TreeViewModel = viewModel()
    val tree by vm.tree.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val showArchived = vm.showArchived
    val edit = vm.edit

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as com.example.gym.LiftLogApp

    val pickJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (text != null) vm.offerImport(text)
            }
        }
    }

    val saveJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val jsonText = Exporter.export(app.database)
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(jsonText) }
                            ?: error("Could not open file for writing")
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(if (saved) "Saved to Files" else "Couldn't save the file")
            }
        }
    }

    val importResult = vm.importResult
    LaunchedEffect(importResult) {
        if (importResult == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(importResult)
        vm.clearImportResult()
    }

    // The day can change while the app is in the background.
    var today by remember { mutableStateOf(currentDate()) }
    LifecycleResumeEffect(Unit) {
        today = currentDate()
        onPauseOrDispose { }
    }
    val due = remember(tree, today, vm.hiddenDue) { dueMuscles(tree, today, vm.hiddenDue) }

    val hiddenDueNotice = vm.hiddenDueNotice
    var lastHiddenDue by remember { mutableStateOf<TreeViewModel.HiddenDueNotice?>(null) }
    SideEffect { if (hiddenDueNotice != null) lastHiddenDue = hiddenDueNotice } // to animate out
    LaunchedEffect(hiddenDueNotice) {
        if (hiddenDueNotice != null) {
            delay(6_000)
            vm.clearHiddenDueNotice()
        }
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = vm.savedScrollIndex,
        initialFirstVisibleItemScrollOffset = vm.savedScrollOffset,
    )
    // Opening Progress leaves this screen, so remember where the list was (as History does).
    fun openProgress(node: ProgressNode) {
        vm.saveScrollPosition(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        vm.openProgress(node)
        onOpenProgress()
    }

    val pinnedIdsMap = remember(tree, vm.collapsedMuscleGroups, vm.collapsedAreas, showArchived) {
        buildPinnedIdsMap(tree, vm.collapsedMuscleGroups, vm.collapsedAreas, showArchived)
    }
    // Heights of each header level, measured from the real rows and the pinned bars (they're the
    // same composables, so the same size). Feed the sticky-stack math in computePinnedStack.
    var catHeightPx by remember { mutableIntStateOf(0) }
    var groupHeightPx by remember { mutableIntStateOf(0) }
    var areaHeightPx by remember { mutableIntStateOf(0) }
    val pinned by remember(pinnedIdsMap) {
        derivedStateOf {
            computePinnedStack(
                items = listState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                    (info.key as? String)?.let { VisibleItem(it, info.offset) }
                },
                idsOf = { key -> pinnedIdsMap[key] },
                catH = catHeightPx,
                groupH = groupHeightPx,
                areaH = areaHeightPx,
            )
        }
    }
    val pinnedCategory = pinned?.let { p -> tree.categories.find { it.id == p.categoryId } }
    val pinnedGroup = pinned?.muscleGroupId?.let { mgId ->
        pinnedCategory?.muscleGroups?.find { it.id == mgId }
    }
    val pinnedArea = pinned?.areaId?.let { aId -> pinnedGroup?.areas?.find { it.id == aId } }

    // Scrolling the page dismisses a pending edit — so an accidental tap on a value/date is
    // easily shrugged off by just scrolling on. Keyed on an actual touch-drag (not plain
    // `isScrollInProgress`): opening the numeric keypad for manual entry focuses a text field,
    // and the keyboard appearing makes the list auto-scroll that field into view — which also
    // flips `isScrollInProgress` to true even though the user never touched the list, cancelling
    // the edit out from under them the moment they tried to type a value.
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(listState) {
        snapshotFlow { isDragged }.collect { dragging ->
            if (dragging && vm.edit != null) vm.cancelEdit()
        }
    }

    // Surface reversible actions (archive / delete row) as an Undo snackbar.
    val undo = vm.undoRequest
    LaunchedEffect(undo) {
        if (undo == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = undo.message,
            actionLabel = "Undo",
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) vm.performUndo() else vm.clearUndo()
    }

    // Plain messages with nothing to undo (e.g. "guess all" found no patterns).
    val notice = vm.notice
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        vm.clearNotice()
    }

    // The weight-increment suggestion is a banner rather than a snackbar: it stays until it's
    // applied or dismissed instead of timing out (or waiting its turn behind the Undo snackbar).
    val suggestion = vm.weightSuggestion
    var lastSuggestion by remember { mutableStateOf<TreeViewModel.WeightSuggestion?>(null) }
    SideEffect { if (suggestion != null) lastSuggestion = suggestion } // so the banner can animate out
    val bannerSuggestion = suggestion ?: lastSuggestion

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // One tray at the bottom edge. The suggestion banner is the bottom-most card and stays put;
        // short-lived snackbars (Undo, notices) appear above it, so nothing already on screen gets
        // pushed around when one arrives or leaves. Both share the same card styling.
        snackbarHost = {
            Column {
                SwipeDismissSnackbarHost(snackbarHostState)
                AnimatedVisibility(
                    visible = hiddenDueNotice != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    (hiddenDueNotice ?: lastHiddenDue)?.let {
                        HiddenDueBanner(it, onUntilTrained = vm::hideDueUntilTrained, onUndo = vm::undoHideDue)
                    }
                }
                AnimatedVisibility(
                    visible = suggestion != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    bannerSuggestion?.let {
                        WeightSuggestionBanner(
                            message = it.message,
                            onApply = vm::applyWeightSuggestion,
                            onDismiss = vm::clearWeightSuggestion,
                        )
                    }
                }
            }
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .imePadding()
                // Tap anywhere not consumed by an edit control → cancel the pending edit.
                .pointerInput(edit != null) {
                    if (edit != null) detectTapGestures { vm.cancelEdit() }
                },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(
                    showArchived = showArchived,
                    onToggleArchived = vm::updateShowArchived,
                    onExport = { scope.launch { shareExport(context, app) } },
                    onSaveToFiles = { saveJson.launch("liftlog-export-${currentDate()}.json") },
                    onGuessAll = vm::guessAllWeightIncrements,
                    onImport = { pickJson.launch(arrayOf("application/json", "text/plain")) },
                    onAddCategory = vm::promptAddCategory,
                    onBodyWeight = onOpenBodyWeight,
                    onCollapseAll = vm::toggleCollapseAllMuscleGroups,
                    onOpenSettings = onOpenSettings,
                    onOpenProgress = { openProgress(ProgressNode.OVERALL) },
                )

                // Clipped so a sticky bar being pushed up past the top edge disappears there
                // instead of drawing over the top bar.
                Box(modifier = Modifier.weight(1f).clipToBounds()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // Extra bottom space so the last row can be scrolled up away from the very
                    // bottom edge — otherwise there's nowhere comfortable to see/reach its inline
                    // wheel editor once it opens.
                    contentPadding = PaddingValues(bottom = 260.dp),
                ) {
                    if (due.isNotEmpty()) {
                        item(key = "due") { DueLabel() }
                        itemsIndexed(due, key = { _, it -> "D${it.areaId}" }) { index, item ->
                            DueRow(
                                due = item,
                                first = index == 0,
                                last = index == due.lastIndex,
                                edit = edit?.takeIf { it.fromDue && it.setRowId == item.row.id },
                                onTap = {
                                    val row = item.row
                                    vm.openWheels(row.id, row.reps, row.weight, row.extraKg, fromDue = true)
                                },
                                onSwiped = { vm.hideDueToday(item) },
                                vm = vm,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    for (category in tree.categories) {
                        item(key = categoryKey(category.id)) {
                            CategoryHeader(
                                modifier = Modifier.onGloballyPositioned { catHeightPx = it.size.height },
                                name = category.name,
                                date = category.lastPerformed,
                                trend = progress.categories[category.id],
                                onOpenProgress = { openProgress(ProgressNode(ProgressLevel.CATEGORY, category.id)) },
                                onAddMuscleGroup = { vm.promptAddMuscleGroup(category.id) },
                                menuExpanded = vm.menuForCategory == category.id,
                                onLongPress = { vm.openCategoryMenu(category.id) },
                                onDismissMenu = vm::closeCategoryMenu,
                                onRename = {
                                    vm.showDialog(TreeViewModel.RowDialog.RenameCategory(category.id, category.name))
                                },
                                onDelete = { vm.askDeleteCategory(category.id, category.name) },
                                onMoveUp = { vm.moveCategory(category.id, -1) },
                                onMoveDown = { vm.moveCategory(category.id, 1) },
                            )
                        }
                        category.muscleGroups.forEach { group ->
                            val groupCollapsed = group.id in vm.collapsedMuscleGroups
                            item(key = muscleGroupKey(group.id)) {
                                MuscleGroupHeader(
                                    modifier = Modifier.onGloballyPositioned { groupHeightPx = it.size.height },
                                    endsCategory = groupCollapsed && group.id == category.muscleGroups.last().id,
                                    name = group.name,
                                    date = group.lastPerformed,
                                    trend = progress.muscleGroups[group.id],
                                    onOpenProgress = { openProgress(ProgressNode(ProgressLevel.MUSCLE_GROUP, group.id)) },
                                    collapsed = groupCollapsed,
                                    onToggle = { vm.toggleMuscleGroup(group.id) },
                                    onAddArea = { vm.promptAddArea(group.id) },
                                    menuExpanded = vm.menuForMuscleGroup == group.id,
                                    onLongPress = { vm.openMuscleGroupMenu(group.id) },
                                    onDismissMenu = vm::closeMuscleGroupMenu,
                                    onRename = {
                                        vm.showDialog(TreeViewModel.RowDialog.RenameMuscleGroup(group.id, group.name))
                                    },
                                    onDelete = { vm.askDeleteMuscleGroup(group.id, group.name) },
                                    onMoveUp = { vm.moveMuscleGroup(group.id, -1) },
                                    onMoveDown = { vm.moveMuscleGroup(group.id, 1) },
                                    onCollapseAllAreas = { vm.collapseAllAreasInGroup(group.id) },
                                )
                            }
                        if (!groupCollapsed) {
                        for (area in group.areas) {
                            val areaCollapsed = area.id in vm.collapsedAreas
                            item(key = areaKey(area.id)) {
                                AreaHeader(
                                    modifier = Modifier.onGloballyPositioned { areaHeightPx = it.size.height },
                                    name = area.name,
                                    date = area.lastPerformed,
                                    trend = progress.areas[area.id],
                                    onOpenProgress = { openProgress(ProgressNode(ProgressLevel.AREA, area.id)) },
                                    collapsed = areaCollapsed,
                                    onToggle = { vm.toggleArea(area.id) },
                                    onAddExercise = { vm.promptAddExercise(area.id) },
                                    menuExpanded = vm.menuForArea == area.id,
                                    onLongPress = { vm.openAreaMenu(area.id) },
                                    onDismissMenu = vm::closeAreaMenu,
                                    onRename = {
                                        vm.showDialog(TreeViewModel.RowDialog.RenameArea(area.id, area.name))
                                    },
                                    onDelete = { vm.askDeleteArea(area.id, area.name) },
                                    onMoveUp = { vm.moveArea(area.id, -1) },
                                    onMoveDown = { vm.moveArea(area.id, 1) },
                                )
                            }
                            if (!areaCollapsed) {
                            val (current, old) = foldOld(area.exercises.filter { showArchived || !it.archived }, today)
                            fun exerciseRows(exercise: ExerciseUi) {
                                val rows = exercise.setRows
                                // An exercise with no visible rows still shows its name.
                                if (rows.isEmpty()) {
                                    item(key = exerciseKey(exercise.id)) {
                                        ExerciseHeader(exercise.name, exercise.lastPerformed)
                                    }
                                }
                                itemsIndexed(rows, key = { _, it -> "S${it.id}" }) { index, row ->
                                    Box(Modifier.padding(horizontal = CARD_MARGIN)) {
                                        SetRowLine(
                                            // Name shows on the first row only; the rest wrap.
                                            exerciseName = if (index == 0) exercise.name else null,
                                            weightConfig = exercise.weightConfig,
                                            row = row,
                                            edit = edit?.takeIf { it.setRowId == row.id && !it.fromDue },
                                            showAddOn = exercise.addOnWeight,
                                            onValueTap = { vm.openWheels(row.id, row.reps, row.weight, row.extraKg) },
                                            onDateTap = { vm.armDate(row.id, row.reps, row.weight, row.extraKg) },
                                            onFlagTap = { vm.cycleFlag(row.id, row.flag) },
                                            onConfirm = vm::confirm,
                                            onCancel = vm::cancelEdit,
                                            onRepsSelected = vm::setPendingReps,
                                            onWeightSelected = vm::setPendingWeight,
                                            onExtraSelected = vm::setPendingExtra,
                                            onHistory = {
                                                vm.saveScrollPosition(
                                                    listState.firstVisibleItemIndex,
                                                    listState.firstVisibleItemScrollOffset,
                                                )
                                                vm.cancelEdit()
                                                onOpenHistory(exercise.id)
                                            },
                                            onNoteTap = {
                                                vm.showDialog(TreeViewModel.RowDialog.EditNote(row.id, row.note))
                                            },
                                            onNoteDelete = { vm.deleteNote(row.id, row.note) },
                                            onLongPress = { vm.openMenu(row.id) },
                                            trend = if (index == 0) progress.exercises[exercise.id] else null,
                                        )
                                        RowMenu(
                                            expanded = vm.menuForSetRow == row.id,
                                            archived = exercise.archived,
                                            isFirstRow = index == 0,
                                            rowCount = rows.size,
                                            addOnWeight = exercise.addOnWeight,
                                            bodyweightBase = exercise.bodyweightBase,
                                            onDismiss = vm::closeMenu,
                                            onEditNote = {
                                                vm.showDialog(TreeViewModel.RowDialog.EditNote(row.id, row.note))
                                            },
                                            onRename = {
                                                vm.showDialog(TreeViewModel.RowDialog.Rename(exercise.id, exercise.name))
                                            },
                                            onAddSetRow = { vm.addSetRow(row.id) },
                                            onArchive = { vm.archive(exercise.id) },
                                            onResurrect = { vm.resurrect(exercise.id) },
                                            onDelete = { vm.askDeleteRow(row.id) },
                                            onDeleteExercise = { vm.askDeleteExercise(exercise.id, exercise.name) },
                                            onWeightIncrements = {
                                                vm.promptWeightIncrements(exercise.id, exercise.weightConfig)
                                            },
                                            onToggleAddOn = { vm.setAddOnWeight(exercise.id, !exercise.addOnWeight) },
                                            onToggleBodyweightBase = {
                                                vm.setBodyweightBase(exercise.id, !exercise.bodyweightBase)
                                            },
                                            onMoveExercise = { vm.promptMoveExercise(exercise.id) },
                                        )
                                    }
                                }
                            }
                            current.forEach(::exerciseRows)
                            if (old.isNotEmpty()) {
                                val open = area.id in vm.openOld
                                item(key = oldKey(area.id)) {
                                    OldExercisesLine(old.size, open) { vm.toggleOld(area.id) }
                                }
                                if (open) old.forEach(::exerciseRows)
                            }
                            }  // if (!areaCollapsed)
                        }
                        }  // if (!groupCollapsed)
                        }
                        item(key = cardEndKey(category.id)) {
                            Spacer(Modifier.height(SECTION_GAP))
                        }
                    }
                }

                // Sticky header stack, drawn over the list at the positions computePinnedStack
                // gives (stacked under each other, pushed up by the next section as it arrives).
                // The real header rows stay in the list and scroll beneath these opaque bars.
                // Full-size so every bar stays inside this Box's bounds and can be tapped.
                val p = pinned
                if (p != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Lowest level first so higher levels draw over (and hide) a bar being
                        // pushed up underneath them.
                        if (pinnedArea != null) {
                            Box(
                                Modifier
                                    .offset { IntOffset(0, p.areaY) }
                                    .onSizeChanged { areaHeightPx = it.height },
                            ) {
                                AreaHeader(
                                    name = pinnedArea.name,
                                    date = pinnedArea.lastPerformed,
                                    trend = progress.areas[pinnedArea.id],
                                    onOpenProgress = { openProgress(ProgressNode(ProgressLevel.AREA, pinnedArea.id)) },
                                    collapsed = pinnedArea.id in vm.collapsedAreas,
                                    onToggle = { vm.toggleArea(pinnedArea.id) },
                                    onAddExercise = { vm.promptAddExercise(pinnedArea.id) },
                                    menuExpanded = vm.menuForArea == pinnedArea.id,
                                    onLongPress = { vm.openAreaMenu(pinnedArea.id) },
                                    onDismissMenu = vm::closeAreaMenu,
                                    onRename = {
                                        vm.showDialog(TreeViewModel.RowDialog.RenameArea(pinnedArea.id, pinnedArea.name))
                                    },
                                    onDelete = { vm.askDeleteArea(pinnedArea.id, pinnedArea.name) },
                                    onMoveUp = { vm.moveArea(pinnedArea.id, -1) },
                                    onMoveDown = { vm.moveArea(pinnedArea.id, 1) },
                                )
                            }
                        }
                        if (pinnedGroup != null) {
                            Box(
                                Modifier
                                    .offset { IntOffset(0, p.groupY) }
                                    .onSizeChanged { groupHeightPx = it.height }
                                    // Beside the band, so rows passing under don't show.
                                    .background(MaterialTheme.colorScheme.background),
                            ) {
                                MuscleGroupHeader(
                                    name = pinnedGroup.name,
                                    date = pinnedGroup.lastPerformed,
                                    trend = progress.muscleGroups[pinnedGroup.id],
                                    onOpenProgress = { openProgress(ProgressNode(ProgressLevel.MUSCLE_GROUP, pinnedGroup.id)) },
                                    collapsed = pinnedGroup.id in vm.collapsedMuscleGroups,
                                    onToggle = { vm.toggleMuscleGroup(pinnedGroup.id) },
                                    onAddArea = { vm.promptAddArea(pinnedGroup.id) },
                                    menuExpanded = vm.menuForMuscleGroup == pinnedGroup.id,
                                    onLongPress = { vm.openMuscleGroupMenu(pinnedGroup.id) },
                                    onDismissMenu = vm::closeMuscleGroupMenu,
                                    onRename = {
                                        vm.showDialog(TreeViewModel.RowDialog.RenameMuscleGroup(pinnedGroup.id, pinnedGroup.name))
                                    },
                                    onDelete = { vm.askDeleteMuscleGroup(pinnedGroup.id, pinnedGroup.name) },
                                    onMoveUp = { vm.moveMuscleGroup(pinnedGroup.id, -1) },
                                    onMoveDown = { vm.moveMuscleGroup(pinnedGroup.id, 1) },
                                    onCollapseAllAreas = { vm.collapseAllAreasInGroup(pinnedGroup.id) },
                                )
                            }
                        }
                        if (pinnedCategory != null) {
                            Box(
                                Modifier
                                    .offset { IntOffset(0, p.categoryY) }
                                    .onSizeChanged { catHeightPx = it.height },
                            ) {
                                CategoryHeader(
                                    name = pinnedCategory.name,
                                    date = pinnedCategory.lastPerformed,
                                    trend = progress.categories[pinnedCategory.id],
                                    onOpenProgress = { openProgress(ProgressNode(ProgressLevel.CATEGORY, pinnedCategory.id)) },
                                    onAddMuscleGroup = { vm.promptAddMuscleGroup(pinnedCategory.id) },
                                    menuExpanded = vm.menuForCategory == pinnedCategory.id,
                                    onLongPress = { vm.openCategoryMenu(pinnedCategory.id) },
                                    onDismissMenu = vm::closeCategoryMenu,
                                    onRename = {
                                        vm.showDialog(TreeViewModel.RowDialog.RenameCategory(pinnedCategory.id, pinnedCategory.name))
                                    },
                                    onDelete = { vm.askDeleteCategory(pinnedCategory.id, pinnedCategory.name) },
                                    onMoveUp = { vm.moveCategory(pinnedCategory.id, -1) },
                                    onMoveDown = { vm.moveCategory(pinnedCategory.id, 1) },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    when (val d = vm.dialog) {
        is TreeViewModel.RowDialog.EditNote -> TextFieldDialog(
            title = "Edit note",
            initial = d.current.orEmpty(),
            onConfirm = { vm.saveNote(d.setRowId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.Rename -> TextFieldDialog(
            title = "Rename exercise",
            initial = d.current,
            onConfirm = { vm.saveRename(d.exerciseId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.RenameArea -> TextFieldDialog(
            title = "Rename muscle",
            initial = d.current,
            onConfirm = { vm.saveRenameArea(d.areaId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.RenameMuscleGroup -> TextFieldDialog(
            title = "Rename muscle group",
            initial = d.current,
            onConfirm = { vm.saveRenameMuscleGroup(d.muscleGroupId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.RenameCategory -> TextFieldDialog(
            title = "Rename category",
            initial = d.current,
            onConfirm = { vm.saveRenameCategory(d.categoryId, it) },
            onDismiss = vm::dismissDialog,
        )
        TreeViewModel.RowDialog.AddCategory -> TextFieldDialog(
            title = "New category",
            initial = "",
            onConfirm = { vm.addCategory(it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.AddMuscleGroup -> TextFieldDialog(
            title = "New muscle group",
            initial = "",
            onConfirm = { vm.addMuscleGroup(d.categoryId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.AddArea -> TextFieldDialog(
            title = "New muscle",
            initial = "",
            onConfirm = { vm.addArea(d.muscleGroupId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.AddExercise -> TextFieldDialog(
            title = "New exercise",
            initial = "",
            onConfirm = { vm.addExercise(d.areaId, it) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.WeightIncrements -> WeightIncrementDialog(
            current = d.current,
            onSave = { vm.saveWeightIncrements(d.exerciseId, it) },
            onGuess = { vm.guessWeightConfigFor(d.exerciseId) },
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.MoveExercise -> MoveExerciseDialog(
            exerciseId = d.exerciseId,
            tree = tree,
            onMove = { areaId -> vm.moveExercise(d.exerciseId, areaId) },
            onCreateMuscleGroup = vm::createMuscleGroupForMove,
            onCreateArea = vm::createAreaForMove,
            onDismiss = vm::dismissDialog,
        )
        is TreeViewModel.RowDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text("Delete ${d.name}?") },
            text = { Text(if (d.sets == 1) "1 logged set goes with it." else "${d.sets} logged sets go with it.") },
            confirmButton = {
                TextButton(onClick = { vm.dismissDialog(); d.delete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = vm::dismissDialog) { Text("Cancel") } },
        )
        null -> Unit
    }

    if (vm.pendingImportJson != null) {
        AlertDialog(
            onDismissRequest = vm::dismissImport,
            title = { Text("Replace all data?") },
            text = {
                Text("This will delete everything currently in the app and replace it with the imported file. There is no undo.")
            },
            confirmButton = {
                TextButton(onClick = vm::confirmImport) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissImport) { Text("Cancel") }
            },
        )
    }
}

/**
 * Maps every item key emitted into the LazyColumn to its owning category/muscle-group/muscle,
 * mirroring the exact skip logic (collapsed groups/areas, archived filter) used to build the
 * list itself. Drives the sticky header stack (see computePinnedStack).
 */
private fun buildPinnedIdsMap(
    tree: TreeUi,
    collapsedMuscleGroups: Set<Long>,
    collapsedAreas: Set<Long>,
    showArchived: Boolean,
): Map<String, PinnedIds> {
    val map = HashMap<String, PinnedIds>()
    for (category in tree.categories) {
        map[categoryKey(category.id)] = PinnedIds(category.id, null, null)
        for (group in category.muscleGroups) {
            map[muscleGroupKey(group.id)] = PinnedIds(category.id, group.id, null)
            if (group.id in collapsedMuscleGroups) continue
            for (area in group.areas) {
                map[areaKey(area.id)] = PinnedIds(category.id, group.id, area.id)
                if (area.id in collapsedAreas) continue
                map[oldKey(area.id)] = PinnedIds(category.id, group.id, area.id)
                for (exercise in area.exercises) {
                    if (!showArchived && exercise.archived) continue
                    val ids = PinnedIds(category.id, group.id, area.id)
                    if (exercise.setRows.isEmpty()) map[exerciseKey(exercise.id)] = ids
                    exercise.setRows.forEach { row -> map["S${row.id}"] = ids }
                }
            }
        }
        map[cardEndKey(category.id)] = PinnedIds(category.id, null, null)
    }
    return map
}

private fun cardEndKey(categoryId: Long) = "Z$categoryId"
private fun oldKey(areaId: Long) = "O$areaId"

// ---- Headers: a band per level, exercises on the plain background between them -------------

private val CARD_MARGIN = 8.dp
private val CARD_RADIUS = 16.dp
private val SECTION_GAP = 8.dp

/**
 * The colour of each level's band. Mixed from the accent colour, not taken from the theme's surface
 * tones: with a neutral wallpaper those are nearly the same grey, and the levels run together.
 */
private object LevelColors {
    val category: Color @Composable get() = tint(MaterialTheme.colorScheme.primary, 0.30f)
    val group: Color @Composable get() = tint(MaterialTheme.colorScheme.primary, 0.16f)
    val area: Color @Composable get() = tint(MaterialTheme.colorScheme.onSurface, 0.09f)

    @Composable
    private fun tint(color: Color, alpha: Float) =
        color.copy(alpha = alpha).compositeOver(MaterialTheme.colorScheme.background)
}

/** One header's band, with a hairline under it so bands of the same level stay apart. */
@Composable
private fun Modifier.band(color: Color, top: Boolean = false, bottom: Boolean = false): Modifier {
    val topRadius = if (top) CARD_RADIUS else 0.dp
    val bottomRadius = if (bottom) CARD_RADIUS else 0.dp
    val line = MaterialTheme.colorScheme.background
    return this
        .padding(horizontal = CARD_MARGIN)
        .clip(RoundedCornerShape(topRadius, topRadius, bottomRadius, bottomRadius))
        .background(color)
        .drawBehind {
            val h = 1.dp.toPx()
            drawRect(line, Offset(0f, size.height - h), Size(size.width, h))
        }
}

/**
 * Stands for a muscle's exercises that weren't done for a year; tapping it shows them below. It is
 * in the exercises' column with its arrow behind it, so it doesn't look like a header.
 */
@Composable
private fun OldExercisesLine(count: Int, open: Boolean, onToggle: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CARD_MARGIN)
            .clickable(onClick = onToggle)
            .heightIn(min = 33.dp)
            .padding(start = ROW_START, end = HEADER_END_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$count older", fontSize = 12.sp, color = color)
        Spacer(Modifier.width(6.dp))
        Chevron(open, color)
    }
}

// ---- Due --------------------------------------------------------------------

private val DUE_COLOR = Color(0xFFFFB74D)

@Composable
private fun DueLabel() {
    Text(
        text = "DUE",
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.3.sp,
        color = DUE_COLOR,
        modifier = Modifier.padding(start = ROW_START + CARD_MARGIN, top = 1.dp, bottom = 4.dp),
    )
}

/** A due muscle and its last set: tap to log it again, swipe it off the screen for "not today". */
@Composable
private fun DueRow(
    due: DueMuscle,
    first: Boolean,
    last: Boolean,
    edit: TreeViewModel.EditState?,
    onTap: () -> Unit,
    onSwiped: () -> Unit,
    vm: TreeViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val drag = rememberDraggableState { delta -> scope.launch { offset.snapTo(offset.value + delta) } }
    val shape = RoundedCornerShape(
        topStart = if (first) CARD_RADIUS else 0.dp,
        topEnd = if (first) CARD_RADIUS else 0.dp,
        bottomStart = if (last) CARD_RADIUS else 0.dp,
        bottomEnd = if (last) CARD_RADIUS else 0.dp,
    )
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = CARD_MARGIN, end = CARD_MARGIN, bottom = if (last) SECTION_GAP else 0.dp)
            .clip(shape)
            .background(colors.surfaceContainerHighest)
            .onSizeChanged { width = it.width }
            .draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                enabled = edit == null, // the wheels are being used
                onDragStopped = { velocity ->
                    val x = offset.value
                    val flung = abs(velocity) > 1_800f && velocity * x > 0 && abs(x) > width * 0.1f
                    if (abs(x) > width * 0.35f || flung) {
                        offset.animateTo(if (x > 0) width.toFloat() else -width.toFloat(), tween(140))
                        onSwiped()
                    } else {
                        offset.animateTo(0f)
                    }
                },
            ),
    ) {
        // Uncovered by the swipe, at the side it leaves free.
        Text(
            "Not today",
            fontSize = 12.sp,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .align(if (offset.value >= 0f) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = ROW_START)
                .alpha((abs(offset.value) / width * 4f).coerceIn(0f, 1f)),
        )
        Column(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(colors.surfaceContainerLow)
                .clickable(enabled = edit == null, onClick = onTap),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 37.dp)
                    .padding(start = ROW_START, end = HEADER_END_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(NAME_WIDTH + 38.dp)) {
                    DueLine(due.exercise.name, 13, colors.onSurface, FontWeight.Medium)
                    DueLine(due.name, 11, colors.primary)
                }
                Spacer(Modifier.width(16.dp))
                if (edit == null) {
                    val value = formatValue(due.row.reps, due.row.weight) +
                        (due.row.extraKg?.takeIf { due.exercise.addOnWeight }?.let { " +${trimFloat(it)}" } ?: "")
                    Text(value, fontSize = 13.sp, color = colors.onSurface, maxLines = 1)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    DueLine("${due.daysSince} d", 12, DUE_COLOR, FontWeight.Medium)
                    DueLine("usually ${due.usualGap}", 10, colors.onSurfaceVariant)
                }
            }
            if (edit != null) {
                WheelEditBar(
                    modifier = Modifier.fillMaxWidth().padding(start = ROW_START, end = HEADER_END_PADDING, bottom = 6.dp),
                    reps = edit.reps,
                    weight = edit.weight,
                    extraKg = edit.extraKg,
                    past = edit.past,
                    showAddOn = due.exercise.addOnWeight,
                    weightConfig = due.exercise.weightConfig,
                    onRepsSelected = vm::setPendingReps,
                    onWeightSelected = vm::setPendingWeight,
                    onExtraSelected = vm::setPendingExtra,
                    onConfirm = vm::confirm,
                    onCancel = vm::cancelEdit,
                )
            }
            if (!last) {
                HorizontalDivider(Modifier.padding(start = ROW_START), color = colors.outlineVariant.copy(alpha = 0.35f))
            }
        }
    }
}

@Composable
private fun DueLine(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal) = Text(
    text,
    fontSize = size.sp,
    lineHeight = (size + 3).sp,
    fontWeight = weight,
    color = color,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** After a swipe: it's gone for today, or, one tap further, until the muscle is trained again. */
@Composable
private fun HiddenDueBanner(notice: TreeViewModel.HiddenDueNotice, onUntilTrained: () -> Unit, onUndo: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                DueLine(if (notice.untilTrained) "Not until you train it" else "Not today", 13, MaterialTheme.colorScheme.onSurface)
                DueLine(notice.name, 11, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!notice.untilTrained) TextButton(onClick = onUntilTrained) { Text("Until I train it") }
            TextButton(onClick = onUndo) { Text("Undo", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Points right when closed, down when open. */
@Composable
private fun Chevron(open: Boolean, color: Color) {
    Canvas(Modifier.size(9.dp).rotate(if (open) 90f else 0f)) {
        val path = Path().apply {
            moveTo(size.width * 0.32f, size.height * 0.08f)
            lineTo(size.width * 0.76f, size.height * 0.5f)
            lineTo(size.width * 0.32f, size.height * 0.92f)
        }
        drawPath(path, color, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryHeader(
    name: String,
    date: LocalDate?,
    trend: Trend?,
    onOpenProgress: () -> Unit,
    onAddMuscleGroup: () -> Unit,
    menuExpanded: Boolean,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Sticky + opaque so the current category stays visible while scrolling.
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .band(LevelColors.category, top = true)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress)
                    .heightIn(min = HEADER_MIN_HEIGHT_CATEGORY)
                    .padding(start = ROW_START, end = HEADER_END_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = name.uppercase(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TrendBadge(trend, MaterialTheme.colorScheme.onSurfaceVariant, onOpenProgress)
                HeaderDate(date, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HeaderMenu(
                expanded = menuExpanded,
                onDismiss = onDismissMenu,
                addLabel = "Add muscle group",
                onAdd = onAddMuscleGroup,
                renameLabel = "Rename category",
                deleteLabel = "Delete category",
                onRename = onRename,
                onDelete = onDelete,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
            )
        }
    }
}

/** Muscle-group header — the new mid level between a category (UPPER/LOWER) and a muscle. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MuscleGroupHeader(
    name: String,
    date: LocalDate?,
    trend: Trend?,
    onOpenProgress: () -> Unit,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onAddArea: () -> Unit,
    menuExpanded: Boolean,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCollapseAllAreas: () -> Unit,
    /** Nothing of its category below it: rounds the bottom off. */
    endsCategory: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Opaque: this header can be pinned (sticky), so content scrolling
                // underneath must not show through.
                .band(LevelColors.group, bottom = endsCategory)
                .combinedClickable(onClick = onToggle, onLongClick = onLongPress)
                .heightIn(min = HEADER_MIN_HEIGHT_GROUP)
                .padding(start = ROW_START, end = HEADER_END_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Chevron(open = !collapsed, color = colors.onSurfaceVariant.copy(alpha = 0.7f))
            Spacer(Modifier.width(8.dp))
            Text(
                text = name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TrendBadge(trend, colors.onSurfaceVariant, onOpenProgress)
            HeaderDate(date, colors.onSurfaceVariant)
        }
        HeaderMenu(
            expanded = menuExpanded,
            onDismiss = onDismissMenu,
            addLabel = "Add muscle",
            onAdd = onAddArea,
            renameLabel = "Rename muscle group",
            deleteLabel = "Delete muscle group",
            onRename = onRename,
            onDelete = onDelete,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onCollapseAllAreas = onCollapseAllAreas,
        )
    }
}

/** Long-press menu shared by category, muscle group, and area headers. */
@Composable
private fun HeaderMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    addLabel: String,
    onAdd: () -> Unit,
    renameLabel: String,
    deleteLabel: String,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onCollapseAllAreas: (() -> Unit)? = null,
) {
    ContextMenu(expanded, onDismiss) {
        // Adding a child comes first (it's the most used), then ordering/layout actions, then
        // rename, then the destructive one on its own.
        MenuAction(addLabel, { onDismiss(); onAdd() })
        MenuDivider()
        onMoveUp?.let { action -> MenuAction("Move up", { onDismiss(); action() }) }
        onMoveDown?.let { action -> MenuAction("Move down", { onDismiss(); action() }) }
        onCollapseAllAreas?.let { action ->
            MenuAction("Collapse / expand all areas", { onDismiss(); action() })
        }
        if (onMoveUp != null || onMoveDown != null || onCollapseAllAreas != null) MenuDivider()
        MenuAction(renameLabel, onRename)
        MenuDivider()
        MenuAction(deleteLabel, onDelete, destructive = true)
    }
}

/** Shared look for the long-press context menus: rounded surface, fixed width, compact rows. */
@Composable
private fun ContextMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        shadowElevation = 14.dp,
        modifier = Modifier.width(236.dp),
        content = content,
    )
}

/** One compact (about 40dp) context-menu row; [destructive] tints it as a warning. */
@Composable
private fun MenuAction(
    text: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = if (trailing != null) 8.dp else 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** Thin rule that separates groups of context-menu rows. */
@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AreaHeader(
    name: String,
    date: LocalDate?,
    trend: Trend?,
    onOpenProgress: () -> Unit,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onAddExercise: () -> Unit,
    menuExpanded: Boolean,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Opaque: pinned via the breadcrumb overlay, so content scrolling
                // underneath must not show through.
                .band(LevelColors.area)
                .combinedClickable(onClick = onToggle, onLongClick = onLongPress)
                .heightIn(min = HEADER_MIN_HEIGHT_AREA)
                .padding(start = ROW_START + 10.dp, end = HEADER_END_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Chevron(open = !collapsed, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
            Spacer(Modifier.width(8.dp))
            Text(
                text = name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TrendBadge(trend, MaterialTheme.colorScheme.onSurfaceVariant, onOpenProgress)
            HeaderDate(date, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HeaderMenu(
            expanded = menuExpanded,
            onDismiss = onDismissMenu,
            addLabel = "Add exercise",
            onAdd = onAddExercise,
            renameLabel = "Rename muscle",
            deleteLabel = "Delete muscle",
            onRename = onRename,
            onDelete = onDelete,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
        )
    }
}

// Header layout shared by the three levels, so the trend and date columns line up from the
// category down to the exercise rows.
private val ROW_START = 12.dp
private val HEADER_END_PADDING = 10.dp
private val HEADER_MIN_HEIGHT_CATEGORY = 32.dp
private val HEADER_MIN_HEIGHT_GROUP = 37.dp
private val HEADER_MIN_HEIGHT_AREA = 35.dp
private val TREND_LINE_WIDTH = 34.dp
private val HEADER_DATE_WIDTH = 54.dp
private val NAME_WIDTH = 108.dp

/**
 * Six-month progress for a header: a tiny line of the progress index plus its % change, coloured
 * like the Progress screen (green up, red down, the header's own muted colour in between). The
 * line and the right-aligned % sit in fixed-width columns, so they stack neatly row after row.
 * Tapping it opens the Progress screen at this section. Nothing is drawn when the section has no
 * recent data.
 */
@Composable
private fun TrendBadge(trend: Trend?, neutral: Color, onClick: () -> Unit) {
    if (trend == null || trend.points.size < 2) return
    val pct = trend.changePct
    val color = trendColor(pct, neutral.copy(alpha = 0.6f))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
    ) {
        Sparkline(trend.points, color, Modifier.size(width = TREND_LINE_WIDTH, height = 12.dp))
        Text(
            text = signedPct(pct),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 4.dp).width(36.dp),
        )
    }
}

/** Last-performed date at a header's right edge: a fixed column, compact grey year for older years. */
@Composable
private fun HeaderDate(date: LocalDate?, color: Color) {
    val label = buildAnnotatedString {
        if (date == null) {
            append("—")
        } else {
            append(formatMonthDay(date))
            olderYear(date)?.let { year ->
                withStyle(SpanStyle(fontSize = 9.sp, color = color.copy(alpha = 0.6f))) {
                    append(" '%02d".format(year % 100))
                }
            }
        }
    }
    Text(
        text = label,
        fontSize = 11.sp,
        color = color,
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier = Modifier.width(HEADER_DATE_WIDTH),
    )
}

@Composable
private fun ExerciseHeader(name: String, date: LocalDate?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CARD_MARGIN)
            .padding(start = ROW_START, end = HEADER_END_PADDING, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatDate(date),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SetRowLine(
    exerciseName: String?,
    weightConfig: WeightConfig,
    row: SetRowUi,
    edit: TreeViewModel.EditState?,
    showAddOn: Boolean,
    onValueTap: () -> Unit,
    onDateTap: () -> Unit,
    onFlagTap: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onRepsSelected: (Float?) -> Unit,
    onWeightSelected: (Float?) -> Unit,
    onExtraSelected: (Float?) -> Unit,
    onHistory: () -> Unit,
    onNoteTap: () -> Unit,
    onNoteDelete: () -> Unit,
    onLongPress: () -> Unit,
    /** The exercise's own recent trend, for its icon (first row only; null = nothing recent). */
    trend: Trend? = null,
) {
    val baseColor =
        if (row.archived) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.onSurface
    val mutedColor =
        if (row.archived) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.onSurfaceVariant

    // While editing, show the pending values (initialised from current).
    val shownReps = edit?.reps ?: row.reps
    val shownWeight = edit?.weight ?: row.weight
    val shownExtra = if (edit != null) edit.extraKg else row.extraKg

    val today = currentDate()
    val daysSince = if (row.date != null) (today.toEpochDay() - row.date.toEpochDay()).coerceAtLeast(0L) else Long.MAX_VALUE
    // Fixed warm amber tint (not theme-derived, so it stays visible in dark mode) — deliberately
    // not blue, since the category/muscle-group/muscle headers are all blue-grey and a blue
    // highlight here read as "another section" rather than a highlight. Today gets an extra
    // boost on top of the day-based fade so it reads as clearly the most recent.
    val recencyColor = Color(0xFFFFA726)
    val recencyAlpha = when {
        row.archived -> 0f
        daysSince == 0L -> 0.22f
        daysSince < 7 -> 0.14f * (7f - daysSince) / 7f
        else -> 0f
    }

    var revealName by remember { mutableStateOf(false) }
    LaunchedEffect(revealName) {
        if (revealName) {
            delay(2500)
            revealName = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (row.archived)
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                else if (recencyAlpha > 0f)
                    Modifier.background(recencyColor.copy(alpha = recencyAlpha)).drawBehind {
                        // A solid edge as well: after a few days the tint alone is hard to see.
                        val fade = (7f - daysSince) / 7f
                        drawRect(recencyColor.copy(alpha = 0.25f + 0.75f * fade), size = Size(3.dp.toPx(), size.height))
                    }
                else Modifier
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ROW_START, end = HEADER_END_PADDING, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (edit?.showWheels == true) {
                // Editing the value: a highlighted bar takes over the row entirely —
                // ✕ cancel on the left, the wheels in the middle, ✓ confirm on the right.
                // Everything else (name, graph, date) falls away while you work here.
                WheelEditBar(
                    modifier = Modifier.weight(1f),
                    reps = edit.reps,
                    weight = edit.weight,
                    extraKg = edit.extraKg,
                    past = edit.past,
                    showAddOn = showAddOn,
                    weightConfig = weightConfig,
                    onRepsSelected = onRepsSelected,
                    onWeightSelected = onWeightSelected,
                    onExtraSelected = onExtraSelected,
                    onConfirm = onConfirm,
                    onCancel = onCancel,
                )
            } else {
                // ── Group 1: name + (reps × weight) + flag, kept tight together ──
                // Name fixed-width (first row only) so the values line up across the rows.
                Box(
                    modifier = Modifier
                        .width(NAME_WIDTH + 38.dp) // the trend icon and the gap before it
                        .combinedClickable(
                            onClick = { if (exerciseName != null) revealName = !revealName },
                            onLongClick = onLongPress,
                        )
                        .padding(vertical = 3.dp),
                ) {
                    if (exerciseName != null) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            // A name too long for one line takes two smaller ones: nearly the same
                            // row height, and look-alike names stay apart.
                            val oneLine = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            val nameStyle = LocalTextStyle.current.merge(oneLine)
                            val measurer = rememberTextMeasurer()
                            val nameWidth = with(LocalDensity.current) { NAME_WIDTH.roundToPx() }
                            val fits = remember(exerciseName, nameStyle, nameWidth, measurer) {
                                measurer.measure(exerciseName, nameStyle, maxLines = 1).size.width <= nameWidth
                            }
                            Text(
                                text = exerciseName,
                                style = if (fits) nameStyle else nameStyle.copy(fontSize = 11.5.sp, lineHeight = 13.sp),
                                color = baseColor,
                                maxLines = if (revealName) Int.MAX_VALUE else if (fits) 1 else 2,
                                overflow = if (revealName) TextOverflow.Visible else TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(4.dp))
                            // One chart icon per exercise (first row only), in a column at the
                            // name's right edge — opens the combined history across all of the
                            // exercise's set rows.
                            ExerciseTrendIcon(trend = trend, tint = mutedColor, onClick = onHistory)
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))
                // Reps × weight, then the ± flag immediately beside it (tight group).
                if (shownReps == null && shownWeight == null) {
                    // Empty: an inviting outlined placeholder instead of a bare dash.
                    Text(
                        text = "reps × wt",
                        fontSize = 11.sp,
                        color = mutedColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, mutedColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .clickable(onClick = onValueTap)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                } else {
                    // The add-on (only for exercises that track one) trails the value in a smaller,
                    // quieter style so the pin weight stays the thing you read first.
                    val valueLabel = buildAnnotatedString {
                        append(formatValue(shownReps, shownWeight))
                        if (showAddOn && shownExtra != null) {
                            withStyle(SpanStyle(fontSize = 11.sp, color = mutedColor)) {
                                append(" +${trimFloat(shownExtra)}")
                            }
                        }
                    }
                    Text(
                        text = valueLabel,
                        fontSize = 13.sp,
                        color = baseColor,
                        maxLines = 1,
                        modifier = Modifier.clickable(onClick = onValueTap),
                    )
                }
                FlagCell(row.flag, dim = row.archived, onClick = onFlagTap)

                // ── Whitespace separating the two groups (long-press = actions menu) ──
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(onClick = {}, onLongClick = onLongPress),
                ) { Spacer(Modifier.fillMaxWidth().padding(vertical = 8.dp)) }

                // ── Group 2: date ──
                if (edit?.armed == true) {
                    // Armed by tapping the date: ✕ cancel, then ✓ confirm (check on the right).
                    Text(
                        text = "✕",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onCancel)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    Text(
                        text = "✓",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onConfirm)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                } else {
                    // Old dates (previous years) show a compact, smaller, grey year.
                    val dateLabel = buildAnnotatedString {
                        if (row.date == null) {
                            append("—")
                        } else {
                            append(formatMonthDay(row.date))
                            olderYear(row.date)?.let { year ->
                                withStyle(
                                    SpanStyle(fontSize = 9.sp, color = mutedColor.copy(alpha = 0.6f)),
                                ) { append(" '%02d".format(year % 100)) }
                            }
                        }
                    }
                    Text(
                        text = dateLabel,
                        fontSize = 12.sp,
                        color = if (daysSince == 0L && !row.archived) recencyColor else mutedColor,
                        maxLines = 1,
                        modifier = Modifier.clickable(onClick = onDateTap),
                    )
                }
            }
        }

        // Note lives on its own line beneath the row; tap to edit it, hold for edit / delete.
        if (!row.note.isNullOrBlank()) {
            var noteMenuOpen by remember { mutableStateOf(false) }
            Box {
                Text(
                    text = row.note,
                    fontSize = 11.sp,
                    fontStyle = FontStyle.Italic,
                    color = mutedColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = onNoteTap, onLongClick = { noteMenuOpen = true })
                        .padding(start = ROW_START, end = HEADER_END_PADDING, bottom = 5.dp),
                )
                ContextMenu(noteMenuOpen, { noteMenuOpen = false }) {
                    MenuAction("Edit note", { noteMenuOpen = false; onNoteTap() })
                    MenuDivider()
                    MenuAction("Delete note", { noteMenuOpen = false; onNoteDelete() }, destructive = true)
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = ROW_START),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        )
    }
}

/** Highlighted in-row editing bar: ✕ cancel · wheels · ✓ confirm. */
@Composable
private fun WheelEditBar(
    modifier: Modifier,
    reps: Float?,
    weight: Float?,
    extraKg: Float?,
    past: PastSets?,
    showAddOn: Boolean,
    weightConfig: WeightConfig,
    onRepsSelected: (Float?) -> Unit,
    onWeightSelected: (Float?) -> Unit,
    onExtraSelected: (Float?) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "✕",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            ValueWheels(
                reps = reps,
                weight = weight,
                extraKg = extraKg,
                showAddOn = showAddOn,
                weightConfig = weightConfig,
                onRepsSelected = onRepsSelected,
                onWeightSelected = onWeightSelected,
                onExtraSelected = onExtraSelected,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "✓",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onConfirm)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        // Always there, so the wheels don't move when it arrives.
        val toBeat = past?.toBeat(reps, weight, extraKg)
        Text(
            text = toBeat?.label().orEmpty(),
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = if (toBeat?.beaten == true) FontWeight.SemiBold else FontWeight.Normal,
            color = if (toBeat?.beaten == true) trendColor(100f, Color.Unspecified) else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
    }
}


@Composable
private fun ValueWheels(
    reps: Float?,
    weight: Float?,
    extraKg: Float?,
    showAddOn: Boolean,
    weightConfig: WeightConfig,
    onRepsSelected: (Float?) -> Unit,
    onWeightSelected: (Float?) -> Unit,
    onExtraSelected: (Float?) -> Unit,
) {
    val repsValues = remember { wheelValues(60f, step = 1f) }
    val weightValues = remember(weightConfig) { weightWheelValues(weightConfig) }
    val extraValues = remember { wheelValues(60f, step = 0.5f) }
    // Swallow stray taps so they don't bubble up and cancel the edit.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
    ) {
        WheelOrTypeField(
            items = repsValues,
            current = reps,
            width = 56.dp,
            blankLabel = "—",
            onSelected = onRepsSelected,
        )
        Text("×", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        WheelOrTypeField(
            items = weightValues,
            current = weight,
            width = 64.dp,
            blankLabel = "BW",
            onSelected = onWeightSelected,
        )
        if (showAddOn) {
            Text("+", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WheelOrTypeField(
                items = extraValues,
                current = extraKg,
                width = 52.dp,
                blankLabel = "—",
                onSelected = onExtraSelected,
            )
        }
    }
}

/**
 * One value slot in the inline editor. Defaults to the scroll wheel; tapping the highlighted
 * number switches it to a numeric keypad so big jumps (e.g. 0 → 100) take a couple of taps
 * instead of a long scroll. Typed input updates the pending value live.
 */
@Composable
internal fun WheelOrTypeField(
    items: List<Float?>,
    current: Float?,
    width: Dp,
    blankLabel: String,
    onSelected: (Float?) -> Unit,
) {
    var typing by remember { mutableStateOf(false) }
    // A value between the wheel's steps gets a slot of its own: the wheel has to show what will be
    // logged, not the nearest step.
    val slots = remember(items) { withValue(items, current) }
    if (typing) {
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        // What was there before typing: all selected, so typing replaces it, and back again when
        // the field is emptied (BW is a choice on the wheel, never the result of a cleared field).
        val before = remember { current }
        var field by remember {
            val text = before?.let(::trimFloat) ?: ""
            mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Box(
            modifier = Modifier.width(width).height(96.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        RoundedCornerShape(6.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                BasicTextField(
                    value = field,
                    onValueChange = {
                        // Some numpads only offer a comma; treat it as a decimal point.
                        val typed = it.copy(text = it.text.replace(',', '.'))
                        if (typed.text == field.text) {
                            field = typed // only the cursor or selection moved
                        } else if (typed.text.matches(TYPED_NUMBER)) {
                            field = typed
                            onSelected(typed.text.toFloatOrNull() ?: before)
                        }
                    },
                    decorationBox = { innerField ->
                        if (field.text.isEmpty()) {
                            Text(
                                before?.let(::trimFloat) ?: blankLabel,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        innerField()
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.focusRequester(focus).fillMaxWidth(),
                )
            }
        }
    } else {
        key(slots) {
            WheelPicker(
                items = slots,
                initialIndex = indexOfValue(slots, current),
                modifier = Modifier.width(width),
                label = { it?.let(::trimFloat) ?: blankLabel },
                onSelected = { onSelected(slots[it]) },
                onCenterClick = { typing = true },
            )
        }
    }
}

/** At most three digits before the point: no set is 1000 kg, but two numbers run together can be. */
private val TYPED_NUMBER = Regex("\\d{0,3}(\\.\\d*)?")

/** Tiny line-chart glyph; taps open the per-row history graph. */
/**
 * An exercise's chart icon: its own recent trend line in the same colours as the header badges
 * (green up, red down, muted flat), or the quiet generic chart glyph when nothing was logged
 * recently. Either way, tapping it opens the exercise's history.
 */
@Composable
private fun ExerciseTrendIcon(trend: Trend?, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 22.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (trend != null && trend.points.size >= 2) {
            Sparkline(
                trend.points,
                trendColor(trend.changePct, tint),
                Modifier.size(width = 28.dp, height = 12.dp),
            )
        } else {
            GraphIcon(tint = tint, onClick = onClick)
        }
    }
}

@Composable
private fun GraphIcon(tint: Color, onClick: () -> Unit) {
    Canvas(
        modifier = Modifier
            .size(20.dp)
            .clickable(onClick = onClick)
            .padding(3.dp),
    ) {
        val w = size.width
        val h = size.height
        // Normalised polyline (y is fraction from top; lower fraction = higher point).
        val pts = listOf(0f to 0.75f, 0.34f to 0.45f, 0.66f to 0.6f, 1f to 0.18f)
        val path = Path()
        pts.forEachIndexed { i, (x, y) ->
            if (i == 0) path.moveTo(x * w, y * h) else path.lineTo(x * w, y * h)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun FlagCell(flag: Flag, dim: Boolean, onClick: () -> Unit) {
    val (glyph, color) = when (flag) {
        Flag.NONE -> "±" to MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        Flag.UP -> "+" to MaterialTheme.colorScheme.primary
        Flag.DOWN -> "−" to MaterialTheme.colorScheme.error
    }
    Text(
        text = glyph,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = if (dim) color.copy(alpha = 0.4f) else color,
        modifier = Modifier
            .clickable(onClick = onClick)
            .width(24.dp),
    )
}

@Composable
private fun RowMenu(
    expanded: Boolean,
    archived: Boolean,
    isFirstRow: Boolean,
    rowCount: Int,
    addOnWeight: Boolean,
    bodyweightBase: Boolean,
    onDismiss: () -> Unit,
    onEditNote: () -> Unit,
    onRename: () -> Unit,
    onAddSetRow: () -> Unit,
    onArchive: () -> Unit,
    onResurrect: () -> Unit,
    onDelete: () -> Unit,
    onDeleteExercise: () -> Unit,
    onWeightIncrements: () -> Unit,
    onToggleAddOn: () -> Unit,
    onToggleBodyweightBase: () -> Unit,
    onMoveExercise: () -> Unit,
) {
    ContextMenu(expanded, onDismiss) {
        if (archived) {
            MenuAction("Resurrect", onResurrect)
        } else {
            // This row.
            MenuAction("Edit note", onEditNote)
            MenuAction("Add set row", onAddSetRow)
            MenuDivider()
            // The exercise: its name, then (name-bearing first row only) how its weight works and
            // where it lives. The add-on switch is rarely needed, so it lives here and stays off
            // until wanted; the menu stays open so the switch visibly flips.
            MenuAction("Rename exercise", onRename)
            if (isFirstRow) {
                MenuAction("Weight increments…", onWeightIncrements)
                MenuAction(
                    text = "Add-on weight",
                    onClick = onToggleAddOn,
                    trailing = {
                        Switch(
                            checked = addOnWeight,
                            onCheckedChange = { onToggleAddOn() },
                            modifier = Modifier.scale(0.72f),
                        )
                    },
                )
                MenuAction(
                    text = "Weight on top of body weight",
                    onClick = onToggleBodyweightBase,
                    trailing = {
                        Switch(
                            checked = bodyweightBase,
                            onCheckedChange = { onToggleBodyweightBase() },
                            modifier = Modifier.scale(0.72f),
                        )
                    },
                )
                MenuAction("Move to muscle group…", onMoveExercise)
            }
            MenuDivider()
            // Ways to remove it: archive is reversible, the deletes are not.
            MenuAction("Archive", onArchive)
            if (rowCount > 1) MenuAction("Delete row", onDelete, destructive = true)
            if (isFirstRow) MenuAction("Delete exercise", onDeleteExercise, destructive = true)
        }
    }
}

@Composable
private fun TextFieldDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = false,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = {
                        Text("Type here…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(text) },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Save") }
                }
            }
        }
    }
}

private enum class GuessState { Idle, Guessing, NoPattern }

/**
 * Configures how an exercise's weight wheel/manual-entry values are generated — the app's usual
 * 0.5kg steps don't match every piece of equipment (2kg dumbbell jumps, a barbell's plates
 * getting coarser once you're loading serious weight, or a machine stacked in pounds).
 */
@Composable
private fun WeightIncrementDialog(
    current: WeightConfig,
    onSave: (WeightConfig) -> Unit,
    onGuess: suspend () -> WeightConfig?,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(current.mode) }
    var stepKg by remember { mutableStateOf(current.stepKg?.let(::trimFloat) ?: "") }
    var heavyThresholdKg by remember { mutableStateOf(current.heavyThresholdKg?.let(::trimFloat) ?: "") }
    var heavyStepKg by remember { mutableStateOf(current.heavyStepKg?.let(::trimFloat) ?: "") }
    var startLbs by remember { mutableStateOf(current.startLbs?.let(::trimFloat) ?: "") }
    var stepLbs by remember { mutableStateOf(current.stepLbs?.let(::trimFloat) ?: "") }
    var roundMode by remember { mutableStateOf(current.roundMode) }
    var guessState by remember { mutableStateOf<GuessState>(GuessState.Idle) }
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 12.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp).imePadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Weight increments", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Guess from history",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(enabled = guessState != GuessState.Guessing) {
                            guessState = GuessState.Guessing
                            scope.launch {
                                val guess = onGuess()
                                if (guess != null) {
                                    mode = guess.mode
                                    stepKg = guess.stepKg?.let(::trimFloat) ?: ""
                                    heavyThresholdKg = guess.heavyThresholdKg?.let(::trimFloat) ?: ""
                                    heavyStepKg = guess.heavyStepKg?.let(::trimFloat) ?: ""
                                    startLbs = guess.startLbs?.let(::trimFloat) ?: ""
                                    stepLbs = guess.stepLbs?.let(::trimFloat) ?: ""
                                    roundMode = guess.roundMode
                                    guessState = GuessState.Idle
                                } else {
                                    guessState = GuessState.NoPattern
                                }
                            }
                        },
                    )
                }
                if (guessState == GuessState.NoPattern) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Not enough of a consistent pattern in this exercise's history to guess an interval.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChip("Default", mode == WeightMode.DEFAULT) { mode = WeightMode.DEFAULT }
                    ModeChip("Step", mode == WeightMode.STEP) { mode = WeightMode.STEP }
                    ModeChip("Pounds", mode == WeightMode.POUNDS) { mode = WeightMode.POUNDS }
                }
                Spacer(Modifier.height(14.dp))
                when (mode) {
                    WeightMode.DEFAULT -> Text(
                        "Uses the normal 0.5kg wheel.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WeightMode.STEP -> Column {
                        NumberField("Step (kg)", stepKg) { stepKg = it }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Optionally switch to a bigger step once the weight reaches a threshold " +
                                "(e.g. a barbell: 0.5kg jumps below 50kg, 1kg from 50kg up).",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField("From (kg)", heavyThresholdKg, Modifier.weight(1f)) { heavyThresholdKg = it }
                            NumberField("Bigger step (kg)", heavyStepKg, Modifier.weight(1f)) { heavyStepKg = it }
                        }
                    }
                    WeightMode.POUNDS -> Column {
                        Text(
                            "The equipment's real increments, in pounds — converted to kg (rounded to " +
                                "1 decimal place, or to whole kg) since the app always displays weight in kg.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField("Starting weight (lbs)", startLbs, Modifier.weight(1f)) { startLbs = it }
                            NumberField("Interval (lbs)", stepLbs, Modifier.weight(1f)) { stepLbs = it }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Round", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModeChip("Up", roundMode == WeightRoundMode.UP) { roundMode = WeightRoundMode.UP }
                            ModeChip("Down", roundMode == WeightRoundMode.DOWN) { roundMode = WeightRoundMode.DOWN }
                            ModeChip("Nearest", roundMode == WeightRoundMode.NEAREST) { roundMode = WeightRoundMode.NEAREST }
                            ModeChip("Whole kg", roundMode == WeightRoundMode.WHOLE_KG) { roundMode = WeightRoundMode.WHOLE_KG }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                WeightConfig(
                                    mode = mode,
                                    stepKg = stepKg.toFloatOrNull(),
                                    heavyThresholdKg = heavyThresholdKg.toFloatOrNull(),
                                    heavyStepKg = heavyStepKg.toFloatOrNull(),
                                    startLbs = startLbs.toFloatOrNull(),
                                    stepLbs = stepLbs.toFloatOrNull(),
                                    roundMode = roundMode,
                                ),
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Save") }
                }
            }
        }
    }
}

/**
 * Re-parents an exercise to a different muscle (area), cascading category → muscle group → muscle
 * so the move is always into a valid, fully-specified location. Either level below the category
 * can be created inline (name field + Add) instead of picking an existing one, so a genuinely new
 * grouping doesn't require leaving this dialog first.
 */
@Composable
private fun MoveExerciseDialog(
    exerciseId: Long,
    tree: TreeUi,
    onMove: (areaId: Long) -> Unit,
    onCreateMuscleGroup: suspend (categoryId: Long, name: String) -> Long,
    onCreateArea: suspend (muscleGroupId: Long, name: String) -> Long,
    onDismiss: () -> Unit,
) {
    val currentLocation = remember(exerciseId, tree) {
        tree.categories.firstNotNullOfOrNull { cat ->
            cat.muscleGroups.firstNotNullOfOrNull { group ->
                group.areas.firstNotNullOfOrNull { area ->
                    if (area.exercises.any { it.id == exerciseId }) Triple(cat.id, group.id, area.id) else null
                }
            }
        }
    }
    var selectedCategoryId by remember { mutableStateOf(currentLocation?.first) }
    var selectedGroupId by remember { mutableStateOf(currentLocation?.second) }
    var selectedAreaId by remember { mutableStateOf(currentLocation?.third) }
    var newGroupName by remember { mutableStateOf("") }
    var newAreaName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val selectedCategory = tree.categories.find { it.id == selectedCategoryId }
    val selectedGroup = selectedCategory?.muscleGroups?.find { it.id == selectedGroupId }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .imePadding()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("Move exercise", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))

                Text("Category", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tree.categories.forEach { cat ->
                        ModeChip(cat.name, selectedCategoryId == cat.id) {
                            selectedCategoryId = cat.id
                            selectedGroupId = null
                            selectedAreaId = null
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Muscle group", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                if (selectedCategory == null) {
                    Text(
                        "Pick a category first.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column {
                        selectedCategory.muscleGroups.forEach { group ->
                            PickRow(group.name, selectedGroupId == group.id) {
                                selectedGroupId = group.id
                                selectedAreaId = null
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = newGroupName,
                            onValueChange = { newGroupName = it },
                            placeholder = { Text("New muscle group", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                val name = newGroupName.trim().ifEmpty { return@TextButton }
                                val categoryId = selectedCategoryId ?: return@TextButton
                                scope.launch {
                                    val id = onCreateMuscleGroup(categoryId, name)
                                    selectedGroupId = id
                                    selectedAreaId = null
                                    newGroupName = ""
                                }
                            },
                        ) { Text("Add") }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Muscle", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                if (selectedGroup == null) {
                    Text(
                        "Pick a muscle group first.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column {
                        selectedGroup.areas.forEach { area ->
                            PickRow(area.name, selectedAreaId == area.id) { selectedAreaId = area.id }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = newAreaName,
                            onValueChange = { newAreaName = it },
                            placeholder = { Text("New muscle", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                val name = newAreaName.trim().ifEmpty { return@TextButton }
                                val groupId = selectedGroupId ?: return@TextButton
                                scope.launch {
                                    val id = onCreateArea(groupId, name)
                                    selectedAreaId = id
                                    newAreaName = ""
                                }
                            },
                        ) { Text("Add") }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { selectedAreaId?.let(onMove) },
                        enabled = selectedAreaId != null,
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Move") }
                }
            }
        }
    }
}

@Composable
private fun PickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.replace(',', '.').filter { c -> c.isDigit() || c == '.' }) },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Build the export JSON, write to cache, and fire a share chooser. */
private suspend fun shareExport(context: android.content.Context, app: com.example.gym.LiftLogApp) {
    val jsonText = Exporter.export(app.database)
    val file = File(context.cacheDir, "liftlog-export-${currentDate()}.json")
    file.writeText(jsonText)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(intent, "Export LiftLog").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
private fun TopBar(
    showArchived: Boolean,
    onToggleArchived: (Boolean) -> Unit,
    onExport: () -> Unit,
    onSaveToFiles: () -> Unit,
    onGuessAll: () -> Unit,
    onImport: () -> Unit,
    onAddCategory: () -> Unit,
    onBodyWeight: () -> Unit,
    onCollapseAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProgress: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val caretColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { menuOpen = true }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LiftLog", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.width(5.dp))
                Canvas(
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(if (menuOpen) 180f else 0f),
                ) {
                    val path = Path().apply {
                        moveTo(size.width * 0.18f, size.height * 0.36f)
                        lineTo(size.width * 0.5f, size.height * 0.66f)
                        lineTo(size.width * 0.82f, size.height * 0.36f)
                    }
                    drawPath(
                        path,
                        color = caretColor,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            AppMenu(
                expanded = menuOpen,
                showArchived = showArchived,
                onDismiss = { menuOpen = false },
                onExport = { menuOpen = false; onExport() },
                onSaveToFiles = { menuOpen = false; onSaveToFiles() },
                onGuessAll = { menuOpen = false; onGuessAll() },
                onImport = { menuOpen = false; onImport() },
                onToggleArchived = onToggleArchived,
                onOpenSettings = { menuOpen = false; onOpenSettings() },
            )
        }
        Spacer(Modifier.weight(1f))
        // Progress: a small rising line over a baseline.
        Canvas(
            modifier = Modifier
                .size(30.dp, 24.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenProgress)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            val w = size.width; val h = size.height
            val sw = 1.8.dp.toPx()
            val s = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawLine(primaryColor.copy(alpha = 0.45f), Offset(0f, h), Offset(w, h), sw * 0.8f, StrokeCap.Round)
            val trendLine = Path().apply {
                moveTo(w * 0.04f, h * 0.78f)
                lineTo(w * 0.36f, h * 0.44f)
                lineTo(w * 0.58f, h * 0.62f)
                lineTo(w * 0.96f, h * 0.10f)
            }
            drawPath(trendLine, primaryColor, style = s)
        }
        Spacer(Modifier.width(4.dp))
        // Collapse / expand all muscle groups — distinct from individual ▸/▾ chevrons
        Canvas(
            modifier = Modifier
                .size(28.dp, 22.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onCollapseAll)
                .padding(3.dp),
        ) {
            val w = size.width; val h = size.height
            val sw = 1.8.dp.toPx()
            val s = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawLine(primaryColor, Offset(0f, h * 0.15f), Offset(w, h * 0.15f), sw)
            drawLine(primaryColor, Offset(0f, h * 0.48f), Offset(w, h * 0.48f), sw)
            val chev = Path().apply {
                moveTo(w * 0.22f, h * 0.68f)
                lineTo(w * 0.5f, h * 0.90f)
                lineTo(w * 0.78f, h * 0.68f)
            }
            drawPath(chev, primaryColor, style = s)
        }
        Text(
            "BW",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBodyWeight)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Text(
            "+ Category",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAddCategory)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * Styled overflow menu for app-level actions, grouped by purpose: data backup as one row of
 * compact tiles, exercise tools, and sync.
 */
@Composable
private fun AppMenu(
    expanded: Boolean,
    showArchived: Boolean,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onSaveToFiles: () -> Unit,
    onGuessAll: () -> Unit,
    onImport: () -> Unit,
    onToggleArchived: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        shadowElevation = 14.dp,
        modifier = Modifier.width(268.dp),
    ) {
        MenuSection("Data", topPadding = 12.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuTile("Share", { ExportGlyph(it) }, onExport, Modifier.weight(1f))
            MenuTile("Save file", { SaveGlyph(it) }, onSaveToFiles, Modifier.weight(1f))
            MenuTile("Import", { ImportGlyph(it) }, onImport, Modifier.weight(1f))
        }

        MenuSection("Exercises")
        MenuRow(
            icon = { StepsGlyph(it) },
            title = "Guess all increments",
            subtitle = "Fill in steps from history",
            onClick = onGuessAll,
        )
        MenuRow(
            icon = { ArchiveGlyph(it) },
            title = "Show archived",
            onClick = { onToggleArchived(!showArchived) },
            trailing = {
                Switch(
                    checked = showArchived,
                    onCheckedChange = onToggleArchived,
                    modifier = Modifier.scale(0.72f),
                )
            },
        )

        MenuSection("Sync")
        MenuRow(
            icon = { SettingsGlyph(it) },
            title = "TrainHub sync",
            subtitle = "Server URL and API key",
            onClick = onOpenSettings,
        )
        Spacer(Modifier.height(6.dp))
    }
}

/** Small caps label that starts a group of menu items. */
@Composable
private fun MenuSection(label: String, topPadding: Dp = 10.dp) {
    Text(
        text = label.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 22.dp, top = topPadding, bottom = 2.dp),
    )
}

/** One compact menu item: icon chip, a title, an optional second line and an optional trailing control. */
@Composable
private fun MenuRow(
    icon: @Composable (Color) -> Unit,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = if (trailing != null) 8.dp else 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(size = 32.dp, glyph = icon)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/** An icon-over-label button, several of which sit side by side for closely related actions. */
@Composable
private fun MenuTile(
    label: String,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconChip(size = 32.dp, glyph = icon)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** A round tinted background behind a small line-drawn glyph, used in the app menu. */
@Composable
private fun IconChip(size: Dp = 38.dp, glyph: @Composable (Color) -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        glyph(MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** File-with-down-arrow glyph for saving the export to a file. */
@Composable
private fun SaveGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val file = Path().apply {
            moveTo(w * 0.24f, h * 0.10f)
            lineTo(w * 0.60f, h * 0.10f)
            lineTo(w * 0.80f, h * 0.30f)
            lineTo(w * 0.80f, h * 0.90f)
            lineTo(w * 0.24f, h * 0.90f)
            close()
            moveTo(w * 0.60f, h * 0.10f)
            lineTo(w * 0.60f, h * 0.30f)
            lineTo(w * 0.80f, h * 0.30f)
        }
        drawPath(file, tint, style = s)
        val arrow = Path().apply {
            moveTo(w * 0.52f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.72f)
            moveTo(w * 0.40f, h * 0.60f)
            lineTo(w * 0.52f, h * 0.72f)
            lineTo(w * 0.64f, h * 0.60f)
        }
        drawPath(arrow, tint, style = s)
    }
}

/** Upload-tray glyph for the export action. */
@Composable
private fun ExportGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val arrow = Path().apply {
            moveTo(w * 0.5f, h * 0.80f)
            lineTo(w * 0.5f, h * 0.16f)
            moveTo(w * 0.30f, h * 0.40f)
            lineTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.70f, h * 0.40f)
        }
        drawPath(arrow, tint, style = s)
        val tray = Path().apply {
            moveTo(w * 0.22f, h * 0.60f)
            lineTo(w * 0.22f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.60f)
        }
        drawPath(tray, tint, style = s)
    }
}

/** Download-tray glyph for the import action (arrow pointing down into tray). */
@Composable
private fun ImportGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val arrow = Path().apply {
            moveTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.5f, h * 0.72f)
            moveTo(w * 0.30f, h * 0.50f)
            lineTo(w * 0.5f, h * 0.72f)
            lineTo(w * 0.70f, h * 0.50f)
        }
        drawPath(arrow, tint, style = s)
        val tray = Path().apply {
            moveTo(w * 0.22f, h * 0.60f)
            lineTo(w * 0.22f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.86f)
            lineTo(w * 0.78f, h * 0.60f)
        }
        drawPath(tray, tint, style = s)
    }
}

/** Staircase glyph for the guess-all-increments action. */
@Composable
private fun StepsGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val stairs = Path().apply {
            moveTo(w * 0.14f, h * 0.82f)
            lineTo(w * 0.14f, h * 0.62f)
            lineTo(w * 0.38f, h * 0.62f)
            lineTo(w * 0.38f, h * 0.42f)
            lineTo(w * 0.62f, h * 0.42f)
            lineTo(w * 0.62f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.22f)
        }
        drawPath(stairs, tint, style = s)
    }
}

/**
 * Persistent suggestion shown after logging a weight on an exercise whose history looks like a
 * fixed increment. Unlike a snackbar it doesn't time out: it stays until applied or dismissed.
 */
@Composable
private fun WeightSuggestionBanner(message: String, onApply: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        // Same 12dp inset as a snackbar's own padding, so the two line up when stacked.
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onApply) { Text("Apply", fontWeight = FontWeight.Bold) }
            Text(
                "✕",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Archive-box glyph for the show-archived toggle. */
@Composable
private fun ArchiveGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val lid = Path().apply {
            moveTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.16f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.40f)
        }
        drawPath(lid, tint, style = s)
        val box = Path().apply {
            moveTo(w * 0.22f, h * 0.40f)
            lineTo(w * 0.22f, h * 0.80f)
            lineTo(w * 0.78f, h * 0.80f)
            lineTo(w * 0.78f, h * 0.40f)
        }
        drawPath(box, tint, style = s)
        drawLine(
            tint,
            androidx.compose.ui.geometry.Offset(w * 0.40f, h * 0.56f),
            androidx.compose.ui.geometry.Offset(w * 0.60f, h * 0.56f),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Simple gear glyph for the TrainHub sync settings row. */
@Composable
private fun SettingsGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val s = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(tint, radius = w * 0.16f, center = androidx.compose.ui.geometry.Offset(cx, cy))
        drawCircle(tint, radius = w * 0.34f, center = androidx.compose.ui.geometry.Offset(cx, cy), style = s)
        val teeth = 6
        repeat(teeth) { i ->
            val angle = (2 * Math.PI * i / teeth).toFloat()
            val innerR = w * 0.34f
            val outerR = w * 0.44f
            val x1 = cx + innerR * kotlin.math.cos(angle)
            val y1 = cy + innerR * kotlin.math.sin(angle)
            val x2 = cx + outerR * kotlin.math.cos(angle)
            val y2 = cy + outerR * kotlin.math.sin(angle)
            drawLine(tint, androidx.compose.ui.geometry.Offset(x1, y1), androidx.compose.ui.geometry.Offset(x2, y2), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
