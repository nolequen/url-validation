package dev.upwake.url

import org.openjdk.jmh.annotations.Benchmark
import org.openjdk.jmh.annotations.BenchmarkMode
import org.openjdk.jmh.annotations.Fork
import org.openjdk.jmh.annotations.Measurement
import org.openjdk.jmh.annotations.Mode
import org.openjdk.jmh.annotations.OutputTimeUnit
import org.openjdk.jmh.annotations.Param
import org.openjdk.jmh.annotations.Scope
import org.openjdk.jmh.annotations.Setup
import org.openjdk.jmh.annotations.State
import org.openjdk.jmh.annotations.Warmup
import java.util.concurrent.TimeUnit
import org.apache.commons.validator.routines.UrlValidator as CommonsUrlValidator

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
open class UrlValidatorBenchmark {
    @Param("typical", "long", "idn")
    var kind: String = "typical"

    private val ours = UrlValidator.default()
    private val commons = CommonsUrlValidator(arrayOf("http", "https"))
    private var input = ""

    @Setup
    fun setup() {
        input =
            when (kind) {
                "typical" -> "https://www.example.com/path/to/page?query=value&other=1#section"
                "long" -> "https://api.example.com/" + "segment/".repeat(200) + "?" + "key=value&".repeat(200)
                "idn" -> "https://bücher.пример.рф/straße?q=ü"
                else -> error("Unknown kind $kind")
            }
    }

    @Benchmark
    fun ours(): Boolean = ours.isValid(input)

    @Benchmark
    fun commons(): Boolean = commons.isValid(input)
}
