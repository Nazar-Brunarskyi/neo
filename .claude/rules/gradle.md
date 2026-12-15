---
paths:
  - "**/*.gradle.kts"
  - "gradle/libs.versions.toml"
  - "gradle.properties"
  - "version.properties"
---

# Gradle

- Версії бібліотек і плагінів живуть тільки в `gradle/libs.versions.toml`.
- Перед додаванням чи оновленням бібліотеки перевір останню стабільну версію в Maven metadata. Не бери версію з пам'яті.
- Без `kapt` і без плагіна `org.jetbrains.kotlin.android`: AGP 9 має вбудований Kotlin, кодогенерація йде через KSP.
- Спільні налаштування модулів — у convention-плагінах у `build-logic/`, а не копіюванням між файлами.
- Номер версії додатка — у `version.properties`. Змінює його команда `/release`, вручну не чіпай.
- Збирай через `./gradlew` з `JAVA_HOME` від Android Studio (див. `CLAUDE.md`).
