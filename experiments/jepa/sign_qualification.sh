#!/usr/bin/env bash
# Owner-authorized temporary signing for standalone LAB qualification only.
# No production key, no upload, no release, no durable signing claim.
set -euo pipefail
umask 077
if [[ $# != 2 ]]; then echo "Usage: $0 UNSIGNED_APK NEW_OUTPUT_DIR" >&2; exit 2; fi
apk="$(realpath "$1")"
mkdir -- "$2"
out="$(realpath "$2")"
bt="${ANDROID_HOME:?SDK required}/build-tools/35.0.0"
"$bt/aapt" dump badging "$apk" > "$out/unsigned-badging.txt"
grep -F "package: name='fr.studioniko.visionlab'" "$out/unsigned-badging.txt"
if "$bt/apksigner" verify "$apk"; then echo "Input already signed" >&2; exit 1; fi
keydir="$(mktemp -d)"
trap 'rm -f -- "$keydir/qualification.p12"; rmdir -- "$keydir"' EXIT
export LAB_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_hex(32))')"
keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$keydir/qualification.p12" -storepass:env LAB_PASSWORD -keypass:env LAB_PASSWORD -alias visionlab-test -keyalg RSA -keysize 3072 -validity 365 -dname "CN=NIKO Vision LAB Qualification Only"
signed="$out/NIKO-Vision-LAB-qualification.apk"
"$bt/apksigner" sign --ks "$keydir/qualification.p12" --ks-key-alias visionlab-test --ks-pass env:LAB_PASSWORD --key-pass env:LAB_PASSWORD --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version 24 --v4-signing-enabled false --out "$signed" "$apk"
"$bt/apksigner" verify --verbose --print-certs --min-sdk-version 29 "$signed" | tee "$out/signature.txt"
# Android 10+ uses v3 preferentially. Verify v2 separately on its own API range.
grep -F 'Verified using v3 scheme (APK Signature Scheme v3): true' "$out/signature.txt"
"$bt/apksigner" verify --verbose --print-certs --min-sdk-version 24 --max-sdk-version 27 "$signed" | tee "$out/signature-v2.txt"
grep -F 'Verified using v2 scheme (APK Signature Scheme v2): true' "$out/signature-v2.txt"
grep -F 'Number of signers: 1' "$out/signature-v2.txt"
diff <(grep -F 'Signer #1 certificate SHA-256 digest:' "$out/signature.txt") <(grep -F 'Signer #1 certificate SHA-256 digest:' "$out/signature-v2.txt")
grep -F 'Number of signers: 1' "$out/signature.txt"
"$bt/zipalign" -c 4 "$signed"
"$bt/aapt" dump badging "$signed" > "$out/signed-badging.txt"
cmp "$out/unsigned-badging.txt" "$out/signed-badging.txt"
python3 - "$apk" "$signed" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as a, zipfile.ZipFile(sys.argv[2]) as b:
    assert a.testzip() is None and b.testzip() is None
    assert sorted(a.namelist()) == sorted(b.namelist())
    for name in a.namelist():
        assert a.read(name) == b.read(name), name
print("PASS: signed APK payload unchanged")
PY
sha256sum "$signed"
echo 'Temporary test signature verified; key discarded after qualification. No update continuity, no distribution.'
