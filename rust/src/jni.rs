use crate::blur::{box_blur, BlurError};
use crate::metadata::sanitize_image;
use jni::objects::{JClass, JIntArray, JString};
use jni::sys::{jboolean, jint, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::fs;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn box_blur_vec(
    mut pixels: Vec<i32>,
    width: usize,
    height: usize,
    radius: usize,
    passes: usize,
) -> Option<Vec<i32>> {
    if width == 0 || height == 0 || radius == 0 || passes == 0 {
        return Some(pixels);
    }
    match box_blur(&mut pixels, width, height, radius, passes) {
        Ok(()) => Some(pixels),
        Err(BlurError::ZeroDimension) => Some(pixels),
        Err(BlurError::BufferTooSmall | BlurError::Overflow) => None,
    }
}

fn jni_box_blur_impl(
    env: &mut JNIEnv,
    pixels: &JIntArray,
    width: jint,
    height: jint,
    radius: jint,
    passes: jint,
) -> jni::errors::Result<bool> {
    if width <= 0 || height <= 0 || radius <= 0 || passes <= 0 {
        return Ok(true);
    }
    let count = (width as i64) * (height as i64);
    let length = env.get_array_length(pixels)? as i64;
    if count > length || count > i32::MAX as i64 {
        return Ok(false);
    }
    let count = count as usize;
    let mut buffer = vec![0i32; count];
    env.get_int_array_region(pixels, 0, &mut buffer)?;
    let Some(result) = box_blur_vec(
        buffer,
        width as usize,
        height as usize,
        radius as usize,
        passes as usize,
    ) else {
        return Ok(false);
    };
    env.set_int_array_region(pixels, 0, &result)?;
    Ok(true)
}

fn sanitize_file_impl(source: &str, destination: &str) -> bool {
    let Ok(input) = fs::read(source) else {
        return false;
    };
    let Ok(output) = sanitize_image(&input) else {
        return false;
    };
    if fs::write(destination, output).is_err() {
        let _ = fs::remove_file(destination);
        return false;
    }
    true
}

fn jni_sanitize_file_impl(
    env: &mut JNIEnv,
    source: &JString,
    destination: &JString,
) -> jni::errors::Result<bool> {
    let source: String = env.get_string(source)?.into();
    let destination: String = env.get_string(destination)?.into();
    Ok(sanitize_file_impl(&source, &destination))
}

#[no_mangle]
pub extern "system" fn Java_com_dannx_walls_ui_editor_NativeBlur_boxBlur<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    pixels: JIntArray<'local>,
    width: jint,
    height: jint,
    radius: jint,
    passes: jint,
) -> jboolean {
    let handled = catch_unwind(AssertUnwindSafe(|| {
        jni_box_blur_impl(&mut env, &pixels, width, height, radius, passes)
    }))
    .ok()
    .and_then(Result::ok)
    .unwrap_or(false);
    if handled {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_dannx_walls_data_NativeMetadata_sanitizeFile<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    source: JString<'local>,
    destination: JString<'local>,
) -> jboolean {
    let handled = catch_unwind(AssertUnwindSafe(|| {
        jni_sanitize_file_impl(&mut env, &source, &destination)
    }))
    .ok()
    .and_then(Result::ok)
    .unwrap_or(false);
    if handled {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn zero_work_is_handled_without_touching_pixels() {
        let result = box_blur_vec(vec![1, 2, 3], 3, 1, 0, 3).unwrap();
        assert_eq!(result, vec![1, 2, 3]);
    }

    #[test]
    fn rejects_invalid_dimensions() {
        assert!(box_blur_vec(vec![1, 2, 3], 3, 2, 1, 1).is_none());
        assert!(box_blur_vec(vec![1, 2, 3], 3, 1, usize::MAX, 1).is_none());
    }

    #[test]
    fn mutates_pixels() {
        let source = vec![0xFF000000u32 as i32, 0xFFFFFFFFu32 as i32];
        let result = box_blur_vec(source, 2, 1, 1, 1).unwrap();
        assert_ne!(result, vec![0xFF000000u32 as i32, 0xFFFFFFFFu32 as i32]);
    }
}
