package com.bodymist.openbudgetbook.data.repository

import androidx.room.Room
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class BudgetSchemaTest {
    @Test fun exportedSchemaMatchesCreatedDatabase() {
        val schema = JSONObject(File("schemas/${BudgetDatabase::class.java.name}/1.json").readText())
            .getJSONObject("database")
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BudgetDatabase::class.java).build()
        try {
            val sqlite = db.openHelper.readableDatabase
            assertEquals(schema.getInt("version"), sqlite.version)
            sqlite.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(schema.getString("identityHash"), cursor.getString(0))
            }
            val tables = mutableSetOf<String>()
            sqlite.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                assertTrue(tables.contains(entities.getJSONObject(index).getString("tableName")))
            }
        } finally {
            db.close()
        }
    }
}
