#!/bin/bash
# SessionStart: tell Claude whether the owner's phone is connected and which NeO version it runs.
# Read-only, and bounded in time so a stuck adb never delays the session.

run() { perl -e 'alarm shift; exec @ARGV' 4 "$@" 2>/dev/null; }

emit() {
  jq -n --arg text "$1" \
    '{hookSpecificOutput: {hookEventName: "SessionStart", additionalContext: $text}}'
  exit 0
}

command -v adb >/dev/null 2>&1 || emit "Phone status: adb is not on PATH, so the phone cannot be checked."

state=$(run adb get-state | tr -d '\r')
if [ "$state" != "device" ]; then
  emit "Phone status: no phone is visible to adb. It is only visible when cabled directly into the MacBook, not through the hub."
fi

model=$(run adb shell getprop ro.product.model | tr -d '\r')
version=$(run adb shell dumpsys package dev.neo | grep -m1 -o 'versionName=[^ ]*' | tr -d '\r')
code=$(run adb shell dumpsys package dev.neo | grep -m1 -o 'versionCode=[0-9]*' | tr -d '\r')

if [ -z "$version" ]; then
  emit "Phone status: ${model:-phone} is connected over adb. NeO (dev.neo) is not installed on it."
fi
emit "Phone status: ${model:-phone} is connected over adb. Installed NeO (dev.neo): $version, $code."
