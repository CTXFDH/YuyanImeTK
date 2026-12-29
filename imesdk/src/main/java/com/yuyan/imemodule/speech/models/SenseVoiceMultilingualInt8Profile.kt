package com.yuyan.imemodule.speech.models

/**
 * SenseVoice CTC 整句定稿模型（第二遍）。
 *
 * 与第一遍流式 transducer 属于不同解码范式（CTC vs transducer），错误模式互补，
 * 用于对整段语音重听并纠正第一遍的近音/同音字与专有名词。
 *
 * 模型本体由 sherpa-onnx 项目（k2-fsa）从 FunAudioLLM/SenseVoiceSmall 转为 int8 onnx；
 * 官方整包（内含 model.int8.onnx + tokens.txt）托管在 GitHub Release，一次下载即可。
 */
val SenseVoiceMultilingualInt8Profile = AsrModelProfile(
    id = "sensevoice-multilingual-int8",
    name = "SenseVoice 整句校验（第二遍）",
    description = "CTC 解码，与第一遍互补纠错，整段重听后定稿，离线运行",
    language = "zh-en-ja-ko-yue",
    size = "155MB",
    downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2",
    encoderFile = "",
    decoderFile = "",
    joinerFile = "",
    modelFile = "model.int8.onnx",
    // 词表随整包提供，不再单独下载。
    tokenDownloadUrl = "",
    role = AsrModelProfile.ROLE_REFINER,
)
