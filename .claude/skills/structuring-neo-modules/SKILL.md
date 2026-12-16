---
name: structuring-neo-modules
description: Use when creating or moving a Gradle module, feature folder, package or build file in NeO, adding a library or Gradle plugin, wiring dependency injection, navigation or app start-up, or deciding where a new class belongs.
---

# Структура модулів NeO

Одна функція — один модуль у `features/`. Новий спільний код потрапляє в `core/` лише тоді, коли він потрібен другій функції.

## Модулі

```
app/                      NeoApplication, MainActivity, NeoNavigation (NavDisplay), DeepLinks (neo://…), BootReceiver
core/ui/                  NeoTheme, NeoStateColors (кольори станів «є / немає / невідомо»), NeoBackButton
core/data/                HttpClient, Json, Clock, диспетчери, @ApplicationScope, AppStartTask
core/widget/              NeoWidgetScaffold, WidgetMessage: рамка віджета і простий стан «немає даних» / «помилка»
core/update/              самооновлення додатка
features/home/            головний екран: список розділів, який передає `app`, шестерня, банер «Доступна версія»; віджет стану
features/power/           «Світло»: екран, віджет, фонове оновлення, alarm на межу графіка
features/settings/        «Налаштування NeO»: кнопка «Оновити», рядок «Робота у фоні»
features/<назва>/         одна функція повністю
build-logic/convention/   convention-плагіни Gradle
gradle/libs.versions.toml усі версії
```

Перелічене в `core/` створюється разом із каркасом, бо потрібне кожній функції. Правило «при другому використанні» стосується всього нового: `RefreshResult` лежить у `features/power`, доки друга функція не завантажує дані, і тоді переїжджає в `core:data`.

Namespace: `dev.neo` для `app` (це й applicationId), `dev.neo.core.ui`, `dev.neo.features.power`.

## Хто від кого залежить

| Модуль | Може залежати від |
|---|---|
| `app` | `features:*`, `core:*` |
| `features:x` | тільки `core:*` |
| `core:x` | тільки `core:*` |

Функції не бачать одна одну. Перехід з однієї функції в іншу робить `app` через callback і id. Так, `features:home` не знає про `features:power`: `app` передає їй список `HomeSection(id, title, onClick)` і callback `onOpenSettings`.

Не створюй поділ api/impl, окремі `-test` модулі чи use case-класи. Use case з'являється, коли та сама логіка потрібна у двох ViewModel.

## Усередині функції

```
features/power/src/main/
  AndroidManifest.xml      receiver-и функції та дозволи, потрібні тільки їй
  res/                     кожен ресурс із префіксом функції: xml/power_widget_info.xml, layout/power_widget_error.xml, drawable/power_ic_bulb.xml (значок сповіщення)
  kotlin/dev/neo/features/power/
    model/       Schedule.kt, PowerStatus.kt, DayTimeline.kt   чисті типи й чисті функції над ними
    data/        PowerRepository.kt           interface + DefaultPowerRepository
                 RefreshResult.kt             лишається у функції, доки другій функції не потрібен
                 PowerApi.kt, ScheduleParser.kt
                 PowerStore.kt                DataStore: група, публікації на два дні (JSON), результат останньої перевірки
    ui/          PowerScreen.kt, PowerViewModel.kt, PowerUiState.kt, GroupPickerScreen.kt, DayStrip.kt
    widget/      PowerWidget.kt, PowerWidgetContent.kt, PowerWidgetModel.kt, PowerRedrawSignal.kt,
                 PowerWidgetReceiver.kt, PowerWidgetEntryPoint.kt, DayStripBitmap.kt
    work/        PowerRefreshWorker.kt, PowerBoundaryAlarm.kt, PowerBoundaryReceiver.kt,
                 PowerSurfaces.kt (interface + DefaultPowerSurfaces), PowerStartTask.kt,
                 PowerNotifier.kt   сповіщення зі станом для Now bar
    navigation/  PowerRoute.kt, PowerEntry.kt
    di/          PowerModule.kt
```

Якщо функції потрібна база, замість `PowerStore` з'являються `PowerDatabase.kt`, `…Dao.kt`, `…Entity.kt` (Room), але `power` її не має: невеликий документ, що замінюється цілим, лежить у DataStore.

- **Публічні тільки маршрут, entry-функція і типи параметрів entry-функції.** У `power` це `PowerRoute` і `powerEntry(onBack)`; у `home` — `HomeRoute`, `homeEntry(sections, onOpenSettings)` і `HomeSection` (її параметр). Усе інше `internal`: моделі, репозиторій, ViewModel, екран, віджет, worker, Hilt-модуль. Hilt, WorkManager і маніфест працюють з `internal`-класами. Публічний клас з `internal`-типом у конструкторі не компілюється, тому винятків не роби.
- Логіка, потрібна і екрану, і віджету, і alarm-у, — чисті функції в `model/`: `powerStatus(data, now)`, `nextRedrawAfter(data, now)`, `outagesOn(data, date)`.
- Функція володіє власним файлом DataStore (`power_settings`); якщо є база — і власним файлом бази.
- Значки — власні векторні ресурси функції без `android:tint` (`power_ic_check.xml`, `home_ic_settings.xml`): композабл `Icon` фарбує їх сам. Бібліотеки іконок немає.
- Дозволи: `INTERNET` — у `core:data`; `POST_NOTIFICATIONS` — у `core:update` (поруч із першим сповіщенням); `RECEIVE_BOOT_COMPLETED` — в `app`, разом із `BootReceiver`; специфічні — у маніфесті функції (у `power`: `USE_EXACT_ALARM`, `POST_NOTIFICATIONS` і `POST_PROMOTED_NOTIFICATIONS`).

| Що | Назва |
|---|---|
| Екран, стан | `PowerScreen`, `PowerViewModel`, `PowerUiState` |
| Репозиторій | `PowerRepository`, `DefaultPowerRepository`, `FakePowerRepository` |
| Потік даних | `fun observePower(): Flow<PowerData>` |
| Оновлення з мережі | `suspend fun refresh(): RefreshResult` |
| Мережа, сховище | `NetworkMenuItem`, `PowerStore`, `ScheduleParser` |
| Віджет, фон | `PowerWidget`, `PowerWidgetReceiver`, `PowerRefreshWorker` |
| Усе, що показує функцію поза екраном | `PowerSurfaces` (interface) і `DefaultPowerSurfaces`; `sync()`: сигнал перемалювання + віджети + сповіщення зі станом + наступний alarm |

## Запуск додатка

«Запуск додатка» в усіх скілах означає старт процесу: `Application.onCreate`.

```kotlin
// core:data
interface AppStartTask { suspend fun onAppStart() }

// features/power/work/PowerStartTask.kt, bound in PowerModule with @Binds @IntoSet
internal class PowerStartTask @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val notifier: PowerNotifier,
    private val surfaces: PowerSurfaces,
    @ApplicationScope private val scope: CoroutineScope
) : AppStartTask {
    override suspend fun onAppStart() {
        notifier.createChannels()
        PowerRefreshWorker.schedule(WorkManager.getInstance(context))
        // Launched, not awaited: a start task must not wait for the network. Launched before the
        // inline sync() so that a redraw that throws here does not cost this start its data refresh.
        scope.launch {
            repository.refresh()
            surfaces.sync()
        }
        surfaces.sync()
    }
}

// app: NeoApplication.onCreate, startTasks is an injected Set<AppStartTask>
startJob = appScope.launch {
    runStartTasks(startTasks) { task, error -> Log.e(TAG, "Start task failed: ${task::class.simpleName}", error) }
}
```

- Після оновлення додатка, перезавантаження телефона чи примусової зупинки процес стартує заново, тому стартова задача відновлює все. Окремого коду «після оновлення» у функції немає.
- Задачі виконуються по черзі, і збій однієї не зупиняє інші (`runStartTasks`). Тому задача не може чекати вічно: нескінченний збір потоку запускай через `scope.launch` у `@ApplicationScope` (зразок — `HomeStartTask`).
- `BootReceiver` — один на додаток, у `app`: власної логіки в ньому немає. Після `ACTION_BOOT_COMPLETED` стартує процес, стартові задачі відновлюють alarm-и, роботи й віджети, а receiver через `goAsync()` чекає `NeoApplication.startJob` не довше 8 с (`withTimeoutOrNull`), щоб система не вбила його посеред роботи. Функції власних boot-receiver-ів не мають.
- Збій фонової корутини в `@ApplicationScope` не валить додаток: область створює `neoApplicationScope`, яка пише помилку в лог.
- `core:data` дає `@ApplicationScope CoroutineScope` (для `Application` і receiver-ів) і `Clock`. `GlobalScope` не використовується.

## Gradle

- Версії живуть тільки в `gradle/libs.versions.toml`. Перед додаванням бібліотеки перевір останню стабільну версію в Maven metadata, не з пам'яті.
- AGP 9 має вбудований Kotlin: не підключай `org.jetbrains.kotlin.android` і `kapt`. Кодогенерація — тільки KSP.
- Плагіни Kotlin (compose, serialization), KSP і Hilt підключені як залежності `build-logic` — саме вони задають версію Kotlin. Модуль застосовує їх тільки через convention-плагіни. Прямий `alias(libs.plugins.kotlin.serialization)` у модулі не знаходиться: плагіна немає в `pluginManagement`.
- `compileSdk { version = release(37) { minorApiLevel = 2 } }`. Простий `compileSdk = 37` не проходить перевірку залежностей Compose.
- `minSdk = 34`. Спільні налаштування — у convention-плагінах, не копіюй їх між модулями.

| Плагін | Що додає |
|---|---|
| `neo.android.feature` | Android library, SDK-рівні, Compose (BOM, Material 3), Hilt + KSP, `core:ui`, `core:data`, lifecycle-runtime-compose, `hilt-lifecycle-viewmodel-compose`, navigation3-runtime, coroutines, тестові бібліотеки |
| `neo.android.library` | Android library, SDK-рівні, Java 17, coroutines, тестові бібліотеки (JUnit, coroutines-test, Turbine) |
| `neo.android.compose` | плагін Compose, BOM, Material 3, tooling |
| `neo.hilt` | Hilt + KSP і примусова версія `kotlin-metadata-jvm` (без неї Hilt 2.61 не читає класи Kotlin 2.5.0) |
| `neo.serialization` | плагін kotlinx.serialization і `kotlinx-serialization-json` |
| `neo.android.application` | тільки для `app`: версія з `version.properties`, підпис, Compose, Hilt |
| `neo.room` | **ще не створено.** Створи разом із першою базою: плагін `androidx.room3`, room3-runtime, `ksp(room3-compiler)`, `sqlite-bundled`, папка схем |

```kotlin
// features/power/build.gradle.kts
plugins {
    alias(libs.plugins.neo.android.feature)
    alias(libs.plugins.neo.room)              // only if the feature has a database
    alias(libs.plugins.neo.serialization)     // routes are @Serializable
}

android { namespace = "dev.neo.features.power" }

dependencies {                                // only what the convention plugins do not add
    implementation(project(":core:widget"))   // brings Glance
    implementation(libs.androidx.activity.compose) // BackHandler, permission or settings launchers
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)          // needed by @HiltWorker
    implementation(libs.androidx.datastore.preferences)
}                                             // Ktor and kotlinx.serialization come with core:data
```

Новий модуль додай у `settings.gradle.kts` (`include(":features:power")`) і в залежності `app`.

`gradle.properties`: `org.gradle.configuration-cache=true`, `org.gradle.caching=true`, `org.gradle.parallel=true`. Також `ksp.incremental=false`: без нього KSP падає з «Number of loaded files in snapshots differs», коли між збірками змінюється властивість `-Pneo.*`.

## Залежності: Hilt

- `@HiltAndroidApp` в `app`, `@HiltViewModel` у ViewModel, `di/PowerModule.kt` з `@Binds` для репозиторію, `PowerSurfaces` (інтерфейс → `DefaultPowerSurfaces`), `PowerNotifier` (інтерфейс → `DefaultPowerNotifier`) і стартової задачі та `@Provides @Singleton` для сховища (`PowerStore`); із базою — ще й для бази та DAO.
- Worker: `@HiltWorker` + `@AssistedInject`. `NeoApplication` реалізує `Configuration.Provider` з `HiltWorkerFactory`, стандартний ініціалізатор WorkManager прибрано з маніфесту.
- Glance-віджет не підтримує ін'єкцію: `EntryPointAccessors.fromApplication(context, PowerWidgetEntryPoint::class.java)`.
- Receiver: `@AndroidEntryPoint`.
- Не тримай залежності в `object` і не пиши service locator.

## Навігація: Navigation 3

```kotlin
// features/power/navigation
@Serializable data object PowerRoute : NavKey

fun EntryProviderScope<NavKey>.powerEntry(onBack: () -> Unit) {
    entry<PowerRoute> { PowerScreen(onBack = onBack) }
}

// app/NeoNavigation.kt
val backStack = rememberNavBackStack(HomeRoute)

// A double tap must not open the same screen twice.
fun open(route: NavKey) {
    if (backStack.lastOrNull() != route) backStack.add(route)
}

NavDisplay(
    backStack = backStack,
    onBack = { popTop(backStack) },
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        // Without it every ViewModel lives as long as the Activity.
        rememberViewModelStoreNavEntryDecorator()
    ),
    entryProvider = entryProvider {
        homeEntry(
            sections = listOf(HomeSection(id = "power", title = powerTitle, onClick = { open(PowerRoute) })),
            onOpenSettings = { open(SettingsRoute) }
        )
        powerEntry(onBack = { popTo(backStack, PowerRoute) })
        settingsEntry(onBack = { popTo(backStack, SettingsRoute) })
    }
)

// app/DeepLinks.kt: an address becomes a route, a route becomes a stack with Home at the bottom
internal fun routeForLink(scheme: String?, host: String?): NavKey? {
    if (scheme != "neo") return null
    return when (host) { "home" -> HomeRoute; "power" -> PowerRoute; "settings" -> SettingsRoute; else -> null }
}
internal fun stackFor(route: NavKey): List<NavKey> =
    if (route == HomeRoute) listOf(HomeRoute) else listOf(HomeRoute, route)

// Back from a top-bar arrow: pops only while the route is on top, so a second tap after the screen
// is gone does not pop Home. System back never pops the last screen.
internal fun popTo(stack: MutableList<NavKey>, route: NavKey) {
    if (stack.lastOrNull() == route) stack.removeAt(stack.lastIndex)
}
internal fun popTop(stack: MutableList<NavKey>) {
    if (stack.size > 1) stack.removeAt(stack.lastIndex)
}
```

- `NavDisplay` вимагає непорожнього back stack і падає на порожньому, тому жоден `onBack` не знімає екран безумовно: стрілка верхньої панелі йде через `popTo(stack, route)`, системна «назад» — через `popTop(stack)`.
- Адреса з віджета чи сповіщення замінює стек на `stackFor(route)`: Home внизу, потрібний екран зверху.
- Декоратор ViewModel потребує `androidx.lifecycle:lifecycle-viewmodel-navigation3`.
- У маршрут клади тільки id, не об'єкти. Колбеки переходу в іншу функцію — параметри `powerEntry(...)`.
- Віджет і сповіщення не бачать `MainActivity`. Вони відкривають екран адресою `neo://power` (`Intent.ACTION_VIEW` з `setPackage`), а `MainActivity` в `app` перетворює адресу на маршрут.

## Версії, перевірені 2026-12-15

AGP 9.5.3 · Gradle 9.9.4 · Kotlin 2.5.0 · KSP 2.3.15 · Compose BOM 2026.12.00 · Glance 1.2.0 · Navigation 3 1.2.2 · Lifecycle 2.11.1 (зокрема lifecycle-viewmodel-navigation3) · Hilt 2.61 · androidx.hilt 1.4.0 (hilt-work, hilt-compiler, hilt-lifecycle-viewmodel-compose) · Ktor 3.6.2 · kotlinx-serialization 1.13.0 · Room 3.0.3 (`androidx.room3`) · sqlite-bundled 2.7.1 · DataStore 1.3.0 · WorkManager 2.12.0 · coroutines 1.11.0 · Turbine 1.2.1

Каркас із цими версіями збирається і запускається на телефоні: Hilt (з виправленням у `neo.hilt`), `NavDisplay` з обома декораторами, Glance, WorkManager з `HiltWorkerFactory`, Ktor, DataStore. Room 3 і плагін `neo.room` ще не пробували.

## Типові помилки

| Помилка | Як правильно |
|---|---|
| `features:a` залежить від `features:b` | Спільне винеси в `core`, перехід зроби через `app` |
| Новий клас одразу в `core` «на майбутнє» | Залиш у функції, перенеси при другому використанні |
| Версія прописана в `build.gradle.kts` | Тільки каталог версій |
| Спільна база на всі функції | У кожної функції свій файл бази |
| Публічний клас у функції | `internal`, крім маршруту, entry-функції і типів її параметрів |
| Реєстрація робіт чи каналів прямо в `NeoApplication` | `AppStartTask` функції |
| `NavDisplay` без декоратора ViewModel | `rememberViewModelStoreNavEntryDecorator()` |
| `onBack`, що знімає екран безумовно | `popTo(stack, route)` для стрілки, `popTop(stack)` для системної «назад»: `NavDisplay` падає на порожньому стеку |
