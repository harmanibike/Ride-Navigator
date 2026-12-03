package com.harmanibike.ridenavigator.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val bikeType: String,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val elevationGainMeters: Double,
    val startedAt: Long,
    val gpxFilePath: String? = null
)

@Dao
interface RideDao {
    @Insert
    suspend fun insert(ride: RideEntity): Long

    @Query("SELECT * FROM rides ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<RideEntity>>

    @Query("SELECT * FROM rides WHERE id = :id")
    suspend fun findById(id: Long): RideEntity?

    @Query("DELETE FROM rides WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [RideEntity::class], version = 1, exportSchema = true)
abstract class RideDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao
}
