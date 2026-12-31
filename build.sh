#!/bin/bash
# Build manual (sem Gradle): javac + d8 + aapt2 + zipalign + apksigner
#
# Pré-requisitos: JDK 17 e Android SDK (platform android-34 + build-tools 34).
# Defina JAVA_HOME e ANDROID_HOME, ou deixe uma pasta tools/ local com
# tools/jdk e tools/sdk — ela é usada automaticamente como reserva
# (inclusive a tools/ do projeto irmão apk-info-dispositivo).
# Por padrão gera um APK para testes locais; RELEASE=1 exige a chave
# correspondente ao APK publicado e um caminho OUTPUT novo.
# Saída: ./velocidade-internet-v1.apk (mude com OUTPUT=/caminho.apk ./build.sh)
set -e
cd "$(dirname "$0")"

for base in "$PWD/tools" "$PWD/../apk-info-dispositivo/tools"; do
  if [ -z "$JAVA_HOME" ] && [ -d "$base/jdk" ]; then export JAVA_HOME="$base/jdk"; fi
  if [ -z "$ANDROID_HOME" ] && [ -d "$base/sdk" ]; then export ANDROID_HOME="$base/sdk"; fi
done
: "${JAVA_HOME:?Defina JAVA_HOME (JDK 17) ou coloque um JDK em tools/jdk}"
: "${ANDROID_HOME:?Defina ANDROID_HOME (Android SDK) ou coloque o SDK em tools/sdk}"
export PATH="$JAVA_HOME/bin:$PATH"

# build-tools: prefere a 34, senão a mais nova instalada
BT=""
for d in "$ANDROID_HOME"/build-tools/34* "$ANDROID_HOME"/build-tools/android-14 "$ANDROID_HOME"/build-tools/*; do
  [ -x "$d/aapt2" ] && BT="$d" && break
done
AJAR="$ANDROID_HOME/platforms/android-34/android.jar"
[ -n "$BT" ] || { echo "build-tools não encontrado em $ANDROID_HOME/build-tools"; exit 1; }
[ -f "$AJAR" ] || { echo "platform android-34 não encontrada: $AJAR"; exit 1; }

RELEASE="${RELEASE:-0}"
case "$RELEASE" in
  0|1) ;;
  *) echo "RELEASE deve ser 0 (teste) ou 1 (release)"; exit 1 ;;
esac
KEYSTORE="debug.keystore"
APK="${OUTPUT:-$PWD/velocidade-internet-v1.apk}"

if [ "$RELEASE" = 1 ]; then
  : "${OUTPUT:?Para release, defina OUTPUT com um caminho novo de APK}"
  KEYSTORE="${RELEASE_KEYSTORE:-debug.keystore}"
  [ -f "$KEYSTORE" ] || { echo "Chave existente de release não encontrada; nenhuma chave será gerada."; exit 1; }
  if [ -e "$APK" ] || [ -L "$APK" ]; then
    echo "O APK de destino já existe; nenhuma sobrescrita de release é permitida."
    exit 1
  fi
  # Build isolado: não apaga nem sobrescreve builds anteriores.
  OUT="$(mktemp -d)"
  OUTPUT_TMP=""
  trap 'rm -rf "$OUT"; if [ -n "$OUTPUT_TMP" ]; then rm -f "$OUTPUT_TMP"; fi' EXIT
else
  echo "Build local para testes; não publique este APK como release."
  OUT="$PWD/build"
  rm -rf "$OUT"
fi
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"

"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
  -cp "$AJAR" -d "$OUT/classes" \
  $(find app/src -name '*.java')

"$BT/d8" --lib "$AJAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')

"$BT/aapt2" compile --dir app/res -o "$OUT/res"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$AJAR" \
  --manifest app/AndroidManifest.xml "$OUT"/res/*.flat

cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex && cd - >/dev/null

"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# A chave de debug só pode ser criada no modo de teste local.
if [ "$RELEASE" = 0 ] && [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -alias androiddebugkey -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=BR" >/dev/null 2>&1
fi

if [ "$RELEASE" = 1 ]; then
  # Só exporta o APK após conferir a chave, o pacote e os metadados.
  CANDIDATE="$OUT/release-candidate.apk"
else
  mkdir -p "$(dirname "$APK")"
  CANDIDATE="$APK"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android \
  --key-pass pass:android --out "$CANDIDATE" \
  "$OUT/aligned.apk"

echo "== verify =="
CERT_INFO="$("$BT/apksigner" verify --verbose --print-certs "$CANDIDATE")"
BADGING="$("$BT/aapt2" dump badging "$CANDIDATE")"
printf '%s\n' "$CERT_INFO" | head -5
printf '%s\n' "$BADGING" | head -6
if [ "$RELEASE" = 1 ]; then
  EXPECTED_SIGNER_SHA256="ae6b3879ca82ade3feea8a8da5dda199891a798aebdfd41f97a6f501a4b4c599"
  ACTUAL="$(printf '%s\n' "$CERT_INFO" | sed -nE 's/^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-f]+)$/\1/p')"
  if [ "$ACTUAL" != "$EXPECTED_SIGNER_SHA256" ]; then
    echo "Certificado diferente do APK público anterior; release não exportado."
    exit 1
  fi
  MANIFEST=app/AndroidManifest.xml
  VERSION_NAME="$(sed -nE 's/.*android:versionName="([^"]+)".*/\1/p' "$MANIFEST")"
  VERSION_CODE="$(sed -nE 's/.*android:versionCode="([0-9]+)".*/\1/p' "$MANIFEST")"
  [[ "$VERSION_NAME" =~ ^[0-9]+(\.[0-9]+){1,3}([-+][A-Za-z0-9.-]+)?$ ]]
  [[ "$VERSION_CODE" =~ ^[1-9][0-9]*$ ]]
  PACKAGE_LINE="$(printf '%s\n' "$BADGING" | sed -n '/^package: /p')"
  [[ "$PACKAGE_LINE" == *"name='com.diego.velocidadeinternet'"* ]]
  [[ "$PACKAGE_LINE" == *"versionName='$VERSION_NAME'"* ]]
  [[ "$PACKAGE_LINE" == *"versionCode='$VERSION_CODE'"* ]]

  # Cria o arquivo final atomicamente e sem substituir qualquer item existente.
  mkdir -p "$(dirname "$APK")"
  OUTPUT_TMP="$(mktemp "$(dirname "$APK")/.signed-apk.XXXXXX")"
  cp "$CANDIDATE" "$OUTPUT_TMP"
  chmod 0644 "$OUTPUT_TMP"
  ln -T "$OUTPUT_TMP" "$APK"
  rm -f "$OUTPUT_TMP"
  OUTPUT_TMP=""
  echo "APK de release verificado: versão $VERSION_NAME ($VERSION_CODE), certificado $ACTUAL."
fi
"$BT/aapt2" dump permissions "$APK"
ls -la "$APK"
