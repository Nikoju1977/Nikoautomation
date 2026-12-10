# RC78 — consolidated audio qualification

Studio Niko. Previous RC78 b98b4afb7743c37e46bf26883773e9865e7ba281 passed run 48658324904 (Android 13 x86_64 emulator, compile, license and APK verification). Temporary debug signing only; no candidate APK artifact was uploaded. Physical ARM64, permanent signing and migration remain blocking. No distribution authorization.

Merged RC77 c7c3be83bd440558760e0d091b9b166998a4cd39: 12 source/test/doc files, disjoint from RC78 changes since common ancestor 90a4d9821731c35301ba3362f9d30823c0a50746. Updated instrumented VideoTranscodeTest gate from 9 to 10 tests. Same versionCode 40 and versionName 5.32.0-rc78 retained because prior qualification APK was not distributed; distinguish builds by commit and checksum. Full regression qualification is required again. No release, Vercel deployment, signer change or bypass of candidate upload conditions. No new dependency.

## Browser regression correction
Run 48664026203 passed Rust/C++/Python/Java/JS, then failed tests/files_ui.py line 15 on the obsolete report text `Fondus 600 / 600 ms` after RC77 introduced the explicit video/audio labels. Corrected the browser fixture and assertion to the explicit visual-only report, and added real Chromium test steps for opt-in, mismatched native report rejection, successful plan, audio export payload and one-use plan. Native bridge remains mocked in Chromium. No runtime change or relaxed gate. The updated browser test and full Android qualification must run again; no APK or signature change.
