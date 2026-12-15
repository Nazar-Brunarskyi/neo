---
name: building-compose-screens
description: Use when writing or changing a Jetpack Compose screen, composable, ViewModel or UiState in NeO, handling UI events, side effects, previews, theming or strings, or when a screen recomposes too often, loses state on rotation, shows stale data, or does not change when the clock passes a deadline.
---

# Екрани на Compose в NeO

Стан іде вниз, події — вгору. ViewModel віддає один `StateFlow<XUiState>` з уже готовими для показу значеннями, екран його тільки малює.

## Зразок

```kotlin
internal sealed interface PowerUiState {
    data object Loading : PowerUiState
    data object NoGroup : PowerUiState                                   // the owner has not chosen a group
    data class NoData(val isRefreshing: Boolean) : PowerUiState          // group chosen, nothing loaded yet
    data class Content(
        val powerIsOn: Boolean,
        val nextChangeAt: String?,      // formatted "14:00"; null when no change is known
        val isRefreshing: Boolean,
        val refreshFailed: Boolean,     // cached data stays on screen, this only adds a note
    ) : PowerUiState
}

@HiltViewModel
internal class PowerViewModel @Inject constructor(
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces,
    private val clock: Clock,
) : ViewModel() {
    private data class Refresh(val inProgress: Boolean = false, val failed: Boolean = false)

    private val refresh = MutableStateFlow(Refresh())
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(clock.zone)

    // State that depends on the clock: emit now, then again each time a boundary passes.
    private val now: Flow<Instant> = repository.observeSchedule().transformLatest { schedule ->
        while (true) {
            val current = clock.instant()
            emit(current)
            val next = schedule?.nextChangeAfter(current) ?: break
            delay(Duration.between(current, next).toMillis() + 1)
        }
    }

    val uiState: StateFlow<PowerUiState> =
        combine(repository.group, repository.observeSchedule(), now, refresh, ::toUiState)
            .onStart { refresh() }   // runs on first open and on return after more than 5 s away
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PowerUiState.Loading)

    fun refresh() {
        if (refresh.value.inProgress) return
        viewModelScope.launch {
            refresh.value = Refresh(inProgress = true)
            val result = repository.refresh()
            refresh.value = Refresh(failed = result is RefreshResult.Retryable || result is RefreshResult.Failed)
            surfaces.sync()          // widgets and the alarm must follow what the screen just loaded
        }
    }

    private fun toUiState(group: String?, schedule: Schedule?, now: Instant, refresh: Refresh) = when {
        group == null -> PowerUiState.NoGroup
        schedule == null -> PowerUiState.NoData(refresh.inProgress)
        else -> PowerUiState.Content(
            powerIsOn = schedule.isPowerOnAt(now),
            nextChangeAt = schedule.nextChangeAfter(now)?.let(timeFormat::format),
            isRefreshing = refresh.inProgress,
            refreshFailed = refresh.failed,
        )
    }
}

// Stateful: collects state. Called from the entry function only.
@Composable
internal fun PowerScreen(viewModel: PowerViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PowerScreen(uiState = uiState, onRefresh = viewModel::refresh)
}

// Stateless: previewed and tested.
@Composable
internal fun PowerScreen(
    uiState: PowerUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) { /* Scaffold + when (uiState) { ... } */ }
```

## Стан

- Взаємовиключні стани — `sealed interface`. Поля, що існують одночасно, — `data class`.
- У стані лежать готові для показу значення: булеві прапорці, відформатований час, короткі рядки-елементи списку. Сирі моделі з `Instant` у composable не йдуть.
- «Ще нічого не завантажено» і «даних немає» — різні стани. Порожній кеш не можна показувати як «усе добре».
- Екран показує кеш, навіть якщо оновлення не вдалося: помилка оновлення — це поле в `Content`, а не окремий екран помилки поверх даних.
- Те, що залежить від годинника, рахується у ViewModel з потоку `now` (як у зразку), а не таймером у composable.
- Оновлення за натисканням — прямий виклик `repository.refresh()` у `viewModelScope`, потім `surfaces.sync()`. Після будь-якої зміни даних чи налаштувань функції (наприклад вибору групи) теж викликай `surfaces.sync()`.
- Збирай через `collectAsStateWithLifecycle()`.
- Одноразові події (повідомлення, перехід) — це теж стан: поле `message`, яке екран показує і гасить викликом `messageShown()`. Не `Channel` і не `SharedFlow`.
- Не запускай корутини в `init` ViewModel.
- `rememberSaveable` — стан елемента (розгорнуто, текст у полі). `SavedStateHandle` — id з маршруту. Списки в Bundle не клади.
- Сортування, фільтрація, форматування дат — у ViewModel, не в тілі composable.

## Будова composable

- Екран функції сам малює свій `Scaffold` і верхню панель. `NeoTheme` застосовується один раз в `app`; прев'ю обгортають себе в `NeoTheme` самі.
- ViewModel не передається нижче рівня екрана. Дочірні composable отримують значення і лямбди.
- Порядок параметрів: обов'язкові → `modifier: Modifier = Modifier` → інші необов'язкові → `content`. `modifier` застосовується один раз, до кореневого елемента.
- Події називай `on` + дія: `onRefresh`, `onGroupSelected`.
- Не приймай `MutableState<T>` чи `State<T>` як параметр.
- Передавай потрібні поля, а не цілий стан.

## Ефекти

- `LaunchedEffect`: у ключах усе, що читає блок. Значення, яке не має перезапускати ефект, обгорни в `rememberUpdatedState`.
- `rememberCoroutineScope` — тільки для запуску з обробників натискань.
- Системні запити дозволів (`rememberLauncherForActivityResult`) живуть у stateful-версії екрана.
- Не змінюй стан під час композиції.

## Продуктивність

Strong skipping увімкнено за замовчуванням, тому:

- не обгортай лямбди в `remember` вручну;
- не розставляй `@Stable`, `@Immutable`, `ImmutableList` «про всяк випадок» — тільки після виміру;
- у `LazyColumn` завжди задавай стабільний `key` (не індекс) і `contentType` для різних рядків;
- стан, що змінюється щокадру, читай у лямбда-модифікаторах (`offset { }`, `drawBehind { }`).

## Тема і системні панелі

- Кольори — тільки ролі `MaterialTheme.colorScheme`, без hex у коді екранів.
- `enableEdgeToEdge()` в Activity, відступи — `innerPadding` від `Scaffold` або `WindowInsets.safeDrawing`.
- Кнопка «назад» — `BackHandler`, не `onBackPressed`.

## Тексти

- Весь видимий текст — у `strings.xml`. Мова за замовчуванням — українська, перекладів немає.
- Назви, коментарі й логи в коді — англійською.
- Час показуй 24-годинним (`HH:mm`), зона — з `Clock`.
- Кількості — `pluralStringResource`: українська має форми one / few / many / other.
- ViewModel не тримає `Context`. Він віддає типізований стан, рядок з ресурсів підставляє екран.
- Іконка зі змістом має `contentDescription`, декоративна — `null`.

## Перевірка

- `@PreviewLightDark` для stateless-версії в `NeoTheme`, по одному прев'ю на кожен варіант `UiState`.
- ViewModel тестується з `FakePowerRepository`, фіксованим `Clock` і `runTest`; перевіряється `uiState.value`.

## Типові помилки

| Помилка | Як правильно |
|---|---|
| `collectAsState()` | `collectAsStateWithLifecycle()` |
| ViewModel у дочірньому composable | Значення і лямбди |
| `List<Outage>` з `Instant` у стані екрана | Готові для показу поля |
| Порожній кеш показано як «світло є» | Окремий стан `NoData` |
| `LaunchedEffect(Unit)` зі старою лямбдою всередині | Ключі або `rememberUpdatedState` |
| Текст рядком у коді | `stringResource` |
| `viewModel()` без Hilt | `hiltViewModel()` |
| Екран помилки, коли кеш є | `Content` з позначкою, що оновлення не вдалося |
| Після оновлення з екрана віджет показує старе | `surfaces.sync()` |
