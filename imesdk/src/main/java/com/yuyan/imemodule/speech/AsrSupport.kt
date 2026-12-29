package com.yuyan.imemodule.speech

import android.content.Context
import androidx.preference.PreferenceManager

internal object AsrSupport {

    private const val PREF_KEEP_ENGINE_ALIVE = "asr_keep_engine_alive"

    @Volatile
    private var warmBackend: AsrBackend? = null

    private fun newBackend(engine: AsrEngine, context: Context): AsrBackend =
        when (engine) {
            AsrEngine.TINYASR -> TinyAsrBackend(context)
            AsrEngine.ONNX -> OfflineAsrBackend(context)
        }

    private fun engineOf(backend: AsrBackend): AsrEngine =
        if (backend is TinyAsrBackend) AsrEngine.TINYASR else AsrEngine.ONNX

    fun create(context: Context): AsrBackend? {
        val expected = AsrEngine.read(context)
        val resident = warmBackend
        if (resident != null) {
            if (engineOf(resident) == expected) return resident
            // 引擎已切换：释放旧链路后端，避免两套句柄常驻。
            releaseModel()
        }
        return newBackend(expected, context)
    }

    fun getLocalName(context: Context): String? = when (AsrEngine.read(context)) {
        AsrEngine.TINYASR -> if (TinyAsrModelManager(context).isReady()) "TinyASR" else null
        AsrEngine.ONNX -> AsrModelManager(context).getSelectedModelInfo()?.name
    }

    fun isKeepEngineAlive(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .getBoolean(PREF_KEEP_ENGINE_ALIVE, false)

    fun warmup(context: Context) {
        val appCtx = context.applicationContext
        val keepAlive = isKeepEngineAlive(appCtx)
        synchronized(this) {
            // 不常驻：不预热加载，模型在真正识别时才创建，用完即释放。
            if (!keepAlive) {
                releaseModel()
                return
            }
            val expected = AsrEngine.read(appCtx)
            if (warmBackend != null) {
                if (engineOf(warmBackend!!) == expected) {
                    warmBackend?.setKeepModelAlive(true)
                    return
                }
                releaseModel()
            }
            val backend = newBackend(expected, appCtx)
            if (!backend.initialize()) return
            backend.setKeepModelAlive(true)
            warmBackend = backend
        }
    }

    /** 一次识别会话结束后调用：未开启常驻时立即释放后端句柄，下次识别再加载。返回是否已释放。 */
    fun releaseIfNotKeptAlive(context: Context): Boolean {
        if (isKeepEngineAlive(context.applicationContext)) return false
        releaseModel()
        return true
    }

    fun setKeepModelAlive(keepAlive: Boolean) {
        synchronized(this) {
            warmBackend?.setKeepModelAlive(keepAlive)
        }
    }

    fun releaseModel() {
        synchronized(this) {
            val backend = warmBackend
            warmBackend = null
            backend?.release()
        }
    }
}
