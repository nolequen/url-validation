package dev.upwake.url.internal

import java.util.Collections

internal fun <T> Iterable<T>.frozenList(): List<T> = Collections.unmodifiableList(toCollection(ArrayList()))

internal fun <T> Iterable<T>.frozenSet(): Set<T> = Collections.unmodifiableSet(toCollection(LinkedHashSet()))

internal fun <K, V> Map<K, V>.frozenMap(): Map<K, V> = Collections.unmodifiableMap(LinkedHashMap(this))
