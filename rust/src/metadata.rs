#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MetadataError {
    UnsupportedFormat,
    Malformed,
    NeedsReencode,
}

const PNG_SIGNATURE: &[u8; 8] = b"\x89PNG\r\n\x1a\n";

pub fn sanitize_image(input: &[u8]) -> Result<Vec<u8>, MetadataError> {
    if input.starts_with(&[0xFF, 0xD8]) {
        sanitize_jpeg(input)
    } else if input.starts_with(PNG_SIGNATURE) {
        sanitize_png(input)
    } else if input.len() >= 12 && &input[0..4] == b"RIFF" && &input[8..12] == b"WEBP" {
        sanitize_webp(input)
    } else {
        Err(MetadataError::UnsupportedFormat)
    }
}

#[derive(Clone, Copy)]
enum Endian {
    Little,
    Big,
}

fn read_u16(data: &[u8], offset: usize, endian: Endian) -> Result<u16, MetadataError> {
    let end = offset.checked_add(2).ok_or(MetadataError::Malformed)?;
    let bytes = data.get(offset..end).ok_or(MetadataError::Malformed)?;
    Ok(match endian {
        Endian::Little => u16::from_le_bytes([bytes[0], bytes[1]]),
        Endian::Big => u16::from_be_bytes([bytes[0], bytes[1]]),
    })
}

fn read_u32(data: &[u8], offset: usize, endian: Endian) -> Result<u32, MetadataError> {
    let end = offset.checked_add(4).ok_or(MetadataError::Malformed)?;
    let bytes = data.get(offset..end).ok_or(MetadataError::Malformed)?;
    Ok(match endian {
        Endian::Little => u32::from_le_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]),
        Endian::Big => u32::from_be_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]),
    })
}

fn exif_orientation(payload: &[u8]) -> Result<Option<u16>, MetadataError> {
    let tiff = payload.strip_prefix(b"Exif\0\0").unwrap_or(payload);
    if tiff.len() < 8 {
        return Err(MetadataError::Malformed);
    }
    let endian = match &tiff[0..2] {
        b"II" => Endian::Little,
        b"MM" => Endian::Big,
        _ => return Err(MetadataError::Malformed),
    };
    if read_u16(tiff, 2, endian)? != 42 {
        return Err(MetadataError::Malformed);
    }
    let ifd_offset = read_u32(tiff, 4, endian)? as usize;
    let count = read_u16(tiff, ifd_offset, endian)? as usize;
    let entries_start = ifd_offset.checked_add(2).ok_or(MetadataError::Malformed)?;
    let entries_size = count.checked_mul(12).ok_or(MetadataError::Malformed)?;
    let entries_end = entries_start
        .checked_add(entries_size)
        .ok_or(MetadataError::Malformed)?;
    if entries_end > tiff.len() {
        return Err(MetadataError::Malformed);
    }

    let mut orientation = None;
    for index in 0..count {
        let entry = entries_start + index * 12;
        let tag = read_u16(tiff, entry, endian)?;
        if tag != 0x0112 {
            continue;
        }
        let field_type = read_u16(tiff, entry + 2, endian)?;
        let value_count = read_u32(tiff, entry + 4, endian)?;
        if field_type != 3 || value_count == 0 {
            return Err(MetadataError::Malformed);
        }
        let value = if value_count == 1 {
            read_u16(tiff, entry + 8, endian)?
        } else {
            let offset = read_u32(tiff, entry + 8, endian)? as usize;
            read_u16(tiff, offset, endian)?
        };
        orientation = Some(value);
    }
    Ok(orientation)
}

fn require_upright(payload: &[u8]) -> Result<(), MetadataError> {
    match exif_orientation(payload)? {
        Some(orientation) if orientation != 1 => Err(MetadataError::NeedsReencode),
        _ => Ok(()),
    }
}

fn sanitize_jpeg(input: &[u8]) -> Result<Vec<u8>, MetadataError> {
    if input.len() < 2 {
        return Err(MetadataError::Malformed);
    }
    let mut output = Vec::with_capacity(input.len());
    output.extend_from_slice(&[0xFF, 0xD8]);
    let mut pos = 2usize;

    while pos < input.len() {
        if input[pos] != 0xFF {
            return Err(MetadataError::Malformed);
        }
        let marker_start = pos;
        while pos < input.len() && input[pos] == 0xFF {
            pos += 1;
        }
        if pos >= input.len() {
            return Err(MetadataError::Malformed);
        }
        let marker = input[pos];
        pos += 1;
        if marker == 0x00 {
            return Err(MetadataError::Malformed);
        }
        if marker == 0xD9 {
            output.extend_from_slice(&input[marker_start..pos]);
            return Ok(output);
        }
        if marker == 0x01 || (0xD0..=0xD7).contains(&marker) {
            output.extend_from_slice(&input[marker_start..pos]);
            continue;
        }

        let length_end = pos.checked_add(2).ok_or(MetadataError::Malformed)?;
        if length_end > input.len() {
            return Err(MetadataError::Malformed);
        }
        let segment_length = u16::from_be_bytes([input[pos], input[pos + 1]]) as usize;
        if segment_length < 2 {
            return Err(MetadataError::Malformed);
        }
        let segment_end = pos
            .checked_add(segment_length)
            .ok_or(MetadataError::Malformed)?;
        if segment_end > input.len() {
            return Err(MetadataError::Malformed);
        }
        let payload_start = pos + 2;

        match marker {
            0xE0..=0xEF | 0xFE => {
                let payload = &input[payload_start..segment_end];
                if marker == 0xE1 && payload.starts_with(b"Exif\0\0") {
                    require_upright(payload)?;
                }
                let keep = (marker == 0xE2 && payload.starts_with(b"ICC_PROFILE\0"))
                    || (marker == 0xEE && payload.starts_with(b"Adobe"));
                if keep {
                    output.extend_from_slice(&input[marker_start..segment_end]);
                }
            }
            _ => {
                output.extend_from_slice(&input[marker_start..segment_end]);
                if marker == 0xDA {
                    let mut scan = segment_end;
                    while scan < input.len() {
                        if input[scan] != 0xFF {
                            scan += 1;
                            continue;
                        }
                        let next_index = scan.checked_add(1).ok_or(MetadataError::Malformed)?;
                        if next_index >= input.len() {
                            return Err(MetadataError::Malformed);
                        }
                        let next = input[next_index];
                        if next == 0x00 || (0xD0..=0xD7).contains(&next) {
                            scan += 2;
                        } else {
                            break;
                        }
                    }
                    output.extend_from_slice(&input[segment_end..scan]);
                    pos = scan;
                    continue;
                }
            }
        }
        pos = segment_end;
    }
    Err(MetadataError::Malformed)
}

fn sanitize_png(input: &[u8]) -> Result<Vec<u8>, MetadataError> {
    if !input.starts_with(PNG_SIGNATURE) {
        return Err(MetadataError::Malformed);
    }
    let mut output = Vec::with_capacity(input.len());
    output.extend_from_slice(PNG_SIGNATURE);
    let mut pos = 8usize;
    let mut saw_iend = false;

    while pos < input.len() {
        let header_end = pos.checked_add(8).ok_or(MetadataError::Malformed)?;
        if header_end > input.len() {
            return Err(MetadataError::Malformed);
        }
        let length =
            u32::from_be_bytes([input[pos], input[pos + 1], input[pos + 2], input[pos + 3]])
                as usize;
        let data_end = header_end
            .checked_add(length)
            .ok_or(MetadataError::Malformed)?;
        let chunk_end = data_end.checked_add(4).ok_or(MetadataError::Malformed)?;
        if chunk_end > input.len() {
            return Err(MetadataError::Malformed);
        }
        let kind = &input[pos + 4..pos + 8];
        let data = &input[header_end..data_end];

        if kind == b"eXIf" {
            require_upright(data)?;
        }
        let strip = kind == b"eXIf"
            || kind == b"tEXt"
            || kind == b"zTXt"
            || kind == b"iTXt"
            || kind == b"tIME";
        if !strip {
            output.extend_from_slice(&input[pos..chunk_end]);
        }
        pos = chunk_end;
        if kind == b"IEND" {
            saw_iend = true;
            break;
        }
    }
    if !saw_iend {
        return Err(MetadataError::Malformed);
    }
    Ok(output)
}

fn sanitize_webp(input: &[u8]) -> Result<Vec<u8>, MetadataError> {
    if input.len() < 12 || &input[0..4] != b"RIFF" || &input[8..12] != b"WEBP" {
        return Err(MetadataError::Malformed);
    }
    let riff_size = u32::from_le_bytes([input[4], input[5], input[6], input[7]]) as usize;
    let declared_end = 8usize
        .checked_add(riff_size)
        .ok_or(MetadataError::Malformed)?;
    if declared_end < 12 || declared_end > input.len() {
        return Err(MetadataError::Malformed);
    }

    let mut output = Vec::with_capacity(declared_end);
    output.extend_from_slice(b"RIFF");
    output.extend_from_slice(&[0, 0, 0, 0]);
    output.extend_from_slice(b"WEBP");
    let mut pos = 12usize;
    let mut saw_image = false;

    while pos < declared_end {
        let header_end = pos.checked_add(8).ok_or(MetadataError::Malformed)?;
        if header_end > declared_end {
            return Err(MetadataError::Malformed);
        }
        let fourcc = &input[pos..pos + 4];
        let size = u32::from_le_bytes([
            input[pos + 4],
            input[pos + 5],
            input[pos + 6],
            input[pos + 7],
        ]) as usize;
        let data_end = header_end
            .checked_add(size)
            .ok_or(MetadataError::Malformed)?;
        let padded_end = data_end
            .checked_add(size & 1)
            .ok_or(MetadataError::Malformed)?;
        if padded_end > declared_end {
            return Err(MetadataError::Malformed);
        }
        let data = &input[header_end..data_end];

        if fourcc == b"EXIF" {
            require_upright(data)?;
        } else if fourcc == b"XMP " {
        } else if fourcc == b"VP8X" {
            if size < 10 {
                return Err(MetadataError::Malformed);
            }
            let mut payload = data.to_vec();
            payload[0] &= !(0x08 | 0x04);
            output.extend_from_slice(fourcc);
            output.extend_from_slice(&(size as u32).to_le_bytes());
            output.extend_from_slice(&payload);
            if size & 1 == 1 {
                output.extend_from_slice(&input[data_end..padded_end]);
            }
        } else {
            output.extend_from_slice(&input[pos..padded_end]);
            if fourcc == b"VP8 " || fourcc == b"VP8L" || fourcc == b"ANMF" {
                saw_image = true;
            }
        }
        pos = padded_end;
    }
    if !saw_image {
        return Err(MetadataError::Malformed);
    }
    let riff_size = output
        .len()
        .checked_sub(8)
        .and_then(|value| u32::try_from(value).ok())
        .ok_or(MetadataError::Malformed)?;
    output[4..8].copy_from_slice(&riff_size.to_le_bytes());
    Ok(output)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tiff_payload(orientation: Option<u16>) -> Vec<u8> {
        let mut out = Vec::new();
        out.extend_from_slice(b"II");
        out.extend_from_slice(&42u16.to_le_bytes());
        out.extend_from_slice(&8u32.to_le_bytes());
        if let Some(value) = orientation {
            out.extend_from_slice(&1u16.to_le_bytes());
            out.extend_from_slice(&0x0112u16.to_le_bytes());
            out.extend_from_slice(&3u16.to_le_bytes());
            out.extend_from_slice(&1u32.to_le_bytes());
            out.extend_from_slice(&value.to_le_bytes());
            out.extend_from_slice(&0u16.to_le_bytes());
            out.extend_from_slice(&0u32.to_le_bytes());
        } else {
            out.extend_from_slice(&0u16.to_le_bytes());
            out.extend_from_slice(&0u32.to_le_bytes());
        }
        out.extend_from_slice(b"GPSLatitude-SECRET");
        out
    }

    fn exif_payload(orientation: Option<u16>) -> Vec<u8> {
        let mut out = Vec::from(&b"Exif\0\0"[..]);
        out.extend_from_slice(&tiff_payload(orientation));
        out
    }

    fn jpeg_segment(marker: u8, payload: &[u8]) -> Vec<u8> {
        let mut out = vec![0xFF, marker];
        out.extend_from_slice(&((payload.len() + 2) as u16).to_be_bytes());
        out.extend_from_slice(payload);
        out
    }

    fn jpeg_with_orientation(orientation: Option<u16>) -> Vec<u8> {
        let mut out = vec![0xFF, 0xD8];
        out.extend(jpeg_segment(0xE0, b"JFIF\0\x01\x01"));
        out.extend(jpeg_segment(0xE1, &exif_payload(orientation)));
        out.extend(jpeg_segment(
            0xE1,
            b"http://ns.adobe.com/xap/1.0/\0<x:xmpmeta>GPS</x:xmpmeta>",
        ));
        out.extend(jpeg_segment(0xE2, b"ICC_PROFILE\0\x01\x01profile"));
        out.extend(jpeg_segment(0xE2, b"MPF\0motion"));
        out.extend(jpeg_segment(0xED, b"Photoshop 3.0\0IPTC"));
        out.extend(jpeg_segment(0xFE, b"COM secret"));
        out.extend(jpeg_segment(0xDB, &[0u8; 4]));
        out.extend(jpeg_segment(0xDA, &[0x01, 0x01, 0x00, 0x00]));
        out.extend_from_slice(&[0x12, 0xFF, 0x00, 0x34, 0xFF, 0xD1, 0x56]);
        out.extend_from_slice(&[0xFF, 0xD9]);
        out.extend_from_slice(b"TRAILING-SECRET");
        out
    }

    fn contains(haystack: &[u8], needle: &[u8]) -> bool {
        haystack
            .windows(needle.len())
            .any(|window| window == needle)
    }

    fn png_chunk(kind: &[u8; 4], data: &[u8]) -> Vec<u8> {
        let mut out = Vec::new();
        out.extend_from_slice(&(data.len() as u32).to_be_bytes());
        out.extend_from_slice(kind);
        out.extend_from_slice(data);
        out.extend_from_slice(&[0, 0, 0, 0]);
        out
    }

    fn png_with_orientation(orientation: Option<u16>) -> Vec<u8> {
        let mut out = Vec::from(&PNG_SIGNATURE[..]);
        out.extend(png_chunk(b"IHDR", &[0u8; 13]));
        if let Some(value) = orientation {
            out.extend(png_chunk(b"eXIf", &tiff_payload(Some(value))));
        }
        out.extend(png_chunk(b"tEXt", b"Comment\0secret"));
        out.extend(png_chunk(b"IDAT", &[1, 2, 3, 4]));
        out.extend(png_chunk(b"IEND", &[]));
        out.extend_from_slice(b"TRAILING-SECRET");
        out
    }

    fn webp_chunk(fourcc: &[u8; 4], data: &[u8]) -> Vec<u8> {
        let mut out = Vec::new();
        out.extend_from_slice(fourcc);
        out.extend_from_slice(&(data.len() as u32).to_le_bytes());
        out.extend_from_slice(data);
        if data.len() % 2 == 1 {
            out.push(0);
        }
        out
    }

    fn webp_with_orientation(orientation: Option<u16>) -> Vec<u8> {
        let mut body = Vec::new();
        body.extend(webp_chunk(b"VP8X", &[0x3C, 0, 0, 0, 0, 0, 0, 0, 0, 0]));
        body.extend(webp_chunk(b"ICCP", b"icc"));
        body.extend(webp_chunk(b"VP8 ", &[1, 2, 3, 4]));
        body.extend(webp_chunk(b"EXIF", &tiff_payload(orientation)));
        body.extend(webp_chunk(b"XMP ", b"<xmp>GPS</xmp>"));
        let mut out = Vec::new();
        out.extend_from_slice(b"RIFF");
        out.extend_from_slice(&((body.len() + 4) as u32).to_le_bytes());
        out.extend_from_slice(b"WEBP");
        out.extend_from_slice(&body);
        out.extend_from_slice(b"TRAILING-SECRET");
        out
    }

    #[test]
    fn strips_jpeg_metadata_and_keeps_image_data() {
        let input = jpeg_with_orientation(Some(1));
        let output = sanitize_jpeg(&input).unwrap();
        assert!(output.starts_with(&[0xFF, 0xD8]));
        assert!(output.ends_with(&[0xFF, 0xD9]));
        assert!(contains(&output, b"ICC_PROFILE"));
        assert!(contains(
            &output,
            &[0x12, 0xFF, 0x00, 0x34, 0xFF, 0xD1, 0x56]
        ));
        assert!(!contains(&output, b"Exif"));
        assert!(!contains(&output, b"GPS"));
        assert!(!contains(&output, b"MPF"));
        assert!(!contains(&output, b"Photoshop"));
        assert!(!contains(&output, b"COM secret"));
        assert!(!contains(&output, b"TRAILING-SECRET"));
    }

    #[test]
    fn rotated_jpeg_requires_reencode() {
        let input = jpeg_with_orientation(Some(6));
        assert_eq!(sanitize_jpeg(&input), Err(MetadataError::NeedsReencode));
    }

    #[test]
    fn malformed_exif_requires_fallback() {
        let mut input = vec![0xFF, 0xD8];
        input.extend(jpeg_segment(0xE1, b"Exif\0\0II\x2a\x00"));
        input.extend_from_slice(&[0xFF, 0xD9]);
        assert_eq!(sanitize_jpeg(&input), Err(MetadataError::Malformed));
    }

    #[test]
    fn strips_png_metadata_and_preserves_chunks() {
        let input = png_with_orientation(Some(1));
        let output = sanitize_png(&input).unwrap();
        assert!(output.starts_with(PNG_SIGNATURE));
        assert!(contains(&output, b"IDAT"));
        assert!(contains(&output, b"IEND"));
        assert!(!contains(&output, b"eXIf"));
        assert!(!contains(&output, b"tEXt"));
        assert!(!contains(&output, b"TRAILING-SECRET"));
    }

    #[test]
    fn rotated_png_requires_reencode() {
        let input = png_with_orientation(Some(8));
        assert_eq!(sanitize_png(&input), Err(MetadataError::NeedsReencode));
    }

    #[test]
    fn strips_webp_metadata_and_updates_header() {
        let input = webp_with_orientation(Some(1));
        let output = sanitize_webp(&input).unwrap();
        assert_eq!(&output[0..4], b"RIFF");
        assert_eq!(&output[8..12], b"WEBP");
        let size = u32::from_le_bytes([output[4], output[5], output[6], output[7]]);
        assert_eq!(size as usize, output.len() - 8);
        assert!(contains(&output, b"VP8 "));
        assert!(contains(&output, b"ICCP"));
        assert!(!contains(&output, b"EXIF"));
        assert!(!contains(&output, b"XMP "));
        let vp8x = output
            .windows(4)
            .position(|window| window == b"VP8X")
            .unwrap();
        assert_eq!(output[vp8x + 8], 0x30);
        assert!(!contains(&output, b"TRAILING-SECRET"));
    }

    #[test]
    fn rotated_webp_requires_reencode() {
        let input = webp_with_orientation(Some(3));
        assert_eq!(sanitize_webp(&input), Err(MetadataError::NeedsReencode));
    }

    #[test]
    fn rejects_unsupported_formats() {
        assert_eq!(
            sanitize_image(b"GIF89a-not-an-allowed-upload"),
            Err(MetadataError::UnsupportedFormat)
        );
    }

    #[test]
    fn accepts_real_png_screenshot() {
        let input = include_bytes!("../../app/src/test/screenshots/about_en.png");
        let output = sanitize_image(input).unwrap();
        assert!(output.starts_with(PNG_SIGNATURE));
        assert!(output.ends_with(&[0, 0, 0, 0, b'I', b'E', b'N', b'D', 0xAE, 0x42, 0x60, 0x82]));
    }
}
