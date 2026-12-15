#!/bin/bash
# Creates the one signing key NeO is signed with for its whole life, and the properties file Gradle reads.
# Run once. It never overwrites: if either file exists it stops, because a replaced key means
# the phone refuses every later update until the app is uninstalled.

set -euo pipefail

KEY_DIR="$HOME/.neo"
KEY_FILE="$KEY_DIR/neo-release.jks"
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
PROPS_FILE="$PROJECT_DIR/keystore.properties"
KEYTOOL="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}/bin/keytool"

if [ -e "$KEY_FILE" ] || [ -e "$PROPS_FILE" ]; then
  echo "Nothing changed: a signing key or keystore.properties already exists."
  echo "  key:        $KEY_FILE $([ -e "$KEY_FILE" ] && echo '(present)' || echo '(missing)')"
  echo "  properties: $PROPS_FILE $([ -e "$PROPS_FILE" ] && echo '(present)' || echo '(missing)')"
  exit 0
fi

if [ ! -x "$KEYTOOL" ]; then
  echo "keytool not found at: $KEYTOOL" >&2
  exit 1
fi

umask 077
mkdir -p "$KEY_DIR"

# The password is random and goes straight into the properties file; it is never printed.
NEO_KEY_PASS="$(openssl rand -hex 24)"
export NEO_KEY_PASS

"$KEYTOOL" -genkeypair \
  -keystore "$KEY_FILE" \
  -storetype PKCS12 \
  -alias neo \
  -keyalg RSA -keysize 4096 \
  -validity 36500 \
  -dname "CN=NeO" \
  -storepass:env NEO_KEY_PASS \
  -keypass:env NEO_KEY_PASS

cat > "$PROPS_FILE" <<EOF
storeFile=$KEY_FILE
storePassword=$NEO_KEY_PASS
keyAlias=neo
keyPassword=$NEO_KEY_PASS
EOF

echo "Created:"
echo "  key:        $KEY_FILE"
echo "  properties: $PROPS_FILE (ignored by git)"
echo "Back up both. Without them no build can update the NeO that is already on the phone."
