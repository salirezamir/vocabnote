package com.example

import com.example.data.local.LdoceRawEntryRow
import com.example.data.local.LdoceXmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LdoceXmlParserTest {

    @Test
    fun `parses core XML with UK and US IPA, nested inline tags, CRLF, and empty audioUrl for TTS`() {
        val coreXml = """
            <Entry>
              <Head>
                <HWD>resilient</HWD>
                <POS>adjective</POS>
                <PronCodes>
                  <PRON>rɪˈzɪliənt</PRON>
                  <AMEVARPRON>${'$'} -ljənt</AMEVARPRON>
                </PronCodes>
              </Head>
              <Sense>
                <DEF>able to become <i>strong</i>, happy, or successful again after a difficult situation:</DEF>
                <SYN>tough</SYN>
                <ColloExa>
                  <COLLO>resilient economy</COLLO>
                  <EXAMPLE>A <COLLOINEXA>resilient economy</COLLOINEXA> recovers quickly after global shocks.</EXAMPLE>
                </ColloExa>
                <EXAMPLE>Children are often remarkably resilient in the face of change.</EXAMPLE>
              </Sense>
              <Tail>
                <RunOn>
                  <DERIV>resilience</DERIV>
                  <POS>noun</POS>
                </RunOn>
                <RunOn>
                  <DERIV>resiliently</DERIV>
                  <POS>adverb</POS>
                </RunOn>
              </Tail>
            </Entry>
        """.trimIndent().replace("\n", "\r\n")

        val parsed = LdoceXmlParser.parseCoreXml(coreXml)
        assertNotNull(parsed)
        parsed!!
        assertEquals("resilient", parsed.headword)
        assertEquals("adjective", parsed.pos)
        assertEquals("/rɪˈzɪliənt/ (US /-ljənt/)", parsed.pronunciation)
        assertEquals(
            listOf("able to become strong, happy, or successful again after a difficult situation"),
            parsed.definitions
        )
        assertTrue(parsed.examples.contains("A resilient economy recovers quickly after global shocks."))
        assertTrue(parsed.examples.contains("Children are often remarkably resilient in the face of change."))

        val result = LdoceXmlParser.assembleLookupResult(
            queryWord = "resilient",
            rows = listOf(
                LdoceRawEntryRow(
                    id = "1001",
                    headword = "resilient",
                    coreXml = coreXml
                )
            )
        )

        assertEquals("", result.audioUrl)
        assertEquals("/rɪˈzɪliənt/ (US /-ljənt/)", result.pronunciation)
        assertEquals(listOf("Longman Dictionary"), result.sourcesUsed)
        assertFalse(result.meaning.contains(":"))
        assertTrue(result.meaning.startsWith("(adj.)"))
        assertTrue(result.hasFullSentenceExample)
        assertEquals(2, result.example.split("\n").size)
        assertEquals(
            listOf("adj: resilient", "noun: resilience", "adv: resiliently"),
            result.wordFamily
        )
        assertTrue(result.synonyms.contains("tough"))
        assertTrue(result.collocations.contains("resilient economy"))
    }

    @Test
    fun `merges collocations table, thesaurus table, and sibling lookup word families cleanly`() {
        val coreXml = """
            <Entry>
              <Head>
                <HWD>opportunity</HWD>
                <POS>n.</POS>
                <PronCodes>
                  <PRON>ˌɒpəˈtjuːnəti</PRON>
                  <AMEVARPRON>ˌɑːpərˈtuːnəti</AMEVARPRON>
                </PronCodes>
              </Head>
              <Sense>
                <DEF>a chance to do something or an occasion when it is easy to do something</DEF>
                <GramExa>
                  <PROPFORM>opportunity to do something</PROPFORM>
                </GramExa>
                <EXAMPLE>in an opportunity</EXAMPLE>
              </Sense>
            </Entry>
        """.trimIndent()

        val collocationsXml = """
            <Collocations>
              <Collocate>
                <COLLOC>golden opportunity</COLLOC>
                <COLLEXA>She seized the golden opportunity to lead the new research lab.</COLLEXA>
              </Collocate>
              <Collocate>
                <COLLOC>equal opportunity</COLLOC>
                <COLLEXA>Every applicant deserves an equal opportunity to demonstrate their skills.</COLLEXA>
              </Collocate>
              <Collocate>
                <COLLOC>equal opportunities</COLLOC>
              </Collocate>
              <Collocate>
                <COLLOC>rare opportunity</COLLOC>
              </Collocate>
              <Collocate>
                <COLLOC>unique opportunity</COLLOC>
              </Collocate>
              <Collocate>
                <COLLOC>missed opportunity</COLLOC>
              </Collocate>
            </Collocations>
        """.trimIndent()

        val thesaurusXml = """
            <Thesaurus>
              <Exponent><EXP>chance</EXP></Exponent>
              <Exponent><EXP>opening</EXP></Exponent>
              <Exponent><EXP>occasion</EXP></Exponent>
            </Thesaurus>
        """.trimIndent()

        val result = LdoceXmlParser.assembleLookupResult(
            queryWord = "opportunity",
            rows = listOf(
                LdoceRawEntryRow(
                    id = "2002",
                    headword = "opportunity",
                    coreXml = coreXml,
                    collocationsXml = collocationsXml,
                    thesaurusXml = thesaurusXml,
                    siblingLookupForms = listOf(
                        "opportunist" to "noun",
                        "opportunistic" to "adjective",
                        "opportunistically" to "adverb",
                        "hardwiredly" to "adverb"
                    )
                )
            )
        )

        // Collocations deduplicated (equal opportunity / equal opportunities) and capped at 4
        assertEquals(4, result.collocations.size)
        assertEquals(
            listOf("golden opportunity", "equal opportunity", "rare opportunity", "unique opportunity"),
            result.collocations
        )

        // Full sentence collocation examples win over the fragment "in an opportunity"
        assertTrue(result.hasFullSentenceExample)
        val exampleLines = result.example.split("\n")
        assertEquals(2, exampleLines.size)
        assertEquals("She seized the golden opportunity to lead the new research lab.", exampleLines[0])
        assertEquals("Every applicant deserves an equal opportunity to demonstrate their skills.", exampleLines[1])

        // Thesaurus synonyms extracted
        assertEquals(listOf("chance", "opening", "occasion"), result.synonyms)

        // Word family normalized strictly to noun:/verb:/adj:/adv: and coined words excluded
        assertTrue(result.wordFamily.contains("noun: opportunity"))
        assertTrue(result.wordFamily.contains("noun: opportunist"))
        assertTrue(result.wordFamily.contains("adj: opportunistic"))
        assertTrue(result.wordFamily.contains("adv: opportunistically"))
        assertFalse(result.wordFamily.any { it.contains("hardwiredly") })
    }

    @Test
    fun `homograph synonyms remain scoped to primary entry and empty lookup returns clear warning`() {
        val woundNounXml = """
            <Entry>
              <Head>
                <HWD>wound</HWD>
                <POS>noun</POS>
                <PronCodes><PRON>wuːnd</PRON></PronCodes>
              </Head>
              <Sense>
                <DEF>an injury to your body made by a weapon or accident</DEF>
                <SYN>injury</SYN>
                <EXAMPLE>The doctor cleaned the deep wound carefully.</EXAMPLE>
              </Sense>
            </Entry>
        """.trimIndent()

        val woundVerbXml = """
            <Entry>
              <Head>
                <HWD>wound</HWD>
                <POS>verb</POS>
                <PronCodes><PRON>waʊnd</PRON></PronCodes>
              </Head>
              <Sense>
                <DEF>past tense of wind</DEF>
                <SYN>coiled</SYN>
                <EXAMPLE>She wound the scarf around her neck.</EXAMPLE>
              </Sense>
            </Entry>
        """.trimIndent()

        val result = LdoceXmlParser.assembleLookupResult(
            queryWord = "wound",
            rows = listOf(
                LdoceRawEntryRow(id = "3001", headword = "wound", homnum = "1", coreXml = woundNounXml),
                LdoceRawEntryRow(id = "3002", headword = "wound", homnum = "2", coreXml = woundVerbXml)
            )
        )

        assertEquals("noun", result.primaryPartOfSpeech)
        assertTrue(result.synonyms.contains("injury"))
        assertFalse("Secondary homograph synonym 'coiled' should not leak", result.synonyms.contains("coiled"))
        assertTrue(result.meaning.contains("(n.)"))
        assertTrue(result.meaning.contains("(v.)"))

        val missing = LdoceXmlParser.assembleLookupResult("nonexistentword", emptyList())
        assertTrue(missing.warningMessage?.contains("not found") == true)
        assertTrue(missing.meaning.isBlank())
    }

    @Test
    fun `extracts dedicated PhrVbEntry senses for phrasal verbs without leaking parent verb senses`() {
        val actCoreXml = """
            <Entry id="act_1" sortname="a_0123">
              <Head>
                <HWD>act</HWD>
                <POS>verb</POS>
                <PronCodes><PRON>ækt</PRON></PronCodes>
              </Head>
              <Sense id="s_parent">
                <DEF>to do something for a particular purpose</DEF>
                <EXAMPLE>We need to act quickly before the storm arrives.</EXAMPLE>
              </Sense>
              <PhrVbEntry id="pv_1">
                <Head>
                  <PHRVBHWD>act up</PHRVBHWD>
                  <POS>phr v</POS>
                </Head>
                <Sense id="s_pv1">
                  <DEF>if children act up, they behave badly</DEF>
                  <SYN>misbehave</SYN>
                  <EXAMPLE>The children started acting up during the long flight.</EXAMPLE>
                </Sense>
              </PhrVbEntry>
              <PhrVbEntry id="pv_2">
                <Head>
                  <PHRVBHWD>act on/upon</PHRVBHWD>
                  <POS>phr v</POS>
                </Head>
                <Sense id="s_pv2">
                  <DEF>to do something because of advice or information you have received</DEF>
                  <EXAMPLE>Police acted upon a tip from an anonymous caller.</EXAMPLE>
                </Sense>
              </PhrVbEntry>
            </Entry>
        """.trimIndent()

        val parentCollocations = "<Collocations><Collocate><COLLOC>act swiftly</COLLOC></Collocate></Collocations>"
        val parentThesaurus = "<Thesaurus><Exponent><EXP>behave</EXP></Exponent></Thesaurus>"

        val actUpResult = LdoceXmlParser.assembleLookupResult(
            queryWord = "act up",
            rows = listOf(
                LdoceRawEntryRow(
                    id = "act_1",
                    headword = "act",
                    coreXml = actCoreXml,
                    collocationsXml = parentCollocations,
                    thesaurusXml = parentThesaurus,
                    siblingLookupForms = listOf("action" to "noun"),
                    matchedPhrasalVerb = "act up"
                )
            )
        )

        assertEquals("phrasal verb", actUpResult.primaryPartOfSpeech)
        assertTrue(actUpResult.meaning.startsWith("(phr. v.)"))
        assertTrue(actUpResult.meaning.contains("behave badly"))
        assertFalse("Parent verb definition should not appear", actUpResult.meaning.contains("particular purpose"))
        assertTrue(actUpResult.example.contains("acting up"))
        assertTrue(actUpResult.synonyms.contains("misbehave"))
        assertFalse("Parent verb collocation should not leak", actUpResult.collocations.contains("act swiftly"))
        assertTrue(actUpResult.wordFamily.isEmpty())

        // Slash variant match ("act upon" matches "<PHRVBHWD>act on/upon</PHRVBHWD>")
        val actUponResult = LdoceXmlParser.assembleLookupResult(
            queryWord = "act upon",
            rows = listOf(
                LdoceRawEntryRow(
                    id = "act_1",
                    headword = "act",
                    coreXml = actCoreXml,
                    matchedPhrasalVerb = "act upon"
                )
            )
        )
        assertTrue(actUponResult.meaning.contains("advice or information"))
        assertTrue(actUponResult.example.contains("anonymous caller"))
    }

    @Test
    fun `generates ampersand inflection query variants and parses multi-root etymology XML`() {
        assertEquals(
            listOf("B & B", "B &amp; B"),
            LdoceXmlParser.searchInflectionQueryVariants("B & B")
        )
        assertEquals(
            listOf("A-&amp;-E", "A-&-E"),
            LdoceXmlParser.searchInflectionQueryVariants("A-&amp;-E")
        )
        assertEquals(
            listOf("abandoned"),
            LdoceXmlParser.searchInflectionQueryVariants("abandoned")
        )

        val multiRootEtymology = "<SENSE>Old French <i>abandoner</i></SENSE><SENSE>from Medieval Latin</SENSE>"
        val parsedEtyms = LdoceXmlParser.parseEtymologyXml(multiRootEtymology)
        assertEquals(
            listOf("Old French abandoner", "from Medieval Latin"),
            parsedEtyms
        )
    }
}
