package org.prakhar.field.sports

import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import kotlin.math.roundToLong

internal object Timing {
    private const val MAX_BYTES = 2 * 1024 * 1024

    fun read(input: InputStream): Values {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(out.size() + count <= MAX_BYTES) { "Choose a TCX file up to 2 MiB." }
            out.write(buffer, 0, count)
        }
        val xml = out.toString("UTF-8")
        require(xml.isNotBlank()) { "This timing file is empty." }
        require(!Regex("<!\\s*(DOCTYPE|ENTITY)", RegexOption.IGNORE_CASE).containsMatchIn(xml)) {
            "TCX files with document types or entities are unsupported."
        }
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newDocumentBuilder()
        parser.setEntityResolver { _, _ -> throw IllegalArgumentException("External references are unsupported.") }
        val document = parser.parse(InputSource(StringReader(xml)))
        val root = document.documentElement
        require(root.localName == "TrainingCenterDatabase") { "Choose a TCX training file." }
        val activities = root.children("Activities").flatMap { it.children("Activity") }
        val running = activities.singleOrNull() ?: throw IllegalArgumentException("Choose one running activity.")
        require(running.getAttribute("Sport").let { it.isEmpty() || it.equals("Running", true) }) { "Choose a running activity." }
        val laps = running.children("Lap")
        require(laps.size == 2) { "Select a file with two recorded laps." }
        val hundredths = laps.map { lap ->
            val metres = lap.value("DistanceMeters")
            require(metres in 395.0..405.0) { "Both laps must cover 395–405 m." }
            val duration = lap.value("TotalTimeSeconds")
            require(duration in 0.01..3600.0) { "Each lap needs a positive duration." }
            (duration * 100).roundToLong()
        }
        val total = hundredths.sum()
        require(total <= 360000) { "Combined time exceeds 60 minutes." }
        return mapOf("first" to format(hundredths.first() / 100.0), "finish" to format(total / 100.0), "method" to "TCX import")
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
            .filter { it.localName == tag && it.namespaceURI == namespaceURI }

    private fun Element.value(tag: String): Double {
        val child = children(tag).singleOrNull()
        val raw = child?.takeIf { node -> (0 until node.childNodes.length).none { node.childNodes.item(it) is Element } }
            ?.textContent.orEmpty().trim()
        require(Regex("\\d+(\\.\\d+)?").matches(raw)) { "Each lap needs $tag." }
        return raw.toDouble()
    }
}
