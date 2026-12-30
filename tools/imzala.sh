#!/usr/bin/env bash
# APK'yı AKLIMDA'nın mevcut anahtarıyla imzalar; sertifika yayındaki APK ile aynı değilse hata verir.
# Kullanım: IMZA_PAKETI=<base64> tools/imzala.sh imzasiz.apk cikti.apk yayindaki.apk
# IMZA_PAKETI: eski.jks ve bilgi.env (ESKI_AD, ESKI_PAROLA, ESKI_ANAHTAR_PAROLA) içeren tar.gz'nin base64 metni.
set -euo pipefail
[ -n "${IMZA_PAKETI:-}" ] || { echo "::error::IMZA_PAKETI gizli değeri yok, imzalanamaz"; exit 1; }
AS="${APKSIGNER:-$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)}"
D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT; chmod 700 "$D"
printf '%s' "$IMZA_PAKETI" | tr -d ' \r\n' | base64 -d | tar -xzf - -C "$D"
deger() { sed -n "s/^$1=//p" "$D/bilgi.env" | tr -d '\r'; }
export ESKI_PAROLA="$(deger ESKI_PAROLA)" ESKI_ANAHTAR_PAROLA="$(deger ESKI_ANAHTAR_PAROLA)"
"$AS" sign --ks "$D/eski.jks" --ks-key-alias "$(deger ESKI_AD)" --ks-pass env:ESKI_PAROLA --key-pass env:ESKI_ANAHTAR_PAROLA --out "$2" "$1"
unset ESKI_PAROLA ESKI_ANAHTAR_PAROLA
iz() { "$AS" verify --print-certs "$1" | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u; }
Y="$(iz "$2")"; E="$(iz "$3")"
[ -n "$E" ] && [ "$Y" = "$E" ] || { echo "::error::İmza yayındakiyle aynı değil, yayınlanmaz. Yeni: $Y / yayındaki: $E"; exit 1; }
echo "İmza yayındaki sürümle aynı: $E"
