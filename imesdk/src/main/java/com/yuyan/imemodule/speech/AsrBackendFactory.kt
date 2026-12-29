package com.yuyan.imemodule.speech

import android.content.Context

object AsrBackendFactory {
    fun create(context: Context): AsrBackend? = AsrSupport.create(context)

    fun getLocalName(context: Context): String? = AsrSupport.getLocalName(context)

    fun warmup(context: Context) = AsrSupport.warmup(context)

    fun setKeepModelAlive(keepAlive: Boolean) = AsrSupport.setKeepModelAlive(keepAlive)

    fun releaseIfNotKeptAlive(context: Context): Boolean = AsrSupport.releaseIfNotKeptAlive(context)

    fun releaseModel() = AsrSupport.releaseModel()
}
