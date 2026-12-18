package com.yuyan.imemodule.utils

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement

/**
 * Add information to the decoding result
 */
class NostalgicSerializer<T, U>(
    private val serializer: KSerializer<T>,
    private val f: (JsonElement) -> U
) : KSerializer<Pair<T, U>> {
    override fun deserialize(decoder: Decoder): Pair<T, U> {
        val jsonDecoder = decoder as JsonDecoder
        val json = jsonDecoder.decodeJsonElement()
        // 必须沿用调用方 Json 的配置（ignoreUnknownKeys/isLenient 等）：
        // 用默认的 Json 解析，旧版本主题文件里已废弃的字段会直接抛 UnknownKey，
        // 整个主题就从这个主题列表里消失了。
        val result = jsonDecoder.json.decodeFromJsonElement(serializer, json)
        return result to f(json)
    }

    override val descriptor: SerialDescriptor = serializer.descriptor

    override fun serialize(encoder: Encoder, value: Pair<T, U>) {
        serializer.serialize(encoder, value.first)
    }
}
