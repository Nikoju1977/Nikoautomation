#!/usr/bin/env bash
# Vision LAB only. Uses an existing, separately managed signing key; never creates one.
set -euo pipefail
umask 077
[[ $# == 2 ]] || { echo 'Usage: visionlab_durable_sign.sh UNSIGNED_APK NEW_OUTPUT_DIR' >&2; exit 2; }
: "${VISIONLAB_KEYSTORE:?Dedicated LAB keystore required}"
: "${VISIONLAB_STORE_PASSWORD:?Dedicated LAB store password required}"
: "${VISIONLAB_KEY_PASSWORD:?Dedicated LAB key password required}"
: "${VISIONLAB_KEY_ALIAS:?Dedicated LAB key alias required}"
: "${VISIONLAB_EXPECTED_CERT_SHA256:?Independently recorded LAB certificate required}"
[[ "$VISIONLAB_EXPECTED_CERT_SHA256" =~ ^[0-9a-f]{64}$ ]] || exit 2
[[ -f "$VISIONLAB_KEYSTORE" ]] || exit 2
export VISIONLAB_STORE_PASSWORD VISIONLAB_KEY_PASSWORD
bt="${ANDROID_HOME:?Android SDK required}/build-tools/35.0.0"
apk="$(realpath "$1")"
[[ -f "$apk" ]] || exit 2
"$bt/aapt" dump badging "$apk" | grep -F "package: name='fr.studioniko.visionlab' " >/dev/null
if "$bt/apksigner" verify "$apk" >/dev/null 2>&1; then echo 'Input already signed' >&2; exit 3; fi
mkdir -- "$2"
out="$(realpath "$2")"
work="$(mktemp -d "$out/.sign.XXXXXXXX")"
trap 'rm -f -- "$work/candidate.apk" "$work/candidate.apk.idsig" "$work/cert.der" "$work/verify.txt" "$work/verify-v2.txt"; rmdir -- "$work"' EXIT
# Check the actual certificate before signing, not merely after publication.
keytool -exportcert -storetype PKCS12 -keystore "$VISIONLAB_KEYSTORE" -storepass:env VISIONLAB_STORE_PASSWORD -alias "$VISIONLAB_KEY_ALIAS" -file "$work/cert.der" >/dev/null
actual="$(sha256sum "$work/cert.der" | cut -d' ' -f1)"
[[ "$actual" == "$VISIONLAB_EXPECTED_CERT_SHA256" ]] || { echo 'Wrong LAB signing certificate; refusing to sign' >&2; exit 3; }
"$bt/apksigner" sign --ks "$VISIONLAB_KEYSTORE" --ks-type PKCS12 --ks-key-alias "$VISIONLAB_KEY_ALIAS" --ks-pass env:VISIONLAB_STORE_PASSWORD --key-pass env:VISIONLAB_KEY_PASSWORD --min-sdk-version 24 --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out "$work/candidate.apk" "$apk"
"$bt/apksigner" verify --verbose --print-certs --min-sdk-version 29 "$work/candidate.apk" > "$work/verify.txt"
"$bt/apksigner" verify --verbose --print-certs --min-sdk-version 24 --max-sdk-version 27 "$work/candidate.apk" > "$work/verify-v2.txt"
for report in "$work/verify.txt" "$work/verify-v2.txt"; do
  grep -Fx 'Number of signers: 1' "$report"
  grep -Fx "Signer #1 certificate SHA-256 digest: $VISIONLAB_EXPECTED_CERT_SHA256" "$report"
done
grep -Fx 'Verified using v3 scheme (APK Signature Scheme v3): true' "$work/verify.txt"
grep -Fx 'Verified using v2 scheme (APK Signature Scheme v2): true' "$work/verify-v2.txt"
"$bt/zipalign" -c 4 "$work/candidate.apk"
python3 - "$apk" "$work/candidate.apk" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as before, zipfile.ZipFile(sys.argv[2]) as after:
    assert before.testzip() is None and after.testzip() is None
    assert sorted(before.namelist()) == sorted(after.namelist())
    assert len(set(before.namelist())) == len(before.namelist())
    for name in before.namelist():
        assert before.read(name) == after.read(name), name
print('PASS: unchanged payload')
PY
mv -- "$work/candidate.apk" "$out/NIKO-Vision-LAB-signed.apk"
sha256sum "$out/NIKO-Vision-LAB-signed.apk"
echo 'Signed candidate only. Rights review, device tests and delivery authorization remain separate.'
