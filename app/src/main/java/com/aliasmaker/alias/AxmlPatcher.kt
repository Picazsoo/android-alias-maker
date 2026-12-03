package com.aliasmaker.alias

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Rewrites the string pool of a binary AndroidManifest.xml, replacing whole strings. */
object AxmlPatcher {
    private const val STRING_POOL = 0x0001
    private const val UTF8_FLAG = 0x100

    fun replaceStrings(axml: ByteArray, replacements: Map<String, String>): ByteArray {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        val fileHeaderSize = 8
        val poolStart = fileHeaderSize
        require(buf.getShort(poolStart).toInt() == STRING_POOL) { "String pool not found" }
        val poolHeaderSize = buf.getShort(poolStart + 2).toInt() and 0xFFFF
        val poolSize = buf.getInt(poolStart + 4)
        val count = buf.getInt(poolStart + 8)
        val styleCount = buf.getInt(poolStart + 12)
        val flags = buf.getInt(poolStart + 16)
        val stringsStart = buf.getInt(poolStart + 20)
        require(styleCount == 0) { "Styled strings not supported" }
        val utf8 = flags and UTF8_FLAG != 0

        val strings = (0 until count).map { i ->
            val off = poolStart + stringsStart + buf.getInt(poolStart + poolHeaderSize + i * 4)
            if (utf8) readUtf8(buf, off) else readUtf16(buf, off)
        }.map { replacements[it] ?: it }

        val data = ByteArrayOutputStream()
        val offsets = IntArray(count)
        strings.forEachIndexed { i, s ->
            offsets[i] = data.size()
            if (utf8) writeUtf8(data, s) else writeUtf16(data, s)
        }
        while (data.size() % 4 != 0) data.write(0)

        val newStringsStart = poolHeaderSize + count * 4
        val newPoolSize = newStringsStart + data.size()
        val rest = axml.copyOfRange(poolStart + poolSize, axml.size)

        val out = ByteBuffer.allocate(fileHeaderSize + newPoolSize + rest.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put(axml, 0, fileHeaderSize)
        out.put(axml, poolStart, poolHeaderSize)
        offsets.forEach { out.putInt(it) }
        out.put(data.toByteArray())
        out.put(rest)
        out.putInt(4, out.capacity())
        out.putInt(poolStart + 4, newPoolSize)
        out.putInt(poolStart + 20, newStringsStart)
        return out.array()
    }

    private fun readUtf8(buf: ByteBuffer, start: Int): String {
        var p = start
        var b = buf.get(p++).toInt() and 0xFF
        if (b and 0x80 != 0) p++
        b = buf.get(p++).toInt() and 0xFF
        var len = b
        if (b and 0x80 != 0) len = ((b and 0x7F) shl 8) or (buf.get(p++).toInt() and 0xFF)
        val bytes = ByteArray(len)
        for (i in 0 until len) bytes[i] = buf.get(p + i)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readUtf16(buf: ByteBuffer, start: Int): String {
        var p = start
        var len = buf.getShort(p).toInt() and 0xFFFF
        p += 2
        if (len and 0x8000 != 0) {
            len = ((len and 0x7FFF) shl 16) or (buf.getShort(p).toInt() and 0xFFFF)
            p += 2
        }
        val sb = StringBuilder(len)
        for (i in 0 until len) sb.append(buf.getShort(p + i * 2).toInt().toChar())
        return sb.toString()
    }

    private fun writeUtf8(out: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeLen8(out, s.length)
        writeLen8(out, bytes.size)
        out.write(bytes)
        out.write(0)
    }

    private fun writeLen8(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write((len shr 8) or 0x80)
            out.write(len and 0xFF)
        } else out.write(len)
    }

    private fun writeUtf16(out: ByteArrayOutputStream, s: String) {
        fun w16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        if (s.length > 0x7FFF) {
            w16(((s.length shr 16) or 0x8000)); w16(s.length and 0xFFFF)
        } else w16(s.length)
        s.forEach { w16(it.code) }
        w16(0)
    }
}
