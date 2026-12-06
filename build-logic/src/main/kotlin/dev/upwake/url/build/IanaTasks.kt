package dev.upwake.url.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

internal object DataFiles {
    const val TLDS = "tlds.tsv"
    const val SPECIAL_USE = "special-use.tsv"
    const val URI_SCHEMES = "uri-schemes.tsv"
    const val IPV4_SPECIAL = "ipv4-special.tsv"
    const val IPV6_SPECIAL = "ipv6-special.tsv"
    const val SPECIAL_USE_CLASSIFICATION = "special-use.tsv"
    const val IP_CLASSIFICATION = "ip.tsv"

    fun read(file: File): TsvResource = TsvResource.read(file) ?: throw GradleException("Missing data file $file")
}

abstract class UpdateIanaDataTask : DefaultTask() {
    @get:Internal
    abstract val resourceDir: DirectoryProperty

    @get:Internal
    abstract val classificationDir: DirectoryProperty

    @get:Internal
    abstract val summaryFile: RegularFileProperty

    init {
        doNotTrackState("Downloads live IANA data")
    }

    @TaskAction
    fun update() {
        val dir = resourceDir.get().asFile
        val summary = Summary()
        val tlds = IanaData.tlds(Source.download(IanaData.TLD_URL))
        val specialUse = IanaData.specialUse(Source.download(IanaData.SPECIAL_USE_URL))
        val ipv4 = IanaData.ipSpecial(Source.download(IanaData.IPV4_SPECIAL_URL), "iana-ipv4-special-registry-1")
        val ipv6 = IanaData.ipSpecial(Source.download(IanaData.IPV6_SPECIAL_URL), "iana-ipv6-special-registry-1")
        listOf(
            Triple(DataFiles.TLDS, "Top-level domains (version ${tlds.header["Version"]})", tlds),
            Triple(DataFiles.SPECIAL_USE, "Special-Use Domain Names", specialUse),
            Triple(DataFiles.URI_SCHEMES, "URI Schemes", IanaData.uriSchemes(Source.download(IanaData.URI_SCHEMES_URL))),
            Triple(DataFiles.IPV4_SPECIAL, "IPv4 Special-Purpose Address Space", ipv4),
            Triple(DataFiles.IPV6_SPECIAL, "IPv6 Special-Purpose Address Space", ipv6),
        ).forEach { (name, title, resource) ->
            val file = File(dir, name)
            summary.diff(title, TsvResource.read(file), resource)
            if (resource.writeIfRowsChanged(file)) {
                logger.lifecycle("Updated $file")
            }
        }
        val classification = classificationDir.get().asFile
        summary.unclassified(
            "special-use names",
            Classification.unclassifiedSpecialUse(specialUse, DataFiles.read(File(classification, DataFiles.SPECIAL_USE_CLASSIFICATION))),
        )
        summary.unclassified(
            "IP ranges",
            Classification.unclassifiedIp(listOf(ipv4, ipv6), DataFiles.read(File(classification, DataFiles.IP_CLASSIFICATION))),
        )
        val output = summaryFile.get().asFile
        output.parentFile.mkdirs()
        output.writeText(summary.render())
        logger.lifecycle("Summary written to $output")
    }
}

abstract class CheckClassificationTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resourceDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val classificationDir: DirectoryProperty

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @TaskAction
    fun verify() {
        val resources = resourceDir.get().asFile
        val classification = classificationDir.get().asFile
        val errors =
            Classification.checkSpecialUse(
                DataFiles.read(File(resources, DataFiles.SPECIAL_USE)),
                DataFiles.read(File(classification, DataFiles.SPECIAL_USE_CLASSIFICATION)),
            ) +
                Classification.checkIp(
                    listOf(
                        DataFiles.read(File(resources, DataFiles.IPV4_SPECIAL)),
                        DataFiles.read(File(resources, DataFiles.IPV6_SPECIAL)),
                    ),
                    DataFiles.read(File(classification, DataFiles.IP_CLASSIFICATION)),
                )
        if (errors.isNotEmpty()) {
            throw GradleException("Registry classification is out of date:\n" + errors.joinToString("\n"))
        }
        reportFile.get().asFile.writeText("OK\n")
    }
}
