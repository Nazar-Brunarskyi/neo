---
name: building-compose-screens
description: Use when writing or changing a Jetpack Compose screen, composable, ViewModel or UiState in NeO, handling UI events, side effects, previews, theming or strings, or when a screen recomposes too often, loses state on rotation, shows stale data, or does not change when the clock passes a deadline.
---

# Екрани на Compose в NeO

Стан іде вниз, події — вгору. ViewModel віддає один `StateFlow<XUiState>` з уже готовими для показу значеннями, екран його тільки малює.

## Зразок

```kotlin
internal sealed interface PowerUiState {
    data object Loading : PowerUiState                  // the store has not answered yet
    data object NoGroup : PowerUiState                  // the owner has not chosen a group
    data class Content(
        val group: String,
        val kind: PowerKind,            // grey kinds (not loaded, load failed, ...) are kinds, not separate states
        val countdown: Countdown?,      // only for the timed kinds
        val untilTime: String?,         // formatted "16:00", Europe/Kyiv
        val stale: Stale?,              // old data stay on screen, this only adds a note
        val today: DayUi,
        val tomorrow: DayUi,
        val isRefreshing: Boolean,
        // ... untilTomorrow, asOf
    ) : PowerUiState
}

@HiltViewModel
internal class PowerViewModel @Inject constructor(
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces,
    private val clock: Clock,
) : ViewModel() {
    private val refreshing = MutableStateFlow(false)

    // Schedule boundaries sit on :00 and :30, so a tick on every whole minute is enough to switch state on time.
    private val now: Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(MINUTE_MILLIS - clock.millis() % MINUTE_MILLIS + 1)
        }
    }

    val uiState: StateFlow<PowerUiState> =
        combine(repository.observePower(), now, refreshing, ::toUiState)
            .onStart { refresh() }   // runs on first open and on return after more than 5 s away
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PowerUiState.Loading)

    fun refresh() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                repository.refresh()
            } finally {
                refreshing.value = false
            }
            surfaces.sync()          // widgets, the status notification and the alarm must follow what the screen just loaded
        }
    }

    fun selectGroup(group: String) {
        viewModelScope.launch {
            repository.selectGroup(group)
            surfaces.sync()
            refresh()
        }
    }

    private fun toUiState(data: PowerData, now: Instant, isRefreshing: Boolean): PowerUiState {
        val group = data.group ?: return PowerUiState.NoGroup
        val status = powerStatus(data, now)       // pure function of the data and "now", shared with the widget
        // ... Content(group, status.kind, countdown from status.until, day lists, isRefreshing)
    }
}

// Stateful: collects state. Called from the entry function only.
@Composable
internal fun PowerScreen(onBack: () -> Unit, viewModel: PowerViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Picking a group is a state of this screen, not a destination, so Back returns to the section.
    var pickingGroup by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = pickingGroup) { pickingGroup = false }

    if (pickingGroup) {
        GroupPickerScreen(
            selected = (uiState as? PowerUiState.Content)?.group,
            onGroupSelected = { group ->
                viewModel.selectGroup(group)
                pickingGroup = false
            },
            onBack = { pickingGroup = false }
        )
    } else {
        PowerScreen(uiState = uiState, onBack = onBack, onRetry = viewModel::refresh, onPickGroup = { pickingGroup = true } /* ... */)
    }
}

// Stateless: previewed and tested.
@Composable
internal fun PowerScreen(
    uiState: PowerUiState,
    canPinWidget: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPickGroup: () -> Unit,
    onAddWidget: () -> Unit,
    onLockScreenStatusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) { /* Scaffold + when (uiState) { ... } */ }
```

## Стан

- Взаємовиключні стани — `sealed interface`. Поля, що існують одночасно, — `data class`.
- У стані лежать готові для показу значення: булеві прапорці, відформатований час, короткі рядки-елементи списку. Сирі моделі з `Instant` у composable не йдуть.
- «Ще нічого не завантажено» і «даних немає» — різні стани. Порожній кеш не можна показувати як «усе добре».
- Екран показує збережене, навіть якщо оновлення не вдалося: окремого поля помилки оновлення в `Content` немає. Невдале оновлення з наявними даними лишає їх на екрані, можливо з позначкою `stale`. Невдале оновлення, коли нічого не збережено, дає сірий стан `LoadFailed`.
- Те, що залежить від годинника, рахується у ViewModel з потоку `now` (як у зразку: тік на кожну хвилину), а не таймером у composable. «Зараз» береться тільки з `Clock`.
- Підекран, який існує тільки всередині екрана (вибір групи), — стан екрана: `rememberSaveable` + `BackHandler`, а не маршрут `NavDisplay`.
- Оновлення за натисканням — прямий виклик `repository.refresh()` у `viewModelScope`, потім `surfaces.sync()`; повторний виклик, поки триває попередній, ігнорується (`if (refreshing.value) return`). Після будь-якої зміни даних чи налаштувань функції теж викликай `surfaces.sync()`: вибір групи — це запис, `sync()`, потім `refresh()`.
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
- Системні запити дозволів (`rememberLauncherForActivityResult`) живуть у stateful-версії екрана. Дозвіл просять у момент увімкнення перемикача (`POST_NOTIFICATIONS` для відліку на заблокованому екрані): дано — зберігаємо `true`, відмова — перемикач лишається вимкненим.
- Не змінюй стан під час композиції.

## Продуктивність

Strong skipping увімкнено за замовчуванням, тому:

- не обгортай лямбди в `remember` вручну;
- не розставляй `@Stable`, `@Immutable`, `ImmutableList` «про всяк випадок» — тільки після виміру;
- у `LazyColumn` завжди задавай стабільний `key` (не індекс) і `contentType` для різних рядків;
- стан, що змінюється щокадру, читай у лямбда-модифікаторах (`offset { }`, `drawBehind { }`).

## Тема і системні панелі

- Кольори — ролі `MaterialTheme.colorScheme`, без hex у коді екранів. Виняток — кольори станів «світло є / немає / невідомо»: вони фіксовані й однакові для екрана та віджета, беруться з `NeoStateColors` (`core:ui`), де єдине місце з hex.
- Стрілка «назад» верхньої панелі — `NeoBackButton` з `core:ui`.
- `enableEdgeToEdge()` в Activity, відступи — `innerPadding` від `Scaffold` або `WindowInsets.safeDrawing`.
- Кнопка «назад» — `BackHandler`, не `onBackPressed`.

## Тексти

- Весь видимий текст — у `strings.xml`. Мова за замовчуванням — українська, перекладів немає.
- Назви, коментарі й логи в коді — англійською.
- Час показуй 24-годинним (`HH:mm`). Звичайно зона — з `Clock`, але час, який публікує постачальник (межі відключень), показується в його фіксованій зоні `KYIV` (`Europe/Kyiv`), а не в зоні `Clock`: графік той самий, де б не був телефон. «Зараз» і тут тільки з `Clock`.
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
| Порожній кеш показано як «світло є» | Окремий сірий стан (`PowerKind.NotLoaded`, `LoadFailed`, `NoSchedule`) |
| `LaunchedEffect(Unit)` зі старою лямбдою всередині | Ключі або `rememberUpdatedState` |
| Текст рядком у коді | `stringResource` |
| `viewModel()` без Hilt | `hiltViewModel()` |
| Екран помилки, коли кеш є | `Content` з позначкою (`stale`), що дані застаріли |
| Після оновлення з екрана віджет показує старе | `surfaces.sync()` |
