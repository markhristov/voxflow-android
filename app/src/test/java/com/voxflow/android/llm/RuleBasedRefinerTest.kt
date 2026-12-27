package com.voxflow.android.llm

import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.RefinementMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleBasedRefinerTest {

    private val refiner = RuleBasedRefiner()

    @Test
    fun stripsFillersAndPunctuates() {
        val raw = "um hey sarah uh i wanted to check in you know"
        val out = refiner.refineSync(raw, RefinementMode.CLEAN)
        assertFalse(out.contains("um", ignoreCase = true))
        assertFalse(out.contains("uh", ignoreCase = true))
        assertFalse(out.contains("you know", ignoreCase = true))
        assertTrue(out.startsWith("Hey"))
        assertTrue(out.endsWith("."))
    }

    @Test
    fun resolvesSpokenSelfCorrection() {
        val raw = "let's meet Tuesday, actually no, Thursday at 3 pm"
        val out = refiner.refineSync(raw, RefinementMode.CLEAN)
        assertFalse(out.contains("Tuesday"))
        assertTrue(out.contains("Thursday"))
    }

    @Test
    fun professionalExpandsContractions() {
        val raw = "i'm gonna send it tomorrow because we're ready"
        val out = refiner.refineSync(raw, RefinementMode.PROFESSIONAL)
        assertTrue(out.contains("I am"))
        assertTrue(out.contains("going to"))
        assertTrue(out.contains("we are"))
    }

    @Test
    fun bulletModeSplitsItems() {
        val raw = "first update the readme then run the tests finally build the apk"
        val out = refiner.refineSync(raw, RefinementMode.BULLETS)
        val lines = out.lines()
        assertTrue("Expected multiple bullets, got: $out", lines.size >= 3)
        assertTrue(lines.all { it.startsWith("- ") })
    }

    @Test
    fun devModeFormatsTechTermsAndGlossary() {
        val raw = "check the fast api endpoint and pie torch model using voxflow"
        val out = refiner.refineSync(raw, RefinementMode.DEVELOPER, glossary = listOf("VoxFlow"))
        assertTrue(out.contains("FastAPI"))
        assertTrue(out.contains("PyTorch"))
        assertTrue(out.contains("VoxFlow"))
    }

    @Test
    fun blankInputReturnsEmpty() {
        assertEquals("", refiner.refineSync("   ", RefinementMode.CLEAN))
    }

    @Test
    fun bulgarianStripsFillersAndResolvesSelfCorrection() {
        val raw = "ъъ здравей мария значи можем ли да се видим във вторник, всъщност не, в четвъртък в 3 часа, нали"
        val out = refiner.refineSync(raw, RefinementMode.CLEAN, language = DictationLanguage.BULGARIAN)
        assertFalse("Should strip 'ъъ': $out", out.contains("ъъ", ignoreCase = true))
        assertFalse("Should replace 'вторник': $out", out.contains("вторник", ignoreCase = true))
        assertTrue("Should keep 'четвъртък': $out", out.contains("четвъртък", ignoreCase = true))
        assertTrue("Should end with '?': $out", out.endsWith("?"))
    }

    @Test
    fun bilingualTranscriptPreservesBothBulgarianAndEnglish() {
        val raw = "ъъ здравей екип um we need to deploy the update днес"
        val out = refiner.refineSync(raw, RefinementMode.CLEAN, language = DictationLanguage.ENGLISH)
        assertFalse("Should strip BG filler: $out", out.contains("ъъ", ignoreCase = true))
        assertFalse("Should strip EN filler: $out", out.contains(" um ", ignoreCase = true))
        assertTrue("Should keep Bulgarian: $out", out.contains("здравей", ignoreCase = true) && out.contains("днес", ignoreCase = true))
        assertTrue("Should keep English: $out", out.contains("deploy the update", ignoreCase = true))
    }
}
