package com.example.gym.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/** Direction marker shown next to a set row: NONE → no marker, UP → +, DOWN → −. */
enum class Flag { NONE, UP, DOWN }

/**
 * How an exercise's weight wheel/manual-entry values are generated.
 * DEFAULT: the app's usual 0.5kg-step list (0..300).
 * STEP: a fixed kg step (e.g. dumbbells = 2kg), optionally switching to a heavier step once a
 * threshold weight is reached (e.g. barbells: 0.5kg below 50kg, 1kg at/above it).
 * POUNDS: the equipment's real increments are in pounds (e.g. a machine stacked in 5lb plates);
 * a starting weight + interval in lbs is converted to kg per entry and rounded per [WeightRoundMode].
 */
enum class WeightMode { DEFAULT, STEP, POUNDS }

/**
 * How a POUNDS-mode step is rounded when converted to kg. UP/DOWN/NEAREST work at 0.1kg precision;
 * WHOLE_KG rounds to the nearest whole kg, matching machines whose plates are printed with
 * whole-kg labels (e.g. 280 lb = "127kg").
 */
enum class WeightRoundMode { UP, DOWN, NEAREST, WHOLE_KG }

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

/** Muscle group (e.g. Chest, Arms) — sits between a category (UPPER/LOWER) and a muscle (area). */
@Entity(
    tableName = "muscle_group",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("categoryId")],
)
data class MuscleGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

/** A muscle (e.g. Upper chest, Biceps). Historically called "area"; now nested under a muscle group. */
@Entity(
    tableName = "area",
    foreignKeys = [
        ForeignKey(
            entity = MuscleGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["muscleGroupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("muscleGroupId")],
)
data class AreaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val muscleGroupId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(
    tableName = "exercise",
    foreignKeys = [
        ForeignKey(
            entity = AreaEntity::class,
            parentColumns = ["id"],
            childColumns = ["areaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("areaId")],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val areaId: Long,
    val name: String,
    val archived: Boolean = false,
    // ---- Custom weight increments (null/DEFAULT = the app's normal 0.5kg-step wheel) ----
    val weightMode: WeightMode = WeightMode.DEFAULT,
    val weightStepKg: Float? = null,
    val weightHeavyThresholdKg: Float? = null,
    val weightHeavyStepKg: Float? = null,
    val weightStartLbs: Float? = null,
    val weightStepLbs: Float? = null,
    val weightRoundMode: WeightRoundMode = WeightRoundMode.UP,
    /**
     * Whether this exercise tracks a hand-added weight on top of the pin/bar (see
     * [LogEntryEntity.extraKg]). Off by default; turning it on shows the add-on in the tree rows
     * and gives the inline editor an add-on wheel.
     */
    val addOnWeight: Boolean = false,
    /**
     * How much 1 kg of add-on counts compared with 1 kg on the pin/bar, for analysis only (charts,
     * estimated 1RM, the progress index). On a machine with a descending resistance profile a plate
     * on the lever loads the weakest point where the stack is lightest, so it counts for more than
     * its kilos. 1 = as logged. Logged values themselves are never changed by it.
     */
    val addOnFactor: Float = 1f,
    /**
     * Whether the logged weight is added on top of the lifter's body weight (weighted dips and
     * pull-ups: "+30" means body weight plus 30), rather than the whole load. Analysis then reads
     * each set's load as the body weight on that day plus the logged weight (none = body weight
     * alone). Logged values themselves are never changed by it.
     */
    val bodyweightBase: Boolean = false,
)

/**
 * A thing tracked over time (e.g. "Bench press working set A"). Multiple parallel set rows
 * under one exercise are normal. Owns an immutable history of [LogEntryEntity] rows.
 */
@Entity(
    tableName = "set_row",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId")],
)
data class SetRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val note: String? = null,
    val flag: Flag = Flag.NONE,
)

/** One body-weight measurement per day (unique constraint on date). */
@Entity(tableName = "body_weight", indices = [Index("date", unique = true)])
data class BodyWeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weight: Float,
    @ColumnInfo(name = "date") val date: LocalDate,
)

/**
 * One row per calendar date that has unsynced changes to upload to TrainHub. Logging (or
 * editing/deleting) any entry on a date upserts this to synced=false; the periodic sync worker
 * re-delivers the WHOLE day's session on every attempt (the server doesn't merge/diff), then
 * flips synced=true only after a confirmed 201.
 */
@Entity(tableName = "sync_queue", indices = [Index("date", unique = true)])
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val synced: Boolean = false,
    val attempts: Int = 0,
    val lastAttemptAt: Long? = null,
    val lastError: String? = null,
)

/** Same pattern as [SyncQueueEntity] but for `POST /body-metrics` — a separate endpoint/queue. */
@Entity(tableName = "body_metrics_sync_queue", indices = [Index("date", unique = true)])
data class BodyMetricsSyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val synced: Boolean = false,
    val attempts: Int = 0,
    val lastAttemptAt: Long? = null,
    val lastError: String? = null,
)

/**
 * One immutable logged data point for a set row. reps/weight are nullable: the seed contains
 * genuine nulls (bodyweight movements have no weight; one row has unknown reps).
 */
@Entity(
    tableName = "log_entry",
    foreignKeys = [
        ForeignKey(
            entity = SetRowEntity::class,
            parentColumns = ["id"],
            childColumns = ["setRowId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("setRowId"), Index("date")],
)
data class LogEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setRowId: Long,
    val reps: Float?,
    val weight: Float?,
    @ColumnInfo(name = "date") val date: LocalDate,
    /**
     * Weight added by hand on top of [weight] (clip-on plates on a stack machine, say) — [weight]
     * stays the pin/bar value so it keeps matching the exercise's weight wheel. Null = none. New
     * entries inherit it from the row's latest entry, so it only needs setting when it changes.
     */
    val extraKg: Float? = null,
)
