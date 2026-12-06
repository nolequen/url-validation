package dev.upwake.url.host

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class IpAddressTest {
    @ParameterizedTest
    @CsvSource("0.0.0.0, 0", "127.0.0.1, 2130706433", "255.255.255.255, -1", "192.0.2.1, -1073741311")
    fun `strict dotted decimal ipv4 is parsed`(
        text: String,
        bits: Int,
    ) {
        val address = Ipv4Address.parse(text)

        assertThat(address.toInt()).isEqualTo(bits)
        assertThat(address.toString()).isEqualTo(text)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "127.1", "0x7f.0.0.1", "2130706433", "017700000001", "127.0.0.01", "256.0.0.1", "1.2.3", "1.2.3.4.5",
            "1.2.3.", ".1.2.3", "1..2.3", "1.2.3.4 ", "１.2.3.4", "", "1.2.3.1000",
        ],
    )
    fun `non-canonical ipv4 forms are rejected`(text: String) {
        assertThat(Ipv4Address.parseOrNull(text)).isNull()
    }

    @Test
    fun `invalid ipv4 parse names the input`() {
        assertThatThrownBy { Ipv4Address.parse("127.1") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("127.1")
    }

    @ParameterizedTest
    @CsvSource(
        "ABCD:EF01:2345:6789:ABCD:EF01:2345:6789, abcd:ef01:2345:6789:abcd:ef01:2345:6789",
        "2001:DB8:0:0:8:800:200C:417A, 2001:db8::8:800:200c:417a",
        "FF01:0:0:0:0:0:0:101, ff01::101",
        "0:0:0:0:0:0:0:1, ::1",
        "0:0:0:0:0:0:0:0, ::",
        "2001:DB8::8:800:200C:417A, 2001:db8::8:800:200c:417a",
        "0:0:0:0:0:0:13.1.68.3, ::d01:4403",
        "0:0:0:0:0:FFFF:129.144.52.38, ::ffff:129.144.52.38",
        "::FFFF:129.144.52.38, ::ffff:129.144.52.38",
        "2001:db8:0:0:1:0:0:1, 2001:db8::1:0:0:1",
        "2001:0db8:0000:0000:0000:0000:0002:0001, 2001:db8::2:1",
        "2001:db8:0:1:1:1:1:1, 2001:db8:0:1:1:1:1:1",
        "2001:db8::1:0, 2001:db8::1:0",
        "1:0:0:2:0:0:0:3, 1:0:0:2::3",
        "1::, 1::",
        "1:2:3:4:5:6:7::, 1:2:3:4:5:6:7:0",
        "::2:3:4:5:6:7:8, 0:2:3:4:5:6:7:8",
        "1:2:3:4:5:6:1.2.3.4, 1:2:3:4:5:6:102:304",
    )
    fun `rfc 4291 forms parse and print in rfc 5952 form`(
        text: String,
        canonical: String,
    ) {
        assertThat(Ipv6Address.parse(text).toString()).isEqualTo(canonical)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", ":", ":::", "1:2:3:4:5:6:7", "1:2:3:4:5:6:7:8:9", "1::2::3", ":1:2:3:4:5:6:7", "1:2:3:4:5:6:7:",
            "12345::", "g::", "1:2:3:4:5:6:7:1.2.3.4", "::1.2.3", "::1.2.3.04", "1.2.3.4::", "::1:2:3:4:5:6:7:8",
            "fe80::1%eth0", "[::1]", "1:2:3:4:5:6:7:8::",
        ],
    )
    fun `malformed ipv6 is rejected`(text: String) {
        assertThat(Ipv6Address.parseOrNull(text)).isNull()
    }

    @ParameterizedTest
    @CsvSource(
        "::ffff:127.0.0.1, 127.0.0.1",
        "::ffff:7f00:1, 127.0.0.1",
        "::7f00:1, 127.0.0.1",
        "64:ff9b::7f00:1, 127.0.0.1",
        "64:ff9b:1:7f00:0:100::, 127.0.0.1",
        "2002:7f00:1::, 127.0.0.1",
        "2002:c000:0201::1, 192.0.2.1",
    )
    fun `embedded ipv4 is extracted by prefix`(
        text: String,
        embedded: String,
    ) {
        assertThat(Ipv6Address.parse(text).embeddedIpv4()).isEqualTo(Ipv4Address.parse(embedded))
    }

    @ParameterizedTest
    @ValueSource(strings = ["::", "::1", "2001:db8::1", "64:ff9b::1:0:7f00:1", "fe80::1"])
    fun `addresses without an embedding prefix embed nothing`(text: String) {
        assertThat(Ipv6Address.parse(text).embeddedIpv4()).isNull()
    }
}
