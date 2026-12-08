package com.v2ray.ang.handler

/** Full Android package names from a remote bypass list. */
object SplitAppList {
    private val packageName = Regex("(?:[A-Za-z_][A-Za-z0-9_]*\\.)+[A-Za-z_][A-Za-z0-9_]*")

    fun parse(content: String): Set<String>? {
        val names = content.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (names.isEmpty() || names.any { !packageName.matches(it) }) return null
        return names.toSet()
    }
}
