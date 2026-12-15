---
description: Зібрати NeO і запустити тести
allowed-tools: Bash, Read, Grep
---

Збери додаток і запусти модульні тести:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug testDebugUnitTest
```

Потім відповідай коротко, українською:

- чи зібралось;
- скільки тестів пройшло і скільки впало;
- якщо щось упало: файл, рядок і текст першої помилки, без повного журналу.

Нічого не виправляй сам, доки власник не попросить. $ARGUMENTS
