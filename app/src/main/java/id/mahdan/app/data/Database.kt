package id.mahdan.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.Mentor
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.Setoran
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter fun intsToText(value: List<Int>) = value.joinToString(",")
    @TypeConverter fun textToInts(value: String) = if (value.isEmpty()) emptyList() else value.split(',').map(String::toInt)
    @TypeConverter fun stringsToText(value: List<String>) = value.joinToString("\n")
    @TypeConverter fun textToStrings(value: String) = if (value.isEmpty()) emptyList() else value.split('\n')
}

@Dao
interface SetoranDao {
    @Query("SELECT * FROM setoran WHERE box = :box ORDER BY createdAt DESC")
    fun observe(box: Box): Flow<List<Setoran>>

    @Query("SELECT * FROM setoran WHERE id = :id")
    fun observe(id: String): Flow<Setoran?>

    @Query("SELECT * FROM setoran WHERE id = :id")
    suspend fun get(id: String): Setoran?

    @Query("SELECT * FROM setoran WHERE driveFileId = :fileId")
    suspend fun getByDriveId(fileId: String): Setoran?

    @Query("SELECT * FROM setoran")
    suspend fun all(): List<Setoran>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(setoran: Setoran): Long

    @Update
    suspend fun update(setoran: Setoran)

    @Query("DELETE FROM setoran WHERE id = :id")
    suspend fun delete(id: String)

    /** Satu-satunya jalan mengubah setoran, supaya UI dan pekerja latar tidak saling menimpa. */
    @Transaction
    suspend fun change(id: String, block: (Setoran) -> Setoran): Setoran? {
        val current = get(id) ?: return null
        val next = block(current)
        if (next != current) update(next)
        return next
    }
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM note WHERE setoranId = :setoranId ORDER BY startMs IS NULL, startMs, createdAt")
    fun observe(setoranId: String): Flow<List<Note>>

    @Query("SELECT * FROM note WHERE setoranId = :setoranId")
    suspend fun forSetoran(setoranId: String): List<Note>

    @Upsert
    suspend fun upsert(note: Note)

    @Insert
    suspend fun insertAll(notes: List<Note>)

    @Query("DELETE FROM note WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM note WHERE setoranId = :setoranId AND author = :author")
    suspend fun deleteBy(setoranId: String, author: NoteAuthor)

    @Query("UPDATE note SET done = :done WHERE id = :id")
    suspend fun setDone(id: String, done: Boolean)

    @Transaction
    suspend fun replaceAi(setoranId: String, notes: List<Note>) {
        deleteBy(setoranId, NoteAuthor.AI)
        insertAll(notes)
    }
}

@Dao
interface MentorDao {
    @Query("SELECT * FROM mentor ORDER BY name")
    fun observe(): Flow<List<Mentor>>

    @Upsert
    suspend fun upsert(mentor: Mentor)

    @Delete
    suspend fun delete(mentor: Mentor)
}

@Database(entities = [Setoran::class, Note::class, Mentor::class], version = 1)
@TypeConverters(Converters::class)
abstract class MahdanDatabase : RoomDatabase() {
    abstract fun setoran(): SetoranDao
    abstract fun notes(): NoteDao
    abstract fun mentors(): MentorDao
}
