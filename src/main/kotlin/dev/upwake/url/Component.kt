package dev.upwake.url

/**
 * The part of a URL a [Violation] refers to.
 */
public enum class Component {
    /** The input as a whole: length, forbidden characters. */
    INPUT,
    SCHEME,
    USER_INFO,
    HOST,
    PORT,
    PATH,
    QUERY,
    FRAGMENT,
}
