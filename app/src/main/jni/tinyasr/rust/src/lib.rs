// TinyASR 独立离线后端的 JNI 桥接（Rust cdylib）。
//
// 与 onnxruntime/sherpa-onnx 链路完全独立，不共享句柄。底层是预编译的 Rust 静态库
// libtinyasr.a（C ABI，见 include/tinyasr.h）。本层只做 JNI <-> C ABI 转发：
// 音频由 16bit/16k/mono PCM 转成 [-1,1] float32；事件 JSON 字符串原样回传 Kotlin 解析。
//
// 符号名与原 C++ 胶水一一对应，Kotlin 侧 external fun 无需改动。

use std::ffi::{c_char, c_int, c_void, CString};
use std::ptr::null_mut;

use jni::objects::{JByteArray, JClass, JString, ReleaseMode};
use jni::sys::{jbyte, jlong, jstring};
use jni::JNIEnv;

// ---- 透明占位类型：对应 tinyasr.h 里的不透明结构体 ----
#[repr(C)]
pub struct TinyasrModels {
    _opaque: [u8; 0],
}
#[repr(C)]
pub struct TinyasrSession {
    _opaque: [u8; 0],
}

extern "C" {
    fn tinyasr_load_file(
        asr_path: *const c_char,
        vad_path: *const c_char,
        err: *mut c_char,
        err_len: usize,
    ) -> *mut TinyasrModels;
    fn tinyasr_set_para_file(
        m: *mut TinyasrModels,
        para_path: *const c_char,
        err: *mut c_char,
        err_len: usize,
    ) -> c_int;
    fn tinyasr_session_new(
        m: *const TinyasrModels,
        lang: *const c_char,
        clock: *mut c_void,
        beam: u32,
        low_cpu: c_int,
        err: *mut c_char,
        err_len: usize,
    ) -> *mut TinyasrSession;
    fn tinyasr_session_push(s: *mut TinyasrSession, pcm: *const f32, n: usize) -> *const c_char;
    fn tinyasr_session_finish(s: *mut TinyasrSession) -> *const c_char;
    fn tinyasr_session_free(s: *mut TinyasrSession);
    fn tinyasr_free(m: *mut TinyasrModels);
}

/// Kotlin 字符串 -> CString；空串/异常返回空 CString。
fn path_or_empty(env: &mut JNIEnv, jstr: &JString) -> CString {
    env.get_string(jstr)
        .ok()
        .map(String::from)
        .and_then(|s| CString::new(s).ok())
        .unwrap_or_else(|| CString::new("").unwrap())
}

/// 把库返回的 UTF-8 C 字符串包成 jstring；空指针/空串返回 null。
fn events_to_jstring(env: &mut JNIEnv, events: *const c_char) -> jstring {
    if events.is_null() || unsafe { *events } == 0 {
        return std::ptr::null_mut();
    }
    let s = unsafe { std::ffi::CStr::from_ptr(events) }
        .to_string_lossy()
        .into_owned();
    env.new_string(s)
        .map(|j| j.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeLoadModels(
    mut env: JNIEnv,
    _class: JClass,
    asr: JString,
    vad: JString,
    para: JString,
) -> jlong {
    let asr_c = path_or_empty(&mut env, &asr);
    let vad_c = path_or_empty(&mut env, &vad);
    let para_c = path_or_empty(&mut env, &para);

    let mut err : [c_char; 1024] = [0; 1024];
    let models = unsafe {
        tinyasr_load_file(asr_c.as_ptr(), vad_c.as_ptr(), err.as_mut_ptr(), err.len())
    };
    if models.is_null() {
        return 0;
    }

    // 分段模型可选：失败不阻断，继续不带分段。
    if !para_c.as_bytes().is_empty() {
        let mut para_err : [c_char; 1024] = [0; 1024];
        unsafe {
            tinyasr_set_para_file(models, para_c.as_ptr(), para_err.as_mut_ptr(), para_err.len());
        }
    }

    models as jlong
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeStartSession(
    mut env: JNIEnv,
    _class: JClass,
    models_handle: jlong,
    lang: JString,
) -> jlong {
    if models_handle == 0 {
        return 0;
    }
    let models = models_handle as *mut TinyasrModels;
    let lang_c = path_or_empty(&mut env, &lang);

    let mut err : [c_char; 1024] = [0; 1024];
    // beam=4, low_cpu=0; clock 回调留空。
    let session = unsafe {
        tinyasr_session_new(models, lang_c.as_ptr(), null_mut(), 4, 0, err.as_mut_ptr(), err.len())
    };
    if session.is_null() {
        0
    } else {
        session as jlong
    }
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativePush(
    mut env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
    pcm: JByteArray,
) -> jstring {
    if session_handle == 0 {
        return std::ptr::null_mut();
    }
    let session = session_handle as *mut TinyasrSession;

    let len = match env.get_array_length(&pcm) {
        Ok(n) => n as usize,
        Err(_) => return std::ptr::null_mut(),
    };
    if len == 0 {
        return std::ptr::null_mut();
    }

    let elements = match unsafe { env.get_array_elements(&pcm, ReleaseMode::NoCopyBack) } {
        Ok(e) => e,
        Err(_) => return std::ptr::null_mut(),
    };
    let bytes: &[jbyte] = &elements;

    // little-endian int16 -> [-1,1] float32，16k mono。
    let mut samples: Vec<f32> = Vec::with_capacity(bytes.len() / 2);
    for chunk in bytes.chunks_exact(2) {
        let s = i16::from_le_bytes([chunk[0] as u8, chunk[1] as u8]);
        samples.push(s as f32 / 32768.0);
    }

    let events = unsafe { tinyasr_session_push(session, samples.as_ptr(), samples.len()) };
    events_to_jstring(&mut env, events)
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeStop(
    mut env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) -> jstring {
    if session_handle == 0 {
        return std::ptr::null_mut();
    }
    let session = session_handle as *mut TinyasrSession;
    let events = unsafe { tinyasr_session_finish(session) };
    events_to_jstring(&mut env, events)
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeReleaseSession(
    _env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) {
    if session_handle != 0 {
        unsafe { tinyasr_session_free(session_handle as *mut TinyasrSession) };
    }
}

#[no_mangle]
pub extern "C" fn Java_com_yuyan_imemodule_speech_TinyAsrNative_nativeReleaseModels(
    _env: JNIEnv,
    _class: JClass,
    models_handle: jlong,
) {
    if models_handle != 0 {
        unsafe { tinyasr_free(models_handle as *mut TinyasrModels) };
    }
}
