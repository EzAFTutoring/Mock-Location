package com.gpssimlab.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_locations")
data class SavedLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** JSON array of [lat, lng] the user placed. */
    val waypointsJson: String,
    /** JSON array of [lat, lng] actually travelled (road-snapped path, or same as waypoints). */
    val pathJson: String,
    val mode: String,
    val distanceMeters: Double,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface SavedLocationDao {
    @Query("SELECT * FROM saved_locations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedLocationEntity>>

    @Insert
    suspend fun insert(entity: SavedLocationEntity): Long

    @Query("UPDATE saved_locations SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM saved_locations WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RouteEntity>>

    @Insert
    suspend fun insert(entity: RouteEntity): Long

    @Query("UPDATE routes SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [SavedLocationEntity::class, RouteEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedLocationDao(): SavedLocationDao
    abstract fun routeDao(): RouteDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "gps_sim_lab.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
