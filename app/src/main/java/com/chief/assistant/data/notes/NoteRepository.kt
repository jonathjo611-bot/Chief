package com.chief.assistant.data.notes

import android.content.Context
import androidx.room.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val tags: String = ""
)

@Dao
interface NoteDao {
    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Query("SELECT * FROM notes ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<NoteEntity>

    @Query("SELECT * FROM notes ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE content LIKE '%' || :q || '%' ORDER BY createdAtMs DESC")
    suspend fun search(q: String): List<NoteEntity>

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM notes")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM notes")
    suspend fun count(): Int
}

@Database(entities = [NoteEntity::class], version = 1, exportSchema = false)
abstract class ChiefDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}

@Singleton
class NoteRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val db = Room.databaseBuilder(
        context.applicationContext,
        ChiefDatabase::class.java,
        "chief.db"
    ).fallbackToDestructiveMigration().build()

    private val dao = db.noteDao()

    suspend fun saveNote(content: String): NoteEntity {
        val entity = NoteEntity(content = content.trim())
        val id = dao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun getRecent(limit: Int = 5): List<NoteEntity> = dao.getRecent(limit)

    suspend fun getNotesAsText(limit: Int = 5): String {
        val notes = getRecent(limit)
        if (notes.isEmpty()) return "You have no saved notes."
        if (notes.size == 1) return "Your note: ${notes[0].content}"
        return "Your ${notes.size} recent notes: " +
               notes.mapIndexed { i, n -> "${i + 1}. ${n.content}" }.joinToString(". ")
    }

    fun observeAll(): Flow<List<NoteEntity>> = dao.observeAll()

    suspend fun deleteNote(id: Long) = dao.delete(id)
    suspend fun clear() = dao.clear()
    suspend fun count() = dao.count()
}
