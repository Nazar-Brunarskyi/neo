#!/bin/bash
# PostToolUse for Write/Edit: format the Kotlin file Claude just changed.
# Never blocks: a missing formatter or a formatting error leaves the file as written.

input=$(cat)
file=$(printf '%s' "$input" | jq -r '.tool_input.file_path // .tool_response.filePath // empty')
[ -z "$file" ] && exit 0
[ -f "$file" ] || exit 0

case "$file" in
  *.kt|*.kts) ;;
  *) exit 0 ;;
esac

case "$file" in
  */spike/*|*/build/*) exit 0 ;;   # throwaway code and generated files are left alone
esac

command -v ktlint >/dev/null 2>&1 || exit 0
ktlint --format "$file" >/dev/null 2>&1
exit 0
