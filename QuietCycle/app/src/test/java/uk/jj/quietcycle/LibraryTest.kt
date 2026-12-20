// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.jj.quietcycle.data.Settings
import uk.jj.quietcycle.logic.Advice
import uk.jj.quietcycle.logic.Library
import uk.jj.quietcycle.logic.Section
import uk.jj.quietcycle.logic.Sources

class LibraryTest {
    private val everyone = Settings()
    private val young = Settings(firstPeriods = true)

    @Test fun thereAreAboutFortyGuidesWithUniqueIds() {
        assertTrue(Library.all.size in 40..48)
        assertEquals(Library.all.size, Library.all.map { it.id }.toSet().size)
        assertEquals(Library.all.size, Library.all.map { it.title }.toSet().size)
    }

    @Test fun everyGuideNamesARealSource() {
        for (a in Library.all) {
            assertTrue("${a.id} has no source", a.sources.isNotEmpty())
            for (id in a.sources) assertNotNull("${a.id} names unknown source $id", Sources.get(id))
        }
        assertEquals(Sources.all.size, Sources.all.map { it.id }.toSet().size)
    }

    @Test fun everyGuideIsShort() {
        for (a in Library.all) {
            assertTrue("${a.id} is ${a.words} words", a.words in 40..230)
            assertTrue(a.minutes in 1..2)
            assertTrue("${a.id} has an empty body", a.body(false).isNotEmpty() && a.body(true).isNotEmpty())
        }
    }

    @Test fun noMarkerEverReachesTheScreen() {
        for (a in Library.all) for (y in listOf(false, true)) {
            val t = a.text(y)
            assertFalse(a.id, "§" in t); assertFalse(a.id, "~" in t)
        }
    }

    @Test fun everySectionHasGuides() {
        for (sec in Section.entries) assertTrue(sec.name, Library.all.any { it.section == sec })
        assertEquals(5, Library.all.count { it.section == Section.FIRST })
    }

    @Test fun firstPeriodsModeLeavesOutSexContraceptionAndPregnancy() {
        val shown = Library.visible(young)
        assertTrue(shown.size >= 25)
        assertTrue(shown.none { it.adult || it.section.adult })
        for (a in shown) {
            val t = (a.title + " " + a.text(true)).lowercase()
            for (word in listOf("sex", "contracepti", "pregnan", "fertile", "unprotected")) assertFalse("${a.id} mentions $word", word in t)
        }
        val sections = Library.sections(young).map { it.first }
        assertEquals(Section.FIRST, sections.first())
        assertFalse(Section.PREGNANCY in sections); assertFalse(Section.MENOPAUSE in sections)
    }

    @Test fun adultsSeeEverythingWithStartingOutLast() {
        assertEquals(Library.all.size, Library.visible(everyone).size)
        val sections = Library.sections(everyone).map { it.first }
        assertEquals(Section.entries.size, sections.size)
        assertEquals(Section.CYCLE, sections.first()); assertEquals(Section.FIRST, sections.last())
        // The fuller wording is kept for adults.
        assertTrue("after sex" in Library.get("period-heavy")!!.text(false))
        assertFalse("after sex" in Library.get("period-heavy")!!.text(true))
        assertTrue("pregnant" in Library.get("cycle-ovpain")!!.urgent(false)!!)
        assertFalse("pregnant" in Library.get("cycle-ovpain")!!.urgent(true)!!)
    }

    @Test fun searchFindsGuidesAndPutsTitleMatchesFirst() {
        assertEquals("period-heavy", Library.search("heavy", everyone).first().id)
        assertEquals("cond-endo", Library.search("endometriosis", everyone).first().id)
        assertTrue(Library.search("emergency contraception", everyone).any { it.id == "preg-emergency" })
        assertTrue(Library.search("PCOS", everyone).any { it.id == "cond-pmos" })
        assertTrue(Library.search("", everyone).isEmpty()); assertTrue(Library.search("a", everyone).isEmpty())
        assertTrue(Library.search("zzzz", everyone).isEmpty())
        // Nothing hidden can be found by searching.
        assertTrue(Library.search("emergency", young).none { it.id == "preg-emergency" })
        assertTrue(Library.search("sex", young).isEmpty())
    }

    @Test fun everyGpCardLeadsToAGuide() {
        val ids = listOf("long", "irregular", "missed", "heavy", "pain", "between", "pregbleed", "meno12", "postmeno")
        assertEquals(ids.toSet(), Library.forPrompt.keys)
        for ((prompt, article) in Library.forPrompt) assertNotNull("$prompt -> $article", Library.get(article))
        assertTrue(Advice.ALWAYS_SHOWN.all { it in Library.forPrompt })
    }

    @Test fun emergencyNumbersAreWrittenTheSameWayEverywhere() {
        val all = Library.all.joinToString(" ") { it.text(false) }
        assertFalse("112" in all)
        assertTrue("999" in all); assertTrue("111" in all); assertTrue("116 123" in all)
    }
}
