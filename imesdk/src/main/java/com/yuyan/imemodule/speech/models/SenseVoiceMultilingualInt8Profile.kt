package com.yuyan.imemodule.speech.models

/**
 * SenseVoice CTC 整句定稿模型（第二遍）。
 *
 * 与第一遍流式 transducer 属于不同解码范式（CTC vs transducer），错误模式互补，
 * 用于对整段语音重听并纠正第一遍的近音/同音字与专有名词。
 */
val SenseVoiceMultilingualInt8Profile = AsrModelProfile(
    id = "sensevoice-multilingual-int8",
    name = "SenseVoice 整句校验（第二遍）",
    description = "CTC 解码，与第一遍互补纠错，整段重听后定稿，离线运行",
    language = "zh-en-ja-ko-yue",
    size = "228.5MB",
    downloadUrl = "https://www.modelscope.cn/models/Cyletix/cyime-model/resolve/master/sensevoice-multilingual-int8-2365baeacb50-model.int8.onnx",
    encoderFile = "",
    decoderFile = "",
    joinerFile = "",
    modelFile = "model.int8.onnx",
    tokenDownloadUrl = "https://www.modelscope.cn/models/Cyletix/cyime-model/resolve/master/sensevoice-multilingual-int8-2365baeacb50-tokens.txt",
    role = AsrModelProfile.ROLE_REFINER,
)
