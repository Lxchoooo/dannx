# Crash reports

If the app closes unexpectedly, it keeps a report of the most recent crash
on the device itself. Nothing is sent automatically.

## Where it is

- Stored in the app's private storage as `crash-reports/last.txt`. Only the
  latest crash is kept; a new one replaces the previous report.
- Excluded from device backups and device transfers, so the report stays on
  this phone.
- Visible in **Settings → Advanced → Last crash report**, which only appears
  when a report exists. From there it can be read, copied, and shared by
  hand. Uninstalling the app or clearing its data removes it.

## What it contains

- App version name and code, Android version, device model, thread name and
  time of the crash.
- The exception type for the failure and each cause, plus their stack
  traces.
- No exception messages, session tokens, email addresses or other personal
  data. Exception messages are left out on purpose because they can carry
  paths or values from the operation that failed.

## Reading a release stack trace

Release builds are shrunk and obfuscated, so the stack trace in the report
uses short names. To read the original names and lines:

1. Download `DannX-mapping.txt` from the release page of the exact version
   printed in the report. Each published release carries its mapping file
   as an asset.
2. Save the report text to a file, for example `crash.txt`.
3. Run R8 retrace with that mapping. The `retrace` tool ships with the
   Android command-line tools package, under `cmdline-tools/` version
   `bin/`:

   ```bash
   retrace DannX-mapping.txt crash.txt
   ```

   The retraced stack trace is written to standard output. Redirect it to
   keep the result:

   ```bash
   retrace DannX-mapping.txt crash.txt > decoded.txt
   ```

Use the mapping of the exact build that crashed. A mapping from another
version will decode names incorrectly or not at all.
