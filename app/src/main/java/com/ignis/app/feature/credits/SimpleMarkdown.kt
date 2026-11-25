package com.ignis.app.feature.credits

/** The few Markdown shapes the credit files use. Pure Kotlin so it is easy to test. */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
}

object SimpleMarkdown {
    /** Headings (#), bullets (- or *), paragraphs (consecutive lines joined). Bold/code/link markers are removed. */
    fun parse(markdown: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += MdBlock.Paragraph(clean(paragraph.toString().trim()))
            paragraph.clear()
        }
        markdown.lines().forEach { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> flush()
                line.startsWith("#") -> {
                    flush()
                    val level = line.takeWhile { it == '#' }.length
                    blocks += MdBlock.Heading(level.coerceIn(1, 3), clean(line.drop(level).trim()))
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    flush()
                    blocks += MdBlock.Bullet(clean(line.drop(2).trim()))
                }
                line.all { it == '-' || it == '=' || it == '_' } -> flush() // horizontal rules
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line)
                }
            }
        }
        flush()
        return blocks
    }

    private val link = Regex("""\[([^\]]+)]\(([^)]+)\)""")

    private fun clean(text: String): String =
        link.replace(text) { "${it.groupValues[1]} (${it.groupValues[2]})" }
            .replace("**", "").replace("__", "").replace("`", "")
}