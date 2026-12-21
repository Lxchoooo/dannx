#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BlurError {
    ZeroDimension,
    BufferTooSmall,
    Overflow,
}

#[inline(always)]
fn channels(pixel: i32) -> (i32, i32, i32, i32) {
    let value = pixel as u32;
    (
        ((value >> 24) & 0xFF) as i32,
        ((value >> 16) & 0xFF) as i32,
        ((value >> 8) & 0xFF) as i32,
        (value & 0xFF) as i32,
    )
}

#[inline(always)]
fn pack(alpha: i32, red: i32, green: i32, blue: i32) -> i32 {
    (((alpha as u32) << 24) | ((red as u32) << 16) | ((green as u32) << 8) | blue as u32) as i32
}

pub fn box_blur(
    pixels: &mut [i32],
    width: usize,
    height: usize,
    radius: usize,
    passes: usize,
) -> Result<(), BlurError> {
    if radius == 0 || passes == 0 || width == 0 || height == 0 {
        return Ok(());
    }

    let count = width.checked_mul(height).ok_or(BlurError::Overflow)?;
    if pixels.len() < count {
        return Err(BlurError::BufferTooSmall);
    }
    if width > i32::MAX as usize || height > i32::MAX as usize {
        return Err(BlurError::Overflow);
    }

    let diameter = radius
        .checked_mul(2)
        .and_then(|value| value.checked_add(1))
        .ok_or(BlurError::Overflow)?;
    if diameter > (i32::MAX as usize) / 255 {
        return Err(BlurError::Overflow);
    }
    let diameter = diameter as i32;

    let mut temporary = vec![0i32; count];
    let source = &mut pixels[..count];
    for _ in 0..passes {
        blur_horizontal(source, &mut temporary, width, height, radius, diameter);
        blur_vertical(&temporary, source, width, height, radius, diameter);
    }
    Ok(())
}

fn blur_horizontal(
    source: &[i32],
    target: &mut [i32],
    width: usize,
    height: usize,
    radius: usize,
    diameter: i32,
) {
    let mut row = 0usize;
    for _ in 0..height {
        let src = &source[row..row + width];
        let dst = &mut target[row..row + width];

        let (a0, r0, g0, b0) = channels(src[0]);
        let edge_terms = (radius + 1) as i32;
        let mut alpha = a0 * edge_terms;
        let mut red = r0 * edge_terms;
        let mut green = g0 * edge_terms;
        let mut blue = b0 * edge_terms;

        let inner_end = radius.min(width - 1);
        for pixel in &src[1..=inner_end] {
            let (a, r, g, b) = channels(*pixel);
            alpha += a;
            red += r;
            green += g;
            blue += b;
        }
        if radius >= width {
            let extra = (radius - width + 1) as i32;
            let (a, r, g, b) = channels(src[width - 1]);
            alpha += a * extra;
            red += r * extra;
            green += g * extra;
            blue += b * extra;
        }

        for x in 0..width {
            dst[x] = pack(
                alpha / diameter,
                red / diameter,
                green / diameter,
                blue / diameter,
            );
            let remove = src[x.saturating_sub(radius).min(width - 1)];
            let add = src[x.saturating_add(radius).saturating_add(1).min(width - 1)];
            let (ra, rr, rg, rb) = channels(remove);
            let (aa, ar, ag, ab) = channels(add);
            alpha += aa - ra;
            red += ar - rr;
            green += ag - rg;
            blue += ab - rb;
        }
        row += width;
    }
}

fn blur_vertical(
    source: &[i32],
    target: &mut [i32],
    width: usize,
    height: usize,
    radius: usize,
    diameter: i32,
) {
    for x in 0..width {
        let (a0, r0, g0, b0) = channels(source[x]);
        let edge_terms = (radius + 1) as i32;
        let mut alpha = a0 * edge_terms;
        let mut red = r0 * edge_terms;
        let mut green = g0 * edge_terms;
        let mut blue = b0 * edge_terms;

        let inner_end = radius.min(height - 1);
        for y in 1..=inner_end {
            let (a, r, g, b) = channels(source[y * width + x]);
            alpha += a;
            red += r;
            green += g;
            blue += b;
        }
        if radius >= height {
            let extra = (radius - height + 1) as i32;
            let (a, r, g, b) = channels(source[(height - 1) * width + x]);
            alpha += a * extra;
            red += r * extra;
            green += g * extra;
            blue += b * extra;
        }

        for y in 0..height {
            let index = y * width + x;
            target[index] = pack(
                alpha / diameter,
                red / diameter,
                green / diameter,
                blue / diameter,
            );
            let remove_y = y.saturating_sub(radius).min(height - 1);
            let add_y = y.saturating_add(radius).saturating_add(1).min(height - 1);
            let (ra, rr, rg, rb) = channels(source[remove_y * width + x]);
            let (aa, ar, ag, ab) = channels(source[add_y * width + x]);
            alpha += aa - ra;
            red += ar - rr;
            green += ag - rg;
            blue += ab - rb;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn naive_pass(source: &[i32], width: usize, height: usize, radius: usize) -> Vec<i32> {
        let diameter = (radius * 2 + 1) as i32;
        let mut horizontal = vec![0i32; width * height];
        for y in 0..height {
            for x in 0..width {
                let mut alpha = 0i32;
                let mut red = 0i32;
                let mut green = 0i32;
                let mut blue = 0i32;
                for offset in -(radius as isize)..=(radius as isize) {
                    let sx = (x as isize + offset).clamp(0, width as isize - 1) as usize;
                    let (a, r, g, b) = channels(source[y * width + sx]);
                    alpha += a;
                    red += r;
                    green += g;
                    blue += b;
                }
                horizontal[y * width + x] = pack(
                    alpha / diameter,
                    red / diameter,
                    green / diameter,
                    blue / diameter,
                );
            }
        }
        let mut output = vec![0i32; width * height];
        for y in 0..height {
            for x in 0..width {
                let mut alpha = 0i32;
                let mut red = 0i32;
                let mut green = 0i32;
                let mut blue = 0i32;
                for offset in -(radius as isize)..=(radius as isize) {
                    let sy = (y as isize + offset).clamp(0, height as isize - 1) as usize;
                    let (a, r, g, b) = channels(horizontal[sy * width + x]);
                    alpha += a;
                    red += r;
                    green += g;
                    blue += b;
                }
                output[y * width + x] = pack(
                    alpha / diameter,
                    red / diameter,
                    green / diameter,
                    blue / diameter,
                );
            }
        }
        output
    }

    fn noise(width: usize, height: usize, seed: u32) -> Vec<i32> {
        let mut state = seed;
        (0..width * height)
            .map(|_| {
                state = state.wrapping_mul(1664525).wrapping_add(1013904223);
                state as i32
            })
            .collect()
    }

    #[test]
    fn uniform_image_stays_uniform() {
        let color = 0xFF3366CCu32 as i32;
        let mut pixels = vec![color; 16 * 16];
        box_blur(&mut pixels, 16, 16, 5, 3).unwrap();
        assert!(pixels.iter().all(|pixel| *pixel == color));
    }

    #[test]
    fn tiny_images_are_supported() {
        let color = 0xFF102030u32 as i32;
        let mut single = vec![color];
        box_blur(&mut single, 1, 1, 9, 3).unwrap();
        assert_eq!(single, vec![color]);

        let mut row = vec![0xFF445566u32 as i32; 8];
        box_blur(&mut row, 8, 1, 3, 1).unwrap();
        assert!(row.iter().all(|pixel| *pixel == 0xFF445566u32 as i32));
    }

    #[test]
    fn rejects_short_buffers() {
        let mut pixels = vec![0; 15];
        assert_eq!(
            box_blur(&mut pixels, 4, 4, 1, 1),
            Err(BlurError::BufferTooSmall)
        );
    }

    #[test]
    fn zero_work_is_a_noop() {
        let mut pixels = vec![0xFF112233u32 as i32; 4];
        let original = pixels.clone();
        box_blur(&mut pixels, 2, 2, 0, 3).unwrap();
        box_blur(&mut pixels, 2, 2, 2, 0).unwrap();
        box_blur(&mut pixels, 0, 2, 2, 1).unwrap();
        assert_eq!(pixels, original);
    }

    #[test]
    fn matches_naive_reference_for_small_and_odd_sizes() {
        let cases = [
            (1usize, 1usize, 1usize, 1usize),
            (1, 7, 3, 2),
            (7, 1, 9, 3),
            (2, 2, 1, 1),
            (5, 3, 2, 2),
            (9, 4, 10, 1),
            (13, 11, 3, 3),
            (31, 17, 5, 2),
        ];
        for (case, (width, height, radius, passes)) in cases.into_iter().enumerate() {
            let original = noise(width, height, 1234 + case as u32);
            let mut optimized = original.clone();
            let mut expected = original;
            for _ in 0..passes {
                expected = naive_pass(&expected, width, height, radius);
            }
            box_blur(&mut optimized, width, height, radius, passes).unwrap();
            assert_eq!(
                optimized, expected,
                "case width={width} height={height} radius={radius} passes={passes}"
            );
        }
    }

    #[test]
    fn matches_naive_reference_for_random_cases() {
        let mut state = 0xC0FFEEu32;
        for _ in 0..40 {
            state = state.wrapping_mul(1664525).wrapping_add(1013904223);
            let width = 1 + (state as usize % 24);
            state = state.wrapping_mul(1664525).wrapping_add(1013904223);
            let height = 1 + (state as usize % 18);
            state = state.wrapping_mul(1664525).wrapping_add(1013904223);
            let radius = 1 + (state as usize % 12);
            state = state.wrapping_mul(1664525).wrapping_add(1013904223);
            let passes = 1 + (state as usize % 3);
            let original = noise(width, height, state);
            let mut optimized = original.clone();
            let mut expected = original;
            for _ in 0..passes {
                expected = naive_pass(&expected, width, height, radius);
            }
            box_blur(&mut optimized, width, height, radius, passes).unwrap();
            assert_eq!(optimized, expected);
        }
    }
}
