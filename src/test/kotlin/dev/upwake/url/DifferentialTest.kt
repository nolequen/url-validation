package dev.upwake.url

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.apache.commons.validator.routines.UrlValidator as CommonsUrlValidator

class DifferentialTest {
    private val ours = UrlValidator.default()
    private val commons = CommonsUrlValidator(arrayOf("http", "https"))
    private val categories = setOf("commons_bug", "intended", "our_bug")

    private fun resource(name: String): List<String> {
        val stream = checkNotNull(javaClass.getResourceAsStream("/differential/$name")) { "Missing $name" }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    }

    private fun verdict(valid: Boolean): String = if (valid) "valid" else "invalid"

    @Test
    fun `divergences from commons validator are all known and categorized`() {
        val known = resource("divergences.tsv").map { it.split('\t') }.associateBy { it[0] }
        known.values.forEach { row ->
            assertThat(row).describedAs("divergence row %s", row).hasSize(5)
            assertThat(row[3]).describedAs("category of %s", row[0]).isIn(categories)
        }
        val actual =
            resource("corpus.txt")
                .map { input -> listOf(input, verdict(commons.isValid(input)), verdict(ours.isValid(input))) }
                .filter { it[1] != it[2] }
        val unknown = actual.filter { known[it[0]]?.subList(1, 3) != it.subList(1, 3) }
        val stale = known.keys - actual.map { it[0] }.toSet()

        assertThat(unknown.map { it.joinToString("\t") }).describedAs("new divergences").isEmpty()
        assertThat(stale).describedAs("listed divergences that no longer diverge").isEmpty()
        assertThat(known.values.filter { it[3] == "our_bug" }.map { it[0] }).describedAs("open bugs of ours").isEmpty()
    }
}
