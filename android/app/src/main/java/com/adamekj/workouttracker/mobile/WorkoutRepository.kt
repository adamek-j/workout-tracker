package com.adamekj.workouttracker.mobile

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

class WorkoutRepository(private val database: WorkoutDatabase) {
    suspend fun load(): JSONObject = withContext(Dispatchers.IO) {
        database.withTransaction {
            val dao = database.workouts()
            val exercises = dao.exercises().groupBy { it.dayDate }
            val sets = dao.sets().groupBy { it.exerciseKey }
            val workouts = JSONArray()
            for (day in dao.days()) {
                val dayExercises = JSONArray()
                for (exercise in exercises[day.date].orEmpty()) {
                    val exerciseSets = JSONArray()
                    for (set in sets[exercise.key].orEmpty()) {
                        exerciseSets.put(JSONObject().apply {
                            put("id", set.id)
                            put("weightKg", set.weightKg)
                            put("reps", set.reps)
                            set.loggedGroup?.let { put("loggedGroup", it) }
                        })
                    }
                    dayExercises.put(JSONObject().apply {
                        put("exerciseId", exercise.exerciseId)
                        put("name", exercise.name)
                        put("muscleGroups", JSONArray(exercise.muscleGroupsJson))
                        put("sets", exerciseSets)
                    })
                }
                workouts.put(JSONObject().apply {
                    put("date", day.date)
                    day.finishedAt?.let { put("finishedAt", it) }
                    put("exercises", dayExercises)
                })
            }
            JSONObject().put("version", 1).put("workouts", workouts)
        }
    }

    suspend fun save(payload: JSONObject) = withContext(Dispatchers.IO) {
        // Validate the entire incoming snapshot BEFORE deleting any existing rows.
        val snapshot = Snapshot.parse(payload)
        database.withTransaction {
            val dao = database.workouts()
            dao.clearDays()
            dao.insertDays(snapshot.days)
            dao.insertExercises(snapshot.exercises)
            dao.insertSets(snapshot.sets)
        }
    }
}

private data class Snapshot(
    val days: List<WorkoutDay>,
    val exercises: List<WorkoutExercise>,
    val sets: List<WorkoutSet>,
) {
    companion object {
        private val groups = setOf(
            "CHEST", "BACK", "BICEPS", "TRICEPS", "SHOULDERS",
            "LEGS", "GLUTES", "CORE", "FOREARMS", "NECK",
        )

        private fun JSONObject.text(key: String): String {
            val value = get(key)
            require(value is String && value.isNotBlank()) { "Invalid $key" }
            return value
        }

        private fun JSONObject.number(key: String): Double {
            val value = get(key)
            require(value is Number && value.toDouble().isFinite()) { "Invalid $key" }
            return value.toDouble()
        }

        fun parse(payload: JSONObject): Snapshot {
            require(payload.get("version") == 1) { "Unsupported history version" }
            val days = mutableListOf<WorkoutDay>()
            val exercises = mutableListOf<WorkoutExercise>()
            val sets = mutableListOf<WorkoutSet>()
            val dates = mutableSetOf<String>()
            val setIds = mutableSetOf<String>()
            val workouts = payload.getJSONArray("workouts")
            for (dayIndex in 0 until workouts.length()) {
                val day = workouts.getJSONObject(dayIndex)
                val date = day.text("date")
                require(LocalDate.parse(date).toString() == date && dates.add(date)) { "Invalid/duplicate date" }
                val finishedAt = if (day.has("finishedAt")) day.text("finishedAt") else null
                finishedAt?.let { Instant.parse(it) }
                days.add(WorkoutDay(date, finishedAt))
                val dayExercises = day.getJSONArray("exercises")
                val exerciseIds = mutableSetOf<Long>()
                for (exerciseIndex in 0 until dayExercises.length()) {
                    val exercise = dayExercises.getJSONObject(exerciseIndex)
                    val id = exercise.number("exerciseId")
                    require(id > 0 && id <= 9_007_199_254_740_991.0 && id % 1.0 == 0.0 && exerciseIds.add(id.toLong())) {
                        "Invalid/duplicate exercise ID"
                    }
                    val key = "$date:${id.toLong()}"
                    val muscleGroups = exercise.getJSONArray("muscleGroups")
                    require(muscleGroups.length() > 0)
                    val exerciseGroups = (0 until muscleGroups.length()).map {
                        val group = muscleGroups.get(it)
                        require(group is String && group in groups) { "Invalid muscle group" }
                        group
                    }
                    exercises.add(WorkoutExercise(
                        key, date, id.toLong(), exercise.text("name"), muscleGroups.toString(), exerciseIndex,
                    ))
                    val exerciseSets = exercise.getJSONArray("sets")
                    for (setIndex in 0 until exerciseSets.length()) {
                        val set = exerciseSets.getJSONObject(setIndex)
                        val setId = set.text("id")
                        require(setIds.add(setId)) { "Duplicate set ID" }
                        val weight = set.number("weightKg")
                        val reps = set.number("reps")
                        require(weight >= 0 && reps >= 1 && reps <= Int.MAX_VALUE && reps % 1.0 == 0.0) { "Invalid set values" }
                        val loggedGroup = if (set.has("loggedGroup")) set.text("loggedGroup") else null
                        require(loggedGroup == null || loggedGroup in exerciseGroups) { "Invalid logged group" }
                        sets.add(WorkoutSet(setId, key, weight, reps.toInt(), loggedGroup, setIndex))
                    }
                }
            }
            return Snapshot(days, exercises, sets)
        }
    }
}
