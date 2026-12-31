//! What Spendember needs of tinyasr, for voice/SpeechModel.kt. Text goes both ways as UTF-8 bytes.
//! A failure is 0 or null, never a crash. Nothing is logged.

use jni_sys::{jbyteArray, jclass, jfloatArray, jint, jlong, JNIEnv};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::ptr::null_mut;
use tinyasr::{Models, Transcription, DEFAULT_BEAM, DEFAULT_CONTEXT_SCORE};

unsafe fn bytes(env: *mut JNIEnv, array: jbyteArray) -> Option<Vec<u8>> {
    if array.is_null() {
        return None;
    }
    let length = ((**env).GetArrayLength?)(env, array);
    let mut out = vec![0u8; length as usize];
    ((**env).GetByteArrayRegion?)(env, array, 0, length, out.as_mut_ptr().cast());
    Some(out)
}

unsafe fn text(env: *mut JNIEnv, array: jbyteArray) -> Option<String> {
    String::from_utf8(bytes(env, array)?).ok()
}

/// The loaded model, to be given to `hear` and once to `free`. 0 when a file is missing or damaged.
#[no_mangle]
pub unsafe extern "system" fn Java_com_spendember_app_voice_NativeSpeech_load(
    env: *mut JNIEnv, _: jclass, asr: jbyteArray, vad: jbyteArray, threads: jint,
) -> jlong {
    catch_unwind(AssertUnwindSafe(|| {
        let mut models = Models::load_file(text(env, asr)?, text(env, vad)?).ok()?;
        models.set_threads(threads.max(1) as usize);
        Some(Box::into_raw(Box::new(models)) as jlong)
    }))
    .ok()
    .flatten()
    .unwrap_or(0)
}

/// The words in 16 kHz mono sound. `hints` are names that may be said, one on each line.
#[no_mangle]
pub unsafe extern "system" fn Java_com_spendember_app_voice_NativeSpeech_hear(
    env: *mut JNIEnv, _: jclass, model: jlong, sound: jfloatArray, language: jbyteArray, hints: jbyteArray,
) -> jbyteArray {
    let heard = catch_unwind(AssertUnwindSafe(|| {
        let models = (model as *const Models).as_ref()?;
        let length = ((**env).GetArrayLength?)(env, sound);
        let mut samples = vec![0f32; length as usize];
        ((**env).GetFloatArrayRegion?)(env, sound, 0, length, samples.as_mut_ptr());
        let hints = text(env, hints)?;
        let hints: Vec<&str> = hints.lines().filter(|line| !line.is_empty()).collect();

        let mut run = Transcription::new(models, &text(env, language)?, DEFAULT_BEAM).ok()?;
        if !hints.is_empty() {
            run.set_context_phrases(&hints, DEFAULT_CONTEXT_SCORE);
        }
        run.push(&samples);
        run.finish();
        let mut out = String::new();
        for word in run.by_ref().flatten() {
            if !word.join && !out.is_empty() {
                out.push(' ');
            }
            out.push_str(&word.text);
        }
        let array = ((**env).NewByteArray?)(env, out.len() as jint);
        if array.is_null() {
            return None;
        }
        ((**env).SetByteArrayRegion?)(env, array, 0, out.len() as jint, out.as_ptr().cast());
        Some(array)
    }));
    heard.ok().flatten().unwrap_or(null_mut())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_spendember_app_voice_NativeSpeech_free(_: *mut JNIEnv, _: jclass, model: jlong) {
    if model != 0 {
        let _ = catch_unwind(AssertUnwindSafe(|| drop(Box::from_raw(model as *mut Models))));
    }
}
