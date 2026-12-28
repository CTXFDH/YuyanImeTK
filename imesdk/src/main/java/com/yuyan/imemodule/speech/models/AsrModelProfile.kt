package com.yuyan.imemodule.speech.models

data class AsrModelProfile(
    val id: String,
    val name: String,
    val description: String,
    val language: String,
    val size: String,
    val downloadUrl: String,
    val encoderFile: String,
    val decoderFile: String,
    val joinerFile: String,
    val tokensFile: String = "tokens.txt",
    // 单 onnx 的 CTC 模型（如 SenseVoice）；为空表示 transducer 三件套。
    val modelFile: String = "",
    // 散件模型的词表下载地址（可选）；为空表示词表随模型包提供。
    val tokenDownloadUrl: String = "",
    // streaming: 边说边出字的第一遍模型；refiner: 整段重听的定稿模型。
    val role: String = ROLE_STREAMING
) {
    companion object {
        const val ROLE_STREAMING = "streaming"
        const val ROLE_REFINER = "refiner"
    }
}
