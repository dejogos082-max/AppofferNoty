package com.example.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Unlimited local persistent memory table for MK Intelligence.
 * Stores personal learnings, explicitly taught rules, query outcomes,
 * and offline mirrors of collective cloud memory without an arbitrary row cap.
 */
@Entity(
    tableName = "mk_memories",
    indices = [
        Index(value = ["scope", "updatedAtMillis"]),
        Index(value = ["topicKey"])
    ]
)
data class MkMemoryEntity(
    @PrimaryKey val id: String,
    /** LOCAL_PERSONAL | TAUGHT_RULE | COLLECTIVE_MIRROR */
    val scope: String,
    /** PREFERENCE | TAUGHT_FACT | QUERY_OUTCOME | CATEGORY_AFFINITY */
    val memoryType: String,
    val topicKey: String,
    val title: String,
    val content: String,
    val category: String = "",
    val keywordsCsv: String = "",
    val winningOfferId: String = "",
    val winningOfferTitle: String = "",
    val priceReference: Double = 0.0,
    val avgDiscount: Int = 0,
    val reinforcements: Int = 1,
    val confidenceScore: Double = 70.0,
    val syncedToCloud: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface MkMemoryDao {

    @Query("SELECT * FROM mk_memories ORDER BY reinforcements DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<MkMemoryEntity>>

    @Query("SELECT * FROM mk_memories WHERE scope = :scope ORDER BY updatedAtMillis DESC")
    fun observeByScope(scope: String): Flow<List<MkMemoryEntity>>

    @Query("SELECT * FROM mk_memories WHERE scope IN ('LOCAL_PERSONAL', 'TAUGHT_RULE') ORDER BY updatedAtMillis DESC")
    fun observePersonalAndTaught(): Flow<List<MkMemoryEntity>>

    @Query("SELECT COUNT(*) FROM mk_memories")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM mk_memories WHERE scope = :scope")
    fun observeCountByScope(scope: String): Flow<Int>

    @Query("SELECT * FROM mk_memories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MkMemoryEntity?

    @Query("SELECT * FROM mk_memories WHERE topicKey = :topicKey AND scope = :scope LIMIT 1")
    suspend fun getByTopicAndScope(topicKey: String, scope: String): MkMemoryEntity?

    @Query(
        """
        SELECT * FROM mk_memories
        WHERE LOWER(title) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(content) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(keywordsCsv) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(category) LIKE '%' || LOWER(:query) || '%'
        ORDER BY reinforcements DESC, confidenceScore DESC, updatedAtMillis DESC
        LIMIT :limit
        """
    )
    suspend fun searchRelevant(query: String, limit: Int = 40): List<MkMemoryEntity>

    @Query("SELECT * FROM mk_memories ORDER BY reinforcements DESC, updatedAtMillis DESC LIMIT :limit")
    suspend fun getTopMemories(limit: Int = 120): List<MkMemoryEntity>

    @Upsert
    suspend fun upsert(entity: MkMemoryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MkMemoryEntity>)

    @Query("DELETE FROM mk_memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM mk_memories WHERE scope = :scope")
    suspend fun clearScope(scope: String)
}
