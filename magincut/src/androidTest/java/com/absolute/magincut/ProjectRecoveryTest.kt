package com.absolute.magincut

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.magincut.data.ClipEntity
import com.absolute.magincut.data.CutDatabase
import com.absolute.magincut.data.MotionLayerEntity
import com.absolute.magincut.data.ProjectEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectRecoveryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "cut-recovery-test.db"

    @After fun cleanup() { context.deleteDatabase(name) }

    @Test fun projectsAndMotionLayersSurviveCloseAndReopen() = runBlocking {
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, CutDatabase::class.java, name).build()
        val db = open()
        val dao = db.dao()
        dao.insertProject(ProjectEntity("p", "Project", 100))
        dao.insertClip(ClipEntity("c", "p", "content://test/video", "clip", 1_000, 3_000, 0))
        dao.insertLayer(MotionLayerEntity("l", "c", "Hello", "RISE", "CENTER", 1_000, 3_000, 0))
        db.close()
        val reopened = open()
        try {
            assertEquals("Project", reopened.dao().projects().first().single().name)
            assertEquals("Hello", reopened.dao().layers("c").single().text)
            reopened.dao().deleteProject("p")
            assertEquals(0, reopened.dao().clips("p").first().size)
            assertEquals(0, reopened.dao().layers("c").size)
        } finally { reopened.close() }
    }

    @Test fun migrationKeepsExistingProjectAndAddsLayersTable() = runBlocking {
        context.deleteDatabase(name)
        // Recreate the actual version-1 schema, including the child foreign key and index.
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { sql ->
            sql.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, `formatVersion` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            sql.execSQL("CREATE TABLE IF NOT EXISTS `clips` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `uri` TEXT NOT NULL, `name` TEXT NOT NULL, `inUs` INTEGER NOT NULL, `outUs` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sql.execSQL("CREATE INDEX IF NOT EXISTS `index_clips_projectId` ON `clips` (`projectId`)")
            sql.execSQL("INSERT INTO `projects` VALUES ('p', 'Old project', 100, 1)")
            sql.execSQL("INSERT INTO `clips` VALUES ('c', 'p', 'content://test/video', 'clip', 0, 1000, 0)")
            sql.version = 1
        }
        val migrated = Room.databaseBuilder(context, CutDatabase::class.java, name)
            .addMigrations(CutDatabase.MIGRATION_1_2, CutDatabase.MIGRATION_2_3).build()
        try {
            assertEquals("Old project", migrated.dao().projects().first().single().name)
            assertEquals(1, migrated.dao().clips("p").first().size)
            // v3 columns arrive with safe defaults for pre-existing rows.
            val upgradedClip = migrated.dao().clipsOnce("p").single()
            assertEquals(1f, upgradedClip.speed, 0f)
            assertEquals(1f, upgradedClip.volume, 0f)
            assertEquals(0, upgradedClip.rotate)
            assertEquals("NONE", upgradedClip.filter)
            // motion_layers was created empty by MIGRATION_1_2, so style-column reads are
            // verified on the first inserted row (a missing ALTER would fail this insert).
            migrated.dao().insertLayer(MotionLayerEntity("l", "c", "New title", "POP", "TOP", 0, 1000, 0))
            val upgradedLayer = migrated.dao().layers("c").single()
            assertEquals("New title", upgradedLayer.text)
            assertNull(upgradedLayer.colorHex)
            assertEquals(0, upgradedLayer.bgMode)
            assertEquals(0, upgradedLayer.sizeMode)
            assertEquals(0, upgradedLayer.uppercase)
            assertEquals(0, upgradedLayer.outlined)
        } finally { migrated.close() }
    }
}
