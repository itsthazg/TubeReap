# Port rules

Behavior the Rust port must keep, learned from the original and from the user.

1. Match the pinned youtube-dl source at commit
   `41b8560994f9c9a6d1591cd48e0b5d768634b100`; do not edit `../youtube-dl-src`.
2. Public stdout/stderr and exit codes that a test records must match the
   Python original, except progress animation, timestamps and JSON key order.
3. Download bytes must match the original exactly; resume must append only the
   missing suffix and must fall back to a full download when the server ignores
   `Range`.
4. TLS must use rustls. Never add OpenSSL or native-tls.
5. No `unsafe` unless unavoidable and justified in a comment; no `unwrap` or
   `expect` in non-test code; errors go through `Result`.
6. Keep Unlicense and source attribution in `README.md` and ported files.
7. Prefer `cargo check` on Termux; avoid large dependency trees and async
   runtimes.
