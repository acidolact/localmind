package dev.ustno.mind.asr

/** One file of the speech model: name on disk, exact size, SHA-256 and download address. */
data class ModelFile(
    val name: String,
    val size: Long,
    val sha256: String,
    val url: String,
)

/** Pure data: which files the GigaAM v4 model needs. No Android or sherpa-onnx classes here. */
object ModelCatalog {
    const val SAMPLE_RATE = 16_000
    const val FEATURE_DIM = 80
    const val MODEL_TYPE = "nemo_transducer"
    const val DECODING_METHOD = "greedy_search"
    const val PROVIDER = "cpu"

    /** Folder name inside the app files directory. */
    const val DIR_NAME = "mind-asr"

    const val ENCODER = "encoder.int8.onnx"
    const val DECODER = "decoder.onnx"
    const val JOINER = "joiner.onnx"
    const val TOKENS = "tokens.txt"
    const val VAD = "silero_vad.onnx"

    const val MODEL_BASE_URL =
        "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-transducer-punct-giga-am-v4-ru-en-2026-11-28/resolve/963201ca6ea635f0c37efa8b1d1ab62f9b47cdb1/"

    // The release tag is movable, the SHA-256 below is the protection.
    const val VAD_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"

    val files: List<ModelFile> = listOf(
        ModelFile(
            name = ENCODER,
            size = 240_077_125L,
            sha256 = "fb46dc31e87e4984dae9a2505dceb2cb9bf7b45dc12992dd09425dc0a773ce9d",
            url = MODEL_BASE_URL + ENCODER,
        ),
        ModelFile(
            name = DECODER,
            size = 4_600_143L,
            sha256 = "af4b2b18119edd8886f7f1707e425fdf6d33b04fecee10694946c097b75073d2",
            url = MODEL_BASE_URL + DECODER,
        ),
        ModelFile(
            name = JOINER,
            size = 2_712_927L,
            sha256 = "5dd00da87105cefba92ee239a04d6e1fdb8b22c3e8240223aa435da732828aee",
            url = MODEL_BASE_URL + JOINER,
        ),
        ModelFile(
            name = TOKENS,
            size = 9_982L,
            sha256 = "4af4f59269ff664ea6a55838b12fa0cb5e07bd5e019202b4d38b3fbc9275e923",
            url = MODEL_BASE_URL + TOKENS,
        ),
        ModelFile(
            name = VAD,
            size = 643_854L,
            sha256 = "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6",
            url = VAD_URL,
        ),
    )

    val totalBytes: Long = files.sumOf { it.size }

    fun byName(name: String): ModelFile? = files.firstOrNull { it.name == name }
}
