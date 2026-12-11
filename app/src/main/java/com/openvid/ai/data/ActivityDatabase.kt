package com.openvid.ai.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "requests")
data class RequestEntity(
    @PrimaryKey val requestId: String, val conversationId: String, val userMessageRef: Long, val responseRef: Long,
    val startedAt: Long, val completedAt: Long?, val phase: String, val errorKind: String?, val errorMessage: String?,
)

@Entity(
    tableName = "activities", primaryKeys = ["requestId", "id"], indices = [Index("requestId")],
    foreignKeys = [ForeignKey(RequestEntity::class, ["requestId"], ["requestId"], onDelete = ForeignKey.CASCADE)]
)
data class ActivityEntity(
    val requestId: String, val id: String, val orderIndex: Int, val title: String, val description: String,
    val type: String, val status: String, val startedAt: Long?, val completedAt: Long?, val metadataJson: String,
    val errorKind: String?, val errorMessage: String?,
)

data class RequestWithActivities(
    @Embedded val request: RequestEntity,
    @Relation(parentColumn = "requestId", entityColumn = "requestId") val activities: List<ActivityEntity>,
)

@Dao
abstract class ActivityDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertRequest(r: RequestEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertActivities(a: List<ActivityEntity>)
    @Transaction open suspend fun saveAll(r: RequestEntity, a: List<ActivityEntity>) { insertRequest(r); insertActivities(a) }
    @Transaction @Query("SELECT * FROM requests WHERE conversationId = :cid ORDER BY startedAt")
    abstract fun observeConversation(cid: String): Flow<List<RequestWithActivities>>
    @Transaction @Query("SELECT * FROM requests WHERE requestId = :rid") abstract suspend fun get(rid: String): RequestWithActivities?
    @Query("UPDATE requests SET phase='FAILED', errorKind='STREAMING_INTERRUPTED', errorMessage='The app closed before this request finished.', completedAt=startedAt WHERE phase='RUNNING' AND startedAt < :before")
    abstract suspend fun markInterrupted(before: Long)
    @Query("DELETE FROM requests") abstract suspend fun clearAll()
    @Query("DELETE FROM requests WHERE conversationId = :cid") abstract suspend fun clearConversation(cid: String)
}

@Database(entities = [RequestEntity::class, ActivityEntity::class], version = 1, exportSchema = false)
abstract class ActivityDatabase : RoomDatabase() {
    abstract fun dao(): ActivityDao
    companion object {
        @Volatile private var inst: ActivityDatabase? = null
        fun get(ctx: Context): ActivityDatabase = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, ActivityDatabase::class.java, "activity.db").build().also { inst = it }
        }
    }
}
