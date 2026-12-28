package com.yuyan.imemodule.speech.models

object AsrModelRegistry {

    val profiles: List<AsrModelProfile> = listOf(
        ZipformerZhInt8Profile,
        XAsr480msZhEnPunctInt8Profile,
        SenseVoiceMultilingualInt8Profile,
    )

    /** 第一遍可选的流式模型。 */
    val streamingProfiles: List<AsrModelProfile> =
        profiles.filter { it.role == AsrModelProfile.ROLE_STREAMING }

    /** 整句定稿（第二遍）模型，按顺序取第一个。 */
    val refinerProfile: AsrModelProfile? =
        profiles.firstOrNull { it.role == AsrModelProfile.ROLE_REFINER }

    val default: AsrModelProfile = streamingProfiles.first()

    fun findById(id: String): AsrModelProfile? = profiles.find { it.id == id }

    fun profileOrDefault(id: String): AsrModelProfile =
        findById(id) ?: default.copy(id = id)
}
