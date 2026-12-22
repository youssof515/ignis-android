package com.ignis.app.domain.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanResponseParserTest {
    private fun ok(body: String) = ScanResponseParser.parse(200, body).getOrThrow()
    private fun error(status: Int, body: String?): ScanError =
        (ScanResponseParser.parse(status, body).exceptionOrNull() as ScanException).error

    @Test fun validAnswer() {
        val r = ok("""{"items":[{"name":"hummus","grams":150,"confidence":"high"},{"name":"pita bread","grams":60.4,"confidence":"medium"}],"left":7}""")
        assertEquals(listOf(ScannedItem("hummus", 150.0, AiConfidence.HIGH), ScannedItem("pita bread", 60.0, AiConfidence.MEDIUM)), r.items)
        assertEquals(7, r.scansLeft)
    }

    @Test fun emptyListIsAValidAnswer() {
        val r = ok("""{"items":[],"left":3}""")
        assertTrue(r.items.isEmpty())
        assertEquals(3, r.scansLeft)
    }

    @Test fun malformedAnswers() {
        for (body in listOf("", "not json", "null", "[]", """{"items":"x","left":1}""", """{"left":1}""", """{"items":[]}""", """{"items":[],"left":"many"}""", """{"items":[""")) {
            assertEquals("body=$body", ScanError.MALFORMED, error(200, body))
        }
        assertEquals(ScanError.MALFORMED, error(200, null))
    }

    @Test fun keepsAtMost8Items() {
        val items = (1..12).joinToString(",") { """{"name":"food $it","grams":50,"confidence":"high"}""" }
        val r = ok("""{"items":[$items],"left":5}""")
        assertEquals(8, r.items.size)
        assertEquals("food 1", r.items.first().name)
        assertEquals("food 8", r.items.last().name)
    }

    @Test fun dropsBadGramsAndClampsLargeOnes() {
        val r = ok(
            """{"items":[
                {"name":"zero","grams":0,"confidence":"high"},
                {"name":"negative","grams":-5,"confidence":"high"},
                {"name":"text","grams":"abc","confidence":"high"},
                {"name":"missing","confidence":"high"},
                {"name":"null grams","grams":null,"confidence":"high"},
                {"name":"huge","grams":9999,"confidence":"high"},
                {"name":"tiny","grams":0.3,"confidence":"high"},
                {"name":"as text","grams":"120","confidence":"high"}
            ],"left":4}""",
        )
        assertEquals(listOf("huge" to 3000.0, "tiny" to 1.0, "as text" to 120.0), r.items.map { it.name to it.grams })
    }

    @Test fun dropsBadNamesAndFallsBackToLowConfidence() {
        val long = "a".repeat(81)
        val r = ok(
            """{"items":[
                {"name":"x","grams":50,"confidence":"high"},
                {"name":"$long","grams":50,"confidence":"high"},
                {"name":42,"grams":50,"confidence":"high"},
                {"name":"  rice \n\t cooked ","grams":50,"confidence":"SURE"},
                "not an object"
            ],"left":4}""",
        )
        assertEquals(listOf(ScannedItem("rice cooked", 50.0, AiConfidence.LOW)), r.items)
    }

    @Test fun leftIsKeptInRange() {
        assertEquals(10, ok("""{"items":[],"left":99}""").scansLeft)
        assertEquals(0, ok("""{"items":[],"left":-3}""").scansLeft)
    }

    @Test fun eachServerErrorHasItsOwnKind() {
        assertEquals(ScanError.CONSENT_REQUIRED, error(403, """{"error":"consent_required"}"""))
        assertEquals(ScanError.ATHLETES_ONLY, error(403, """{"error":"athletes_only"}"""))
        assertEquals(ScanError.DAILY_LIMIT, error(429, """{"error":"daily_limit","left":0}"""))
        assertEquals(ScanError.AI_UNAVAILABLE, error(502, """{"error":"ai_unavailable"}"""))
        assertEquals(ScanError.AI_BUSY, error(503, """{"error":"ai_busy"}"""))
        assertEquals(ScanError.TIMEOUT, error(504, """{"error":"timeout"}"""))
        assertEquals(ScanError.NOT_CONFIGURED, error(500, """{"error":"not_configured"}"""))
        assertEquals(ScanError.TOO_LARGE, error(413, """{"error":"too_large"}"""))
        assertEquals(ScanError.BAD_PHOTO, error(400, """{"error":"bad_request"}"""))
        assertEquals(ScanError.SIGNED_OUT, error(401, """{"error":"unauthorized"}"""))
        assertEquals(ScanError.UNKNOWN, error(500, """{"error":"server_error"}"""))
    }

    @Test fun gatewayErrorsWithoutOurBodyUseTheStatus() {
        assertEquals(ScanError.SIGNED_OUT, error(401, """{"code":401,"message":"Invalid JWT"}"""))
        assertEquals(ScanError.TIMEOUT, error(504, "<html>Gateway Timeout</html>"))
        assertEquals(ScanError.AI_UNAVAILABLE, error(502, null))
        assertEquals(ScanError.UNKNOWN, error(546, ""))
    }

    @Test fun itemParsingIsStrictAboutTypes() {
        assertNull(ScanResponseParser.item(kotlinx.serialization.json.JsonPrimitive("hummus")))
    }
}
