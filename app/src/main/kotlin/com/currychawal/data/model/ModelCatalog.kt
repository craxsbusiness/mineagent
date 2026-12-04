package com.currychawal.data.model

/**
 * Static catalog of the models this app can download.
 *
 * All entries come from a single Hugging Face repo
 * ([ModelCatalog.SOURCE_REPO]). Sizes and SHA-256 digests are pinned —
 * the download manager refuses to finalize a file whose digest does not
 * match. These values were verified against the LFS objects at
 * `resolve/main/` when this catalog was written.
 */
data class ModelSpec(
    /** Stable id used in Room rows and DataStore (e.g. "q4_k_m"). */
    val id: String,
    /** LFS filename under [ModelCatalog.BASE_URL]. */
    val filename: String,
    /** Human-readable name shown in the Model Manager. */
    val displayName: String,
    /** Quantization tag (Q4_K_M, Q8_0, …). */
    val quantization: String,
    /** Exact byte size of the LFS object. */
    val sizeBytes: Long,
    /** Lowercase hex SHA-256 of the final file. */
    val sha256: String,
    /** One-line description of the trade-off. */
    val blurb: String,
    /** True when this quant is recommended on a 4 GB device. */
    val recommendedFor4Gb: Boolean,
)

object ModelCatalog {

    const val SOURCE_REPO = "Qwen/Qwen2.5-0.5B-Instruct-GGUF"
    const val BASE_URL = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/"

    /** The model downloaded when the user accepts the default. */
    const val DEFAULT_MODEL_ID = "q4_k_m"

    val models: List<ModelSpec> = listOf(
        ModelSpec(
            id = "q4_0",
            filename = "qwen2.5-0.5b-instruct-q4_0.gguf",
            displayName = "Qwen2.5 0.5B — Q4_0",
            quantization = "Q4_0",
            sizeBytes = 428_730_208L,
            sha256 = "7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed",
            blurb = "Smallest download; plain 4-bit quantization.",
            recommendedFor4Gb = true,
        ),
        ModelSpec(
            id = "q4_k_m",
            filename = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            displayName = "Qwen2.5 0.5B — Q4_K_M",
            quantization = "Q4_K_M",
            sizeBytes = 491_400_032L,
            sha256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
            blurb = "Better quality per byte than Q4_0. Recommended default.",
            recommendedFor4Gb = true,
        ),
        ModelSpec(
            id = "q5_0",
            filename = "qwen2.5-0.5b-instruct-q5_0.gguf",
            displayName = "Qwen2.5 0.5B — Q5_0",
            quantization = "Q5_0",
            sizeBytes = 490_475_360L,
            sha256 = "925946ab27801fea3eead42933f857b6449c6d299f062e374cee2ac48426f2a5",
            blurb = "5-bit quantization; slightly higher quality, similar size.",
            recommendedFor4Gb = true,
        ),
        ModelSpec(
            id = "q5_k_m",
            filename = "qwen2.5-0.5b-instruct-q5_k_m.gguf",
            displayName = "Qwen2.5 0.5B — Q5_K_M",
            quantization = "Q5_K_M",
            sizeBytes = 522_186_592L,
            sha256 = "041474553fcabfc2a2d67903f9d2c2e50bd92528e670da4f33b5d0ce6e59fd55",
            blurb = "Best 5-bit variant; a little larger and slower.",
            recommendedFor4Gb = true,
        ),
        ModelSpec(
            id = "q8_0",
            filename = "qwen2.5-0.5b-instruct-q8_0.gguf",
            displayName = "Qwen2.5 0.5B — Q8_0",
            quantization = "Q8_0",
            sizeBytes = 675_710_816L,
            sha256 = "ca59ca7f13d0e15a8cfa77bd17e65d24f6844b554a7b6c12e07a5f89ff76844e",
            blurb = "Near-lossless 8-bit. Large download and RAM footprint — " +
                "a tight fit on a 4 GB device.",
            recommendedFor4Gb = false,
        ),
    )

    fun byId(id: String?): ModelSpec? = models.firstOrNull { it.id == id }

    val default: ModelSpec
        get() = byId(DEFAULT_MODEL_ID) ?: error("default model id $DEFAULT_MODEL_ID not in catalog")
}
