package app.aurora.platform

import java.io.BufferedInputStream
import java.io.File
import java.io.RandomAccessFile

/** Duración (y etiquetas de Opus) de los formatos que jaudiotagger no conoce, leídas de la cabecera del archivo. */
internal object MediaHeaders {
    fun durationSec(f: File): Int? = runCatching {
        when (f.extension.lowercase()) {
            "opus" -> opus(f)
            "aac" -> adts(f)
            "mkv", "webm" -> matroska(f)
            "avi" -> avi(f)
            "ts" -> transportStream(f)
            else -> Mp4.durationSec(f)
        }
    }.getOrNull()?.takeIf { it > 0 }

    private fun RandomAccessFile.bytes(at: Long, n: Int): ByteArray {
        seek(at)
        return ByteArray(minOf(n.toLong(), length() - at).coerceAtLeast(0).toInt()).also { readFully(it) }
    }
    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.le32(i: Int) = u(i) or (u(i + 1) shl 8) or (u(i + 2) shl 16) or (u(i + 3) shl 24)
    private fun ByteArray.find(what: ByteArray, from: Int = 0): Int = (from..size - what.size).firstOrNull { i -> what.indices.all { this[i + it] == what[it] } } ?: -1
    private val OGGS = "OggS".toByteArray()

    /** La última página Ogg dice cuántas muestras hay en total (siempre a 48 kHz). */
    private fun opus(f: File): Int? = RandomAccessFile(f, "r").use { raf ->
        val head = raf.bytes(0, 512)
        val h = head.find("OpusHead".toByteArray()).takeIf { it >= 0 } ?: return null
        val preSkip = head.u(h + 10) or (head.u(h + 11) shl 8)
        val tail = raf.bytes((raf.length() - 65_536).coerceAtLeast(0), 65_536)
        val last = (tail.size - 14 downTo 0).firstOrNull { i -> OGGS.indices.all { tail[i + it] == OGGS[it] } } ?: return null
        val samples = (7 downTo 0).fold(0L) { n, i -> (n shl 8) or tail.u(last + 6 + i).toLong() }
        ((samples - preSkip) / 48_000.0 + .5).toInt()
    }

    /** Etiquetas de un archivo Opus (TITLE, ARTIST…) en mayúsculas. Vacío si no tiene o no es Opus. */
    fun opusTags(f: File): Map<String, String> = runCatching {
        RandomAccessFile(f, "r").use { raf ->
            val packet = java.io.ByteArrayOutputStream()
            var at = 0L
            var index = 0
            // El segundo paquete son las etiquetas; con una portada dentro puede ocupar muchas páginas.
            while (index < 2 && packet.size() < 16_000_000) {
                val head = raf.bytes(at, 27 + 255)
                if (head.size < 28 || head.find(OGGS) != 0) break
                val segments = head.u(26)
                val sizes = (0 until segments).map { head.u(27 + it) }
                val body = raf.bytes(at + 27 + segments, sizes.sum())
                var p = 0
                for (n in sizes) {
                    if (index == 1) packet.write(body, p, n)
                    p += n
                    if (n < 255) index++
                    if (index == 2) break
                }
                at += 27 + segments + sizes.sum()
            }
            val b = packet.toByteArray()
            if (b.find("OpusTags".toByteArray()) != 0) return emptyMap()
            var p = 12 + b.le32(8)
            val count = b.le32(p); p += 4
            buildMap {
                repeat(count) {
                    val n = b.le32(p); p += 4
                    if (n < 0 || p + n > b.size) return@buildMap
                    // La portada (en base64) no hace falta aquí.
                    if (n < 100_000) String(b, p, n, Charsets.UTF_8).split('=', limit = 2).takeIf { it.size == 2 }?.let { (k, v) -> putIfAbsent(k.uppercase(), v) }
                    p += n
                }
            }
        }
    }.getOrDefault(emptyMap())

    private val ADTS_RATES = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)

    /** AAC suelto: no guarda la duración, se cuentan sus bloques (1024 muestras cada uno). */
    private fun adts(f: File): Int? = BufferedInputStream(f.inputStream(), 1 shl 16).use { s ->
        var h = s.readNBytes(7)
        if (h.size == 7 && h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte()) {
            val rest = s.readNBytes(3)
            val size = (h.u(6) shl 21) or (rest.u(0) shl 14) or (rest.u(1) shl 7) or rest.u(2)
            s.skipNBytes(size.toLong()); h = s.readNBytes(7)
        }
        var blocks = 0L
        var rate = 0
        while (h.size == 7 && h.u(0) == 0xFF && (h.u(1) and 0xF6) == 0xF0) {
            rate = ADTS_RATES.getOrNull((h.u(2) shr 2) and 0xF) ?: return null
            val length = ((h.u(3) and 3) shl 11) or (h.u(4) shl 3) or (h.u(5) shr 5)
            if (length < 7) break
            blocks += (h.u(6) and 3) + 1
            if (s.skip((length - 7).toLong()) < length - 7) break
            h = s.readNBytes(7)
        }
        if (rate == 0) null else (blocks * 1024.0 / rate + .5).toInt()
    }

    /** Matroska/WebM: Segment → Info → Duration × TimestampScale. */
    private fun matroska(f: File): Int? = RandomAccessFile(f, "r").use { raf ->
        fun number(keepMarker: Boolean): Long {
            val first = raf.readUnsignedByte()
            val n = Integer.numberOfLeadingZeros(first) - 24
            if (n > 7) return -1
            var v = (if (keepMarker) first else first and (0xFF shr (n + 1))).toLong()
            var unknown = !keepMarker && v == (0xFF shr (n + 1)).toLong()
            repeat(n) { val b = raf.readUnsignedByte(); if (b != 0xFF) unknown = false; v = (v shl 8) or b.toLong() }
            return if (unknown) Long.MAX_VALUE else v
        }
        var scale = 1_000_000L
        var duration = 0.0
        fun walk(end: Long) {
            while (raf.filePointer < end - 1) {
                val id = number(true)
                val size = number(false)
                if (id < 0 || size < 0) return
                val start = raf.filePointer
                val stop = if (size > end - start) end else start + size
                when (id) {
                    0x18538067L -> { walk(stop); return }
                    0x1549A966L -> { walk(stop); return }
                    0x2AD7B1L -> scale = (0 until size.toInt()).fold(0L) { n, _ -> (n shl 8) or raf.readUnsignedByte().toLong() }
                    0x4489L -> duration = if (size == 4L) raf.readFloat().toDouble() else raf.readDouble()
                }
                raf.seek(stop)
            }
        }
        walk(raf.length())
        (duration * scale / 1e9 + .5).toInt()
    }

    /** AVI: microsegundos por fotograma × número de fotogramas (cabecera "avih"). */
    private fun avi(f: File): Int? = RandomAccessFile(f, "r").use { raf ->
        val b = raf.bytes(0, 4096)
        val h = b.find("avih".toByteArray()).takeIf { it >= 0 } ?: return null
        ((b.le32(h + 8).toLong() and 0xFFFFFFFFL) * (b.le32(h + 24).toLong() and 0xFFFFFFFFL) / 1e6 + .5).toInt()
    }

    /** MPEG-TS: diferencia entre la primera y la última marca de reloj (PCR, 90 kHz) del mismo programa. */
    private fun transportStream(f: File): Int? = RandomAccessFile(f, "r").use { raf ->
        fun clocks(b: ByteArray): List<Pair<Int, Long>> {
            val sync = (0 until 188).firstOrNull { o -> o + 376 < b.size && b.u(o) == 0x47 && b.u(o + 188) == 0x47 && b.u(o + 376) == 0x47 } ?: return emptyList()
            return (sync..b.size - 188 step 188).mapNotNull { i ->
                if (b.u(i) != 0x47 || b.u(i + 3) and 0x20 == 0 || b.u(i + 4) < 7 || b.u(i + 5) and 0x10 == 0) return@mapNotNull null
                val pid = ((b.u(i + 1) and 0x1F) shl 8) or b.u(i + 2)
                pid to ((b.u(i + 6).toLong() shl 25) or (b.u(i + 7).toLong() shl 17) or (b.u(i + 8).toLong() shl 9) or (b.u(i + 9).toLong() shl 1) or (b.u(i + 10).toLong() shr 7))
            }
        }
        val size = 2_000_000
        val (pid, first) = clocks(raf.bytes(0, size)).firstOrNull() ?: return null
        val last = clocks(raf.bytes((raf.length() - size).coerceAtLeast(0), size)).lastOrNull { it.first == pid }?.second ?: return null
        // El reloj da la vuelta cada ~26 horas.
        (((last - first + (1L shl 33)) % (1L shl 33)) / 90_000.0 + .5).toInt()
    }
}
