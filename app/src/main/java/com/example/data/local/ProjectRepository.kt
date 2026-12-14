package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import com.example.model.CollageProjectState
import com.example.model.PhotoProjectState
import com.example.model.ProjectType
import com.example.model.VideoProjectState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StorageStats(
    val tempCacheBytes: Long,
    val projectsBytes: Long,
    val totalAppMediaBytes: Long
)

class ProjectRepository(private val context: Context) {
    private val db = ShortAppDatabase.getInstance(context)
    private val projectDao = db.projectDao()
    private val exportDao = db.exportHistoryDao()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val videoAdapter = moshi.adapter(VideoProjectState::class.java)
    private val photoAdapter = moshi.adapter(PhotoProjectState::class.java)
    private val collageAdapter = moshi.adapter(CollageProjectState::class.java)

    val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()
    val recentProjects: Flow<List<ProjectEntity>> = projectDao.observeRecentProjects()
    val latestDraft: Flow<ProjectEntity?> = projectDao.observeLatestDraft()
    val exportHistory: Flow<List<ExportHistoryEntity>> = exportDao.observeExports()

    suspend fun saveVideoProject(
        state: VideoProjectState,
        thumbnail: Bitmap? = null,
        isDraft: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val existing = projectDao.getById(state.projectId)
        val thumbPath = thumbnail?.let { saveThumbnail(state.projectId, it) } ?: existing?.thumbnailPath
        val now = System.currentTimeMillis()
        projectDao.upsert(
            ProjectEntity(
                id = state.projectId,
                title = state.title,
                type = ProjectType.VIDEO.name,
                thumbnailPath = thumbPath,
                projectJson = videoAdapter.toJson(state),
                durationMs = state.totalDurationMs,
                aspectRatio = state.aspectRatio.label,
                isDraft = isDraft,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    suspend fun savePhotoProject(
        state: PhotoProjectState,
        thumbnail: Bitmap? = null,
        isDraft: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val existing = projectDao.getById(state.projectId)
        val thumbPath = thumbnail?.let { saveThumbnail(state.projectId, it) } ?: existing?.thumbnailPath
        val now = System.currentTimeMillis()
        projectDao.upsert(
            ProjectEntity(
                id = state.projectId,
                title = state.title,
                type = ProjectType.PHOTO.name,
                thumbnailPath = thumbPath,
                projectJson = photoAdapter.toJson(state),
                durationMs = 0L,
                aspectRatio = "Photo",
                isDraft = isDraft,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    suspend fun saveCollageProject(
        state: CollageProjectState,
        thumbnail: Bitmap? = null,
        isDraft: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val existing = projectDao.getById(state.projectId)
        val thumbPath = thumbnail?.let { saveThumbnail(state.projectId, it) } ?: existing?.thumbnailPath
        val now = System.currentTimeMillis()
        projectDao.upsert(
            ProjectEntity(
                id = state.projectId,
                title = state.title,
                type = ProjectType.COLLAGE.name,
                thumbnailPath = thumbPath,
                projectJson = collageAdapter.toJson(state),
                durationMs = 0L,
                aspectRatio = state.aspectRatio.label,
                isDraft = isDraft,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    suspend fun loadVideoProject(projectId: String): VideoProjectState? = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(projectId) ?: return@withContext null
        runCatching { videoAdapter.fromJson(entity.projectJson) }.getOrNull()
    }

    suspend fun loadPhotoProject(projectId: String): PhotoProjectState? = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(projectId) ?: return@withContext null
        runCatching { photoAdapter.fromJson(entity.projectJson) }.getOrNull()
    }

    suspend fun loadCollageProject(projectId: String): CollageProjectState? = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(projectId) ?: return@withContext null
        runCatching { collageAdapter.fromJson(entity.projectJson) }.getOrNull()
    }

    suspend fun renameProject(id: String, newTitle: String) {
        val entity = projectDao.getById(id) ?: return
        val now = System.currentTimeMillis()
        val updatedJson = when (entity.type) {
            ProjectType.VIDEO.name -> videoAdapter.fromJson(entity.projectJson)?.copy(title = newTitle)?.let { videoAdapter.toJson(it) }
            ProjectType.PHOTO.name -> photoAdapter.fromJson(entity.projectJson)?.copy(title = newTitle)?.let { photoAdapter.toJson(it) }
            ProjectType.COLLAGE.name -> collageAdapter.fromJson(entity.projectJson)?.copy(title = newTitle)?.let { collageAdapter.toJson(it) }
            else -> null
        }
        if (updatedJson != null) {
            projectDao.upsert(entity.copy(title = newTitle, projectJson = updatedJson, updatedAt = now))
        } else {
            projectDao.renameProject(id, newTitle, now)
        }
    }

    suspend fun markDraftDismissed(id: String) {
        projectDao.markCompleted(id, System.currentTimeMillis())
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(id)
        entity?.thumbnailPath?.let { File(it).delete() }
        projectDao.deleteById(id)
    }

    suspend fun duplicateProject(id: String) = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(id) ?: return@withContext
        val newId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val copiedTitle = "${entity.title} (Copy)"
        val newThumb = entity.thumbnailPath?.let { src ->
            val srcFile = File(src)
            if (srcFile.exists()) {
                val dstFile = File(thumbnailsDir(), "$newId.jpg")
                srcFile.copyTo(dstFile, overwrite = true)
                dstFile.absolutePath
            } else null
        }
        projectDao.upsert(
            entity.copy(
                id = newId,
                title = copiedTitle,
                thumbnailPath = newThumb,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun recordExport(
        projectId: String,
        fileName: String,
        contentUri: String,
        mediaType: String,
        resolutionLabel: String,
        fps: Int,
        fileSizeBytes: Long
    ) {
        exportDao.insert(
            ExportHistoryEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                fileName = fileName,
                contentUri = contentUri,
                mediaType = mediaType,
                resolutionLabel = resolutionLabel,
                fps = fps,
                fileSizeBytes = fileSizeBytes,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    private fun thumbnailsDir(): File =
        File(context.filesDir, "thumbnails").apply { mkdirs() }

    private fun saveThumbnail(projectId: String, bitmap: Bitmap): String {
        val file = File(thumbnailsDir(), "$projectId.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        return file.absolutePath
    }

    suspend fun computeStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val cacheBytes = dirSize(context.cacheDir)
        val filesBytes = dirSize(context.filesDir)
        StorageStats(
            tempCacheBytes = cacheBytes,
            projectsBytes = filesBytes,
            totalAppMediaBytes = cacheBytes + filesBytes
        )
    }

    suspend fun clearTempFiles(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "builtin_audio") {
                child.deleteRecursively()
            }
        }
        val after = dirSize(context.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
