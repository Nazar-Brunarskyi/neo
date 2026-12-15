# Каркас NeO: план реалізації

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Додаток NeO, який ставиться на телефон власника, показує головний екран, сам знаходить нову версію, оновлюється кнопкою «Оновити» і має один віджет робочого столу.

**Architecture:** Багатомодульний Gradle-проєкт: `app` збирає все докупи, `core:*` дає спільне (дані, тема, основа віджетів, оновлення), `features:home` — перша функція з екраном і віджетом. Оновлення читає невеликий файл `update.json` за адресою, заданою при збірці, завантажує APK, звіряє контрольну суму і ставить його через `PackageInstaller`.

**Tech Stack:** Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, Compose + Material 3, Navigation 3, Glance, Hilt (KSP), WorkManager, Ktor Client (OkHttp), kotlinx.serialization, DataStore.

**Spec:** окремого документа немає. Вимоги зібрані в розділі «Що будуємо» нижче, у `.claude/CLAUDE.md` і в п'яти скілах у `.claude/skills/`. Власник сказав починати без обговорення деталей, тому всі рішення нижче — мої.

## Що будуємо

1. **Головний екран.** Назва, встановлена версія, стан оновлення, кнопка «Перевірити» і кнопка «Оновити», коли є новіша версія. Після оновлення показує «Оновлено з X до Y».
2. **Оновлення кнопкою.** Перевірка при запуску і раз на 6 годин у фоні. Є новіша версія — сповіщення. Власник тисне «Оновити», NeO завантажує APK, звіряє SHA-256, запускає встановлення. Вікно Play Protect власник закриває сам.
3. **Віджет стану.** Показує версію NeO і час останньої перевірки оновлень. Його завдання в каркасі — довести, що віджети переживають оновлення додатка.
4. **Доставка через GitHub.** Файл робочого процесу, який за міткою `v*` збирає підписаний APK і викладає його разом з `update.json` у GitHub Releases. Сам репозиторій на GitHub у цьому плані не створюється: це окремий крок після рішення власника (завдання 9).

Поза планом: функція «світло», база Room, переклади, обфускація коду.

## Global Constraints

- Тільки Samsung Galaxy S24 Ultra, `minSdk = 34`, `targetSdk = 36`, `compileSdk` 37.2 (`release(37) { minorApiLevel = 2 }`).
- `applicationId` і namespace `app`: `dev.neo`. Модулі: `dev.neo.core.<назва>`, `dev.neo.features.<назва>`.
- Версії тільки в `gradle/libs.versions.toml`; номер версії додатка — у `version.properties`.
- Без `kapt` і без плагіна `org.jetbrains.kotlin.android`.
- Тексти для екрана — українською в `strings.xml`; код і коментарі — англійською.
- Усередині функції все `internal`, крім маршруту та entry-функції.
- Один ключ підпису для debug і release. Ключ лежить поза репозиторієм у `~/.neo/`, паролі — у `keystore.properties` (у `.gitignore`).
- Правила з `.claude/rules/` і зразки зі скілів обов'язкові. Якщо зразок зі скіла не компілюється, виправ скіл у тому ж завданні.
- Коміти не робляться: власник не просив, і репозиторію git ще немає. `git init` — у завданні 9.
- Збірка: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`, далі `./gradlew`.

## Review Focus

Що найімовірніше зламається у власника і чого не видно з опису:

1. **Вікно Play Protect лишилось без відповіді.** Очікування: зрозумілий текст і кнопка «Спробувати ще раз», а не вічне «Встановлення…». Тест: `installFailureFor` у завданні 4.
2. **Немає мережі або відповідь не JSON** (сторінка входу в Wi-Fi). Очікування: «Не вдалося перевірити», додаток не падає. Тест: `UpdateFeedTest` у завданні 4.
3. **Завантажений APK пошкоджений або обірваний.** Очікування: встановлення не починається, файл видаляється. Тест: `sha256Hex` і перевірка в `UpdateInstaller`, завдання 4–5.
4. **У файлі оновлення версія така сама або нижча.** Очікування: «Встановлено останню версію». Тест: `toAvailableUpdate` у завданні 4.
5. **NeO не має дозволу ставити додатки.** Очікування: екран пояснює і відкриває потрібне налаштування. Перевірка на телефоні в завданні 8.

---

### Task 1: Проєкт, який збирається і запускається

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`, `.gitignore`, `.editorconfig`, `version.properties`, `gradle/libs.versions.toml`, Gradle wrapper 9.9.4
- Create: `build-logic/settings.gradle.kts`, `build-logic/convention/build.gradle.kts`
- Create: `build-logic/convention/src/main/kotlin/neo.android.application.gradle.kts`, `neo.android.library.gradle.kts`, `neo.android.compose.gradle.kts`, `neo.hilt.gradle.kts`, `neo.android.feature.gradle.kts`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/dev/neo/NeoApplication.kt`, `MainActivity.kt`, `app/src/main/res/values/strings.xml`

**Interfaces:**
- Produces: плагіни `neo.android.application`, `neo.android.library`, `neo.android.compose`, `neo.hilt`, `neo.android.feature`; `version.properties` з ключами `versionCode`, `versionName`.

- [ ] **Step 1:** Перевір у Maven metadata версії артефактів, яких ще не звіряли: `navigation3-ui`, `hilt-lifecycle-viewmodel-compose`, `glance-material3`, `ktor-client-okhttp`, `ktor-client-mock`, `kotlinx-coroutines-test`.
- [ ] **Step 2:** Створи wrapper, каталог версій, `build-logic` і модуль `app` з `@HiltAndroidApp NeoApplication` та `@AndroidEntryPoint MainActivity`, яка показує текст «NeO».
- [ ] **Step 3:** `./gradlew :app:assembleDebug`. Очікування: `BUILD SUCCESSFUL`. Це перша перевірка поєднання Hilt 2.61 + KSP + Kotlin 2.5.0 + AGP 9.5.3.
- [ ] **Step 4:** `adb install -r` і запуск. Очікування: екран з текстом «NeO», у `logcat` немає `FATAL EXCEPTION`.

### Task 2: `core:data` і `core:ui`

**Files:**
- Create: `core/data/build.gradle.kts`, `core/data/src/main/AndroidManifest.xml` (дозвіл `INTERNET`)
- Create: `core/data/src/main/kotlin/dev/neo/core/data/AppStartTask.kt`, `ApplicationScope.kt`, `NeoHttpClient.kt`, `di/CoreDataModule.kt`
- Create: `core/ui/build.gradle.kts`, `core/ui/src/main/kotlin/dev/neo/core/ui/NeoTheme.kt`
- Modify: `NeoApplication.kt` (запуск стартових задач), `MainActivity.kt` (`NeoTheme`, edge-to-edge)
- Test: `core/data/src/test/kotlin/dev/neo/core/data/NeoHttpClientTest.kt`

**Interfaces:**
- Produces:
  - `interface AppStartTask { suspend fun onAppStart() }`
  - `@Qualifier annotation class ApplicationScope`
  - `fun neoHttpClient(engine: HttpClientEngine, json: Json): HttpClient` — `expectSuccess = true`, таймаути 10/15/30 с, до 2 повторів
  - Hilt: `Clock`, `@ApplicationScope CoroutineScope`, `Json`, `HttpClient`, порожній `Set<AppStartTask>` через `@Multibinds`
  - `@Composable fun NeoTheme(content: @Composable () -> Unit)` — динамічні кольори Material 3

- [ ] **Step 1:** Тест `neoHttpClient throws on 404` з `MockEngine`: відповідь 404 дає `ClientRequestException`.
- [ ] **Step 2:** Тест `neoHttpClient ignores unknown json keys`: тіло `{"a":1,"extra":true}` розбирається в `data class A(val a: Int)`.
- [ ] **Step 3:** `./gradlew :core:data:testDebugUnitTest` — тести падають, бо коду немає.
- [ ] **Step 4:** Напиши код. Тести проходять.
- [ ] **Step 5:** `NeoApplication.onCreate` запускає `startTasks.forEach { it.onAppStart() }` у `@ApplicationScope`. `./gradlew :app:assembleDebug` проходить.

### Task 3: Підпис і номер версії

**Files:**
- Create: `scripts/create-signing-key.sh`
- Modify: `build-logic/.../neo.android.application.gradle.kts` (читання `version.properties`, `keystore.properties`, змінних середовища)
- Modify: `app/build.gradle.kts` (`buildConfigField` `UPDATE_FEED_URL` з властивості `neo.updateFeedUrl`)

**Interfaces:**
- Produces: `BuildConfig.UPDATE_FEED_URL: String` (порожній рядок, якщо адресу не задано); `BuildConfig.VERSION_CODE`, `VERSION_NAME`.

- [ ] **Step 1:** Скрипт створює `~/.neo/neo-release.jks` (RSA 4096, термін 100 років) і `keystore.properties` з випадковим паролем. Якщо ключ уже є, скрипт нічого не змінює і виходить з повідомленням.
- [ ] **Step 2:** Підпис: спершу `keystore.properties`, потім змінні `NEO_KEYSTORE_FILE`, `NEO_KEYSTORE_PASSWORD`, `NEO_KEY_ALIAS`, `NEO_KEY_PASSWORD`; якщо немає ні того, ні іншого — стандартний debug-підпис. Той самий підпис для debug і release.
- [ ] **Step 3:** `./gradlew :app:assembleDebug :app:assembleRelease`; `apksigner verify --print-certs` показує однаковий відбиток для обох APK.
- [ ] **Step 4:** `adb install -r` debug-збірки. Якщо на телефоні вже стоїть `dev.neo` з іншим підписом, зупинись і спитай власника.

### Task 4: `core:update` — логіка, покрита тестами

**Files:**
- Create: `core/update/build.gradle.kts`
- Create: `core/update/src/main/kotlin/dev/neo/core/update/UpdateModels.kt`, `UpdateFeed.kt`, `Checksums.kt`, `InstallFailures.kt`, `VersionTracker.kt`, `UpdateSettings.kt`
- Test: `core/update/src/test/kotlin/dev/neo/core/update/UpdateModelsTest.kt`, `UpdateFeedTest.kt`, `ChecksumsTest.kt`, `InstallFailuresTest.kt`, `VersionTrackerTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Serializable data class UpdateManifest(val versionCode: Int, val versionName: String, val apk: String, val sha256: String, val notes: String = "")
  data class AvailableUpdate(val versionCode: Int, val versionName: String, val apkUrl: String, val sha256: String, val notes: String)
  fun UpdateManifest.toAvailableUpdate(feedUrl: String, installedVersionCode: Int): AvailableUpdate?   // null when not newer
  enum class UpdateFailure { NotConfigured, Network, BadManifest, ChecksumMismatch, PlayProtectTimeout, NeedsInstallPermission, Rejected, Unknown }
  sealed interface FeedResult { data class Success(val manifest: UpdateManifest); data class Failure(val reason: UpdateFailure) }
  class UpdateFeed(client: HttpClient, feedUrl: String) { suspend fun fetch(): FeedResult }
  fun sha256Hex(file: File): String
  fun installFailureFor(status: Int, message: String?): UpdateFailure
  data class VersionChange(val from: String, val to: String)
  class VersionTracker(settings: UpdateSettings, currentVersionName: String) { suspend fun consumeVersionChange(): VersionChange? }
  ```
- `UpdateSettings` — DataStore `update_settings`: `lastSeenVersion: String?`, `lastCheckedAt: Instant?`.

- [ ] **Step 1: тести `toAvailableUpdate`.** Новіша версія дає об'єкт; та сама і нижча дають `null`; відносний `apk = "neo.apk"` з `feedUrl = "https://h/x/update.json"` дає `https://h/x/neo.apk`; абсолютний `apk` лишається як є.
- [ ] **Step 2: тести `UpdateFeed.fetch`** з `MockEngine`: правильний JSON → `Success`; порожній `feedUrl` → `Failure(NotConfigured)` без запиту; `IOException` → `Network`; 500 → `Network`; 404 → `BadManifest`; тіло HTML з `text/html` → `BadManifest`; JSON без `sha256` → `BadManifest`.
- [ ] **Step 3: тести `sha256Hex`.** Файл з текстом `abc` дає `ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`.
- [ ] **Step 4: тести `installFailureFor`.** `(STATUS_FAILURE_ABORTED, "INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed")` → `PlayProtectTimeout`; `(STATUS_FAILURE_ABORTED, "User rejected")` і `(STATUS_FAILURE_ABORTED, null)` → `Rejected`; `(STATUS_FAILURE_INVALID, null)`, `(STATUS_FAILURE, "щось інше")` і будь-який інший статус → `Unknown`.
- [ ] **Step 5: тести `VersionTracker`** з підробленими налаштуваннями: перший запуск → `null` і версія збережена; та сама версія → `null`; інша версія → `VersionChange(from, to)` один раз, удруге `null`.
- [ ] **Step 6:** `./gradlew :core:update:testDebugUnitTest` падає; напиши код; тести проходять.

### Task 5: `core:update` — завантаження, встановлення, фон

**Files:**
- Create: `core/update/src/main/AndroidManifest.xml` (`REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, receiver)
- Create: `core/update/src/main/kotlin/dev/neo/core/update/UpdateRepository.kt`, `UpdateInstaller.kt`, `InstallResultReceiver.kt`, `UpdateCheckWorker.kt`, `UpdateNotifier.kt`, `UpdateStartTask.kt`, `di/UpdateModule.kt`
- Create: `core/update/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: усе із завдання 4; `AppStartTask`, `@ApplicationScope`, `HttpClient`, `Clock` із завдання 2.
- Produces:
  ```kotlin
  sealed interface UpdateState {
      data object Idle; data object Checking; data object UpToDate
      data class Available(val update: AvailableUpdate)
      data class Downloading(val update: AvailableUpdate, val percent: Int?)
      data class Installing(val update: AvailableUpdate)          // waiting for the system and Play Protect
      data class Failed(val reason: UpdateFailure, val update: AvailableUpdate?)
  }
  interface UpdateRepository {
      val state: StateFlow<UpdateState>
      val lastCheckedAt: Flow<Instant?>
      suspend fun check()
      suspend fun downloadAndInstall()
      suspend fun consumeVersionChange(): VersionChange?
      fun canInstallPackages(): Boolean
  }
  ```
- Hilt-модуль приймає `@Named("updateFeedUrl") String`, `@Named("versionCode") Int`, `@Named("versionName") String` — їх дає `app`.

- [ ] **Step 1:** `UpdateInstaller`: завантажує APK у `cacheDir/update/neo.apk` потоком, звіряє `sha256Hex`, за розбіжності видаляє файл і повертає `ChecksumMismatch`; відкриває сесію `PackageInstaller` з `USER_ACTION_NOT_REQUIRED` і віддає результат у `InstallResultReceiver`.
- [ ] **Step 2:** `InstallResultReceiver`: `STATUS_PENDING_USER_ACTION` → запускає `EXTRA_INTENT`; `STATUS_SUCCESS` → нічого (процес перезапуститься); інше → `installFailureFor` і стан `Failed`.
- [ ] **Step 3:** `UpdateCheckWorker`: раз на 6 годин, потрібна мережа, політика `UPDATE`. Є новіша версія → `UpdateNotifier` показує сповіщення (тег `update`, сталий id), натискання відкриває `neo://home`.
- [ ] **Step 4:** `UpdateStartTask`: створює канал сповіщень, реєструє worker, запускає `check()`.
- [ ] **Step 5:** `./gradlew :core:update:testDebugUnitTest :app:assembleDebug` проходить.

### Task 6: `features:home` — головний екран

**Files:**
- Create: `features/home/build.gradle.kts`, `features/home/src/main/AndroidManifest.xml`
- Create: `features/home/src/main/kotlin/dev/neo/features/home/navigation/HomeRoute.kt`, `HomeEntry.kt`, `ui/HomeViewModel.kt`, `ui/HomeScreen.kt`, `di/HomeModule.kt`
- Create: `features/home/src/main/res/values/strings.xml`
- Modify: `app` — `NavDisplay` з `HomeRoute`, обробка `neo://home`, значення для `@Named` з `BuildConfig`
- Test: `features/home/src/test/kotlin/dev/neo/features/home/ui/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `UpdateRepository` із завдання 5.
- Produces: `@Serializable data object HomeRoute : NavKey`; `fun EntryProviderScope<NavKey>.homeEntry()`;
  ```kotlin
  internal data class HomeUiState(
      val versionName: String,
      val update: UpdateUi,
      val updatedFrom: String?,           // set once after an update: "0.1.0"
      val needsInstallPermission: Boolean,
  )
  internal sealed interface UpdateUi {
      data object Idle; data object Checking; data object UpToDate
      data class Available(val versionName: String, val notes: String)
      data class Downloading(val percent: Int?)
      data object Installing
      data class Failed(val reason: UpdateFailure, val canRetry: Boolean)
  }
  ```

- [ ] **Step 1: тести `HomeViewModel`** з `FakeUpdateRepository`: кожен `UpdateState` дає відповідний `UpdateUi`; `Failed(PlayProtectTimeout, update)` дає `canRetry = true`; `Failed(NotConfigured, null)` дає `canRetry = false`; `consumeVersionChange()` з `VersionChange("0.1.0","0.1.1")` дає `updatedFrom = "0.1.0"`.
- [ ] **Step 2:** Тести падають; напиши ViewModel і екран; тести проходять.
- [ ] **Step 3:** Екран: якщо `needsInstallPermission`, кнопка «Оновити» відкриває `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` для `dev.neo`, а після повернення продовжує.
- [ ] **Step 4:** `./gradlew :app:assembleDebug`, встановлення, запуск: видно версію і стан «Адресу оновлень не налаштовано».

### Task 7: `core:widget` і віджет стану

**Files:**
- Create: `core/widget/build.gradle.kts`, `core/widget/src/main/kotlin/dev/neo/core/widget/NeoWidgetScaffold.kt`, `WidgetMessage.kt`
- Create: `features/home/src/main/kotlin/dev/neo/features/home/widget/StatusWidget.kt`, `StatusWidgetReceiver.kt`, `StatusWidgetEntryPoint.kt`, `work/HomeSurfaces.kt`, `work/HomeStartTask.kt`
- Create: `features/home/src/main/res/xml/home_status_widget_info.xml`, `res/layout/home_status_widget_preview.xml`
- Modify: маніфест `features/home`, `HomeViewModel` (виклик `surfaces.sync()` після перевірки)

**Interfaces:**
- Produces: `@Composable fun NeoWidgetScaffold(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit)`; `@Composable fun WidgetMessage(text: String)`; `internal class HomeSurfaces { suspend fun sync() }`.
- Клас `dev.neo.features.home.widget.StatusWidgetReceiver` після першого встановлення перейменовувати не можна.

- [ ] **Step 1:** Віджет показує «NeO», версію і «Перевірено о HH:mm» або «Ще не перевірялось». Натискання відкриває `neo://home`.
- [ ] **Step 2:** `HomeStartTask` і worker оновлень викликають `HomeSurfaces.sync()`.
- [ ] **Step 3:** Збірка, встановлення. Власник додає віджет на робочий стіл; перевір `adb shell dumpsys appwidget | grep dev.neo`.

### Task 8: Перевірка оновлення на телефоні

- [ ] **Step 1:** Збери версію 1 з `-Pneo.updateFeedUrl=http://127.0.0.1:8765/update.json`, постав на телефон.
- [ ] **Step 2:** Підніми `versionCode` до 2, збери APK, поклади в тимчасову папку разом з `update.json` (з правильним SHA-256), запусти `python3 -m http.server 8765` і `adb reverse tcp:8765 tcp:8765`.
- [ ] **Step 3:** На телефоні: «Перевірити» → з'являється «Оновити» → натиснути → у вікні Play Protect «Install without scanning». Очікування: додаток перезапускається з версією 2 і показує «Оновлено з … до …».
- [ ] **Step 4:** Перевір, що віджет лишився на робочому столі й показує нову версію.
- [ ] **Step 5:** Повтори з версією 3 і не відповідай у вікні Play Protect 30 секунд. Очікування: текст про Play Protect і кнопка повтору.
- [ ] **Step 6:** Зіпсуй SHA-256 в `update.json`. Очікування: «Файл оновлення пошкоджений», встановлення не починається.
- [ ] **Step 7:** Зупини сервер, прибери `adb reverse`, поверни `version.properties` до початкового номера, збери й постав збірку без локальної адреси.

Дозвіл для `127.0.0.1` по HTTP існує лише в debug-збірці (`app/src/debug/res/xml/network_security_config.xml`).

### Task 9: Доставка через GitHub (зупинка для рішення власника)

**Files:**
- Create: `.github/workflows/release.yml`

- [ ] **Step 1:** Робочий процес за міткою `v*`: JDK 21, ключ із секрету `NEO_KEYSTORE_BASE64`, `./gradlew :app:assembleRelease`, обчислення SHA-256, файл `update.json`, `gh release create` з `neo.apk` і `update.json`.
- [ ] **Step 2: зупинись і спитай власника.** Потрібні його рішення: назва репозиторію; відкритий він чи закритий (для закритого додатку потрібен токен на читання, для відкритого — ні); дозвіл на `git init`, перший коміт, створення репозиторію, завантаження ключа в секрети GitHub і першу відправку.
- [ ] **Step 3:** Після згоди: `git init`, перший коміт, `gh repo create`, секрети, відправка, мітка `v0.1.0`, перевірка, що у випуску є обидва файли, і що телефон бачить оновлення з GitHub.

### Task 10: Документи

- [ ] **Step 1:** `.claude/CLAUDE.md`: розділ «Структура проєкту» описує те, що створено; додай, де лежить ключ підпису і як перевірити оновлення локально.
- [ ] **Step 2:** Виправ у скілах усе, що під час збірки виявилось неточним; у `structuring-neo-modules` заміни примітку «ще не компілювали» на фактичний результат.
- [ ] **Step 3:** Звір команди `/build`, `/install`, `/release` з тим, як проєкт збирається насправді.
- [ ] **Step 4:** Один свіжий рецензент (`android-reviewer`) читає весь код каркаса; виправ знайдене.
