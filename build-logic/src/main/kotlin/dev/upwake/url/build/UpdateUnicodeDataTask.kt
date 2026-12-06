package dev.upwake.url.build

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.util.Properties

abstract class UpdateUnicodeDataTask : DefaultTask() {
    @get:Internal
    abstract val versionFile: RegularFileProperty

    @get:Internal
    abstract val resourceFile: RegularFileProperty

    @get:Internal
    abstract val testResourceDir: DirectoryProperty

    init {
        doNotTrackState("Downloads Unicode data")
    }

    @TaskAction
    fun update() {
        val properties = Properties()
        versionFile
            .get()
            .asFile
            .reader()
            .use(properties::load)
        val version = checkNotNull(properties.getProperty("unicode.version")) { "No unicode.version in ${versionFile.get()}" }
        val base = "https://www.unicode.org/Public/$version/"
        val files =
            listOf(
                "idna/IdnaMappingTable.txt",
                "ucd/UnicodeData.txt",
                "ucd/DerivedNormalizationProps.txt",
                "ucd/extracted/DerivedBidiClass.txt",
                "ucd/extracted/DerivedJoiningType.txt",
                "ucd/extracted/DerivedCombiningClass.txt",
                "ucd/extracted/DerivedGeneralCategory.txt",
            ).map { Source.download(base + it) }
        files.forEach { check(it.text.contains(version) || it.url.endsWith("UnicodeData.txt")) { "${it.url} is not version $version" } }
        val tables =
            UnicodeTables(version, files).build(
                files[0].text,
                files[1].text,
                files[2].text,
                files[3].text,
                files[4].text,
                files[5].text,
                files[6].text,
            )
        val resource = resourceFile.get().asFile
        resource.parentFile.mkdirs()
        resource.writeBytes(tables)
        logger.lifecycle("Wrote $resource (${tables.size} bytes)")
        val testDir = testResourceDir.get().asFile
        testDir.mkdirs()
        listOf("idna/IdnaTestV2.txt", "ucd/NormalizationTest.txt").forEach {
            val source = Source.download(base + it)
            File(testDir, it.substringAfterLast('/')).writeBytes(source.bytes)
        }
    }
}
