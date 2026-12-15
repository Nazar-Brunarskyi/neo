#!/bin/bash
# PreToolUse guard for Write/Edit.
# Secrets are never written by Claude; the Gradle wrapper changes only with the owner's OK.
# It does not see shell commands: a file changed through Bash is outside this guard.

input=$(cat)
file=$(printf '%s' "$input" | jq -r '.tool_input.file_path // empty')
[ -z "$file" ] && exit 0

decide() {
  jq -n --arg decision "$1" --arg reason "$2" \
    '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: $decision, permissionDecisionReason: $reason}}'
  exit 0
}

case "$(basename "$file")" in
  *.jks|*.keystore|*.p12|*.pem|keystore.properties|.env|.env.*)
    decide deny "Це файл із секретами (ключ підпису, паролі або токени). Claude його не змінює: власник робить це сам."
    ;;
esac

case "$file" in
  */gradle/wrapper/*)
    decide ask "Зміна Gradle wrapper: від неї залежить уся збірка. Потрібне підтвердження власника."
    ;;
esac

exit 0
