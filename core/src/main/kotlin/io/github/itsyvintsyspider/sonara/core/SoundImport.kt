package io.github.itsyvintsyspider.sonara.core

import java.io.IOException
import java.util.zip.ZipInputStream
import kotlin.math.ln
import kotlin.math.log10

sealed interface ImportResult {
    data class Curve(val curve: ImportedCurve) : ImportResult

    /** [skipped] counts filters Sonara has no equivalent for. */
    data class Filters(val filters: List<EqFilter>, val skipped: Int) : ImportResult

    data class Failed(val reason: String) : ImportResult
}

const val MAX_IMPORT_BYTES = 32_000_000

/** Recognises the file by its content, since these files are often renamed. */
fun importSound(fileName: String, bytes: ByteArray): ImportResult {
    val name = fileName.substringBeforeLast('.').ifBlank { "Imported" }.take(ImportedCurve.MAX_NAME)
    if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF") return importImpulse(name, bytes)
    val text = bytes.decodeToString().removePrefix("\uFEFF")
    return when {
        SAMPLE_RATE_LINE.containsMatchIn(text) -> importDdc(name, text)
        GRAPHIC_LINE.containsMatchIn(text) -> importGraphic(name, text)
        FILTER_LINE.containsMatchIn(text) -> importParametric(text)
        else -> ImportResult.Failed("This is not a DDC, impulse response or AutoEq file.")
    }
}

/** Like [importSound], but also opens a .zip and returns every curve in it. Other files in the zip are ignored. */
fun importSounds(fileName: String, bytes: ByteArray): List<ImportResult> {
    if (bytes.size < 4 || String(bytes, 0, 4, Charsets.ISO_8859_1) != "PK\u0003\u0004") return listOf(importSound(fileName, bytes))
    val curves = mutableListOf<ImportResult>()
    var left = MAX_UNZIPPED_BYTES
    try {
        ZipInputStream(bytes.inputStream()).use { zip ->
            repeat(MAX_ZIP_ENTRIES) {
                val entry = zip.nextEntry ?: return@use
                if (entry.isDirectory) return@repeat
                // Limits what a damaged or hostile zip can unpack to.
                val content = zip.readNBytes(minOf(left, MAX_IMPORT_BYTES) + 1)
                left -= content.size
                if (left < 0 || content.size > MAX_IMPORT_BYTES) return listOf(ImportResult.Failed("This zip file is too large."))
                importSound(entry.name.substringAfterLast('/'), content).takeIf { it is ImportResult.Curve }?.let(curves::add)
            }
        }
    } catch (_: IOException) {
        if (curves.isEmpty()) return listOf(ImportResult.Failed("This zip file is damaged."))
    } catch (_: IllegalArgumentException) {
        // Thrown for entry names that are not valid text.
        if (curves.isEmpty()) return listOf(ImportResult.Failed("This zip file is damaged."))
    }
    return curves.ifEmpty { listOf(ImportResult.Failed("There are no DDC, impulse response or AutoEq graphic files in this zip.")) }
}

private const val MAX_UNZIPPED_BYTES = 128_000_000
private const val MAX_ZIP_ENTRIES = 1000

/** Adds an imported sound. The preamp is left to auto headroom, which works it out from the actual peak. */
fun AudioProfile.withImport(result: ImportResult): AudioProfile = when (result) {
    is ImportResult.Curve ->
        copy(imports = imports.filter { it.kind != result.curve.kind } + result.curve, autoHeadroom = true)
    is ImportResult.Filters -> copy(filters = result.filters, preampDb = 0f, autoHeadroom = true)
    is ImportResult.Failed -> this
}

private val SAMPLE_RATE_LINE = Regex("""^\s*SR_(\d{4,6})\s*:(.*)$""", RegexOption.MULTILINE)

/** Each section is b0, b1, b2, a1, a2, with a1 and a2 stored negated compared to the usual convention. */
private fun importDdc(name: String, text: String): ImportResult {
    val byRate = SAMPLE_RATE_LINE.findAll(text).associate { it.groupValues[1].toInt() to it.groupValues[2] }
    val rate = listOf(48000, 44100).firstOrNull { it in byRate } ?: byRate.keys.max()
    val numbers = byRate.getValue(rate).split(',').filter { it.isNotBlank() }.map { it.trim().toDoubleOrNull() }
    if (numbers.isEmpty() || numbers.size % 5 != 0 || numbers.any { it == null || !it.isFinite() }) {
        return ImportResult.Failed("This DDC file is damaged.")
    }
    val sections = numbers.filterNotNull().chunked(5) { (b0, b1, b2, a1, a2) -> Biquad(b0, b1, b2, -a1, -a2) }
    return ImportResult.Curve(
        ImportedCurve(
            CurveKind.DDC, name,
            ImportedCurve.sample { hz ->
                if (hz < rate / 2.0) sections.sumOf { it.magnitudeDb(hz, rate.toDouble()) } else 0.0
            },
        ),
    )
}

private val GRAPHIC_LINE = Regex("""^\s*GraphicEQ:(.*)$""", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))

private fun importGraphic(name: String, text: String): ImportResult {
    val points = GRAPHIC_LINE.find(text)!!.groupValues[1].split(';').filter { it.isNotBlank() }.map { pair ->
        val numbers = pair.trim().split(WHITESPACE).map { it.toDoubleOrNull() }
        val hz = numbers.getOrNull(0)
        val db = numbers.getOrNull(1)
        if (numbers.size != 2 || hz == null || db == null || !db.isFinite() || !(hz > 0 && hz < 1e6)) {
            return ImportResult.Failed("This GraphicEQ file is damaged.")
        }
        ln(hz) to db
    }.sortedBy { it.first }.distinctBy { it.first }
    if (points.size < 2) return ImportResult.Failed("This GraphicEQ file is damaged.")
    return ImportResult.Curve(
        ImportedCurve(
            CurveKind.GRAPHIC, name,
            ImportedCurve.sample { hz ->
                val x = ln(hz)
                val next = points.indexOfFirst { it.first >= x }
                when (next) {
                    -1 -> points.last().second
                    0 -> points.first().second
                    else -> {
                        val (x0, y0) = points[next - 1]
                        val (x1, y1) = points[next]
                        y0 + (y1 - y0) * (x - x0) / (x1 - x0)
                    }
                }
            },
        ),
    )
}

private val WHITESPACE = Regex("""\s+""")
private val FILTER_LINE = Regex(
    """^\s*Filter\s*\d*\s*:\s*(ON|OFF)\s+([A-Z]+)(.*)$""", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE),
)
private val CHANNEL_LINE = Regex("""^\s*Channel\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
private val FILTER_CODES = mapOf(
    FilterType.PEAK to "PK", FilterType.LOW_SHELF to "LSC", FilterType.HIGH_SHELF to "HSC",
    FilterType.HIGH_PASS to "HPQ", FilterType.LOW_PASS to "LPQ",
)

/** AutoEq's ParametricEQ.txt, which is Equalizer APO's format. */
private fun importParametric(text: String): ImportResult {
    fun value(rest: String, key: String) =
        Regex("""\b$key\s+([-+]?[\d.]+)""", RegexOption.IGNORE_CASE).find(rest)?.groupValues?.get(1)?.toFloatOrNull()

    val filters = mutableListOf<EqFilter>()
    var skipped = 0
    var side: Side? = Side.BOTH
    text.lineSequence().forEach { line ->
        CHANNEL_LINE.find(line)?.let { match ->
            side = when (match.groupValues[1].trim().uppercase()) {
                "L" -> Side.LEFT
                "R" -> Side.RIGHT
                "ALL", "L R" -> Side.BOTH
                else -> null
            }
        }
        val (state, code, rest) = FILTER_LINE.find(line)?.destructured ?: return@forEach
        val type = FILTER_CODES.entries.find { it.value.equals(code, ignoreCase = true) }?.key
        val hz = value(rest, "Fc")
        val gain = value(rest, "Gain") ?: if (type?.hasGain == false) 0f else null
        val q = value(rest, "Q")
        val on = side
        if (type == null || hz == null || gain == null || q == null || on == null || filters.size == AudioProfile.MAX_FILTERS) {
            skipped++
        } else {
            filters += EqFilter(type, hz.toInt(), gain, q, on, state.equals("ON", ignoreCase = true)).sanitized()
        }
    }
    return if (filters.isEmpty()) {
        ImportResult.Failed("Sonara cannot use any of the filters in this file.")
    } else {
        ImportResult.Filters(filters, skipped)
    }
}

/** Parametric and graphic EQ in AutoEq's ParametricEQ.txt format. Imported curves cannot be written as filters. */
fun AudioProfile.toParametricText(): String = buildString {
    appendLine("Preamp: ${fixed(effectivePreampDb, 1)} dB")
    val all = graphicFilters().filter { it.gainDb != 0f } + filters
    var number = 0
    Side.entries.forEach { side ->
        val group = all.filter { it.side == side }
        if (group.isNotEmpty() && side != Side.BOTH) appendLine("Channel: ${if (side == Side.LEFT) "L" else "R"}")
        group.forEach { f ->
            val gain = if (f.type.hasGain) " Gain ${fixed(f.gainDb, 1)} dB" else ""
            val state = if (f.enabled) "ON" else "OFF"
            appendLine("Filter ${++number}: $state ${FILTER_CODES[f.type]} Fc ${f.frequencyHz} Hz$gain Q ${fixed(f.q, 2)}")
        }
    }
}

/** The whole EQ, imported curves included, as one GraphicEQ line. Left and right are averaged. */
fun AudioProfile.toGraphicText(): String {
    val curve = EqCurve(this)
    return "GraphicEQ: " + ImportedCurve.GRID_HZ.map { it.toInt() }.distinct().joinToString("; ") { hz ->
        val db = (curve.db(hz.toDouble(), Side.LEFT) + curve.db(hz.toDouble(), Side.RIGHT)) / 2
        "$hz ${fixed((db + effectivePreampDb).toFloat(), 1)}"
    } + "\n"
}

/** Always a decimal point, whatever the phone's language. */
private fun fixed(value: Float, decimals: Int) = String.format(java.util.Locale.ROOT, "%.${decimals}f", value)

internal fun powerToDb(power: Double) = 10 * log10(power.coerceAtLeast(1e-12))
