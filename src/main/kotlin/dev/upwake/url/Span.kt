package dev.upwake.url

/**
 * A range of UTF-16 indices in the validated input: [start] inclusive, [end] exclusive.
 */
public class Span(
    public val start: Int,
    public val end: Int,
) {
    init {
        require(start in 0..end) { "Invalid span: start=$start, end=$end" }
    }

    /** Number of UTF-16 code units the span covers. */
    public val length: Int get() = end - start

    override fun equals(other: Any?): Boolean = other is Span && start == other.start && end == other.end

    override fun hashCode(): Int = 31 * start + end

    override fun toString(): String = "[$start, $end)"
}
