package dev.upwake.url.build

import org.gradle.api.Plugin
import org.gradle.api.Project

class DataPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val resourceDir = project.layout.projectDirectory.dir("src/main/resources/dev/upwake/url/data")
        val classificationDir = project.layout.projectDirectory.dir("data/classification")
        project.tasks.register("updateIanaData", UpdateIanaDataTask::class.java) {
            it.group = GROUP
            it.description = "Downloads the IANA registries and regenerates the bundled data."
            it.resourceDir.set(resourceDir)
            it.classificationDir.set(classificationDir)
            it.summaryFile.set(project.layout.buildDirectory.file("data-update/summary.md"))
        }
        project.tasks.register("updateUnicodeData", UpdateUnicodeDataTask::class.java) {
            it.group = GROUP
            it.description = "Downloads the Unicode data of the pinned version and regenerates the IDNA and NFC tables."
            it.versionFile.set(project.layout.projectDirectory.file("data/unicode.properties"))
            it.resourceFile.set(resourceDir.file("unicode.bin"))
            it.testResourceDir.set(project.layout.projectDirectory.dir("src/test/resources/unicode"))
        }
        val checkClassification =
            project.tasks.register("checkClassification", CheckClassificationTask::class.java) {
                it.group = GROUP
                it.description = "Checks that every registry entry is classified and every classification matches the registry."
                it.resourceDir.set(resourceDir)
                it.classificationDir.set(classificationDir)
                it.reportFile.set(project.layout.buildDirectory.file("data-check/classification.txt"))
            }
        project.pluginManager.withPlugin("base") {
            project.tasks.named("check").configure { it.dependsOn(checkClassification) }
        }
    }

    private companion object {
        const val GROUP = "data"
    }
}
