---
name: writing-data-layer
description: Use when adding or changing a repository, network call (Ktor Client), JSON parsing (kotlinx.serialization), Room database, DAO, entity, migration or DataStore settings in NeO, or when cached data is stale, duplicated or lost after an app update, or a request fails, hangs or crashes on unknown JSON or an unexpected response.
---

# Дані в NeO

Локальне сховище — єдине джерело правди. Читання — це `Flow` з Room або DataStore. Мережа тільки записує в сховище через `refresh()`. Екран і віджет ніколи не читають відповідь мережі напряму.

## Зразок

```kotlin
internal interface PowerRepository {
    fun observePower(): Flow<PowerData>       // group, publications by date, lastCheckedAt, lastOutcome
    suspend fun selectGroup(group: String)
    /** Never throws, except on cancellation. */
    suspend fun refresh(): RefreshResult
}

// Lives in the feature until a second feature loads data; then it moves to core:data.
internal sealed interface RefreshResult {
    data object Updated : RefreshResult     // today's request counted as a successful check
    data object Skipped : RefreshResult     // nothing to refresh yet, e.g. no group chosen
    data object Retryable : RefreshResult   // no network, timeout, 5xx, a body that is not JSON
    data object Failed : RefreshResult      // any other answer that did not count
}

// What one request gave back.
private sealed interface Answer {
    data class Read(val parsed: ParsedSchedule) : Answer
    data object Retryable : Answer
    data object Failed : Answer
}

@Singleton
internal class DefaultPowerRepository @Inject constructor(
    private val api: PowerApi,
    private val store: PowerStore,
    private val clock: Clock
) : PowerRepository {

    // The worker and the screen may refresh at the same moment.
    private val refreshLock = Mutex()

    override fun observePower(): Flow<PowerData> = store.data

    override suspend fun selectGroup(group: String) {
        store.update { it.copy(group = group) }
    }

    override suspend fun refresh(): RefreshResult = refreshLock.withLock {
        if (store.data.first().group == null) return RefreshResult.Skipped
        val today = answer { api.fetchToday() }
        val tomorrow = answer { api.fetchTomorrow() }
        val now = clock.instant()
        var result: RefreshResult = RefreshResult.Skipped
        // One write for both answers, so a reader never sees one of them applied without the other.
        store.update { current ->
            val outcome = apply(current, today, tomorrow, now)   // pure: (data, answers, now) -> (data, result)
            result = outcome.second
            outcome.first
        }
        result
    }

    private suspend fun answer(request: suspend () -> String): Answer = try {
        Answer.Read(parseSchedule(request()))
    } catch (e: IOException) { // no network, includes Ktor timeouts
        Answer.Retryable
    } catch (e: ServerResponseException) { // 5xx
        Answer.Retryable
    } catch (e: ResponseException) { // 3xx, 4xx
        Answer.Failed
    } catch (e: SerializationException) { // 200 but not JSON, e.g. a Wi-Fi login page
        Answer.Retryable
    }
}
```

## Помилки

- `refresh()` ніколи не кидає виняток, крім скасування: worker і ViewModel вирішують за `RefreshResult`. Список `catch` у зразку — той, що реально вживає код: `IOException`, `ServerResponseException` (раніше за `ResponseException`, бо це її підклас), `SerializationException`. Тіло відповіді, яке не є JSON (сторінка входу в Wi-Fi), — `Retryable`: це збій мережі, а не відповідь провайдера. Розбір відповіді має відбуватися всередині цього `try`.
- Лови конкретні типи. Не пиши `catch (e: Exception)` і `runCatching` у suspend-коді: вони ковтають `CancellationException` і ламають скасування.
- «Ще не налаштовано» — це `Skipped`, а не помилка.
- Сирий текст винятку не показується власнику.

## Що вважається успішною перевіркою

Рішення приймає чиста функція `apply(current, todayAnswer, tomorrowAnswer, now)`, тому її тестують без мережі й сховища (`DefaultPowerRepositoryTest`).

| Відповідь на «сьогодні» | Результат |
|---|---|
| Опубліковано, дата — сьогодні, є рядок групи | Успішна перевірка: `lastCheckedAt = now`, `Updated` |
| Порожньо (тексту немає) або дата не сьогоднішня | Успішна перевірка, якщо збереженого графіка на сьогодні немає; якщо він є — це невдала перевірка (`Failed`), збережене лишається |
| Текст є, але рядка з датою немає, або немає рядка групи | `Unreadable`: невдала перевірка (`Failed`), збережене лишається |
| Мережа, 5xx, не JSON | `Retryable` |
| Інша відповідь | `Failed` |

- Дата всередині публікації вирішує, під яким ключем вона збережена, а не адреса, з якої вона прийшла. Публікація на вчора ніколи не стає «сьогоднішньою»; зберігаються тільки сьогодні й завтра, учорашня лишається до наступної доби (межа північі для нічного відключення).
- Старіша публікація не заміняє новішу (за «станом на»); публікація без «станом на» не порівнюється й заміняє.
- Невдала перевірка не рухає `lastCheckedAt`: за ним рахується позначка «дані застаріли». Порожній «успіх» там, де графік на сьогодні вже збережено, не має стирати його.
- Поки сповіщень про зміну графіка немає, `Updated` — `data object`. Коли вони з'являться, `Updated` дістане `changed`: `true`, коли набір відключень, які ще не закінчились, відрізняється від збереженого і це не перше завантаження; минулі відключення, які зникли з відповіді, зміною не вважаються. Інакше власник отримає хибне сповіщення «графік змінився» після першого запуску і щоранку.

Доки нічого не завантажено, `PowerData.lastOutcome` — `null` і `powerStatus` дає сірий стан `NotLoaded`: порожній кеш не видається за «відключень немає».

## Розбір тексту постачальника

`parseSchedule(rawHtml)` у `ScheduleParser.kt`:

- Терпимий до розмітки: розмітка в різні роки різна, текст — ні. Рядок завершують тільки блокові теги (`p`, `br`, `div`, `li`, `tr`, `h1`–`h6`), рядкові (`<b>`) прибираються, пробіли зводяться до одного.
- Суворий до змісту: рядок групи, що не збігся з шаблоном повністю, відкидається цілим і ніколи не читається наполовину; інші групи лишаються.
- Не кидає виняток: невпізнане — це `Empty` / `Unreadable` / група без даних, тобто видимий стан, а не збій.

## Три моделі (для функції з Room)

`power` не має мережевого типу чи entity: розібрані публікації він зберігає в DataStore. Якщо функція тримає дані в Room:

| Шар | Тип |
|---|---|
| Мережа | `NetworkSchedule` (`@Serializable`) |
| База | `ScheduleEntity` (група, `syncedAt`), `OutageEntity` |
| Модель | `Schedule`, `Outage` у `model/` |

Усі `internal`. Перетворення — функції-розширення `asEntity()`, `asModel()`. Екран і віджет бачать тільки модель.

## Ktor

- Один `HttpClient` на весь додаток, його дає `core:data`. Функція свій клієнт не створює.
- `PowerApi` — клас, який приймає `HttpClient`; базова адреса — константа в ньому.
- Рушій OkHttp. Фабрика клієнта приймає `HttpClientEngine`, щоб тест підставив `MockEngine`.
- `Json { ignoreUnknownKeys = true; explicitNulls = false }`: провайдер додасть поле — додаток не впаде.
- `expectSuccess = true`, інакше 404 і 500 вважаються успіхом.
- `HttpTimeout`: connect 10 с, socket 15 с, request 30 с. Без нього немає обмеження на весь запит.
- `HttpRequestRetry` встановлюється перед `HttpTimeout`, щонайбільше 2 повтори. Далі повторює worker.
- Якщо сервер віддає JSON як `text/plain`, зареєструй цей тип: `json(json, contentType = ContentType.Text.Plain)`.
- Логування запитів — тільки в debug-збірці.

## Room 3

- Артефакти `androidx.room3`, генерація через KSP. Функції DAO — `suspend` або повертають `Flow`.
- Драйвер обов'язковий: `Room.databaseBuilder<PowerDatabase>(context, "power.db").setDriver(BundledSQLiteDriver())`.
- Заміна кешованого документа — в одній транзакції (`@Transaction` у DAO), інакше екран побачить порожній проміжний стан.
- До `Flow`-запитів додавай `distinctUntilChanged()`.
- Час зберігай як `Long` (epoch millis), без конвертерів. Якщо конвертер усе ж потрібен: у Room 3 анотація називається `@ColumnTypeConverter`.
- Імена колонок не збігаються зі словами SQL: `group_id`, не `group`.
- Експорт схеми увімкнено, файли схем лежать у репозиторії.

**Міграції.** NeO оновлюється поверх наявних даних, тому зміна схеми без міграції ламає додаток у власника.

| Що в таблиці | Що робити при зміні схеми |
|---|---|
| Кеш, який можна завантажити знову | `fallbackToDestructiveMigration(dropAllTables = true)` |
| Те, що власник ввів сам | `@AutoMigration` і тест міграції. Знищувати не можна |

## DataStore

- Preferences DataStore — кілька простих значень функції (обрана група, перемикач сповіщень) і невеликий документ, який замінюється цілим (публікації на два дні: `PowerStore` пише кожну як JSON-рядок під ключем `publication_<дата>`). Те, що росте чи запитується частинами, — у Room.
- Сховище створюється з обробником пошкодження: `preferencesDataStore(name = "power_settings", corruptionHandler = powerSettingsCorruptionHandler())` (у ньому `ReplaceFileCorruptionHandler { emptyPreferences() }`, `data/PowerStore.kt`). Без нього пошкоджений файл робить кожен наступний запис невдалим назавжди, і вибрана група та оновлення пропадають, доки не стерти дані додатка.
- `PowerStore.update { }` — один атомарний цикл «прочитати, змінити, записати» (`edit`), щоб читач ніколи не бачив половину змін.
- Клас налаштувань приймає `DataStore<Preferences>` у конструкторі й ловить `IOException` і на читанні (`data.catch { emit(emptyPreferences()) }`), і на записі: пошкоджений файл означає «нічого не збережено», а не падіння при кожному запуску. Так його можна тестувати на JVM зі справжнім сховищем у тимчасовій папці (зразок — `DataStoreUpdateSettings` і його тест у `core:update`).
- `DataStore<Preferences>` не віддавай через Hilt напряму: у двох функцій цей тип зіткнеться. Створюй сховище фабрикою `powerStore(context)` (`data/PowerStore.kt`), яку викликає провайдер `provideStore` у `PowerModule` (`@Singleton`) — так на файл буде рівно один екземпляр.
- Читання — `Flow`, запис — `edit { }`. Ніякого `runBlocking`.
- Списки, що ростуть, і все, що треба шукати чи оновлювати частинами, — у Room.

## Потоки і час

- Room, Ktor і DataStore вже безпечні для головного потоку: не обгортай їх у `withContext(Dispatchers.IO)`.
- Блокуючий або важкий код обгортай диспетчером, який прийшов через ін'єкцію.
- `GlobalScope` не використовується.
- Час у моделі — `java.time.Instant`.
- Час з offset (`2026-12-15T14:00:00+02:00`) розбирай через `OffsetDateTime.parse(...).toInstant()`. Якщо провайдер дає час без offset (як Львівобленерго: «16:00», хвилини від початку доби), задавай зону явно — `KYIV = ZoneId.of("Europe/Kyiv")` у `model/Schedule.kt`, не покладайся на зону телефона.
- «Зараз» усюди — у репозиторії, ViewModel, віджеті, alarm-і — приходить через ін'єкцію `Clock`, щоб тест міг підставити свій час.

## Тести

- ViewModel тестується з `FakePowerRepository` (чи `InMemoryPowerStore`), worker — через чисту функцію `shouldRetry`.
- Репозиторій — з `MockEngine` і сховищем у пам'яті (`InMemoryPowerStore`); справжній DataStore — на JVM у тимчасовій папці (`DataStorePowerStoreTest`). Якщо є Room: `Room.inMemoryDatabaseBuilder<PowerDatabase>().setDriver(BundledSQLiteDriver())`.
- `runTest`, для потоків — Turbine.
- Для рішення «чи це успішна перевірка» потрібні тести: опубліковано, порожньо, нечитабельно, збій; порожньо чи нечитабельно при збереженому сьогоднішньому графіку; старіша публікація проти новішої; вчорашня публікація. Якщо з'явиться `changed` — ще й: перше завантаження, ті самі дані, зникло минуле відключення, з'явилось нове.

## Типові помилки

| Помилка | Як правильно |
|---|---|
| Екран показує відповідь мережі | Мережа пише у сховище, екран читає сховище |
| `catch (e: Exception)` | Конкретні типи винятків |
| `refresh()` кидає виняток на неочікувану відповідь | Повертає `Failed` |
| Новий `HttpClient` у функції | Клієнт з `core:data` |
| Дані, що ростуть чи запитуються частинами, у DataStore | Room. Невеликий документ, який замінюється цілим (публікації на два дні), може лежати в DataStore як JSON |
| DataStore без обробника пошкодження | `ReplaceFileCorruptionHandler { emptyPreferences() }` |
| Порожня відповідь затирає збережений графік | Порожня відповідь при збереженому сьогоднішньому — невдала перевірка, збережене лишається |
| Рядок графіка прочитано наполовину | Рядок, що не збігся повністю, відкидається цілим |
| `fallbackToDestructiveMigration` для даних власника | `@AutoMigration` |
| `Instant.now()` | `Clock` через ін'єкцію |
| `changed = true` при першому завантаженні (коли `changed` з'явиться) | Порівнюй лише незавершені відключення, перше завантаження — не зміна |
