package com.adamekj.workouttracker.mobile

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val name = "test-${java.util.UUID.randomUUID()}.db"
    private var database = Room.databaseBuilder(context, WorkoutDatabase::class.java, name).build()

    private fun history() = JSONObject("""
        {"version":1,"workouts":[{"date":"2026-12-01","finishedAt":"2026-12-01T18:00:00Z","exercises":[
          {"exerciseId":3,"name":"Lat Pulldown","muscleGroups":["BACK"],"sets":[
            {"id":"a","weightKg":55.5,"reps":12,"loggedGroup":"BACK"},
            {"id":"b","weightKg":60,"reps":10}
          ]}
        ]}]}
    """.trimIndent())

    @After fun cleanup() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test fun historySurvivesDatabaseReopenAndCanBeReopenedAndDeleted() = runBlocking {
        WorkoutRepository(database).save(history())
        database.close()
        database = Room.databaseBuilder(context, WorkoutDatabase::class.java, name).build()
        val repository = WorkoutRepository(database)
        val restored = repository.load()
        val day = restored.getJSONArray("workouts").getJSONObject(0)
        assertEquals("2026-12-01T18:00:00Z", day.getString("finishedAt"))
        val sets = day.getJSONArray("exercises").getJSONObject(0).getJSONArray("sets")
        assertEquals(55.5, sets.getJSONObject(0).getDouble("weightKg"), 0.001)
        assertEquals(10, sets.getJSONObject(1).getInt("reps"))
        assertFalse(sets.getJSONObject(1).has("loggedGroup"))
        day.remove("finishedAt")
        sets.remove(0)
        repository.save(restored)
        val updated = repository.load().getJSONArray("workouts").getJSONObject(0)
        assertFalse(updated.has("finishedAt"))
        assertEquals("b", updated.getJSONArray("exercises").getJSONObject(0).getJSONArray("sets").getJSONObject(0).getString("id"))
        repository.save(JSONObject("""{"version":1,"workouts":[]}"""))
        assertEquals(0, repository.load().getJSONArray("workouts").length())
    }

    @Test fun invalidSnapshotDoesNotErasePreviousHistory() = runBlocking {
        val repository = WorkoutRepository(database)
        repository.save(history())
        val invalid = history()
        invalid.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises")
            .getJSONObject(0).getJSONArray("sets").getJSONObject(0).put("reps", -1)
        val failure = runCatching { repository.save(invalid) }
        assertTrue(failure.isFailure)
        val stored = repository.load().getJSONArray("workouts").getJSONObject(0)
        assertEquals(12, stored.getJSONArray("exercises").getJSONObject(0)
            .getJSONArray("sets").getJSONObject(0).getInt("reps"))
    }
}
