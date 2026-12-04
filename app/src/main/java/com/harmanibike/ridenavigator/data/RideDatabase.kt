package com.harmanibike.ridenavigator.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    val gpxFilePath: String? = null,
    val maxSpeedKmh: Double = 0.0
)

@Entity(
    tableName = "ride_points",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("rideId"), Index(value = ["rideId", "recordedAt"])]
)
data class RidePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val recordedAt: Long
)

@Entity(tableName = "active_ride_session")
data class ActiveRideSessionEntity(
    @PrimaryKey val id: Int = 1,
    val bikeType: String,
    val startedAt: Long,
    val elapsedMillis: Long,
    val distanceMeters: Double,
    val elevationGainMeters: Double,
    val maxSpeedKmh: Double,
    val isPaused: Boolean
)

@Entity(
    tableName = "active_ride_points",
    foreignKeys = [
        ForeignKey(
            entity = ActiveRideSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index(value = ["sessionId", "recordedAt"])]
)
data class ActiveRidePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Int = 1,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val recordedAt: Long
)

@Dao
interface RideDao {
    @Insert
    suspend fun insert(ride: RideEntity): Long

    @Insert
    suspend fun insertPoints(points: List<RidePointEntity>)

    @Insert
    suspend fun insertActivePoint(point: ActiveRidePointEntity)

    @Insert
    suspend fun insertActiveSession(session: ActiveRideSessionEntity)

    @Update
    suspend fun updateActiveSession(session: ActiveRideSessionEntity)

    @Transaction
    suspend fun saveActiveSession(session: ActiveRideSessionEntity) {
        if (getActiveSession() == null) insertActiveSession(session)
        else updateActiveSession(session)
    }

    @Query("SELECT * FROM active_ride_session WHERE id = 1 LIMIT 1")
    suspend fun getActiveSession(): ActiveRideSessionEntity?

    @Query("SELECT * FROM active_ride_points WHERE sessionId = 1 ORDER BY recordedAt ASC")
    suspend fun getActivePoints(): List<ActiveRidePointEntity>

    @Query("DELETE FROM active_ride_session WHERE id = 1")
    suspend fun clearActiveSession()

    @Query("SELECT * FROM ride_points WHERE rideId = :rideId ORDER BY recordedAt ASC")
    suspend fun getPoints(rideId: Long): List<RidePointEntity>

    @Query("SELECT * FROM rides ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<RideEntity>>

    @Query("SELECT * FROM rides WHERE id = :id")
    suspend fun findById(id: Long): RideEntity?

    @Query("SELECT * FROM rides ORDER BY startedAt DESC")
    suspend fun getAllOnce(): List<RideEntity>

    @Query("SELECT * FROM rides WHERE title = :title AND startedAt = :startedAt LIMIT 1")
    suspend fun findByTitleAndStartedAt(title: String, startedAt: Long): RideEntity?

    @Query("DELETE FROM rides WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [RideEntity::class, RidePointEntity::class, ActiveRideSessionEntity::class, ActiveRidePointEntity::class],
    version = 4,
    exportSchema = true
)
abstract class RideDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS active_ride_session (id INTEGER NOT NULL PRIMARY KEY, bikeType TEXT NOT NULL, startedAt INTEGER NOT NULL, elapsedMillis INTEGER NOT NULL, distanceMeters REAL NOT NULL, elevationGainMeters REAL NOT NULL, maxSpeedKmh REAL NOT NULL, isPaused INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS active_ride_points (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, altitudeMeters REAL NOT NULL, accuracyMeters REAL NOT NULL, recordedAt INTEGER NOT NULL, FOREIGN KEY(sessionId) REFERENCES active_ride_session(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_active_ride_points_sessionId ON active_ride_points (sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_active_ride_points_sessionId_recordedAt ON active_ride_points (sessionId, recordedAt)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rides ADD COLUMN maxSpeedKmh REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rides ADD COLUMN gpxFilePath TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS ride_points (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, rideId INTEGER NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, altitudeMeters REAL NOT NULL, accuracyMeters REAL NOT NULL, recordedAt INTEGER NOT NULL, FOREIGN KEY(rideId) REFERENCES rides(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ride_points_rideId ON ride_points (rideId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ride_points_rideId_recordedAt ON ride_points (rideId, recordedAt)")
            }
        }
    }
}
