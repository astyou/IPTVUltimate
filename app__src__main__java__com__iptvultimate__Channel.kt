package com.iptvultimate

data class Channel(val name: String, val url: String, val group: String, val logo: String)

object M3uParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")
    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name = ""; var group = "Autres"; var logo = ""
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF")) {
                val attrs = attr.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                group = attrs["group-title"]?.ifBlank { null } ?: "Autres"
                logo = attrs["tvg-logo"] ?: ""
                name = line.substringAfterLast(",", "").trim().ifBlank { attrs["tvg-name"] ?: "Sans nom" }
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                out.add(Channel(name.ifBlank { line }, line, group, logo))
                name = ""
            }
        }
        return out
    }
}
