package com.example.data.local

import androidx.compose.runtime.Immutable
import com.example.data.remote.DictionaryLookupResult
import com.example.data.remote.VocabTextQuality
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

@Immutable
data class LdoceSuggestion(
    val id: String,
    val headword: String,
    val pos: String,
    val homnum: String = "",
    val isPhrasalVerb: Boolean = false
)

data class LdoceRawEntryRow(
    val id: String,
    val headword: String,
    val homnum: String = "",
    val coreXml: String,
    val collocationsXml: String? = null,
    val thesaurusXml: String? = null,
    val siblingLookupForms: List<Pair<String, String>> = emptyList(),
    val matchedPhrasalVerb: String? = null
)

data class LdoceParsedCore(
    val headword: String,
    val pos: String,
    val pronunciation: String,
    val definitions: List<String>,
    val synonyms: List<String>,
    val collocations: List<String>,
    val gramPatterns: List<String>,
    val examples: List<String>,
    val runOnWordFamily: List<String>
)

object LdoceXmlParser {

    private fun newDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isValidating = false
        isExpandEntityReferences = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newDocumentBuilder()

    private fun parseXml(xml: String): Document? {
        val cleaned = xml.trim()
        if (cleaned.isEmpty()) return null
        return runCatching {
            newDocumentBuilder().parse(InputSource(StringReader(cleaned)))
        }.getOrNull()
    }

    private fun innerText(node: Node?): String {
        if (node == null) return ""
        return VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(node.textContent.orEmpty()))
    }

    private fun directChildren(parent: Element, tagName: String): List<Element> {
        val results = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element && child.tagName.equals(tagName, ignoreCase = true)) {
                results.add(child)
            }
        }
        return results
    }

    private fun firstDirectChild(parent: Element, tagName: String): Element? =
        directChildren(parent, tagName).firstOrNull()

    private fun descendants(parent: Element, tagName: String): List<Element> {
        val nodes = parent.getElementsByTagName(tagName)
        return buildList(nodes.length) {
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element) add(node)
            }
        }
    }

    /**
     * Generates query candidates for `searchinflections.InflectionWords`, handling the 37 rows
     * in LDOCE that contain XML-escaped `&amp;` (e.g. `B &amp; B`, `A-&amp;-E`).
     */
    fun searchInflectionQueryVariants(query: String): List<String> {
        val clean = VocabTextQuality.cleanText(query)
        if (clean.isEmpty()) return emptyList()
        val variants = linkedSetOf(clean)
        if ("&amp;" in clean) {
            variants.add(clean.replace("&amp;", "&"))
        } else if ('&' in clean) {
            variants.add(clean.replace("&", "&amp;"))
        }
        return variants.toList()
    }

    fun normalizePos(rawPos: String): String {
        val cleaned = VocabTextQuality.cleanText(rawPos).lowercase()
        if (cleaned == "phr v" || cleaned == "phr. v." || cleaned == "phrasal verb" ||
            cleaned.startsWith("phr v ") || cleaned.startsWith("phr. v")
        ) {
            return "phrasal verb"
        }
        val firstToken = cleaned
            .split(',', '/', ';', ' ')
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .trimEnd('.')
        return when (firstToken) {
            "n", "noun" -> "noun"
            "v", "verb", "vb" -> "verb"
            "adj", "adjective" -> "adjective"
            "adv", "adverb" -> "adverb"
            "prep", "preposition" -> "preposition"
            "conj", "conjunction" -> "conjunction"
            "interj", "interjection" -> "interjection"
            "pron", "pronoun" -> "pronoun"
            "det", "determiner" -> "determiner"
            else -> firstToken
        }
    }

    fun formatPosBadge(pos: String): String = when (normalizePos(pos)) {
        "phrasal verb" -> "(phr. v.)"
        "noun" -> "(n.)"
        "verb" -> "(v.)"
        "adjective" -> "(adj.)"
        "adverb" -> "(adv.)"
        "preposition" -> "(prep.)"
        "conjunction" -> "(conj.)"
        "interjection" -> "(interj.)"
        else -> {
            val norm = normalizePos(pos)
            if (norm.isNotBlank()) "(${norm.take(4)}.)" else ""
        }
    }

    private fun formatIpa(ukPron: String, usPron: String): String {
        val uk = cleanIpaSegment(ukPron)
        val us = cleanIpaSegment(usPron)
        return when {
            uk.isNotBlank() && us.isNotBlank() && uk != us -> "/$uk/ (US /$us/)"
            uk.isNotBlank() -> "/$uk/"
            us.isNotBlank() -> "/$us/"
            else -> ""
        }
    }

    private fun cleanIpaSegment(raw: String): String {
        return VocabTextQuality.cleanText(raw)
            .trim()
            .trimStart('$', '/', ',', ';', ' ')
            .trimEnd('/', ',', ';', ' ')
            .trim()
    }

    private fun extractSenseDetails(
        parent: Element,
        headword: String,
        definitions: LinkedHashSet<String>,
        synonyms: LinkedHashSet<String>,
        collocations: LinkedHashSet<String>,
        gramPatterns: LinkedHashSet<String>,
        examples: LinkedHashSet<String>
    ) {
        val senses = directChildren(parent, "Sense").ifEmpty { descendants(parent, "Sense") }
        for (senseEl in senses) {
            descendants(senseEl, "DEF").forEach { defEl ->
                val def = VocabTextQuality.cleanDefinition(innerText(defEl))
                if (def.isNotBlank()) definitions.add(def)
            }

            descendants(senseEl, "SYN").forEach { synEl ->
                val syn = VocabTextQuality.cleanText(innerText(synEl)).trimEnd('.', ',', ';')
                if (syn.isNotBlank() && !syn.equals(headword, ignoreCase = true)) {
                    synonyms.add(syn)
                }
            }

            descendants(senseEl, "RELATEDWD").forEach { relEl ->
                val rel = VocabTextQuality.cleanText(innerText(relEl)).trimEnd('.', ',', ';')
                if (rel.isNotBlank() && !rel.equals(headword, ignoreCase = true)) {
                    synonyms.add(rel)
                }
            }

            descendants(senseEl, "ColloExa").forEach { colloExa ->
                descendants(colloExa, "COLLO").forEach { colloEl ->
                    val phrase = VocabTextQuality.cleanText(innerText(colloEl))
                    if (phrase.isNotBlank()) collocations.add(phrase)
                }
            }

            descendants(senseEl, "GramExa").forEach { gramExa ->
                descendants(gramExa, "PROPFORM").forEach { propEl ->
                    val phrase = VocabTextQuality.cleanText(innerText(propEl))
                    if (phrase.isNotBlank()) gramPatterns.add(phrase)
                }
            }

            descendants(senseEl, "EXAMPLE").forEach { exEl ->
                val ex = VocabTextQuality.cleanMultilineExample(innerText(exEl))
                ex.split('\n').filter { it.isNotBlank() }.forEach { examples.add(it) }
            }
        }
    }

    fun parseCoreXml(coreXml: String, fallbackHeadword: String = ""): LdoceParsedCore? {
        val doc = parseXml(coreXml) ?: return null
        val root = doc.documentElement ?: return null

        val headEl = firstDirectChild(root, "Head")
        val hwd = headEl?.let { innerText(firstDirectChild(it, "HWD")) }
            .orEmpty()
            .ifBlank { VocabTextQuality.cleanText(fallbackHeadword) }

        val posRaw = headEl?.let { innerText(firstDirectChild(it, "POS")) }.orEmpty()
        val pos = normalizePos(posRaw)

        val pronCodesEl = headEl?.let { firstDirectChild(it, "PronCodes") }
        val ukPron = pronCodesEl?.let { descendants(it, "PRON").firstOrNull()?.let(::innerText) }.orEmpty()
        val usPron = pronCodesEl?.let { descendants(it, "AMEVARPRON").firstOrNull()?.let(::innerText) }.orEmpty()
        val pronunciation = formatIpa(ukPron, usPron)

        val definitions = linkedSetOf<String>()
        val synonyms = linkedSetOf<String>()
        val collocations = linkedSetOf<String>()
        val gramPatterns = linkedSetOf<String>()
        val examples = linkedSetOf<String>()

        extractSenseDetails(
            parent = root,
            headword = hwd,
            definitions = definitions,
            synonyms = synonyms,
            collocations = collocations,
            gramPatterns = gramPatterns,
            examples = examples
        )

        // Extract morphological derivations from <Tail>/<RunOn> (<DERIV> + <POS>)
        val runOnWordFamily = linkedSetOf<String>()
        val canonicalBasePos = VocabTextQuality.normalizeWordFamilyLabel(pos)
        if (canonicalBasePos != null && hwd.isNotBlank() && ' ' !in hwd) {
            runOnWordFamily.add("$canonicalBasePos: ${hwd.lowercase()}")
        }

        val tailEls = directChildren(root, "Tail")
        for (tailEl in tailEls) {
            descendants(tailEl, "RunOn").forEach { runOnEl ->
                val deriv = descendants(runOnEl, "DERIV").firstOrNull()?.let(::innerText).orEmpty()
                val runOnPos = descendants(runOnEl, "POS").firstOrNull()?.let(::innerText).orEmpty()
                val canonicalPos = VocabTextQuality.normalizeWordFamilyLabel(runOnPos)
                    ?: inferPosFromSuffix(deriv)
                if (canonicalPos != null && deriv.isNotBlank() && ' ' !in deriv) {
                    runOnWordFamily.add("$canonicalPos: ${deriv.lowercase()}")
                }
            }
        }

        return LdoceParsedCore(
            headword = hwd,
            pos = pos,
            pronunciation = pronunciation,
            definitions = definitions.toList(),
            synonyms = synonyms.toList(),
            collocations = collocations.toList(),
            gramPatterns = gramPatterns.toList(),
            examples = examples.toList(),
            runOnWordFamily = runOnWordFamily.toList()
        )
    }

    /**
     * Extracts a dedicated `<PhrVbEntry>` inside a parent verb's `<Entry>` XML (e.g. `act up` inside `act`).
     * Supports exact matches and slash variants such as `act on/upon` matching `act on` or `act upon`.
     */
    fun parsePhrasalVerbFromCoreXml(
        coreXml: String,
        targetPhrasalVerb: String,
        fallbackHeadword: String = ""
    ): LdoceParsedCore? {
        val doc = parseXml(coreXml) ?: return null
        val root = doc.documentElement ?: return null
        val targetClean = VocabTextQuality.cleanText(targetPhrasalVerb)
        if (targetClean.isBlank()) return parseCoreXml(coreXml, fallbackHeadword)

        val phrVbEntries = directChildren(root, "PhrVbEntry").ifEmpty { descendants(root, "PhrVbEntry") }
        val matchedEl = phrVbEntries.firstOrNull { pvEl ->
            val pvHwd = firstDirectChild(pvEl, "Head")
                ?.let { innerText(firstDirectChild(it, "PHRVBHWD")) }
                .orEmpty()
            matchesPhrasalVerbHeadword(pvHwd, targetClean)
        } ?: return parseCoreXml(coreXml, fallbackHeadword)

        val pvHeadEl = firstDirectChild(matchedEl, "Head")
        val pvHwd = pvHeadEl?.let { innerText(firstDirectChild(it, "PHRVBHWD")) }
            .orEmpty()
            .ifBlank { targetClean }
        val pvPosRaw = pvHeadEl?.let { innerText(firstDirectChild(it, "POS")) }.orEmpty()
        val pvPos = normalizePos(pvPosRaw.ifBlank { "phr v" })

        val pronCodesEl = pvHeadEl?.let { firstDirectChild(it, "PronCodes") }
        val ukPron = pronCodesEl?.let { descendants(it, "PRON").firstOrNull()?.let(::innerText) }.orEmpty()
        val usPron = pronCodesEl?.let { descendants(it, "AMEVARPRON").firstOrNull()?.let(::innerText) }.orEmpty()
        val pronunciation = formatIpa(ukPron, usPron)

        val definitions = linkedSetOf<String>()
        val synonyms = linkedSetOf<String>()
        val collocations = linkedSetOf<String>()
        val gramPatterns = linkedSetOf<String>()
        val examples = linkedSetOf<String>()

        extractSenseDetails(
            parent = matchedEl,
            headword = pvHwd,
            definitions = definitions,
            synonyms = synonyms,
            collocations = collocations,
            gramPatterns = gramPatterns,
            examples = examples
        )

        return LdoceParsedCore(
            headword = pvHwd,
            pos = pvPos,
            pronunciation = pronunciation,
            definitions = definitions.toList(),
            synonyms = synonyms.toList(),
            collocations = collocations.toList(),
            gramPatterns = gramPatterns.toList(),
            examples = examples.toList(),
            runOnWordFamily = emptyList()
        )
    }

    private fun matchesPhrasalVerbHeadword(candidateHwd: String, target: String): Boolean {
        val cand = VocabTextQuality.cleanText(candidateHwd).lowercase()
        val tgt = VocabTextQuality.cleanText(target).lowercase()
        if (cand.isEmpty() || tgt.isEmpty()) return false
        if (cand == tgt) return true

        // Handle slash-separated particle variants like "act on/upon" matching "act on" or "act upon"
        if ('/' in cand) {
            val expanded = expandSlashVariants(cand)
            if (tgt in expanded) return true
        }
        return false
    }

    private fun expandSlashVariants(phrase: String): Set<String> {
        val tokens = phrase.split(' ').filter { it.isNotBlank() }
        var acc = listOf("")
        for (token in tokens) {
            val options = if ('/' in token) token.split('/').filter { it.isNotBlank() } else listOf(token)
            acc = acc.flatMap { prefix ->
                options.map { opt -> if (prefix.isEmpty()) opt else "$prefix $opt" }
            }
        }
        return acc.toSet()
    }

    /**
     * Parses `etymology.sense`, wrapping multi-root `<SENSE>` fragments in `<Etymology>...</Etymology>`.
     */
    fun parseEtymologyXml(etymologyXml: String?): List<String> {
        if (etymologyXml.isNullOrBlank()) return emptyList()
        val doc = parseXml("<Etymology>$etymologyXml</Etymology>") ?: return emptyList()
        val root = doc.documentElement ?: return emptyList()
        return directChildren(root, "SENSE")
            .map(::innerText)
            .filter { it.isNotBlank() }
    }

    fun parseCollocationsXml(collocationsXml: String?): Pair<List<String>, List<String>> {
        if (collocationsXml.isNullOrBlank()) return emptyList<String>() to emptyList()
        val doc = parseXml(collocationsXml) ?: return emptyList<String>() to emptyList()
        val root = doc.documentElement ?: return emptyList<String>() to emptyList()

        val collocations = linkedSetOf<String>()
        val examples = linkedSetOf<String>()

        descendants(root, "Collocate").forEach { colEl ->
            val phrase = descendants(colEl, "COLLOC").firstOrNull()?.let(::innerText).orEmpty()
            if (phrase.isNotBlank()) collocations.add(phrase)

            descendants(colEl, "COLLEXA").forEach { exEl ->
                val ex = VocabTextQuality.cleanMultilineExample(innerText(exEl))
                ex.split('\n').filter { it.isNotBlank() }.forEach { examples.add(it) }
            }
        }
        return collocations.toList() to examples.toList()
    }

    fun parseThesaurusXml(thesaurusXml: String?): List<String> {
        if (thesaurusXml.isNullOrBlank()) return emptyList()
        val doc = parseXml(thesaurusXml) ?: return emptyList()
        val root = doc.documentElement ?: return emptyList()

        val synonyms = linkedSetOf<String>()
        descendants(root, "Exponent").forEach { expEl ->
            val word = descendants(expEl, "EXP").firstOrNull()?.let(::innerText).orEmpty()
            if (word.isNotBlank()) synonyms.add(word)
        }
        return synonyms.toList()
    }

    fun assembleLookupResult(
        queryWord: String,
        rows: List<LdoceRawEntryRow>
    ): DictionaryLookupResult {
        val cleanQuery = VocabTextQuality.cleanText(queryWord)
        if (rows.isEmpty()) {
            return DictionaryLookupResult(
                warningMessage = "\"$cleanQuery\" was not found in the Longman SQLite database."
            )
        }

        val parsedCores = rows.mapNotNull { row ->
            val parsed = if (!row.matchedPhrasalVerb.isNullOrBlank()) {
                parsePhrasalVerbFromCoreXml(row.coreXml, row.matchedPhrasalVerb, row.headword)
            } else {
                parseCoreXml(row.coreXml, row.headword)
            }
            parsed?.let { row to it }
        }
        if (parsedCores.isEmpty()) {
            return DictionaryLookupResult(
                warningMessage = "Could not parse Longman entry for \"$cleanQuery\"."
            )
        }

        val primaryCore = parsedCores.first().second
        val primaryPos = primaryCore.pos
        val resolvedIpa = parsedCores.firstNotNullOfOrNull { (_, core) ->
            core.pronunciation.takeIf { it.isNotBlank() }
        }.orEmpty()

        val defsByPos = linkedMapOf<String, LinkedHashSet<String>>()
        val primarySynonyms = linkedSetOf<String>()
        val secondarySynonyms = linkedSetOf<String>()
        val rawCollocations = linkedSetOf<String>()
        val fallbackGramPatterns = linkedSetOf<String>()
        val fullSentenceExamples = linkedSetOf<String>()
        val fragmentExamples = linkedSetOf<String>()
        val rawWordFamily = linkedSetOf<String>()

        parsedCores.forEachIndexed { index, (row, core) ->
            val isPrimary = index == 0
            val isPhrasalVerbMatch = !row.matchedPhrasalVerb.isNullOrBlank()
            val posKey = core.pos.ifBlank { "other" }
            val bucket = defsByPos.getOrPut(posKey) { linkedSetOf() }
            core.definitions.forEach { bucket.add(it) }

            val synTarget = if (isPrimary) primarySynonyms else secondarySynonyms
            core.synonyms.forEach { synTarget.add(it) }

            val colloExamples = if (!isPhrasalVerbMatch) {
                val thesaurusWords = parseThesaurusXml(row.thesaurusXml)
                thesaurusWords.forEach { synTarget.add(it) }

                val (tableCollocations, cEx) = parseCollocationsXml(row.collocationsXml)
                tableCollocations.forEach { rawCollocations.add(it) }
                cEx
            } else {
                emptyList()
            }

            core.collocations.forEach { rawCollocations.add(it) }
            core.gramPatterns.forEach { fallbackGramPatterns.add(it) }

            (core.examples + colloExamples).forEach { ex ->
                if (VocabTextQuality.isFullSentence(ex)) {
                    fullSentenceExamples.add(ex)
                } else {
                    fragmentExamples.add(ex)
                }
            }

            if (!isPhrasalVerbMatch) {
                core.runOnWordFamily.forEach { rawWordFamily.add(it) }
                row.siblingLookupForms.forEach { (sibHwd, sibPos) ->
                    val canonicalPos = VocabTextQuality.normalizeWordFamilyLabel(sibPos)
                    val cleanHwd = VocabTextQuality.cleanText(sibHwd).lowercase()
                    if (canonicalPos != null && cleanHwd.isNotBlank() && ' ' !in cleanHwd) {
                        rawWordFamily.add("$canonicalPos: $cleanHwd")
                    }
                }
            }
        }

        val orderedPos = defsByPos.keys.filter { defsByPos[it].orEmpty().isNotEmpty() }
        val meaningLines = mutableListOf<String>()
        val perPosLimit = if (orderedPos.size <= 2) 2 else 1
        orderedPos.forEachIndexed { index, pos ->
            val defs = defsByPos[pos].orEmpty().toList()
            val limit = if (orderedPos.size > 2 && index == 0) 2 else perPosLimit
            val badge = if (pos == "other") "" else formatPosBadge(pos)
            defs.take(limit).forEach { def ->
                meaningLines.add(if (badge.isNotBlank()) "$badge $def" else def)
            }
        }

        val chosenSynonyms = if (primarySynonyms.isNotEmpty()) {
            primarySynonyms.toList()
        } else {
            secondarySynonyms.toList()
        }
        val cleanSynonyms = VocabTextQuality.filterRareDatamuseSynonyms(chosenSynonyms, cleanQuery).take(6)

        val cleanCollocations = VocabTextQuality.sanitizeCollocations(
            collocations = rawCollocations.toList() + fallbackGramPatterns.toList(),
            targetWord = primaryCore.headword.ifBlank { cleanQuery },
            maxCount = 4
        )

        val cleanWordFamily = VocabTextQuality.sanitizeWordFamily(
            items = rawWordFamily.toList(),
            targetWord = primaryCore.headword.ifBlank { cleanQuery }
        )

        val hasFullSentence = fullSentenceExamples.isNotEmpty()
        val chosenExamples = if (hasFullSentence) {
            fullSentenceExamples.take(2)
        } else {
            fragmentExamples.take(2)
        }

        val detectedPos = orderedPos.filter { it != "other" }.toSet()

        return DictionaryLookupResult(
            pronunciation = resolvedIpa,
            audioUrl = "", // Built-in Android TTS plays pronunciation for Longman offline entries
            wordFamily = cleanWordFamily,
            meaning = VocabTextQuality.cleanMultilineMeaning(meaningLines.joinToString("\n")),
            synonyms = cleanSynonyms,
            antonyms = emptyList(), // Left for optional Gemini AI gap-fill when enabled
            collocations = cleanCollocations,
            example = VocabTextQuality.cleanMultilineExample(chosenExamples.joinToString("\n")),
            detectedPartsOfSpeech = detectedPos,
            primaryPartOfSpeech = primaryPos,
            hasFullSentenceExample = hasFullSentence,
            hasRawNoisyCollocations = false,
            hasUnverifiedDatamuseSynonyms = false,
            sourcesUsed = listOf("Longman Dictionary")
        )
    }

    private fun inferPosFromSuffix(word: String): String? {
        val lower = word.trim().lowercase()
        if (lower.length < 4) return null
        return when {
            lower.endsWith("ly") -> "adv"
            lower.endsWith("ment") || lower.endsWith("ness") || lower.endsWith("tion") ||
                lower.endsWith("sion") || lower.endsWith("ity") || lower.endsWith("ism") -> "noun"
            lower.endsWith("ful") || lower.endsWith("less") || lower.endsWith("ous") ||
                lower.endsWith("ive") || lower.endsWith("able") || lower.endsWith("ible") -> "adj"
            else -> null
        }
    }
}
