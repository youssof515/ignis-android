package com.ignis.app.feature.credits

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class SimpleMarkdownTest {
    @Test
    fun parsesHeadingsBulletsAndParagraphs() {
        val blocks = SimpleMarkdown.parse("# Title\n\nSome **bold** text\nsecond line\n\n- one\n- `two`\n")
        assertEquals(
            listOf(
                MdBlock.Heading(1, "Title"),
                MdBlock.Paragraph("Some bold text second line"),
                MdBlock.Bullet("one"),
                MdBlock.Bullet("two"),
            ),
            blocks,
        )
    }

    @Test
    fun linksKeepTheirAddress() {
        val blocks = SimpleMarkdown.parse("See [RepDB](https://repdb.co) now")
        assertEquals(listOf<MdBlock>(MdBlock.Paragraph("See RepDB (https://repdb.co) now")), blocks)
    }

    @Test
    fun realAttributionFile_mentionsRepDbAndBodyHighlighter() {
        val file = File("src/main/assets/exercise_media/ATTRIBUTION.md")
        assumeTrue("exercise media not in this checkout", file.isFile)
        val text = SimpleMarkdown.parse(file.readText())
            .joinToString(" ") { it.toString() }
        assertTrue("RepDB" in text)
        assertTrue("react-native-body-highlighter" in text)
    }
}