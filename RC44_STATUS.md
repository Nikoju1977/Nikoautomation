# RC44 — Universal Format Engine, lot 2

Base RC43 833a93b663fb986010814c9c62b2f0a9f23d1ab5. RC41 qualification completed successfully; RC43 CI 48390224219 failed in browser regression; all host tests passed.

Five dependency-free bounded image writers: TGA RGB24, single-strip uncompressed RGB8 TIFF, QOI RGB8, single PNG RGB8 ICO, and monochrome XBM. JSON input, 1–128 pixels per dimension subject also to 80,000 character input limit; no arbitrary image import, layers, transparency, compression optimization or full format coverage. QOI writes valid literal RGB opcodes, not an optimized encoder. No file/network access in writers. Existing FileFactory export path reused.

Host validation: python -m unittest discover -s tests -v executed on the new module and dedicated test in isolated host directory, 4/4 methods PASS, no skips. Pillow 12.3.0 independently decoded all five formats and checked pixels, odd row padding, single pixel, maximum XBM dimensions and malformed inputs. Exact tested Git blobs: image_writers.py e61e0de903fcdbe7e295b77840ff321e9682b916 and test_image_writers.py abef42899a0aaf643c8c748ee3e6328eb029ce30; fetched after push and matched. Full integrated regression, Android bridge checks and physical test pending.

Expected registry: 87 canonical IDs, 60 operational (bounded), 27 signature-only, 39 with creation, 40 remaining. TIFF, QOI and ICO were already signature-only; TGA and XBM add canonical IDs. Version 5.13.0-rc44 / code 21. RC44 qualification uses one standard public runner after RC43 completed; no concurrent build, release, main merge or paid deployment. Signing and physical ARM64 qualification still blocking.

RC43 failure: browser test retained '50 / 100' after the registry changed to 55. RC44 updates the exact assertion to 60 and tests the TIFF export example; the full browser suite remains mandatory. No assertion removed or ignored. See run 48390224219. RC44 qualification pending.
