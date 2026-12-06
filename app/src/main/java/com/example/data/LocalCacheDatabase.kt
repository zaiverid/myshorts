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

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_videos")
data class CachedVideoEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val username: String,
    val userAvatarUrl: String?,
    val userVerified: Boolean,
    val videoUrl: String,
    val thumbnailUrl: String?,
    val title: String,
    val description: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val soundName: String,
    val likeCount: Long,
    val commentCount: Long,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface RecentSearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY searchedAtMs DESC LIMIT 15")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearAll()
}

@Dao
interface CachedVideoDao {
    @Query("SELECT * FROM cached_videos ORDER BY cachedAtMs DESC LIMIT 50")
    fun observeCachedVideos(): Flow<List<CachedVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(videos: List<CachedVideoEntity>)

    @Query("DELETE FROM cached_videos")
    suspend fun clearAll()
}

@Database(
    entities = [RecentSearchEntity::class, CachedVideoEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalCacheDatabase : RoomDatabase() {
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun cachedVideoDao(): CachedVideoDao

    companion object {
        @Volatile
        private var INSTANCE: LocalCacheDatabase? = null

        fun getInstance(context: Context): LocalCacheDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalCacheDatabase::class.java,
                    "myshorts_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
