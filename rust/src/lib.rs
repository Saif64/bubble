//! Bubble's text reading, search sounds and MMS codec. No Android calls, no network, and nothing is logged.
//!
//! Kotlin reaches all of it through one function: a number for what to do, and the arguments as bytes ([`wire`]).

mod app;
mod calls;
mod host;
mod mms;
#[cfg(test)]
mod samples;
mod screens;
mod search;
mod smart;
mod text;
mod ui;
mod wire;

use jni_sys::{JNI_VERSION_1_6, JNIEnv, JavaVM, jbyteArray, jint, jobject};
use std::ffi::c_void;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::ptr::null_mut;
use std::sync::Mutex;

/// Where in the code the last panic was.
static LAST_PANIC: Mutex<String> = Mutex::new(String::new());

/// A panic's message can hold a piece of the text it failed on, so none is ever printed; only its place is kept.
#[unsafe(no_mangle)]
pub extern "system" fn JNI_OnLoad(_vm: *mut JavaVM, _reserved: *mut c_void) -> jint {
    std::panic::set_hook(Box::new(|info| {
        if let (Some(place), Ok(mut last)) = (info.location(), LAST_PANIC.lock()) {
            *last = place.to_string();
        }
    }));
    JNI_VERSION_1_6
}

/// Null when the arguments are malformed or the reading failed: a hostile text must never crash the SMS receiver.
///
/// # Safety
/// Called by the JVM only, with a valid `env` and a `byte[]`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_io_github_saif64_bubble_rust_RustLibrary_call(
    env: *mut JNIEnv,
    _this: jobject,
    op: jint,
    args: jbyteArray,
) -> jbyteArray {
    let input = unsafe { bytes_of(env, args) };
    match catch_unwind(AssertUnwindSafe(|| calls::answer(op, &input))) {
        Ok(Some(answer)) => unsafe { array_of(env, &answer) },
        _ => null_mut(),
    }
}

unsafe fn bytes_of(env: *mut JNIEnv, array: jbyteArray) -> Vec<u8> {
    unsafe {
        let jni = &(**env).v1_1;
        let length = (jni.GetArrayLength)(env, array);
        let mut bytes = vec![0u8; length as usize];
        (jni.GetByteArrayRegion)(env, array, 0, length, bytes.as_mut_ptr().cast());
        bytes
    }
}

unsafe fn array_of(env: *mut JNIEnv, bytes: &[u8]) -> jbyteArray {
    let Ok(length) = jint::try_from(bytes.len()) else { return null_mut() };
    unsafe {
        let jni = &(**env).v1_1;
        let array = (jni.NewByteArray)(env, length);
        if !array.is_null() {
            (jni.SetByteArrayRegion)(env, array, 0, length, bytes.as_ptr().cast());
        }
        array
    }
}
