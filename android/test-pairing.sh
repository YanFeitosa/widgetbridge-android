#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
javac --release 17 -encoding UTF-8 -d "$d" src/java/br/com/widgetbridge/android/Pairing.java test/PairingTest.java
java -cp "$d" br.com.widgetbridge.android.PairingTest
