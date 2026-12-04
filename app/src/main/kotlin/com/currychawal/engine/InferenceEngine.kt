package com.currychawal.engine

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Public contract of the offline inference engine.
 *
 * Exactly one engine instance exists per process; all inference is
 * CPU-only and happens off the main thread. Consumers observe [state]
 * and call [loadModel] / [generate] / [stop] / [unload] to drive the
 * model lifecycle.
 */
interface InferenceEngine {

    sealed interface State {
        object Uninitialized : State
        object Initializing : State
        object Initialized : State
        object LoadingModel : State
        object UnloadingModel : State
        object ModelReady : State
        object Generating : State
        object Benchmarking : State
        data class Error(val cause: Throwable) : State
    }

    val state: StateFlow<State>

    /**
     * Load a GGUF model file. Fails if the file does not exist or is not
     * a valid GGUF. May throw [ModelFileException].
     */
    suspend fun loadModel(pathToModel: String)

    /**
     * Set the system prompt used for all subsequent generations. Must be
     * called after [loadModel] and before the first [generate].
     */
    suspend fun setSystemPrompt(prompt: String)

    /**
     * Stream the assistant's reply to [message] as incremental text chunks.
     * The flow completes when generation ends naturally, or when [stop]
     * is requested.
     */
    fun generate(message: String, maxTokens: Int = 256): Flow<String>

    /** Request cancellation of the in-flight [generate] stream. */
    fun stop()

    /** Unload the current model and free native resources. */
    fun unload()

    /** Fully shut down the engine. No further calls are valid. */
    fun destroy()

    /** Run a quick prompt-process / text-gen benchmark. */
    suspend fun benchmark(pp: Int, tg: Int, pl: Int, runs: Int = 1): String
}

class ModelFileException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * Process-wide engine accessor. Loads the native library on first call;
 * the returned instance is shared for the whole app lifetime. UI code
 * should only ever obtain the engine through this — never construct an
 * implementation directly.
 */
fun getInferenceEngine(context: android.content.Context): InferenceEngine =
    InferenceEngineImpl.getInstance(context)
