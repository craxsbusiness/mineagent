package com.currychawal.engine

import android.content.Context
import android.util.Log
import com.currychawal.engine.InferenceEngine.State
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * JNI-backed implementation of [InferenceEngine].
 *
 * All native calls run on a dedicated single-threaded dispatcher so that
 * the (non-thread-safe) llama.cpp global state is never touched from two
 * threads at once. No call ever blocks the main thread.
 */
internal class InferenceEngineImpl private constructor(
    private val nativeLibDir: String,
) : InferenceEngine {

    companion object {
        private const val TAG = "InferenceEngine"

        @Volatile
        private var instance: InferenceEngine? = null

        /**
         * Obtain the process-wide singleton. Loads and initializes the
         * native library on first use.
         *
         * @throws UnsatisfiedLinkError if the native library is missing or
         * cannot be loaded.
         */
        fun getInstance(context: Context): InferenceEngine {
            if (instance != null) return instance!!

            synchronized(this) {
                if (instance != null) return instance!!

                val libDir = context.applicationInfo.nativeLibraryDir
                require(libDir.isNotBlank()) { "Expected a valid native library path" }

                try {
                    val impl = InferenceEngineImpl(libDir)
                    instance = impl
                    return impl
                } catch (e: UnsatisfiedLinkError) {
                    Log.e(TAG, "Failed to load native library from $libDir", e)
                    throw e
                }
            }
        }
    }

    // -- JNI methods. Names must match the JNI exports in engine.cpp.
    // The `native` prefix keeps them from colliding with the public
    // InferenceEngine methods of the same arity. --
    private external fun nativeInit(nativeLibDir: String)
    private external fun nativeLoad(modelPath: String): Int
    private external fun nativePrepare(): Int
    private external fun nativeSystemInfo(): String
    private external fun nativeBenchModel(pp: Int, tg: Int, pl: Int, nr: Int): String
    private external fun nativeProcessSystemPrompt(systemPrompt: String): Int
    private external fun nativeProcessUserPrompt(userPrompt: String, predictLength: Int): Int
    private external fun nativeGenerateNextTokenBytes(): ByteArray?
    private external fun nativeFinalizeGeneration()
    private external fun nativeUnload()
    private external fun nativeShutdown()

    private val _state =
        MutableStateFlow<InferenceEngine.State>(InferenceEngine.State.Uninitialized)
    override val state: StateFlow<InferenceEngine.State> = _state.asStateFlow()

    @Volatile private var readyForSystemPrompt = false
    @Volatile private var cancelGeneration = false

    private val engineDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engineScope = CoroutineScope(engineDispatcher + SupervisorJob())

    init {
        try {
            check(_state.value is State.Uninitialized) {
                "Engine already initialized"
            }
            _state.value = State.Initializing
            Log.i(TAG, "Loading native library...")
            System.loadLibrary("currychawal-engine")
            nativeInit(nativeLibDir)
            _state.value = State.Initialized
            Log.i(TAG, "Native library loaded. System info:\n${nativeSystemInfo()}")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize native layer", t)
            _state.value = State.Error(t)
            throw t
        }
    }

    override suspend fun loadModel(pathToModel: String) {
        withContext(engineDispatcher) {
            require(_state.value is State.Initialized || _state.value is State.Error) {
                "Cannot load a model in ${stateLabel()}"
            }
            require(readyForSystemPrompt == false) { "Unload the current model first" }

            val file = File(pathToModel)
            require(file.exists()) { "Model file not found: $pathToModel" }
            require(file.isFile) { "Not a regular file: $pathToModel" }
            require(file.canRead()) { "Cannot read: $pathToModel" }

            Log.i(TAG, "Loading model: $pathToModel")
            _state.value = State.LoadingModel
            try {
                when (val loadResult = nativeLoad(pathToModel)) {
                    0 -> Unit
                    else -> throw ModelFileException("Failed to load model ($loadResult)")
                }
                when (val prepResult = nativePrepare()) {
                    0 -> Unit
                    else -> throw IOException("Failed to prepare inference resources ($prepResult)")
                }

                readyForSystemPrompt = true
                cancelGeneration = false
                _state.value = State.ModelReady
                Log.i(TAG, "Model ready.")
            } catch (t: Throwable) {
                // OOM or native failure: clean up whatever got half-created so
                // the engine is not left in an unusable state.
                Log.e(TAG, "Model load failed; unloading partial state", t)
                try { nativeUnload() } catch (ignored: Throwable) { Log.w(TAG, "Cleanup unload ignored", ignored) }
                _state.value = State.Error(t)
                readyForSystemPrompt = false
                throw t
            }
        }
    }

    override suspend fun setSystemPrompt(prompt: String) {
        withContext(engineDispatcher) {
            require(prompt.isNotBlank()) { "System prompt must not be blank" }
            require(readyForSystemPrompt) {
                "System prompt must be set immediately after the model is loaded"
            }
            require(_state.value is State.ModelReady) {
                "Cannot set system prompt in ${stateLabel()}"
            }

            _state.value = State.LoadingModel // transitional: prompt processing
            try {
                when (val result = nativeProcessSystemPrompt(prompt)) {
                    0 -> Unit
                    else -> {
                        val t = IOException("Failed to process system prompt ($result)")
                        _state.value = State.Error(t)
                        throw t
                    }
                }
                readyForSystemPrompt = false
                cancelGeneration = false
                _state.value = State.ModelReady
                Log.i(TAG, "System prompt processed; awaiting user prompt.")
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                _state.value = State.Error(t)
                throw t
            }
        }
    }

    override fun generate(message: String, maxTokens: Int): Flow<String> = flow {
        require(message.isNotEmpty()) { "Prompt must not be empty" }
        require(_state.value is State.ModelReady) {
            "Generation unavailable in ${stateLabel()}"
        }

        Log.i(TAG, "Sending user prompt (${message.length} chars)")
        _state.value = State.Generating
        cancelGeneration = false

        when (val result = nativeProcessUserPrompt(message, maxTokens)) {
            0 -> Unit
            else -> {
                _state.value = State.ModelReady
                return@flow
            }
        }

        try {
            // Buffer bytes to handle UTF-8 boundary issues.
            // llama.cpp produces token_pieces that may end mid-UTF-8 character.
            // We accumulate bytes and decode only when we have a complete sequence.
            val utf8Buffer = ArrayList<Byte>()

            // Helper: check how many bytes a UTF-8 lead byte expects
            fun utf8SequenceLength(b: Byte): Int {
                val unsigned = b.toInt() and 0xFF
                return when {
                    unsigned and 0x80 == 0x00 -> 1  // 0xxxxxxx
                    unsigned and 0xE0 == 0xC0 -> 2  // 110xxxxx
                    unsigned and 0xF0 == 0xE0 -> 3  // 1110xxxx
                    unsigned and 0xF8 == 0xF0 -> 4  // 11110xxx
                    else -> 0  // Invalid lead byte
                }
            }

            while (!cancelGeneration) {
                currentCoroutineContext().ensureActive()
                val chunkBytes = nativeGenerateNextTokenBytes()
                if (chunkBytes == null) break

                for (byte in chunkBytes) {
                    utf8Buffer.add(byte)
                }

                // Try to decode complete UTF-8 characters
                while (utf8Buffer.isNotEmpty()) {
                    val leadByte = utf8Buffer[0].toInt() and 0xFF
                    val seqLen = utf8SequenceLength(leadByte.toByte())

                    if (seqLen == 0) {
                        // Invalid byte, skip it
                        utf8Buffer.removeAt(0)
                        continue
                    }

                    if (utf8Buffer.size < seqLen) {
                        // Incomplete sequence, need more bytes
                        break
                    }

                    // We have a complete sequence, decode it
                    val bytesToDecode = ByteArray(seqLen)
                    for (i in 0 until seqLen) {
                        bytesToDecode[i] = utf8Buffer[i]
                    }

                    val charStr = String(bytesToDecode, 0, seqLen, Charsets.UTF_8)
                    emit(charStr)

                    // Remove consumed bytes
                    repeat(seqLen) { utf8Buffer.removeAt(0) }
                }
            }

            // Flush any remaining bytes (incomplete sequences at end of generation)
            if (utf8Buffer.isNotEmpty()) {
                val remainingBytes = ByteArray(utf8Buffer.size)
                for (i in utf8Buffer.indices) {
                    remainingBytes[i] = utf8Buffer[i]
                }
                try {
                    val remaining = String(remainingBytes, 0, remainingBytes.size, Charsets.UTF_8)
                    if (remaining.isNotEmpty()) emit(remaining)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not decode final UTF-8 bytes, may be truncated", e)
                }
            }

            // Record the generated reply (full or partial) in native chat
            // history so later turns retain conversational context. Idempotent:
            // a no-op if the native layer already finalized via EOG/stop-pos.
            nativeFinalizeGeneration()

            if (cancelGeneration) {
                Log.i(TAG, "Generation aborted on request. Generated so far: " +
                    "tokens are retained for user inspection.")
            } else {
                Log.i(TAG, "Generation complete.")
            }
        } catch (t: CancellationException) {
            Log.i(TAG, "Generation flow cancelled by consumer.")
            cancelGeneration = true
            // Record the partial reply in native chat history so later turns
            // keep the model's own interrupted response as context.
            try { nativeFinalizeGeneration() } catch (ignored: Throwable) {}
            _state.value = State.ModelReady
            throw t
        } catch (t: Throwable) {
            Log.e(TAG, "Error during generation", t)
            _state.value = State.Error(t)
            throw t
        }
        _state.value = State.ModelReady
    }.flowOn(engineDispatcher)

    override fun stop() {
        cancelGeneration = true
        Log.i(TAG, "Stop requested.")
    }

    override fun unload() {
        cancelGeneration = true
        runBlocking(engineDispatcher) {
            when (val s = _state.value) {
                is State.ModelReady -> {
                    Log.i(TAG, "Unloading model.")
                    _state.value = State.UnloadingModel
                    try { nativeUnload() } catch (t: Throwable) {
                        Log.e(TAG, "unload() failed", t)
                    }
                    readyForSystemPrompt = false
                    _state.value = State.Initialized
                }

                is State.Error -> {
                    Log.i(TAG, "Resetting error state.")
                    _state.value = State.Initialized
                }

                else -> Log.w(TAG, "unload() no-op in ${stateLabel()}")
            }
        }
    }

    override fun destroy() {
        cancelGeneration = true
        runBlocking(engineDispatcher) {
            when (_state.value) {
                is State.Uninitialized, is State.Initializing -> {
                    // nothing to free
                }
                is State.Initialized -> nativeShutdown()
                else -> {
                    try { nativeUnload() } catch (_: Throwable) {}
                    nativeShutdown()
                }
            }
        }
        engineScope.cancel()
        Log.i(TAG, "Engine destroyed.")
    }

    override suspend fun benchmark(pp: Int, tg: Int, pl: Int, runs: Int): String =
        withContext(engineDispatcher) {
            require(_state.value is State.ModelReady) {
                "Benchmark unavailable in ${stateLabel()}"
            }
            _state.value = State.Benchmarking
            val result = nativeBenchModel(pp, tg, pl, runs)
            _state.value = State.ModelReady
            result
        }

    private fun stateLabel(): String = when (val s = _state.value) {
        State.Uninitialized -> "Uninitialized"
        State.Initializing -> "Initializing"
        State.Initialized -> "Initialized"
        State.LoadingModel -> "LoadingModel"
        State.UnloadingModel -> "UnloadingModel"
        State.ModelReady -> "ModelReady"
        State.Generating -> "Generating"
        State.Benchmarking -> "Benchmarking"
        is State.Error -> "Error"
    }
}
