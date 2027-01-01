//! The screens' door to Android: `RustScreens.kt` on the other side. Everything here runs on Android's main thread.

use crate::screens::{Screens, Touched};
use crate::ui::build::{Field, Host};
use crate::ui::sem::Wish;
use crate::ui::text::{Ask, Laid};
use crate::wire::Answer;
use jni_sys::{JNIEnv, jboolean, jbyteArray, jfloat, jint, jintArray, jlong, jmethodID, jobject, jstring, jvalue};
use std::cell::Cell;
use std::ffi::CStr;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::ptr::null_mut;

thread_local! {
    /// Java's side of the call being answered: what the screens ask of Android goes through it.
    static ENV: Cell<*mut JNIEnv> = const { Cell::new(null_mut()) };
}

/// Android's text layout, pictures and text fields, asked through `ScreenHost`.
struct Android {
    host: jobject,
    /// Sixteen numbers that go over with a question and come back with its answer.
    numbers: jintArray,
    lay: jmethodID,
    letter_at: jmethodID,
    load: jmethodID,
    field: jmethodID,
    /// The fields as they were last asked about, and how tall they were.
    fields: Vec<(i32, u64, f32)>,
}

const NUMBERS: usize = 16;

fn env() -> *mut JNIEnv {
    ENV.with(Cell::get)
}

macro_rules! jni {
    ($name:ident $(, $arg:expr)*) => {{
        let env = env();
        ((**env).v1_4.$name)(env $(, $arg)*)
    }};
}

impl Android {
    /// # Safety
    /// [host] is a `ScreenHost`.
    unsafe fn new(host: jobject) -> Android {
        unsafe {
            let class = jni!(GetObjectClass, host);
            let method = |name: &CStr, signature: &CStr| jni!(GetMethodID, class, name.as_ptr(), signature.as_ptr());
            Android {
                lay: method(c"lay", c"(ILjava/lang/String;[I[I)V"),
                letter_at: method(c"letterAt", c"(IFF)I"),
                load: method(c"load", c"(ILjava/lang/String;I)J"),
                field: method(c"field", c"(ILjava/lang/String;Ljava/lang/String;[I)F"),
                host: jni!(NewGlobalRef, host),
                numbers: jni!(NewGlobalRef, jni!(NewIntArray, NUMBERS as jint)),
                fields: Vec::new(),
            }
        }
    }

    unsafe fn text(text: &str) -> jstring {
        let units: Vec<u16> = text.encode_utf16().collect();
        unsafe { jni!(NewString, units.as_ptr(), units.len() as jint) }
    }

    /// Hands over the numbers of a question.
    unsafe fn give(&self, numbers: &[i32]) {
        unsafe { jni!(SetIntArrayRegion, self.numbers, 0, numbers.len() as jint, numbers.as_ptr()) }
    }

    unsafe fn take<const N: usize>(&self) -> [i32; N] {
        let mut out = [0; N];
        unsafe { jni!(GetIntArrayRegion, self.numbers, 0, N as jint, out.as_mut_ptr()) }
        out
    }

    /// Whether the question failed on Android's side; what it threw goes on to whoever asked for the frame.
    unsafe fn failed() -> bool {
        unsafe { jni!(ExceptionCheck) }
    }
}

fn bits(v: f32) -> i32 {
    v.to_bits() as i32
}

fn float(v: i32) -> f32 {
    f32::from_bits(v as u32)
}

impl Host for Android {
    fn lay(&mut self, ask: Ask) -> Laid {
        let look = ask.look;
        unsafe {
            if Android::failed() {
                return Laid::default();
            }
            self.give(&[
                bits(ask.size),
                bits(ask.line),
                bits(ask.spacing),
                bits(ask.width),
                i32::from(look.weight),
                look.family as i32,
                look.align as i32,
                i32::from(look.lines),
                look.cut as i32,
                i32::from(look.figures),
            ]);
            let spans = if ask.words.spans.is_empty() { null_mut() } else { self.spans(&ask) };
            let text = Android::text(&ask.words.text);
            let args = [jvalue { i: ask.id }, jvalue { l: text }, jvalue { l: spans }, jvalue { l: self.numbers }];
            jni!(CallVoidMethodA, self.host, self.lay, args.as_ptr());
            jni!(DeleteLocalRef, text);
            if !spans.is_null() {
                jni!(DeleteLocalRef, spans);
            }
            if Android::failed() {
                return Laid::default();
            }
            let [w, h, baseline, lines, cut] = self.take();
            Laid { id: ask.id, w: float(w), h: float(h), baseline: float(baseline), lines: lines as u16, cut: cut != 0 }
        }
    }

    fn letter_at(&mut self, id: i32, text: &str, x: f32, y: f32) -> Option<usize> {
        let args = [jvalue { i: id }, jvalue { f: x }, jvalue { f: y }];
        let unit = unsafe { jni!(CallIntMethodA, self.host, self.letter_at, args.as_ptr()) };
        let unit = usize::try_from(unit).ok()?;
        // Android counts in UTF-16.
        let mut units = 0;
        text.char_indices()
            .find(|(_, c)| {
                units += c.len_utf16();
                units > unit
            })
            .map(|(at, _)| at)
    }

    fn load(&mut self, id: i32, from: &str, px: i32) -> Option<(f32, f32)> {
        unsafe {
            let from = Android::text(from);
            let args = [jvalue { i: id }, jvalue { l: from }, jvalue { i: px }];
            let size = jni!(CallLongMethodA, self.host, self.load, args.as_ptr());
            jni!(DeleteLocalRef, from);
            (size != 0).then_some(((size >> 32) as f32, (size & 0xFFFF_FFFF) as f32))
        }
    }

    fn field(&mut self, field: &Field, id: i32, size: f32, line: f32, width: f32) -> f32 {
        let numbers = [
            bits(size),
            bits(line),
            bits(width),
            i32::from(field.look.weight),
            field.look.family as i32,
            field.look.color.0 as i32,
            field.hint_color.0 as i32,
            field.cursor.0 as i32,
            field.kind as i32,
            i32::from(field.max_lines),
            i32::from(field.focus),
            field.action as i32,
            i32::from(field.fixed),
            field.version as i32,
            field.look.align as i32,
        ];
        let key = {
            use crate::ui::hash;
            let words = hash::text(hash::text(hash::start(), &field.text), &field.hint);
            numbers.iter().fold(words, |h, &n| hash::add(h, n as u64))
        };
        if let Some((_, _, high)) = self.fields.iter().find(|f| (f.0, f.1) == (id, key)) {
            return *high;
        }
        unsafe {
            self.give(&numbers);
            let (text, hint) = (Android::text(&field.text), Android::text(&field.hint));
            let args = [jvalue { i: id }, jvalue { l: text }, jvalue { l: hint }, jvalue { l: self.numbers }];
            let high = jni!(CallFloatMethodA, self.host, self.field, args.as_ptr());
            jni!(DeleteLocalRef, text);
            jni!(DeleteLocalRef, hint);
            self.fields.retain(|f| f.0 != id);
            self.fields.push((id, key, high));
            high
        }
    }

    fn fields_left(&mut self, on: &[(i32, [f32; 4])]) {
        self.fields.retain(|field| on.iter().any(|(id, _)| *id == field.0));
    }
}

impl Android {
    /// Five numbers for each piece that looks different: from, to (in UTF-16), colour, background, and its weight
    /// doubled, with one more when underlined.
    unsafe fn spans(&self, ask: &Ask) -> jintArray {
        let text = &ask.words.text;
        let unit = |at: usize| text[..at].encode_utf16().count() as i32;
        let all: Vec<i32> = ask
            .words
            .spans
            .iter()
            .flat_map(|s| {
                let weight = i32::from(s.weight) * 2 + i32::from(s.underline);
                [unit(s.at.start), unit(s.at.end), s.color.0 as i32, s.bg.0 as i32, weight]
            })
            .collect();
        unsafe {
            let array = jni!(NewIntArray, all.len() as jint);
            jni!(SetIntArrayRegion, array, 0, all.len() as jint, all.as_ptr());
            array
        }
    }
}

impl Drop for Android {
    fn drop(&mut self) {
        unsafe {
            jni!(DeleteGlobalRef, self.host);
            jni!(DeleteGlobalRef, self.numbers);
        }
    }
}

/// Runs [act] on the screens behind [handle]. A mistake in here ends the app, as one in Kotlin would: the screens are
/// in no state to go on. What it says names a place in the code and never a word of a text.
fn with<T>(env: *mut JNIEnv, handle: jlong, act: impl FnOnce(&mut Screens) -> T) -> Option<T> {
    ENV.with(|e| e.set(env));
    let done = catch_unwind(AssertUnwindSafe(|| act(unsafe { &mut *(handle as *mut Screens) })));
    done.map_err(|_| unsafe { give_up(env) }).ok()
}

unsafe fn give_up(env: *mut JNIEnv) {
    let place = crate::LAST_PANIC.lock().map(|p| p.clone()).unwrap_or_default();
    let message = std::ffi::CString::new(place).unwrap_or_default();
    unsafe {
        if !jni!(ExceptionCheck) {
            let class = jni!(FindClass, c"java/lang/IllegalStateException".as_ptr());
            ((**env).v1_4.ThrowNew)(env, class, message.as_ptr());
        }
    }
}

macro_rules! door {
    ($name:ident($env:ident, $($arg:ident: $kind:ty),*) $(-> $answer:ty)? $body:block) => {
        /// # Safety
        /// Called by the JVM only.
        #[unsafe(export_name = concat!("Java_io_github_saif64_bubble_rust_RustScreens_", stringify!($name)))]
        pub unsafe extern "system" fn $name($env: *mut JNIEnv, _this: jobject, $($arg: $kind),*) $(-> $answer)? $body
    };
}

door!(open(env, host: jobject) -> jlong {
    ENV.with(|e| e.set(env));
    Box::into_raw(Box::new(Screens::new(Box::new(unsafe { Android::new(host) })))) as jlong
});

door!(close(env, handle: jlong) {
    ENV.with(|e| e.set(env));
    drop(unsafe { Box::from_raw(handle as *mut Screens) });
});

door!(tell(env, handle: jlong, what: jint, args: jbyteArray) -> jboolean {
    let args = unsafe { crate::bytes_of(env, args) };
    with(env, handle, |s| s.tell(what, &args)).unwrap_or(false)
});

door!(frame(env, handle: jlong, nanos: jlong, into: jintArray) -> jint {
    with(env, handle, |s| {
        s.frame(nanos as f64 / 1e9);
        unsafe { read_frame(s, into) }
    })
    .unwrap_or(0)
});

// The last frame again, when it didn't fit the first time.
door!(read(env, handle: jlong, into: jintArray) -> jint {
    with(env, handle, |s| unsafe { read_frame(s, into) }).unwrap_or(0)
});

/// How many numbers the frame is; they are in [into] when it has the room.
unsafe fn read_frame(screens: &Screens, into: jintArray) -> jint {
    let out = &screens.ui.painter.out;
    unsafe {
        if out.len() <= jni!(GetArrayLength, into) as usize && !jni!(ExceptionCheck) {
            jni!(SetIntArrayRegion, into, 0, out.len() as jint, out.as_ptr().cast());
        }
    }
    out.len() as jint
}

// A finger: 0 down, 1 moves, 2 up, 3 taken away. Answers with the text field it came down on, or the smallest number.
door!(touch(env, handle: jlong, nanos: jlong, what: jint, x: jfloat, y: jfloat, vx: jfloat, vy: jfloat) -> jlong {
    let what = match what {
        0 => Touched::Down,
        1 => Touched::Move,
        2 => Touched::Up(vx, vy),
        _ => Touched::Cancel,
    };
    with(env, handle, |s| s.touch(nanos as f64 / 1e9, what, x, y)).flatten().map_or(jlong::MIN, jlong::from)
});

// Where everything was left, to be told to the next screens.
door!(keep(env, handle: jlong) -> jbyteArray {
    with(env, handle, |s| s.keep()).map_or(null_mut(), |bytes| unsafe { crate::array_of(env, &bytes) })
});

door!(said(env, handle: jlong) -> jbyteArray {
    with(env, handle, |s| s.ui.tell()).map_or(null_mut(), |bytes| unsafe { crate::array_of(env, &bytes) })
});

// What a screen reader asks: 0 a click, 1 a long one, 2 on, 3 back, 4 set to a value, and from 10 its own actions.
door!(wish(env, handle: jlong, which: jint, wish: jint, value: jfloat) -> jboolean {
    let wish = match wish {
        0 => Wish::Click,
        1 => Wish::LongClick,
        2 => Wish::Scroll(true),
        3 => Wish::Scroll(false),
        4 => Wish::Set(value),
        n => Wish::Action((n - 10).max(0) as usize),
    };
    with(env, handle, |s| s.wish(which, wish)).unwrap_or(false)
});

// What was tapped since the last time, or null when nothing was.
door!(events(env, handle: jlong) -> jbyteArray {
    let said = with(env, handle, |s| std::mem::take(&mut s.app.said)).unwrap_or_default();
    if said.is_empty() {
        return null_mut();
    }
    let all = Answer::default().list(&said, |out, one| out.bytes(Some(one)));
    unsafe { crate::array_of(env, &all.0) }
});
