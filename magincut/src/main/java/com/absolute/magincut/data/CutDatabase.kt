package com.absolute.magincut.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAt: Long,
    val formatVersion: Int = 1
)

@Entity(
    tableName = "clips",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["projectId"])]
)
data class ClipEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val uri: String,
    val name: String,
    val inUs: Long,
    val outUs: Long,
    val position: Int
)

// Time bounds are absolute source-media microseconds. This preserves animation phase after a split.
@Entity(
    tableName = "motion_layers",
    foreignKeys = [ForeignKey(entity = ClipEntity::class, parentColumns = ["id"], childColumns = ["clipId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["clipId"])]
)
data class MotionLayerEntity(
    @PrimaryKey val id: String,
    val clipId: String,
    val text: String,
    val preset: String,
    val placement: String,
    val startUs: Long,
    val endUs: Long,
    val zIndex: Int
)

@Dao
interface CutDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun projects(): Flow<List<ProjectEntity>>
    @Query("SELECT * FROM clips WHERE projectId = :projectId ORDER BY position, id") fun clips(projectId: String): Flow<List<ClipEntity>>
    @Query("SELECT * FROM clips WHERE id = :id") suspend fun clip(id: String): ClipEntity?
    @Query("SELECT COALESCE(MAX(position), -1) FROM clips WHERE projectId = :projectId") suspend fun maxPosition(projectId: String): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertProject(project: ProjectEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertClip(clip: ClipEntity)
    @Update suspend fun updateClip(clip: ClipEntity)
    @Query("UPDATE clips SET position = position + 1 WHERE projectId = :projectId AND position > :position") suspend fun shiftAfter(projectId: String, position: Int)
    @Query("UPDATE projects SET updatedAt = :time WHERE id = :id") suspend fun touch(id: String, time: Long)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun deleteProject(id: String)
    @Query("SELECT * FROM motion_layers WHERE clipId = :clipId ORDER BY zIndex, id") fun observeLayers(clipId: String): Flow<List<MotionLayerEntity>>
    @Query("SELECT * FROM motion_layers WHERE clipId = :clipId ORDER BY zIndex, id") suspend fun layers(clipId: String): List<MotionLayerEntity>
    @Query("SELECT * FROM motion_layers WHERE id = :id") suspend fun layer(id: String): MotionLayerEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertLayer(layer: MotionLayerEntity)
    @Update suspend fun updateLayer(layer: MotionLayerEntity)
    @Query("DELETE FROM motion_layers WHERE id = :id") suspend fun deleteLayer(id: String)
}

@Database(entities = [ProjectEntity::class, ClipEntity::class, MotionLayerEntity::class], version = 2, exportSchema = false)
abstract class CutDatabase : RoomDatabase() {
    abstract fun dao(): CutDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `motion_layers` (
                    `id` TEXT NOT NULL, `clipId` TEXT NOT NULL, `text` TEXT NOT NULL,
                    `preset` TEXT NOT NULL, `placement` TEXT NOT NULL, `startUs` INTEGER NOT NULL,
                    `endUs` INTEGER NOT NULL, `zIndex` INTEGER NOT NULL, PRIMARY KEY(`id`),
                    FOREIGN KEY(`clipId`) REFERENCES `clips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )""".trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_motion_layers_clipId` ON `motion_layers` (`clipId`)")
            }
        }
        @Volatile private var instance: CutDatabase? = null
        fun get(context: Context): CutDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CutDatabase::class.java, "magin-cut.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
