package com.example.gym.ui

import android.app.Application
import androidx.room.withTransaction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gym.LiftLogApp
import com.example.gym.data.Flag
import com.example.gym.data.LiftLogDao
import com.example.gym.data.WeightConfig
import com.example.gym.data.WeightMode
import com.example.gym.data.weightConfig
import com.example.gym.currentDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---- Display models (read-only, assembled from the DAO flows) ------------

data class SetRowUi(
    val id: Long,
    val reps: Float?,
    val weight: Float?,
    val extraKg: Float?,
    val note: String?,
    val flag: Flag,
    val date: LocalDate?,
    val hasEntry: Boolean,
    val archived: Boolean,
)

data class ExerciseUi(
    val id: Long,
    val name: String,
    val lastPerformed: LocalDate?,
    val setRows: List<SetRowUi>,
    val archived: Boolean = false,
    val weightConfig: WeightConfig = WeightConfig(),
    val addOnWeight: Boolean = false,
    val bodyweightBase: Boolean = false,
)

data class AreaUi(
    val id: Long,
    val name: String,
    val lastPerformed: LocalDate?,
    val exercises: List<ExerciseUi>,
)

data class MuscleGroupUi(
    val id: Long,
    val name: String,
    val lastPerformed: LocalDate?,
    val areas: List<AreaUi>,
)

data class CategoryUi(
    val id: Long,
    val name: String,
    val lastPerformed: LocalDate?,
    val muscleGroups: List<MuscleGroupUi>,
)

data class TreeUi(
    val categories: List<CategoryUi> = emptyList(),
    val categoryCount: Int = 0,
    val areaCount: Int = 0,
    val exerciseCount: Int = 0,
    val setRowCount: Int = 0,
    val logEntryCount: Int = 0,
    val loaded: Boolean = false,
    /** The days each muscle (by id) was trained. */
    val trainingDays: Map<Long, List<LocalDate>> = emptyMap(),
)

class TreeViewModel(app: Application) : AndroidViewModel(app) {

    private val db = (app as LiftLogApp).database
    private val dao: LiftLogDao = db.dao()

    val tree: StateFlow<TreeUi> = combine(
        dao.observeCategories(),
        dao.observeMuscleGroups(),
        dao.observeAreas(),
        dao.observeExercises(),
        dao.observeAllSetRows(),
        dao.observeLatestEntryPerSetRow(),
        dao.observeExerciseLastPerformed(),
        dao.observeAreaLastPerformed(),
        dao.observeMuscleGroupLastPerformed(),
        dao.observeCategoryLastPerformed(),
        dao.observeLogEntryCount(),
        dao.observeTrainingDays(),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val categories = values[0] as List<com.example.gym.data.CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val muscleGroups = values[1] as List<com.example.gym.data.MuscleGroupEntity>
        @Suppress("UNCHECKED_CAST")
        val areas = values[2] as List<com.example.gym.data.AreaEntity>
        @Suppress("UNCHECKED_CAST")
        val exercises = values[3] as List<com.example.gym.data.ExerciseEntity>
        @Suppress("UNCHECKED_CAST")
        val setRows = values[4] as List<com.example.gym.data.SetRowEntity>
        @Suppress("UNCHECKED_CAST")
        val latest = values[5] as List<com.example.gym.data.LatestEntry>
        @Suppress("UNCHECKED_CAST")
        val exLast = values[6] as List<com.example.gym.data.LastPerformed>
        @Suppress("UNCHECKED_CAST")
        val areaLast = values[7] as List<com.example.gym.data.LastPerformed>
        @Suppress("UNCHECKED_CAST")
        val mgLast = values[8] as List<com.example.gym.data.LastPerformed>
        @Suppress("UNCHECKED_CAST")
        val catLast = values[9] as List<com.example.gym.data.LastPerformed>
        val logEntryCount = values[10] as Int
        @Suppress("UNCHECKED_CAST")
        val trainingDays = values[11] as List<com.example.gym.data.TrainingDay>

        val latestBySetRow = latest.associateBy { it.setRowId }
        val exLastById = exLast.associate { it.parentId to it.lastPerformed }
        val areaLastById = areaLast.associate { it.parentId to it.lastPerformed }
        val mgLastById = mgLast.associate { it.parentId to it.lastPerformed }
        val catLastById = catLast.associate { it.parentId to it.lastPerformed }

        val setRowsByExercise = setRows.groupBy { it.exerciseId }
        val exercisesByArea = exercises.groupBy { it.areaId }
        val areasByMuscleGroup = areas.groupBy { it.muscleGroupId }
        val muscleGroupsByCategory = muscleGroups.groupBy { it.categoryId }

        // Categories, muscle groups, and muscles keep their user-defined sort_order (from DB).
        // Only exercises are sorted by most-recent activity (never-performed last).
        val categoryUis = categories.map { category ->
            val groupUis = muscleGroupsByCategory[category.id].orEmpty().map { group ->
                val areaUis = areasByMuscleGroup[group.id].orEmpty().map { area ->
                    val exerciseUis = exercisesByArea[area.id].orEmpty().map { exercise ->
                        val rowUis = setRowsByExercise[exercise.id].orEmpty().map { row ->
                            val entry = latestBySetRow[row.id]
                            SetRowUi(
                                id = row.id,
                                reps = entry?.reps,
                                weight = entry?.weight,
                                extraKg = entry?.extraKg,
                                note = row.note,
                                flag = row.flag,
                                date = entry?.date,
                                hasEntry = entry != null,
                                archived = exercise.archived,
                            )
                        }
                        ExerciseUi(
                            exercise.id,
                            exercise.name,
                            exLastById[exercise.id],
                            rowUis,
                            exercise.archived,
                            exercise.weightConfig(),
                            exercise.addOnWeight,
                            exercise.bodyweightBase,
                        )
                    }.sortedWith(compareByDescending { it.lastPerformed })
                    AreaUi(area.id, area.name, areaLastById[area.id], exerciseUis)
                }
                MuscleGroupUi(group.id, group.name, mgLastById[group.id], areaUis)
            }
            CategoryUi(category.id, category.name, catLastById[category.id], groupUis)
        }

        TreeUi(
            categories = categoryUis,
            categoryCount = categories.size,
            areaCount = areas.size,
            exerciseCount = exercises.size,
            setRowCount = setRows.size,
            logEntryCount = logEntryCount,
            loaded = true,
            trainingDays = trainingDays.groupBy({ it.areaId }, { it.date }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TreeUi())

    // ---- Progress index (tree header trends + the Progress screen) -----------

    /**
     * The progress index for every node of the tree over its whole history (see
     * buildProgressHistory); null while loading, ProgressHistory.EMPTY when nothing usable is
     * logged. Recomputed off the main thread whenever an entry or body weight changes; cheap at
     * personal-log sizes.
     */
    // Whether strength is taken as the best of the last 4 weeks instead of each week as logged (a
    // way to compare; remembered across launches).
    private val prefs = app.getSharedPreferences("liftlog_ui", android.content.Context.MODE_PRIVATE)
    private val smoothingFlow = MutableStateFlow(prefs.getBoolean("progress_best_of_4", false))
    val progressSmoothing: StateFlow<Boolean> = smoothingFlow

    fun setProgressSmoothing(on: Boolean) {
        smoothingFlow.value = on
        prefs.edit().putBoolean("progress_best_of_4", on).apply()
    }

    val progressHistory: StateFlow<ProgressHistory?> = combine(
        dao.observeProgressRows(),
        dao.observeBodyWeightHistory(),
        smoothingFlow,
    ) { rows, bodyWeights, smoothing ->
        buildProgressHistory(
            entries = rows.map {
                ProgressEntry(
                    it.date, it.reps, it.weight, it.extraKg,
                    it.exerciseId, it.areaId, it.muscleGroupId, it.categoryId,
                    addOnFactor = it.addOnFactor,
                    bodyweightBase = it.bodyweightBase,
                )
            },
            bodyWeights = bodyWeights.map { it.date to it.weight },
            today = currentDate(),
            peakWeeks = if (smoothing) 4 else 1,
        ) ?: ProgressHistory.EMPTY
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Six-month trend for every category, muscle group and area header. */
    val progress: StateFlow<ProgressTrends> = progressHistory
        .map { it?.headerTrends(26) ?: ProgressTrends() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressTrends())

    /**
     * Where the Progress screen is: the nodes drilled through, current last. Back pops one; a
     * breadcrumb tap jumps to an ancestor. Kept here so it survives a trip into History and back.
     */
    var progressStack by mutableStateOf(listOf(ProgressNode.OVERALL))
        private set
    var progressRange by mutableStateOf(ProgressRange.SIX_MONTHS)
        private set

    /** Opens the Progress screen fresh at [node] (Overall from the top bar, a section from its header). */
    fun openProgress(node: ProgressNode) {
        progressStack = listOf(node)
    }

    fun progressPush(node: ProgressNode) {
        if (progressStack.last() != node) progressStack = progressStack + node
    }

    /** Breadcrumb: back to [node] if it's on the way here, otherwise start from it. */
    fun progressGoTo(node: ProgressNode) {
        val i = progressStack.indexOf(node)
        progressStack = if (i >= 0) progressStack.take(i + 1) else listOf(node)
    }

    /** One step back; false when already at the screen's starting node (so the screen closes). */
    fun progressBack(): Boolean {
        if (progressStack.size <= 1) return false
        progressStack = progressStack.dropLast(1)
        return true
    }

    fun updateProgressRange(range: ProgressRange) {
        progressRange = range
    }

    // ---- UI state: show-archived (survives recomposition) ----

    var showArchived by mutableStateOf(false)
        private set

    fun updateShowArchived(value: Boolean) {
        showArchived = value
    }

    // ---- Scroll position (survives navigation) ---------------------------

    var savedScrollIndex by mutableStateOf(0)
        private set
    var savedScrollOffset by mutableStateOf(0)
        private set

    fun saveScrollPosition(index: Int, offset: Int) {
        savedScrollIndex = index
        savedScrollOffset = offset
    }

    // ---- Collapse state (what is open is remembered for the day) ---------

    var collapsedMuscleGroups by mutableStateOf<Set<Long>>(emptySet())
        private set
    var collapsedAreas by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun toggleMuscleGroup(id: Long) {
        collapsedMuscleGroups = if (id in collapsedMuscleGroups) collapsedMuscleGroups - id
        else collapsedMuscleGroups + id
        // A group with one muscle in it has nothing to choose from: open that too.
        if (id !in collapsedMuscleGroups) {
            tree.value.categories.flatMap { it.muscleGroups }.find { it.id == id }?.areas?.singleOrNull()
                ?.let { collapsedAreas = collapsedAreas - it.id }
        }
        saveOpenSections()
    }

    fun toggleArea(id: Long) {
        collapsedAreas = if (id in collapsedAreas) collapsedAreas - id
        else collapsedAreas + id
        saveOpenSections()
    }

    /** Muscles whose folded old exercises (see foldOld) are shown. */
    var openOld by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun toggleOld(areaId: Long) {
        openOld = if (areaId in openOld) openOld - areaId else openOld + areaId
        saveOpenSections()
    }

    fun toggleCollapseAllMuscleGroups() {
        val allIds = tree.value.categories.flatMap { it.muscleGroups }.map { it.id }.toSet()
        collapsedMuscleGroups = if (collapsedMuscleGroups.containsAll(allIds)) emptySet()
        else allIds
        saveOpenSections()
    }

    /**
     * Remembers what is open, so the app being ended between two sets doesn't close it all. Only
     * for the day: the next workout is mostly other muscles.
     */
    private fun saveOpenSections() {
        val groups = tree.value.categories.flatMap { it.muscleGroups }
        prefs.edit()
            .putLong("open_day", currentDate().toEpochDay())
            .putStringSet("open_groups", groups.map { it.id }.minus(collapsedMuscleGroups).mapTo(HashSet()) { "$it" })
            .putStringSet("open_areas", groups.flatMap { it.areas }.map { it.id }.minus(collapsedAreas).mapTo(HashSet()) { "$it" })
            .putStringSet("open_old", openOld.mapTo(HashSet()) { "$it" })
            .apply()
    }

    private fun openToday(key: String): Set<Long> =
        if (prefs.getLong("open_day", -1) != currentDate().toEpochDay()) emptySet()
        else prefs.getStringSet(key, null).orEmpty().mapNotNullTo(HashSet()) { it.toLongOrNull() }

    // Both collapsible levels start collapsed, but for what was open earlier today (once, when real data first
    // arrives) — after that this never fires again, so it doesn't fight the user's own
    // expand/collapse taps on later tree updates (e.g. adding a new exercise).
    private var defaultCollapseApplied = false

    init {
        viewModelScope.launch {
            tree.collect { t ->
                if (!defaultCollapseApplied && t.loaded) {
                    defaultCollapseApplied = true
                    val allGroups = t.categories.flatMap { it.muscleGroups }
                    collapsedMuscleGroups = allGroups.map { it.id }.toSet() - openToday("open_groups")
                    collapsedAreas = allGroups.flatMap { it.areas }.map { it.id }.toSet() - openToday("open_areas")
                    openOld = openToday("open_old")
                }
            }
        }
    }

    fun collapseAllAreasInGroup(muscleGroupId: Long) {
        val group = tree.value.categories.flatMap { it.muscleGroups }.find { it.id == muscleGroupId }
        val areaIds = group?.areas?.map { it.id }?.toSet() ?: return
        collapsedAreas = if (collapsedAreas.containsAll(areaIds)) collapsedAreas - areaIds
        else collapsedAreas + areaIds
        saveOpenSections()
    }

    // ---- Due hints swiped away (a view setting: kept out of the log and its export) ----

    var hiddenDue by mutableStateOf(HiddenDue(readHidden("due_not_today"), readHidden("due_until_trained")))
        private set

    /** The hint that was just swiped away, for the popup that offers more than "not today". */
    data class HiddenDueNotice(val areaId: Long, val name: String, val untilTrained: Boolean = false)

    var hiddenDueNotice by mutableStateOf<HiddenDueNotice?>(null)
        private set

    fun hideDueToday(due: DueMuscle) {
        cancelEdit()
        saveHiddenDue(hiddenDue.copy(onDay = hiddenDue.onDay + (due.areaId to currentDate().toEpochDay())))
        hiddenDueNotice = HiddenDueNotice(due.areaId, due.name)
    }

    fun hideDueUntilTrained() {
        val notice = hiddenDueNotice ?: return
        val last = tree.value.trainingDays[notice.areaId]?.maxOrNull() ?: return
        saveHiddenDue(hiddenDue.copy(untilTrained = hiddenDue.untilTrained + (notice.areaId to last.toEpochDay())))
        hiddenDueNotice = notice.copy(untilTrained = true)
    }

    fun undoHideDue() {
        val id = hiddenDueNotice?.areaId ?: return
        saveHiddenDue(HiddenDue(hiddenDue.onDay - id, hiddenDue.untilTrained - id))
        hiddenDueNotice = null
    }

    fun clearHiddenDueNotice() {
        hiddenDueNotice = null
    }

    private fun saveHiddenDue(hidden: HiddenDue) {
        val today = currentDate().toEpochDay()
        hiddenDue = hidden.copy(onDay = hidden.onDay.filterValues { it == today })
        fun Map<Long, Long>.pack() = mapTo(HashSet()) { (id, day) -> "$id:$day" }
        prefs.edit()
            .putStringSet("due_not_today", hiddenDue.onDay.pack())
            .putStringSet("due_until_trained", hiddenDue.untilTrained.pack())
            .apply()
    }

    private fun readHidden(key: String): Map<Long, Long> =
        prefs.getStringSet(key, null).orEmpty().associate { it.substringBefore(':').toLong() to it.substringAfter(':').toLong() }

    // ---- Move sections (swap sort_order of adjacent siblings) ------------

    fun moveCategory(id: Long, direction: Int) {
        val cats = tree.value.categories
        val idx = cats.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val other = idx + direction
        if (other !in cats.indices) return
        viewModelScope.launch {
            val newOrder = cats.toMutableList().also { it.add(other, it.removeAt(idx)) }
            newOrder.forEachIndexed { i, c -> dao.updateCategorySortOrder(c.id, i) }
        }
    }

    fun moveMuscleGroup(id: Long, direction: Int) {
        val groups = tree.value.categories
            .firstOrNull { it.muscleGroups.any { g -> g.id == id } }
            ?.muscleGroups ?: return
        val idx = groups.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val other = idx + direction
        if (other !in groups.indices) return
        viewModelScope.launch {
            val newOrder = groups.toMutableList().also { it.add(other, it.removeAt(idx)) }
            newOrder.forEachIndexed { i, g -> dao.updateMuscleGroupSortOrder(g.id, i) }
        }
    }

    fun moveArea(id: Long, direction: Int) {
        val areas = tree.value.categories.flatMap { it.muscleGroups }
            .firstOrNull { it.areas.any { a -> a.id == id } }
            ?.areas ?: return
        val idx = areas.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val other = idx + direction
        if (other !in areas.indices) return
        viewModelScope.launch {
            val newOrder = areas.toMutableList().also { it.add(other, it.removeAt(idx)) }
            newOrder.forEachIndexed { i, a -> dao.updateAreaSortOrder(a.id, i) }
        }
    }

    // ---- Fast write loop -------------------------------------------------

    /**
     * Transient per-row edit state. At most one row is "active" at a time. `reps`/`weight` are the
     * pending values the next confirm will log (initialised from the row's current value, null =
     * unchanged/bodyweight). `armed` shows the commit checkmark; `showWheels` shows the pickers.
     */
    data class EditState(
        val setRowId: Long,
        val reps: Float?,
        val weight: Float?,
        val extraKg: Float?,
        val armed: Boolean = false,
        val showWheels: Boolean = false,
        /** Opened from the due list, so the wheels show there and not (also) in the tree. */
        val fromDue: Boolean = false,
        /** What to beat; null until it is loaded. */
        val past: PastSets? = null,
    )

    var edit by mutableStateOf<EditState?>(null)
        private set

    /** Tap the date → arm this row for commit (show checkmark), keeping any pending edits. */
    fun armDate(setRowId: Long, currentReps: Float?, currentWeight: Float?, currentExtra: Float?) {
        val current = edit?.takeIf { it.setRowId == setRowId }
        edit = (current ?: EditState(setRowId, currentReps, currentWeight, currentExtra)).copy(armed = true)
    }

    /** Tap reps × weight → reveal the inline wheels, keeping any pending/armed state. */
    fun openWheels(
        setRowId: Long,
        currentReps: Float?,
        currentWeight: Float?,
        currentExtra: Float?,
        fromDue: Boolean = false,
    ) {
        val current = edit?.takeIf { it.setRowId == setRowId && it.fromDue == fromDue }
        edit = (current ?: EditState(setRowId, currentReps, currentWeight, currentExtra, fromDue = fromDue))
            .copy(showWheels = true)
        viewModelScope.launch {
            val exercise = dao.exerciseIdOf(setRowId)?.let { dao.getExercise(it) } ?: return@launch
            val today = currentDate()
            // Correcting today's set: that set itself is not the one to beat.
            val sets = dao.entriesOfSameExercise(setRowId).filterNot { it.setRowId == setRowId && it.date == today }
            edit = edit?.let {
                if (it.setRowId == setRowId) it.copy(past = PastSets(sets, exercise.addOnFactor, exercise.bodyweightBase))
                else it
            }
        }
    }

    fun setPendingReps(reps: Float?) {
        edit = edit?.copy(reps = reps)
    }

    fun setPendingWeight(weight: Float?) {
        edit = edit?.copy(weight = weight)
    }

    fun setPendingExtra(extraKg: Float?) {
        edit = edit?.copy(extraKg = extraKg)
    }

    /** Row-menu switch: whether this exercise tracks a hand-added weight (shown in rows, editable inline). */
    fun setBodyweightBase(exerciseId: Long, enabled: Boolean) {
        viewModelScope.launch { dao.setBodyweightBase(exerciseId, enabled) }
    }

    fun setAddOnWeight(exerciseId: Long, enabled: Boolean) {
        viewModelScope.launch { dao.setAddOnWeight(exerciseId, enabled) }
    }

    /** Tap anywhere else → cancel, no write. */
    fun cancelEdit() {
        edit = null
    }

    /** Tap the checkmark → upsert today's log entry (one per day; undoable). */
    fun confirm() {
        val state = edit ?: return
        edit = null
        viewModelScope.launch {
            val today = currentDate()
            val existing = dao.getLogEntryForDate(state.setRowId, today)
            if (existing != null) {
                val updated = existing.copy(reps = state.reps, weight = state.weight, extraKg = state.extraKg)
                dao.updateLogEntry(updated)
                enqueueSync(today)
                undoRequest = UndoRequest("Updated today's log") { dao.updateLogEntry(existing); enqueueSync(today) }
            } else {
                val id = dao.insertLogEntry(
                    com.example.gym.data.LogEntryEntity(
                        setRowId = state.setRowId,
                        reps = state.reps,
                        weight = state.weight,
                        date = today,
                        // Starts from the row's latest add-on (see openWheels), so it carries over.
                        extraKg = state.extraKg,
                    ),
                )
                enqueueSync(today)
                undoRequest = UndoRequest("Logged today") { dao.deleteLogEntry(id); enqueueSync(today) }
            }
            if (state.weight != null) suggestWeightIncrementsIfDefault(state.setRowId)
        }
    }

    /** A detected weight-increment pattern offered via snackbar; applied only if the user taps it. */
    class WeightSuggestion(val exerciseId: Long, val message: String, val config: WeightConfig)

    var weightSuggestion by mutableStateOf<WeightSuggestion?>(null)
        private set

    // Each exercise is offered at most once per session, whether accepted or ignored, so a
    // declined suggestion doesn't come back on every log.
    private val suggestedExerciseIds = mutableSetOf<Long>()

    /**
     * Runs after each log: for an exercise still on the default wheel, checks its weight history for
     * a consistent equipment increment. Cheap by design — a primary-key lookup first, and the history
     * scan only for default-mode exercises not already offered this session.
     */
    private suspend fun suggestWeightIncrementsIfDefault(setRowId: Long) {
        val exerciseId = dao.exerciseIdOf(setRowId) ?: return
        if (exerciseId in suggestedExerciseIds) return
        val exercise = dao.getExercise(exerciseId) ?: return
        if (exercise.weightMode != WeightMode.DEFAULT) return
        val config = guessWeightConfig(dao.weightHistoryForExercise(exerciseId)) ?: return
        suggestedExerciseIds += exerciseId
        val step = when (config.mode) {
            WeightMode.POUNDS -> config.stepLbs?.let { "${trimFloat(it)} lb" }
            else -> config.stepKg?.let { "${trimFloat(it)} kg" }
        } ?: return
        weightSuggestion = WeightSuggestion(
            exerciseId = exerciseId,
            message = "${exercise.name} looks like $step steps",
            config = config,
        )
    }

    fun applyWeightSuggestion() {
        val s = weightSuggestion ?: return
        weightSuggestion = null
        saveWeightIncrements(s.exerciseId, s.config)
    }

    fun clearWeightSuggestion() {
        weightSuggestion = null
    }

    /** Queues [date]'s session for TrainHub upload and nudges the sync worker to try right away. */
    private suspend fun enqueueSync(date: LocalDate) {
        dao.enqueueDateForSync(com.example.gym.data.SyncQueueEntity(date = date))
        com.example.gym.sync.TrainHubSyncWorker.requestImmediateSync(getApplication())
    }

    /** Tap the ± cell → cycle NONE → UP → DOWN, persisted immediately. */
    fun cycleFlag(setRowId: Long, current: Flag) {
        val next = when (current) {
            Flag.NONE -> Flag.UP
            Flag.UP -> Flag.DOWN
            Flag.DOWN -> Flag.NONE
        }
        viewModelScope.launch { dao.updateFlag(setRowId, next) }
    }

    // ---- Phase 5: long-press menu, dialogs, undo -------------------------

    sealed interface RowDialog {
        data class EditNote(val setRowId: Long, val current: String?) : RowDialog
        data class Rename(val exerciseId: Long, val current: String) : RowDialog
        data class RenameArea(val areaId: Long, val current: String) : RowDialog
        data class RenameMuscleGroup(val muscleGroupId: Long, val current: String) : RowDialog
        data class RenameCategory(val categoryId: Long, val current: String) : RowDialog
        data object AddCategory : RowDialog
        data class AddMuscleGroup(val categoryId: Long) : RowDialog
        data class AddArea(val muscleGroupId: Long) : RowDialog
        data class AddExercise(val areaId: Long) : RowDialog
        data class WeightIncrements(val exerciseId: Long, val current: WeightConfig) : RowDialog
        data class MoveExercise(val exerciseId: Long) : RowDialog
        data class ConfirmDelete(val name: String, val sets: Int, val delete: () -> Unit) : RowDialog
    }

    /** A reversible action surfaced via snackbar. */
    class UndoRequest(val message: String, val perform: suspend () -> Unit)

    var menuForSetRow by mutableStateOf<Long?>(null)
        private set
    var menuForArea by mutableStateOf<Long?>(null)
        private set
    var menuForMuscleGroup by mutableStateOf<Long?>(null)
        private set
    var menuForCategory by mutableStateOf<Long?>(null)
        private set
    var dialog by mutableStateOf<RowDialog?>(null)
        private set
    var undoRequest by mutableStateOf<UndoRequest?>(null)
        private set

    fun openMenu(setRowId: Long) {
        cancelEdit()
        menuForSetRow = setRowId
    }

    fun closeMenu() {
        menuForSetRow = null
    }

    fun openAreaMenu(areaId: Long) {
        cancelEdit()
        menuForArea = areaId
    }

    fun closeAreaMenu() {
        menuForArea = null
    }

    fun openMuscleGroupMenu(muscleGroupId: Long) {
        cancelEdit()
        menuForMuscleGroup = muscleGroupId
    }

    fun closeMuscleGroupMenu() {
        menuForMuscleGroup = null
    }

    fun openCategoryMenu(categoryId: Long) {
        cancelEdit()
        menuForCategory = categoryId
    }

    fun closeCategoryMenu() {
        menuForCategory = null
    }

    fun showDialog(d: RowDialog) {
        menuForSetRow = null
        menuForArea = null
        menuForMuscleGroup = null
        menuForCategory = null
        dialog = d
    }

    fun dismissDialog() {
        dialog = null
    }

    fun saveNote(setRowId: Long, note: String?) {
        dialog = null
        val clean = note?.trim()?.takeUnless { it.isEmpty() }
        viewModelScope.launch { dao.updateNote(setRowId, clean) }
    }

    /** Clears a row's note, with an Undo that puts the old text back. */
    fun deleteNote(setRowId: Long, previous: String?) {
        if (previous.isNullOrBlank()) return
        viewModelScope.launch {
            dao.updateNote(setRowId, null)
            undoRequest = UndoRequest("Note deleted") { dao.updateNote(setRowId, previous) }
        }
    }

    fun saveRename(exerciseId: Long, name: String) {
        dialog = null
        val clean = name.trim()
        if (clean.isNotEmpty()) viewModelScope.launch { dao.renameExercise(exerciseId, clean) }
    }

    // ---- Add category / area / exercise ----------------------------------

    fun promptAddCategory() { dialog = RowDialog.AddCategory }
    fun promptAddMuscleGroup(categoryId: Long) { dialog = RowDialog.AddMuscleGroup(categoryId) }
    fun promptAddArea(muscleGroupId: Long) { dialog = RowDialog.AddArea(muscleGroupId) }
    fun promptAddExercise(areaId: Long) { dialog = RowDialog.AddExercise(areaId) }

    fun promptWeightIncrements(exerciseId: Long, current: WeightConfig) {
        showDialog(RowDialog.WeightIncrements(exerciseId, current))
    }

    fun saveWeightIncrements(exerciseId: Long, config: WeightConfig) {
        dialog = null
        viewModelScope.launch { writeWeightConfig(exerciseId, config) }
    }

    private suspend fun writeWeightConfig(exerciseId: Long, config: WeightConfig) {
        dao.updateWeightConfig(
            exerciseId = exerciseId,
            mode = config.mode,
            stepKg = config.stepKg,
            heavyThresholdKg = config.heavyThresholdKg,
            heavyStepKg = config.heavyStepKg,
            startLbs = config.startLbs,
            stepLbs = config.stepLbs,
            roundMode = config.roundMode,
        )
    }

    /** A short message surfaced via snackbar that has nothing to undo. */
    var notice by mutableStateOf<String?>(null)
        private set

    fun clearNotice() { notice = null }

    /**
     * Runs the history guess over every visible exercise still on the default wheel and applies
     * whatever it finds in one go (undoable). Exercises already configured are left alone, so
     * undo only ever has to put them back to the default wheel.
     */
    fun guessAllWeightIncrements() {
        viewModelScope.launch {
            val changed = mutableListOf<Long>()
            for (exercise in dao.allExercises()) {
                if (exercise.archived || exercise.weightMode != WeightMode.DEFAULT) continue
                val config = guessWeightConfig(dao.weightHistoryForExercise(exercise.id)) ?: continue
                writeWeightConfig(exercise.id, config)
                changed += exercise.id
            }
            // A pending suggestion for an exercise that was just configured is moot.
            if (weightSuggestion?.let { it.exerciseId in changed } == true) weightSuggestion = null
            if (changed.isEmpty()) {
                notice = "No exercise has a clear increment pattern yet"
                return@launch
            }
            val n = changed.size
            undoRequest = UndoRequest("Set increments for $n exercise${if (n == 1) "" else "s"}") {
                changed.forEach { writeWeightConfig(it, WeightConfig()) }
            }
        }
    }

    /** Looks at every weight ever logged for this exercise and guesses a [WeightConfig] from the
     *  pattern, or null if its history isn't consistent/plentiful enough to be confident. */
    suspend fun guessWeightConfigFor(exerciseId: Long): WeightConfig? =
        guessWeightConfig(dao.weightHistoryForExercise(exerciseId))

    fun promptMoveExercise(exerciseId: Long) {
        showDialog(RowDialog.MoveExercise(exerciseId))
    }

    fun moveExercise(exerciseId: Long, newAreaId: Long) {
        dialog = null
        viewModelScope.launch { dao.updateExerciseArea(exerciseId, newAreaId) }
    }

    /** Creates a muscle group inline from the move-exercise dialog, returning its new id. */
    suspend fun createMuscleGroupForMove(categoryId: Long, name: String): Long {
        val sortOrder = tree.value.categories.find { it.id == categoryId }?.muscleGroups?.size ?: 0
        return dao.insertMuscleGroup(
            com.example.gym.data.MuscleGroupEntity(categoryId = categoryId, name = name, sortOrder = sortOrder),
        )
    }

    /** Creates a muscle (area) inline from the move-exercise dialog, returning its new id. */
    suspend fun createAreaForMove(muscleGroupId: Long, name: String): Long {
        val sortOrder = tree.value.categories.flatMap { it.muscleGroups }
            .find { it.id == muscleGroupId }?.areas?.size ?: 0
        return dao.insertArea(
            com.example.gym.data.AreaEntity(muscleGroupId = muscleGroupId, name = name, sortOrder = sortOrder),
        )
    }

    fun addCategory(name: String) {
        dialog = null
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            val sortOrder = tree.value.categories.size
            dao.insertCategory(com.example.gym.data.CategoryEntity(name = clean, sortOrder = sortOrder))
        }
    }

    fun addMuscleGroup(categoryId: Long, name: String) {
        dialog = null
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            val sortOrder = tree.value.categories.find { it.id == categoryId }?.muscleGroups?.size ?: 0
            dao.insertMuscleGroup(
                com.example.gym.data.MuscleGroupEntity(categoryId = categoryId, name = clean, sortOrder = sortOrder),
            )
        }
    }

    fun addArea(muscleGroupId: Long, name: String) {
        dialog = null
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            val sortOrder = tree.value.categories.flatMap { it.muscleGroups }
                .find { it.id == muscleGroupId }?.areas?.size ?: 0
            dao.insertArea(com.example.gym.data.AreaEntity(muscleGroupId = muscleGroupId, name = clean, sortOrder = sortOrder))
        }
    }

    fun addExercise(areaId: Long, name: String) {
        dialog = null
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            // Seed one empty set row so the new exercise is immediately loggable.
            db.withTransaction {
                val exerciseId = dao.insertExercise(
                    com.example.gym.data.ExerciseEntity(areaId = areaId, name = clean),
                )
                dao.insertSetRow(com.example.gym.data.SetRowEntity(exerciseId = exerciseId))
            }
        }
    }

    fun saveRenameArea(areaId: Long, name: String) {
        dialog = null
        val clean = name.trim()
        if (clean.isNotEmpty()) viewModelScope.launch { dao.renameArea(areaId, clean) }
    }

    fun saveRenameMuscleGroup(muscleGroupId: Long, name: String) {
        dialog = null
        val clean = name.trim()
        if (clean.isNotEmpty()) viewModelScope.launch { dao.renameMuscleGroup(muscleGroupId, clean) }
    }

    fun saveRenameCategory(categoryId: Long, name: String) {
        dialog = null
        val clean = name.trim()
        if (clean.isNotEmpty()) viewModelScope.launch { dao.renameCategory(categoryId, clean) }
    }

    // ---- Delete exercise / area / category (undoable; restores the subtree) ----

    /** Deletes right away what has nothing logged in it; otherwise asks first, saying how much goes. */
    private fun confirmDelete(name: String?, loggedDates: suspend () -> List<LocalDate>, delete: () -> Unit) {
        menuForSetRow = null
        menuForArea = null
        menuForMuscleGroup = null
        menuForCategory = null
        viewModelScope.launch {
            val sets = loggedDates().size
            if (sets == 0) delete() else dialog = RowDialog.ConfirmDelete(name ?: "this row", sets, delete)
        }
    }

    fun askDeleteExercise(id: Long, name: String) =
        confirmDelete(name, { dao.loggedDatesUnder(exerciseId = id) }) { deleteExercise(id) }

    fun askDeleteArea(id: Long, name: String) =
        confirmDelete(name, { dao.loggedDatesUnder(areaId = id) }) { deleteArea(id) }

    fun askDeleteMuscleGroup(id: Long, name: String) =
        confirmDelete(name, { dao.loggedDatesUnder(muscleGroupId = id) }) { deleteMuscleGroup(id) }

    fun askDeleteCategory(id: Long, name: String) =
        confirmDelete(name, { dao.loggedDatesUnder(categoryId = id) }) { deleteCategory(id) }

    fun askDeleteRow(id: Long) = confirmDelete(null, { dao.loggedDatesUnder(setRowId = id) }) { deleteRow(id) }

    /** Days that lost (or regained) sets need re-delivering to TrainHub. */
    private suspend fun enqueueSync(entries: List<com.example.gym.data.LogEntryEntity>) =
        entries.map { it.date }.distinct().forEach { enqueueSync(it) }

    private fun deleteExercise(exerciseId: Long) {
        menuForSetRow = null
        viewModelScope.launch {
            val exercise = dao.getExercise(exerciseId) ?: return@launch
            val rows = dao.setRowsOf(exerciseId)
            val entries = rows.flatMap { dao.getEntriesFor(it.id) }
            dao.deleteExercise(exerciseId)
            enqueueSync(entries)
            undoRequest = UndoRequest("Exercise deleted") {
                db.withTransaction {
                    dao.insertExercise(exercise)
                    rows.forEach { dao.insertSetRow(it) }
                    entries.forEach { dao.insertLogEntry(it) }
                }
                enqueueSync(entries)
            }
        }
    }

    private fun deleteArea(areaId: Long) {
        menuForArea = null
        viewModelScope.launch {
            val area = dao.getArea(areaId) ?: return@launch
            val exercises = dao.exercisesOf(areaId)
            val rows = exercises.flatMap { dao.setRowsOf(it.id) }
            val entries = rows.flatMap { dao.getEntriesFor(it.id) }
            dao.deleteArea(areaId)
            enqueueSync(entries)
            undoRequest = UndoRequest("Area deleted") {
                db.withTransaction {
                    dao.insertArea(area)
                    exercises.forEach { dao.insertExercise(it) }
                    rows.forEach { dao.insertSetRow(it) }
                    entries.forEach { dao.insertLogEntry(it) }
                }
                enqueueSync(entries)
            }
        }
    }

    private fun deleteMuscleGroup(muscleGroupId: Long) {
        menuForMuscleGroup = null
        viewModelScope.launch {
            val group = dao.getMuscleGroup(muscleGroupId) ?: return@launch
            val areas = dao.areasOf(muscleGroupId)
            val exercises = areas.flatMap { dao.exercisesOf(it.id) }
            val rows = exercises.flatMap { dao.setRowsOf(it.id) }
            val entries = rows.flatMap { dao.getEntriesFor(it.id) }
            dao.deleteMuscleGroup(muscleGroupId)
            enqueueSync(entries)
            undoRequest = UndoRequest("Muscle group deleted") {
                db.withTransaction {
                    dao.insertMuscleGroup(group)
                    areas.forEach { dao.insertArea(it) }
                    exercises.forEach { dao.insertExercise(it) }
                    rows.forEach { dao.insertSetRow(it) }
                    entries.forEach { dao.insertLogEntry(it) }
                }
                enqueueSync(entries)
            }
        }
    }

    private fun deleteCategory(categoryId: Long) {
        menuForCategory = null
        viewModelScope.launch {
            val category = dao.getCategory(categoryId) ?: return@launch
            val groups = dao.muscleGroupsOf(categoryId)
            val areas = groups.flatMap { dao.areasOf(it.id) }
            val exercises = areas.flatMap { dao.exercisesOf(it.id) }
            val rows = exercises.flatMap { dao.setRowsOf(it.id) }
            val entries = rows.flatMap { dao.getEntriesFor(it.id) }
            dao.deleteCategory(categoryId)
            enqueueSync(entries)
            undoRequest = UndoRequest("Category deleted") {
                db.withTransaction {
                    dao.insertCategory(category)
                    groups.forEach { dao.insertMuscleGroup(it) }
                    areas.forEach { dao.insertArea(it) }
                    exercises.forEach { dao.insertExercise(it) }
                    rows.forEach { dao.insertSetRow(it) }
                    entries.forEach { dao.insertLogEntry(it) }
                }
                enqueueSync(entries)
            }
        }
    }

    fun addSetRow(setRowId: Long) {
        menuForSetRow = null
        viewModelScope.launch {
            val exerciseId = dao.exerciseIdOf(setRowId) ?: return@launch
            dao.insertSetRow(com.example.gym.data.SetRowEntity(exerciseId = exerciseId))
        }
    }

    fun archive(exerciseId: Long) {
        menuForSetRow = null
        viewModelScope.launch {
            dao.setExerciseArchived(exerciseId, true)
            undoRequest = UndoRequest("Archived") { dao.setExerciseArchived(exerciseId, false) }
        }
    }

    fun resurrect(exerciseId: Long) {
        menuForSetRow = null
        viewModelScope.launch { dao.setExerciseArchived(exerciseId, false) }
    }

    private fun deleteRow(setRowId: Long) {
        menuForSetRow = null
        viewModelScope.launch {
            try {
                // Capture for undo (the row plus its full history) before deleting.
                val row = dao.getSetRow(setRowId)
                val entries = dao.getEntriesFor(setRowId)
                // The history goes explicitly, in one transaction with the row, rather than relying
                // on the foreign-key cascade alone.
                db.withTransaction {
                    dao.deleteEntriesFor(setRowId)
                    dao.deleteSetRow(setRowId)
                }
                enqueueSync(entries)
                if (row != null) {
                    undoRequest = UndoRequest("Row deleted") {
                        db.withTransaction {
                            dao.insertSetRow(row)
                            entries.forEach { dao.insertLogEntry(it) }
                        }
                        enqueueSync(entries)
                    }
                }
            } catch (e: Exception) {
                // Never fail silently: say what went wrong.
                notice = "Couldn't delete the row: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun performUndo() {
        val req = undoRequest ?: return
        undoRequest = null
        weightSuggestion = null // may have been derived from the log being undone
        viewModelScope.launch { req.perform() }
    }

    fun clearUndo() {
        undoRequest = null
    }

    // ---- Import (replace entire DB from a previously exported JSON) --------

    var pendingImportJson by mutableStateOf<String?>(null)
        private set
    var importResult by mutableStateOf<String?>(null)
        private set

    fun offerImport(json: String) { pendingImportJson = json }
    fun dismissImport() { pendingImportJson = null }
    fun clearImportResult() { importResult = null }

    fun confirmImport() {
        val json = pendingImportJson ?: return
        pendingImportJson = null
        viewModelScope.launch {
            val result = com.example.gym.data.seed.Importer.import(db, json)
            importResult = when (result) {
                is com.example.gym.data.seed.Importer.Result.Success ->
                    "Imported ${result.entries} entries across ${result.categories} categories"
                is com.example.gym.data.seed.Importer.Result.Failure ->
                    "Import failed: ${result.message}"
            }
        }
    }
}

// Stable keys for expansion state, namespaced by level so ids never collide.
fun categoryKey(id: Long) = "C$id"
fun muscleGroupKey(id: Long) = "G$id"
fun areaKey(id: Long) = "A$id"
fun exerciseKey(id: Long) = "E$id"
