package com.mathis.mandala.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The background photos stay out of Android's cloud backup (REV-6 F12): favourites keep their photos,
 * and a backup over 25 MB would be dropped as a whole. Both rule files, and both named in the manifest.
 */
class BackupRulesTest {
    private val main = File("src/main")

    @Test
    fun backgroundPhotosAreLeftOutOfTheBackup() {
        val manifest = File(main, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        val exclude = "<exclude domain=\"file\" path=\"backgrounds/\" />"
        assertTrue(File(main, "res/xml/backup_rules.xml").readText().contains(exclude))
        val cloud = File(main, "res/xml/data_extraction_rules.xml").readText().substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        assertTrue(cloud.contains(exclude))
    }
}
