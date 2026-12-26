# Third-party notices

DannX distributes the following third-party assets and libraries. Their
licences are reproduced here as required by their terms.

## Fonts

### Google Sans Flex

    Copyright 2015 Google LLC

- **Licence:** SIL Open Font License 1.1. See [`licenses/OFL-1.1.txt`](licenses/OFL-1.1.txt).
- **Source:** Google Fonts (`fonts.gstatic.com`).
- **Modified:** yes. Static instances at expanded widths (display 118,
  headline 114, title 110, body 104) instanced from the variable font and
  subset to Latin by `scripts/generate_font_instances.py` (fonttools).

## Libraries

### MaterialKolor / Material Color Utilities

- **Licence:** MIT for the Kotlin port, Apache License 2.0 for the upstream
  Material Color Utilities. See [`licenses/MIT-materialkolor.txt`](licenses/MIT-materialkolor.txt)
  and [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt).
- **Source:** <https://github.com/jordond/materialkolor>, a Kotlin port of
  <https://github.com/material-foundation/material-color-utilities>.
- Published as `com.materialkolor:material-color-utilities`.
- Used to generate the Material 3 colour schemes from the seed colours and
  palette styles offered in Settings.

### Poko annotations

- **Licence:** Apache License 2.0. See [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt).
- **Source:** <https://github.com/drewhamilton/Poko>.
- Runtime annotation dependency of MaterialKolor; not bundled as code.

### jni-rs

- **Licence:** MIT or Apache License 2.0.
- **Source:** <https://github.com/jni-rs/jni-rs>.
- Published as `jni`.
- Used by the native Rust core to expose the progressive blur kernel to Kotlin.
