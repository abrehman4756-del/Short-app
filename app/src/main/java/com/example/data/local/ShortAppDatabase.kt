package com.example.data.local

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

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String, // VIDEO, PHOTO, COLLAGE
    val thumbnailPath: String?,
    val projectJson: String,
    val durationMs: Long,
    val aspectRatio: String,
    val isDraft: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val fileName: String,
    val contentUri: String,
    val mediaType: String, // VIDEO or IMAGE
    val resolutionLabel: String,
    val fps: Int,
    val fileSizeBytes: Long,
    val createdAt: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC LIMIT 10")
    fun observeRecentProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isDraft = 1 ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatestDraft(): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameProject(id: String, title: String, updatedAt: Long)

    @Query("UPDATE projects SET isDraft = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markCompleted(id: String, updatedAt: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ExportHistoryDao {
    @Query("SELECT * FROM export_history ORDER BY createdAt DESC LIMIT 20")
    fun observeExports(): Flow<List<ExportHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ExportHistoryEntity)
}

@Database(
    entities = [ProjectEntity::class, ExportHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ShortAppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun exportHistoryDao(): ExportHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: ShortAppDatabase? = null

        fun getInstance(context: Context): ShortAppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShortAppDatabase::class.java,
                    "short_app_studio.db"
                ).build().also { INSTANCE = it }
            }
    }
}
