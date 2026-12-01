package com.adamekj.workouttracker.mobile

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Room

@Entity(tableName = "workout_days")
data class WorkoutDay(
    @PrimaryKey val date: String,
    val finishedAt: String?,
)

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [ForeignKey(
        entity = WorkoutDay::class,
        parentColumns = ["date"], childColumns = ["dayDate"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("dayDate")],
)
data class WorkoutExercise(
    @PrimaryKey val key: String,
    val dayDate: String,
    val exerciseId: Long,
    val name: String,
    val muscleGroupsJson: String,
    val position: Int,
)

@Entity(
    tableName = "exercise_sets",
    foreignKeys = [ForeignKey(
        entity = WorkoutExercise::class,
        parentColumns = ["key"], childColumns = ["exerciseKey"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("exerciseKey")],
)
data class WorkoutSet(
    @PrimaryKey val id: String,
    val exerciseKey: String,
    val weightKg: Double,
    val reps: Int,
    val loggedGroup: String?,
    val position: Int,
)

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_days ORDER BY date")
    fun days(): List<WorkoutDay>

    @Query("SELECT * FROM workout_exercises ORDER BY dayDate, position")
    fun exercises(): List<WorkoutExercise>

    @Query("SELECT * FROM exercise_sets ORDER BY exerciseKey, position")
    fun sets(): List<WorkoutSet>

    @Query("DELETE FROM workout_days")
    fun clearDays()

    @Insert fun insertDays(days: List<WorkoutDay>)
    @Insert fun insertExercises(exercises: List<WorkoutExercise>)
    @Insert fun insertSets(sets: List<WorkoutSet>)
}

@Database(
    entities = [WorkoutDay::class, WorkoutExercise::class, WorkoutSet::class],
    version = 1,
    exportSchema = true,
)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workouts(): WorkoutDao

    companion object {
        @Volatile private var instance: WorkoutDatabase? = null

        fun get(context: Context): WorkoutDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, WorkoutDatabase::class.java, "workouts.db",
            ).build().also { instance = it }
        }
    }
}
