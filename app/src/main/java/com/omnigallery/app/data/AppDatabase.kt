package com.omnigallery.app.data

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

/** ML Kit results for one media item, keyed by its MediaStore uri string. */
@Entity(tableName = "media_index")
data class MediaIndexEntity(
    @PrimaryKey val uri: String,
    val labels: String,        // comma-separated lowercase labels
    val ocrText: String,       // lowercase recognised text
    val faceCount: Int,
    val blurScore: Double,     // Laplacian variance; -1 = not computed
    val indexedAtMs: Long,
)

@Entity(tableName = "item_state")
data class ItemStateEntity(
    @PrimaryKey val uri: String,
    val favourite: Boolean = false,
    val locked: Boolean = false,
)

@Entity(tableName = "manual_tag", primaryKeys = ["uri", "tag"])
data class ManualTagEntity(
    val uri: String,
    val tag: String,
)

@Dao
interface GalleryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIndex(entity: MediaIndexEntity)

    @Query("SELECT * FROM media_index")
    fun observeIndex(): Flow<List<MediaIndexEntity>>

    @Query("SELECT uri FROM media_index")
    suspend fun indexedUris(): List<String>

    @Query("DELETE FROM media_index")
    suspend fun clearIndex()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(entity: ItemStateEntity)

    @Query("SELECT * FROM item_state")
    fun observeStates(): Flow<List<ItemStateEntity>>

    @Query("SELECT * FROM item_state WHERE uri = :uri")
    suspend fun state(uri: String): ItemStateEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTag(entity: ManualTagEntity)

    @Query("DELETE FROM manual_tag WHERE uri = :uri AND tag = :tag")
    suspend fun removeTag(uri: String, tag: String)

    @Query("SELECT * FROM manual_tag")
    fun observeTags(): Flow<List<ManualTagEntity>>
}

@Database(
    entities = [MediaIndexEntity::class, ItemStateEntity::class, ManualTagEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): GalleryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "omnigallery.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
