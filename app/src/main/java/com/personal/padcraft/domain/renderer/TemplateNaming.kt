package com.personal.padcraft.domain.renderer

/** Pure helper naming the working copy Widget Studio forks after a template was pinned. */
object TemplateNaming {

    private val SUFFIX = Regex("""\s*\((\d+)\)$""")

    /** "Cloud Clock" -> "Cloud Clock (2)", "Cloud Clock (2)" -> "Cloud Clock (3)", skipping taken names. */
    fun nextCopyName(name: String, existingNames: Collection<String>): String {
        val base = name.replace(SUFFIX, "").ifBlank { "Mẫu" }
        val taken = existingNames.toSet()
        var n = (SUFFIX.find(name)?.groupValues?.get(1)?.toIntOrNull() ?: 1) + 1
        while ("$base ($n)" in taken) n++
        return "$base ($n)"
    }
}
