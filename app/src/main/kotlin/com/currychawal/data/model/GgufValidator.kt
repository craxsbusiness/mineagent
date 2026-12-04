package com.currychawal.data.model

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Result of a structural GGUF check. */
sealed interface GgufValidation {
    /** The file parses as GGUF; [architecture] is the value of `general.architecture`. */
    data class Valid(val architecture: String?, val version: Int) : GgufValidation
    /** The file is not a valid, complete GGUF header. [reason] is safe to show a user. */
    data class Invalid(val reason: String) : GgufValidation
}

/**
 * Pure-Kotlin, dependency-free validator for GGUF files, written to match the
 * parser in the pinned llama.cpp submodule (ggml/src/gguf.cpp).
 *
 * It walks the header (magic, version, tensor/KV counts, the KV pairs, and
 * the tensor metadata) — enough to reject truncated files, non-GGUF data, and
 * absurd counts with a human-readable reason, *before* the engine ever
 * touches the file. The SHA-256 digest of the whole file (see
 * [ModelCatalog]) remains the authoritative integrity gate.
 *
 * No native code is invoked here, so it is safe to run on the UI-facing IO
 * thread and can never surface a native stack trace.
 *
 * Format facts (per the pinned parser):
 *  - magic "GGUF" (4 bytes), then version (u32, 2..3 supported; 1 rejected),
 *    n_tensors (i64), n_kv (i64);
 *  - each KV: string key + u32 value type (0..12); type 9 is ARRAY =
 *    u32 element type + u64 count + element payloads;
 *  - strings are u64 length + raw bytes, **no alignment padding**;
 *  - tensor metadata: string name + u32 n_dims + 4 × i64 dims + u32
 *    ggml type + u64 data offset (the data blob itself is NOT read).
 */
object GgufValidator {

    private const val MAGIC = "GGUF"
    private const val MIN_HEADER_SIZE = 28L // magic(4)+version(4)+n_tensors(8)+n_kv(8)
    private const val MAX_KV = 1_000_000L
    private const val MAX_TENSORS = 1_000_000L

    /** GGUF value types as numbered by the pinned ggml header (0..12). */
    private const val TYPE_STRING = 8
    private const val TYPE_ARRAY = 9
    private const val TYPE_COUNT = 13

    fun validate(file: File): GgufValidation {
        if (!file.exists() || !file.isFile) return GgufValidation.Invalid("model file is missing")
        val size = file.length()
        if (size < MIN_HEADER_SIZE) return GgufValidation.Invalid("file is too small to be a model")

        var raf: RandomAccessFile? = null
        try {
            raf = RandomAccessFile(file, "r")
            val r = GgufReader(raf, size)

            val magic = r.readStringRaw(4)
            if (magic != MAGIC) return GgufValidation.Invalid("not a GGUF file (bad magic)")

            val version = r.readU32()
            if (version == 1) return GgufValidation.Invalid("GGUF version 1 is obsolete")
            if (version < 2 || version > 3) return GgufValidation.Invalid("unsupported GGUF version $version")

            val nTensors = r.readI64()
            val nKv = r.readI64()
            if (nKv < 0 || nKv > MAX_KV) return GgufValidation.Invalid("implausible key/value count")
            if (nTensors < 0 || nTensors > MAX_TENSORS) return GgufValidation.Invalid("implausible tensor count")

            var architecture: String? = null
            for (i in 0 until nKv) {
                val key = r.readString()
                if (key.isEmpty()) return GgufValidation.Invalid("empty key in model header")
                var type = r.readU32()
                if (type >= TYPE_COUNT) return GgufValidation.Invalid("corrupt value type in header")
                // Per pinned llama.cpp: arrays have a second type (element type) + count (n).
                if (type == TYPE_ARRAY) {
                    val elementType = r.readU32()
                    if (elementType >= TYPE_COUNT) return GgufValidation.Invalid("corrupt array element type")
                    val count = r.readI64()
                    if (count < 0 || count > MAX_KV) return GgufValidation.Invalid("implausible array count")
                    when (key) {
                        // No known array keys we care about; skip the array payload.
                        else -> r.skipValue(elementType, count)
                    }
                } else {
                    when (key) {
                        "general.architecture" -> {
                            if (type != TYPE_STRING) {
                                return GgufValidation.Invalid("general.architecture is not a string")
                            }
                            architecture = r.readString()
                        }
                        else -> r.skipValue(type, 1)
                    }
                }
            }

            // Tensor metadata (names, shapes, types, offsets) — cheap to walk,
            // and catches files truncated between the header and the data blob.
            // Per pinned llama.cpp: each tensor writes n_dims × i64 (not 4), then type + offset.
            for (i in 0 until nTensors) {
                r.readString()
                val nDims = r.readU32()
                if (nDims > 4) return GgufValidation.Invalid("tensor with too many dimensions")
                r.skipBytes(nDims.toLong() * 8) // n_dims × i64, per pinned writer (gguf.cpp:1537-1539)
                r.readU32() // ggml type
                r.readI64() // data offset
            }

            return GgufValidation.Valid(architecture, version)
        } catch (e: IOException) {
            return GgufValidation.Invalid("could not read model header")
        } catch (e: GgufReader.StructuralError) {
            return GgufValidation.Invalid(e.message ?: "malformed GGUF header")
        } finally {
            raf?.close()
        }
    }

    /** Little-endian GGUF reader over a [RandomAccessFile]. */
    private class GgufReader(private val raf: RandomAccessFile, private val size: Long) {

        /** Thrown when the structure is inconsistent (bad length, past EOF, …). */
        class StructuralError(message: String) : Exception(message)

        private fun checkBound() {
            if (raf.filePointer > size) throw StructuralError("header runs past end of file")
        }

        fun readStringRaw(n: Int): String = String(readBytes(n), Charsets.UTF_8)

        /** Reads [n] raw bytes (for the magic and fixed-size fields). */
        fun readBytes(n: Int): ByteArray {
            val buf = ByteArray(n)
            raf.readFully(buf)
            checkBound()
            return buf
        }

        fun skipBytes(n: Long) {
            raf.skipBytes(n.toInt())
            checkBound()
        }

        fun readU32(): Int = readLe(4).toInt()

        fun readI64(): Long = readLe(8)

        private fun readLe(n: Int): Long {
            val b = readBytes(n)
            var v = 0L
            // Little-endian: last byte is most significant.
            for (i in n - 1 downTo 0) v = (v shl 8) or (b[i].toLong() and 0xFFL)
            return v
        }

        /** Reads a length-prefixed GGUF string (u64 byte length, no padding). */
        fun readString(): String {
            val len = readI64()
            if (len < 0 || len > size) throw StructuralError("corrupt string length")
            return String(readBytes(len.toInt()), Charsets.UTF_8)
        }

        /**
         * Skips the payload of a scalar [type] value, repeated [count] times
         * (arrays pass their element type and count).
         */
        fun skipValue(type: Int, count: Long) {
            if (type == TYPE_ARRAY) throw StructuralError("nested arrays are not a valid GGUF type")
            for (i in 0 until count) when (type) {
                0, 1, 7 -> skipBytes(1)   // u8, i8, bool
                2, 3 -> skipBytes(2)      // u16, i16
                4, 5, 6 -> skipBytes(4)   // u32, i32, f32
                8 -> readString()         // string
                10, 11, 12 -> skipBytes(8) // u64, i64, f64
                else -> throw StructuralError("unknown value type $type")
            }
        }
    }
}
