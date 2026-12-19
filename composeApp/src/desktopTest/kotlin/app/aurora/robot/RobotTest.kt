package app.aurora.robot

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Pruebas automáticas de toda la interfaz (ver docs/PRUEBAS.md).
 *
 * - [everyScreenOpens]: abre todas las pantallas y ventanas, en celular y escritorio (unos 3 min, con AURORA_COMPLETO=1).
 * - [everyButtonWorks]: toca todos los controles de todas las pantallas, uno por uno y con la app recién abierta. Tarda
 *   mucho: solo corre con AURORA_ROBOT=/ruta, donde deja `informe.txt` (caídas, botones sin efecto, textos cortados).
 */
class RobotTest {
    private fun all() = scenarios(false) + scenarios(true)

    @Test fun everyScreenOpens() {
        if (System.getenv("AURORA_COMPLETO") == null) return
        val problems = mutableListOf<String>()
        for (s in all()) runCatching {
            s.robot(1f).use { r ->
                s.open(r); r.frames(40)
                r.errors.forEach { problems += "${s.name}: ${it.short()}" }
            }
        }.onFailure { problems += "${s.name}: ${it.short()}" }
        assertTrue(problems.isEmpty(), problems.joinToString("\n", "\n"))
    }

    @Test fun textFieldsHaveAName() = knownBug("los campos de texto de las ventanas no tienen nombre para el lector de pantalla") {
        val bad = scenarios(false).filter { Regex("editar datos|corregir datos|lista nueva|renombrar").containsMatchIn(it.name) }.mapNotNull { s ->
            s.robot(1f).use { r -> s.open(r); r.namelessFields().takeIf { it > 0 }?.let { "${s.name}: $it" } }
        }
        assertTrue(bad.isEmpty(), "$bad")
    }

    @Test fun libraryIndexHasNoRepeatedLetters() = knownBug("el índice de Biblioteca muestra # dos veces") {
        val s = scenarios(false).first { it.name.endsWith("· biblioteca") }
        val letters = s.robot(1f).use { r -> s.open(r); r.clickables().map(r::label).filter { it.startsWith("Ir a ") } }
        assertTrue(letters.size > 20, "no apareció el índice: $letters".also { check(letters.size > 20) { it } })
        assertTrue(letters.size == letters.toSet().size, "repetidas: ${letters.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }

    @Test fun everyButtonWorks() {
        val dir = File(System.getenv("AURORA_ROBOT") ?: return).apply { mkdirs() }
        val only = System.getenv("AURORA_ROBOT_SOLO")?.let(::Regex)
        val report = File(dir, "informe.txt").apply { writeText("") }
        fun log(s: String) { report.appendText(s + "\n"); println(s) }
        val seen = HashSet<String>()
        // Lo que está en todas las pantallas (pestañas, lateral, barra de reproducción) se prueba una vez, desde Inicio.
        val common = listOf(false, true).associateWith { d -> scenarios(d).first { it.name.endsWith("· inicio") }.let { labels(it).toSet() } }
        var taps = 0
        for (s in all().filter { only == null || only.containsMatchIn(it.name) }) {
            // Textos que no caben, con letra normal y grande.
            for (scale in listOf(1f, 1.5f)) runCatching { s.robot(scale).use { r -> s.open(r); r.clippedTexts().forEach { log("TEXTO ×$scale | ${s.name} | $it") }
                r.snap(File(dir, "${s.name.replace(Regex("[^\\p{L}\\d]+"), "-")}-$scale.png")) } }.onFailure { log("CAÍDA al abrir ×$scale | ${s.name} | ${it.short()}") }
            for (label in labels(s)) {
                // Las filas repetidas (otra canción, otra letra del índice) hacen lo mismo: basta una por pantalla.
                if (!s.name.endsWith("· inicio") && label in common.getValue(s.name.startsWith("escritorio"))) continue
                if (!seen.add(s.name + "|" + kind(label))) continue
                taps++
                runCatching {
                    val r = s.robot(1f)
                    try {
                        s.open(r)
                        if (!r.scrollTo(label)) return@runCatching
                        val before = r.fingerprint()
                        r.tap(label)
                        if (r.fingerprint() == before) log("SIN EFECTO | ${s.name} | «$label»")
                    } finally { r.close() }
                    r.errors.forEach { log("CAÍDA | ${s.name} | «$label» | ${it.short()}") }
                }.onFailure { log("CAÍDA | ${s.name} | «$label» | ${it.short()}") }
            }
            println("… ${s.name} ($taps toques)")
        }
        log("FIN: $taps toques")
    }

    private fun labels(s: Scenario): List<String> = runCatching {
        s.robot(1f).use { r ->
            s.open(r)
            val out = LinkedHashSet<String>()
            repeat(8) { out += r.clickables().map(r::label); r.scrollPage() }
            out.filter { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    private fun kind(label: String) = label.replace(Regex("^Ir a .*"), "Ir a").replace(Regex("\\p{L} canción \\d+|Artista \\d|Álbum \\d|Video \\d|\\d+"), "#")

    private fun Throwable.short(): String = generateSequence(this) { it.cause }.joinToString(" ← ") { e ->
        "${e::class.simpleName}: ${e.message?.take(160)} @ ${e.stackTrace.firstOrNull { it.className.startsWith("app.aurora") && "robot" !in it.className }}"
    }
}
