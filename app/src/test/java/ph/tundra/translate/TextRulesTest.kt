package ph.tundra.translate

import org.junit.Assert.*
import org.junit.Test

class TextRulesTest {
    @Test fun soldCounts() {
        assertEquals("100,000+ sold", TextRules.known("已拼10万+件"))
        assertEquals("12,000 sold", TextRules.known("已拼1.2万件"))
        assertEquals("356 sold", TextRules.known("已拼 356 件"))
        assertEquals("¥25.80  100,000+ sold", TextRules.known("¥25.80   已拼10万+件"))
        assertNull(TextRules.known("纯棉短袖"))
    }

    @Test fun ignoresNonChineseAndLoneCharacters() {
        assertFalse(TextRules.worthTranslating("USB-C 65W"))
        assertFalse(TextRules.worthTranslating("口"))
        assertTrue(TextRules.worthTranslating("红"))
        assertTrue(TextRules.worthTranslating("充电器"))
    }

    @Test fun joinsWrappedTitle() {
        val g = TextRules.group(listOf(
            Line("夏季新款纯棉短袖男士", Box(10, 0, 400, 30)),
            Line("宽松上衣", Box(10, 38, 170, 68)),
        ))
        assertEquals(1, g.size)
        assertEquals(Box(10, 0, 400, 68), g[0].box)
        assertEquals("夏季新款纯棉短袖男士宽松上衣", g[0].text)
    }

    @Test fun usesExactTextOnlyWhenItMatches() {
        val p = Piece("纯棉短袖男土", Box(10, 10, 200, 40), 30)
        val at = Box(0, 0, 210, 50)
        assertEquals("纯棉短袖男士", TextRules.correct(p, listOf(Line("纯棉短袖男士", at))).text)
        assertEquals(p.text, TextRules.correct(p, listOf(Line("完全不同的文字", at))).text)
        assertEquals(p.text, TextRules.correct(p, listOf(Line("纯棉短袖男士", Box(0, 300, 210, 350)))).text)
    }

    @Test fun keepsShortLabelsApart() {
        val g = TextRules.group(listOf(
            Line("颜色", Box(10, 0, 70, 30)),
            Line("尺码", Box(10, 38, 70, 68)),
        ))
        assertEquals(2, g.size)
    }
}
