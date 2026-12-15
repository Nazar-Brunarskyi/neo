---
description: Зібрати NeO, поставити на підключений телефон і перевірити, що він запускається
allowed-tools: Bash, Read, Grep
---

1. Перевір телефон: `adb devices -l`. Якщо його немає, зупинись і скажи власнику підключити телефон кабелем прямо в MacBook, не через хаб.
2. Збери:
   ```bash
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
   ./gradlew :app:assembleDebug
   ```
3. Постав поверх наявної версії, не видаляючи дані: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
   - Якщо встановлення відхилено через інший підпис або нижчу версію, не видаляй додаток сам. Поясни причину і спитай власника.
4. Очисти журнал і запусти: `adb logcat -c && adb shell am start -n dev.neo/.MainActivity`.
5. Зачекай кілька секунд і перевір падіння: `adb logcat -d -t 300 | grep -E "AndroidRuntime|FATAL EXCEPTION" -A 15`.

Відповідай коротко: яка версія встановлена, чи запустився додаток, і текст падіння, якщо воно було. $ARGUMENTS
