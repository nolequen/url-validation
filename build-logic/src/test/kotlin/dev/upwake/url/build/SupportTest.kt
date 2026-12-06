package dev.upwake.url.build

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

class SupportTest {
    @ParameterizedTest
    @CsvSource(
        "10.0.0.0/8, 10.0.0.0/8",
        "2001:0db8:0000::/32, 2001:db8::/32",
        "::ffff:0:0/96, ::ffff:0:0/96",
        "::/128, ::/128",
        "2001:1:0:0:0:0:0:1/128, 2001:1::1/128",
        "100:0:0:1::/64, 100:0:0:1::/64",
    )
    fun `cidr is normalized`(
        text: String,
        expected: String,
    ) {
        assertThat(Cidr.parse(text).toString()).isEqualTo(expected)
    }

    @ParameterizedTest
    @ValueSource(strings = ["10.0.0.1/8", "10.0.0.0", "10.0.0.0/33", "1::2::3/128", "example.com/8"])
    fun `malformed cidr is rejected`(text: String) {
        assertThatThrownBy { Cidr.parse(text) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `resource with unchanged rows keeps its header`(
        @TempDir dir: File,
    ) {
        val file = File(dir, "data.tsv")
        TsvResource(mapOf("Version" to "1"), listOf(listOf("a", "b"))).writeIfRowsChanged(file)

        val written = TsvResource(mapOf("Version" to "2"), listOf(listOf("a", "b"))).writeIfRowsChanged(file)

        assertThat(written).isFalse()
        assertThat(file.readText()).isEqualTo("# Version: 1\na\tb\n")
    }

    @Test
    fun `summary lists added, removed and changed entries`() {
        val summary = Summary()
        val old = TsvResource(emptyMap(), listOf(listOf("a", "1"), listOf("b", "1")))

        summary.diff("Data", old, TsvResource(emptyMap(), listOf(listOf("a", "2"), listOf("c", "1"))))

        assertThat(summary.render()).isEqualTo("### Data\n\n- Added: `c`\n- Removed: `b`\n- Changed: `a`\n")
    }
}
