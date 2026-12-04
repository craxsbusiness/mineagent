package com.currychawal.data.model

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * Unit tests for GgufValidator.
 *
 * These tests validate the structural parsing of GGUF files without
 * requiring native code or a full Android environment.
 *
 * GGUF is LITTLE-ENDIAN; RandomAccessFile writes big-endian, so every
 * multi-byte field goes through the [writeLeInt]/[writeLeLong] helpers
 * below to match what a real model file contains.
 */
class GgufValidatorTest {

    private fun RandomAccessFile.writeLeInt(v: Int) {
        write(
            byteArrayOf(
                (v and 0xFF).toByte(),
                ((v shr 8) and 0xFF).toByte(),
                ((v shr 16) and 0xFF).toByte(),
                ((v shr 24) and 0xFF).toByte(),
            )
        )
    }

    private fun RandomAccessFile.writeLeLong(v: Long) {
        write(
            byteArrayOf(
                (v and 0xFF).toByte(),
                ((v shr 8) and 0xFF).toByte(),
                ((v shr 16) and 0xFF).toByte(),
                ((v shr 24) and 0xFF).toByte(),
                ((v shr 32) and 0xFF).toByte(),
                ((v shr 40) and 0xFF).toByte(),
                ((v shr 48) and 0xFF).toByte(),
                ((v shr 56) and 0xFF).toByte(),
            )
        )
    }

    /** Writes a complete GGUF header: magic + version + n_tensors + n_kv. */
    private fun RandomAccessFile.writeHeader(version: Int, nTensors: Long, nKv: Long) {
        writeBytes("GGUF")
        writeLeInt(version)
        writeLeLong(nTensors)
        writeLeLong(nKv)
    }

    /** Pads the file to at least [to] bytes (validator's MIN_HEADER_SIZE). */
    private fun RandomAccessFile.padTo(to: Long) {
        while (filePointer < to) writeByte(0)
    }

    /** Creates a minimal valid GGUF file with the given parameters */
    private fun createValidGguf(
        architecture: String = "llama",
        nTensors: Long = 0,
        kvPairs: List<Pair<String, Any>> = emptyList(),
        tensorShapes: List<List<Long>> = emptyList()
    ): File {
        val tempFile = File.createTempFile("test_model", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(3, nTensors, kvPairs.size.toLong())

            // Write KV pairs
            for ((key, value) in kvPairs) {
                val keyBytes = key.toByteArray(Charsets.UTF_8)
                raf.writeLeLong(keyBytes.size.toLong())
                raf.write(keyBytes)
                when (value) {
                    is String -> {
                        val bytes = value.toByteArray(Charsets.UTF_8)
                        raf.writeLeInt(8) // TYPE_STRING
                        raf.writeLeLong(bytes.size.toLong())
                        raf.write(bytes)
                    }
                    is Long -> {
                        raf.writeLeInt(12) // TYPE_U64
                        raf.writeLeLong(value)
                    }
                    is Int -> {
                        raf.writeLeInt(6) // TYPE_U32
                        raf.writeLeInt(value)
                    }
                }
            }

            // Write tensor metadata
            for (shape in tensorShapes) {
                val nameBytes = "weight".toByteArray(Charsets.UTF_8)
                raf.writeLeLong(nameBytes.size.toLong())
                raf.write(nameBytes)

                raf.writeLeInt(shape.size)
                for (dim in shape) raf.writeLeLong(dim)
                raf.writeLeInt(0)                       // ggml type (F32 placeholder)
                raf.writeLeLong(raf.filePointer + 1024) // data offset (past end)
            }

            // Pad to data offset if needed
            while (raf.filePointer < nTensors * 1024) {
                raf.writeByte(0)
            }
        }

        return tempFile
    }

    @Test
    fun `valid file returns Valid result`() {
        val gguf = createValidGguf(
            architecture = "llama",
            nTensors = 0,
            kvPairs = listOf("general.architecture" to "llama")
        )

        val result = GgufValidator.validate(gguf)

        assertTrue(result is GgufValidation.Valid)
        with (result as GgufValidation.Valid) {
            assertEquals("llama", architecture)
            assertEquals(3, version)
        }
    }

    @Test
    fun `missing file returns Invalid`() {
        val result = GgufValidator.validate(File("/nonexistent/model.gguf"))

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("model file is missing", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `corrupted magic returns Invalid`() {
        val tempFile = File.createTempFile("bad_magic", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeBytes("XXXX")
            raf.writeLeInt(3)
            raf.writeLeLong(0) // n_tensors
            raf.writeLeLong(0) // n_kv
            raf.padTo(28)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("not a GGUF file (bad magic)", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `version 1 returns obsolete error`() {
        val tempFile = File.createTempFile("obsolete", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(1, 0, 0)
            raf.padTo(28)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("GGUF version 1 is obsolete", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `unsupported version returns Invalid`() {
        val tempFile = File.createTempFile("bad_version", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(99, 0, 0)
            raf.padTo(28)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("unsupported GGUF version 99", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `implausible kv count returns Invalid`() {
        val tempFile = File.createTempFile("bad_kv", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(3, 0, 1_000_001) // Over MAX_KV
            raf.padTo(28)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("implausible key/value count", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `implausible tensor count returns Invalid`() {
        val tempFile = File.createTempFile("bad_tensors", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(3, -5, 0) // Negative tensor count
            raf.padTo(28)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("implausible tensor count", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `tensor with too many dimensions returns Invalid`() {
        val tempFile = File.createTempFile("bad_tensor", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            // n_tensors = 1 so the validator actually walks the tensor metadata
            raf.writeHeader(3, 1, 0)

            val nameBytes = "weight".toByteArray(Charsets.UTF_8)
            raf.writeLeLong(nameBytes.size.toLong())
            raf.write(nameBytes)
            raf.writeLeInt(5) // n_dims > 4
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("tensor with too many dimensions", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `empty key returns Invalid`() {
        val tempFile = File.createTempFile("empty_key", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(3, 0, 1)

            // Empty string key, TYPE_STRING value (length never reached)
            raf.writeLeLong(0)
            raf.writeLeInt(8)
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("empty key in model header", (result as GgufValidation.Invalid).reason)
    }

    @Test
    fun `array KV pair is handled correctly`() {
        val tempFile = File.createTempFile("array_kv", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeHeader(3, 0, 1)

            // KV pair with TYPE_ARRAY: u32 element type + u64 count + payload
            val keyBytes = "test.array".toByteArray(Charsets.UTF_8)
            raf.writeLeLong(keyBytes.size.toLong())
            raf.write(keyBytes)
            raf.writeLeInt(9)  // TYPE_ARRAY
            raf.writeLeInt(7)  // TYPE_I8 element type
            raf.writeLeLong(3) // 3 elements
            raf.write(byteArrayOf(1, 2, 3))
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Valid)
    }

    @Test
    fun `file too small returns Invalid`() {
        val tempFile = File.createTempFile("small", ".gguf")
        tempFile.deleteOnExit()

        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.writeBytes("GGUF")
            raf.writeLeInt(3)
            // Too small - missing n_tensors and n_kv
        }

        val result = GgufValidator.validate(tempFile)

        assertTrue(result is GgufValidation.Invalid)
        assertEquals("file is too small to be a model", (result as GgufValidation.Invalid).reason)
    }
}
