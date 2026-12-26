package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "engines")
data class SavedEngineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val kind: String,
    val binaryPath: String?,
    val packageName: String?,
    val abi: String,
    val hashMb: Int,
    val threads: Int,
    val ponder: Boolean,
    val multiPv: Int,
    val skillLevel: Int,
    val contempt: Int,
    val moveOverheadMs: Int,
    val customOptionsSerialized: String,
    val status: String,
    val diagnosticNote: String,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pgn_games")
data class SavedPgnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val event: String,
    val white: String,
    val black: String,
    val date: String,
    val result: String,
    val eco: String,
    val initialFen: String,
    val movesCount: Int,
    val rawPgn: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "match_records")
data class MatchRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val engineWhiteName: String,
    val engineBlackName: String,
    val result: String,
    val movesCount: Int,
    val moveTimeSec: Int,
    val rawPgn: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface EngineDao {
    @Query("SELECT * FROM engines ORDER BY installedAt ASC")
    fun observeAll(): Flow<List<SavedEngineEntity>>

    @Query("SELECT COUNT(*) FROM engines")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(engine: SavedEngineEntity)

    @Query("DELETE FROM engines WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PgnDao {
    @Query("SELECT * FROM pgn_games ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedPgnEntity>>

    @Query("SELECT * FROM pgn_games ORDER BY createdAt ASC")
    suspend fun getAll(): List<SavedPgnEntity>

    @Query("SELECT COUNT(*) FROM pgn_games")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(game: SavedPgnEntity): Long

    @Query("DELETE FROM pgn_games WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MatchRecordDao {
    @Query("SELECT * FROM match_records ORDER BY createdAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<MatchRecordEntity>>

    @Query("SELECT * FROM match_records ORDER BY createdAt ASC")
    suspend fun getAll(): List<MatchRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: MatchRecordEntity): Long

    @Query("DELETE FROM match_records")
    suspend fun clearAll()
}

@Database(
    entities = [SavedEngineEntity::class, SavedPgnEntity::class, MatchRecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun engineDao(): EngineDao
    abstract fun pgnDao(): PgnDao
    abstract fun matchRecordDao(): MatchRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "neon_chess_uci.db"
                ).build().also { INSTANCE = it }
            }
    }
}
