---
name: writing-data-layer
description: Use when adding or changing a repository, network call (Ktor Client), JSON parsing (kotlinx.serialization), Room database, DAO, entity, migration or DataStore settings in NeO, or when cached data is stale, duplicated or lost after an app update, or a request fails, hangs or crashes on unknown JSON or an unexpected response.
---

# Дані в NeO

Локальне сховище — єдине джерело правди. Читання — це `Flow` з Room або DataStore. Мережа тільки записує в сховище через `refresh()`. Екран і віджет ніколи не читають відповідь мережі напряму.

## Зразок

```kotlin
internal interface PowerRepository {
    val group: Flow<String?>                  // null: the owner has not chosen a group yet
    fun observeSchedule(): Flow<Schedule?>    // null: nothing loaded yet for the chosen group
    suspend fun selectGroup(group: String)
    suspend fun refresh(): RefreshResult
}

// Lives in core:data, shared by all features. Not created yet: add it with the first feature that loads data.
sealed interface RefreshResult {
    data class Updated(val changed: Boolean) : RefreshResult
    data object Skipped : RefreshResult     // nothing to refresh yet, e.g. no group chosen
    data object Retryable : RefreshResult   // no network, timeout, 5xx
    data object Failed : RefreshResult      // any other response: retrying will not help
}

internal class DefaultPowerRepository @Inject constructor(
    private val api: PowerApi,
    private val dao: OutageDao,
    private val settings: PowerSettings,
    private val clock: Clock,
) : PowerRepository {

    override val group: Flow<String?> = settings.group

    override fun observeSchedule(): Flow<Schedule?> =
        settings.group.flatMapLatest { group ->
            if (group == null) flowOf(null) else dao.observe(group).map { it?.asModel() }
        }.distinctUntilChanged()

    override suspend fun selectGroup(group: String) {
        settings.setGroup(group)
        dao.deleteOtherGroups(group)
    }

    override suspend fun refresh(): RefreshResult {
        val group = settings.group.first() ?: return RefreshResult.Skipped
        return try {
            val fresh = api.fetchSchedule(group).outages.map { it.asEntity(group) }   // parses times
            RefreshResult.Updated(changed = dao.replaceAll(group, fresh, clock.millis()))
        } catch (e: IOException) {                    // no network, includes Ktor timeouts
            RefreshResult.Retryable
        } catch (e: ServerResponseException) {        // 5xx
            RefreshResult.Retryable
        } catch (e: ResponseException) {              // 3xx, 4xx
            RefreshResult.Failed
        } catch (e: NoTransformationFoundException) { // 200 but not JSON, e.g. a Wi-Fi login page
            RefreshResult.Failed
        } catch (e: ContentConvertException) {        // body did not match the DTO
            RefreshResult.Failed
        } catch (e: DateTimeParseException) {         // a time in the body is malformed
            RefreshResult.Failed
        }
    }
}
```

## Помилки

- `refresh()` ніколи не кидає виняток, крім скасування: worker і ViewModel вирішують за `RefreshResult`. Список `catch` у зразку — мінімальний; розбір відповіді має відбуватися всередині цього `try`.
- Лови конкретні типи. Не пиши `catch (e: Exception)` і `runCatching` у suspend-коді: вони ковтають `CancellationException` і ламають скасування.
- «Ще не налаштовано» — це `Skipped`, а не помилка.
- Сирий текст винятку не показується власнику.

## Що означає `changed`

`dao.replaceAll(group, fresh, nowMillis)` в одній транзакції замінює рядки групи, записує час завантаження (`syncedAt`) і повертає `changed`.

`changed` дорівнює `true`, коли набір відключень, які ще не закінчились, відрізняється від збереженого і це не перше завантаження для групи. Минулі відключення, які зникли з відповіді, зміною не вважаються. Інакше власник отримає хибне сповіщення «графік змінився» після першого запуску і щоранку.

`Schedule` містить `syncedAt`. Доки нічого не завантажено, `observeSchedule()` віддає `null`: порожній кеш не видається за «відключень немає».

## Три моделі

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

- Preferences DataStore — кілька простих значень функції (обрана група, перемикач сповіщень).
- Клас налаштувань приймає `DataStore<Preferences>` у конструкторі й ловить `IOException` і на читанні (`data.catch { emit(emptyPreferences()) }`), і на записі: пошкоджений файл означає «нічого не збережено», а не падіння при кожному запуску. Так його можна тестувати на JVM зі справжнім сховищем у тимчасовій папці (зразок — `DataStoreUpdateSettings` і його тест у `core:update`).
- `DataStore<Preferences>` не віддавай через Hilt напряму: у двох функцій цей тип зіткнеться. Створюй сховище всередині провайдера `PowerSettings` (singleton) — так на файл буде рівно один екземпляр.
- Читання — `Flow`, запис — `edit { }`. Ніякого `runBlocking`.
- Списки, графіки і все, що треба шукати чи оновлювати частинами, — у Room.

## Потоки і час

- Room, Ktor і DataStore вже безпечні для головного потоку: не обгортай їх у `withContext(Dispatchers.IO)`.
- Блокуючий або важкий код обгортай диспетчером, який прийшов через ін'єкцію.
- `GlobalScope` не використовується.
- Час у моделі — `java.time.Instant`.
- Час з offset (`2026-12-15T14:00:00+02:00`) розбирай через `OffsetDateTime.parse(...).toInstant()`. Якщо провайдер дає час без offset, задавай зону явно (`ZoneId.of("Europe/Kyiv")`), не покладайся на зону телефона.
- «Зараз» усюди — у репозиторії, ViewModel, віджеті, alarm-і — приходить через ін'єкцію `Clock`, щоб тест міг підставити свій час.

## Тести

- ViewModel і worker тестуються з `FakePowerRepository`.
- Репозиторій — з `MockEngine` і базою в пам'яті: `Room.inMemoryDatabaseBuilder<PowerDatabase>().setDriver(BundledSQLiteDriver())`.
- `runTest`, для потоків — Turbine.
- Для `changed` потрібні тести: перше завантаження, ті самі дані, зникло минуле відключення, з'явилось нове.

## Типові помилки

| Помилка | Як правильно |
|---|---|
| Екран показує відповідь мережі | Мережа пише в Room, екран читає Room |
| `catch (e: Exception)` | Конкретні типи винятків |
| `refresh()` кидає виняток на неочікувану відповідь | Повертає `Failed` |
| Новий `HttpClient` у функції | Клієнт з `core:data` |
| Графік у DataStore | Room |
| `fallbackToDestructiveMigration` для даних власника | `@AutoMigration` |
| `Instant.now()` | `Clock` через ін'єкцію |
| `changed = true` при першому завантаженні | Порівнюй лише незавершені відключення, перше завантаження — не зміна |
