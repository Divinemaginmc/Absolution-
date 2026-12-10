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
    val position: Int,
    /** Playback/export speed multiplier;1 = realtime. */
    val speed: Float = 1f,
    /** Audio gain0..1;0 mutes. */
    val volume: Float = 1f,
    /** Clockwise rotation in degrees:0,90,180 or270. */
    val rotate: Int = 0,
    /** Color filter name from the editor's filter set. */
    val filter: String = "NONE",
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
    val zIndex: Int,
    /** Title color as "RRGGBB"; null keeps the preset's automatic color. */
    val colorHex: String? = null,
    /**0 = none,1 = pill,2 = box. */
    val bgMode: Int = 0,
    /**0 = auto,1 = small,2 = large. */
    val sizeMode: Int = 0,
    val uppercase: Int = 0,
    val outlined: Int = 0,
)

@Dao
interface CutDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun projects(): Flow<List<ProjectEntity>>
    @Query("SELECT * FROM clips WHERE projectId = :projectId ORDER BY position, id") fun clips(projectId: String): Flow<List<ClipEntity>>
    @Query("SELECT * FROM clips WHERE projectId = :projectId ORDER BY position, id") suspend fun clipsOnce(projectId: String): List<ClipEntity>
    @Query("SELECT * FROM clips WHERE id = :id") suspend fun clip(id: String): ClipEntity?
    @Query("SELECT COALESCE(MAX(position), -1) FROM clips WHERE projectId = :projectId") suspend fun maxPosition(projectId: String): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertProject(project: ProjectEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertClip(clip: ClipEntity)
    @Update suspend fun updateClip(clip: ClipEntity)
    @Query("UPDATE clips SET position = position + 1 WHERE projectId = :projectId AND position > :position") suspend fun shiftAfter(projectId: String, position: Int)
    @Query("UPDATE projects SET updatedAt = :time WHERE id = :id") suspend fun touch(id: String, time: Long)
    @Query("UPDATE projects SET name = :name WHERE id = :id") suspend fun renameProject(id: String, name: String)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun deleteProject(id: String)
    @Query("DELETE FROM clips WHERE id = :id") suspend fun deleteClip(id: String)
    @Query("DELETE FROM clips WHERE projectId = :projectId") suspend fun clearClips(projectId: String)
    @Query("SELECT * FROM motion_layers WHERE clipId = :clipId ORDER BY zIndex, id") fun observeLayers(clipId: String): Flow<List<MotionLayerEntity>>
    @Query("SELECT motion_layers.* FROM motion_layers INNER JOIN clips ON clips.id = motion_layers.clipId WHERE clips.projectId = :projectId ORDER BY motion_layers.clipId, motion_layers.zIndex, motion_layers.id") fun observeProjectLayers(projectId: String): Flow<List<MotionLayerEntity>>
    @Query("SELECT * FROM motion_layers WHERE clipId = :clipId ORDER BY zIndex, id") suspend fun layers(clipId: String): List<MotionLayerEntity>
    @Query("SELECT * FROM motion_layers WHERE id = :id") suspend fun layer(id: String): MotionLayerEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertLayer(layer: MotionLayerEntity)
    @Update suspend fun updateLayer(layer: MotionLayerEntity)
    @Query("DELETE FROM motion_layers WHERE id = :id") suspend fun deleteLayer(id: String)
}

@Database(entities = [ProjectEntity::class, ClipEntity::class, MotionLayerEntity::class], version = 3, exportSchema = false)
abstract class CutDatabase : RoomDatabase() {
    abstract fun dao(): CutDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `motion_layers` (
                    `id` TEXT NOT NULL, `clipId` TEXT NOT NULL, `text` TEXT NOT NULL,
                    `preset` TEXT NOT NULL, `placement` TEXT NOT NULL,
                    `startUs` INTEGER NOT NULL, `endUs` INTEGER NOT NULL, `zIndex` INTEGER NOT NULL, PRIMARY KEY(`id`),
                    FOREIGN KEY(`clipId`) REFERENCES `clips` (`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )""".trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_motion_layers_clipId` ON `motion_layers` (`clipId`)")
            }
        }
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `speed` REAL NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `volume` REAL NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `rotate` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `clips` ADD COLUMN `filter` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE `motion_layers` ADD COLUMN `colorHex` TEXT")
                db.execSQL("ALTER TABLE `motion_layers` ADD COLUMN `bgMode` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `motion_layers` ADD COLUMN `sizeMode` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `motion_layers` ADD COLUMN `uppercase` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `motion_layers` ADD COLUMN `outlined` INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile private var instance: CutDatabase? = null
        fun get(context: Context): CutDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CutDatabase::class.java, "magin-cut.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
