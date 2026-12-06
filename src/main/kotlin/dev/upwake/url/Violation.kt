package dev.upwake.url

import dev.upwake.url.internal.frozenMap

/**
 * One reason why a value is invalid.
 *
 * @property component the part of the URL the violation refers to.
 * @property code a stable identifier for programmatic handling.
 * @property message a human-readable English message; use [code] and [args] to build localized messages.
 * @property args code-specific details under the keys documented on each [StandardCode].
 * @property span the offending part of the input.
 */
public class Violation(
    public val component: Component,
    public val code: ViolationCode,
    public val message: String,
    args: Map<String, String>,
    public val span: Span,
) {
    public val args: Map<String, String> = args.frozenMap()

    override fun equals(other: Any?): Boolean =
        other is Violation &&
            component == other.component &&
            code == other.code &&
            message == other.message &&
            args == other.args &&
            span == other.span

    override fun hashCode(): Int {
        var result = component.hashCode()
        result = 31 * result + code.hashCode()
        result = 31 * result + message.hashCode()
        result = 31 * result + args.hashCode()
        return 31 * result + span.hashCode()
    }

    override fun toString(): String = "$component $code at $span: $message"
}
