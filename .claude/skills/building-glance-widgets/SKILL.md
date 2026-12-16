---
name: building-glance-widgets
description: Use when adding or changing a home-screen widget in NeO (Jetpack Glance, GlanceAppWidget, app widget provider XML), or when a widget is stuck on loading, shows stale data, flickers, loses items, does not update after a refresh, reboot or app update, or needs a countdown or clock.
---

# Віджети на Glance в NeO

Віджет — пасивне відображення репозиторію функції. Він нічого не завантажує сам: дані приносить worker або екран, а перемальовує віджет `PowerSurfaces.sync()`.

## Зразок

```kotlin
internal class PowerWidget : GlanceAppWidget() {
    // One phone: compose for the actual size, read it with LocalSize.current.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = EntryPointAccessors.fromApplication(context, PowerWidgetEntryPoint::class.java)
        val repository = deps.powerRepository()
        val clock = deps.clock()
        val redrawSignal = deps.redrawSignal()
        // Read once before provideContent: the widget never flashes "loading" over known data.
        val initial = repository.observePower().first()

        provideContent {
            // Keep observing: update() does not restart a live session, so a single read goes stale.
            val data by repository.observePower().collectAsState(initial)
            // update() does not move "now" in a live session, and delay() below stands still while the
            // phone sleeps; sync() bumps this so a boundary alarm after a sleep still restarts the block.
            val tick by redrawSignal.generation.collectAsState()
            // Time is state too: a plain clock.instant() would keep the old status after a boundary.
            // The block sets "now" at its top, so every restart (new data or a tick) reads the clock again.
            val now by produceState(clock.instant(), data, tick) {
                value = clock.instant()
                while (true) {
                    val next = nextRedrawAfter(data, value) ?: break
                    delay(Duration.between(clock.instant(), next).toMillis().coerceAtLeast(0) + 1)
                    value = clock.instant()
                }
            }
            PowerWidgetContent(data, now, clock)   // calls powerStatus(data, now); NeoWidgetScaffold supplies GlanceTheme
        }
    }
}

internal class PowerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PowerWidget()
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PowerWidgetEntryPoint {
    fun powerRepository(): PowerRepository
    fun clock(): Clock
    fun redrawSignal(): PowerRedrawSignal
}

// A @Singleton tick; PowerSurfaces.sync() bumps it before updateAll().
@Singleton
internal class PowerRedrawSignal @Inject constructor() {
    private val state = MutableStateFlow(0)
    val generation: StateFlow<Int> = state.asStateFlow()
    fun bump() { state.update { it + 1 } }
}
```

Чому є `PowerRedrawSignal`: за вихідним кодом Glance 1.2.0 `update()`/`updateAll()` на живій сесії не перекомпоновує те, чиї входи не змінилися, а `delay()` у `produceState` стоїть, поки телефон спить. Без сигналу час-лише зміна (межа графіка) могла б загубитися, доки сесія жива. Тому `sync()` піднімає сигнал перед `updateAll`, а сигнал є ключем `produceState`. Це так збудовано в коді; чи справді віджет перемальовується після справжнього сну, **ще не перевірено на телефоні**. Телефон на USB-кабелі не засинає й не переходить у doze, тож цю перевірку роби на відключеному телефоні або з примусовим idle. Перший віджет перевір так: онови дані, і менш ніж за 45 секунд до межі подивись, чи статус перемкнувся.

Composable вмісту (`PowerWidgetContent`) — окрема функція поза класом. Статус рахують ті самі чисті функції з `model/`, що й на екрані (`powerStatus(data, now)`, `nextRedrawAfter(data, value)`).

**Не перейменовуй і не переміщуй клас Receiver після того, як версія з ним потрапила на телефон: уже розміщені віджети зникнуть.**

## Дані

- У `provideGlance` немає мережі й довгої роботи. Після `provideContent` сесія живе близько 45 секунд.
- Стан Glance (`updateAppWidgetState`) — лише для налаштувань конкретного екземпляра віджета. Після запису завжди викликай `update()`: сам запис нічого не перемальовує.

## Хто оновлює віджет

Усі шляхи ведуть в одне місце: `PowerSurfaces.sync()` викликає `PowerWidget().updateAll(context)`, оновлює сповіщення зі станом (`notifier.sync()`) і переставляє alarm.

| Коли | Хто викликає `sync()` |
|---|---|
| Worker приніс нові дані | `PowerRefreshWorker` |
| Власник оновив дані чи змінив налаштування на екрані | ViewModel |
| Запуск додатка (також після оновлення, перезавантаження, зупинки) | `PowerStartTask` |
| Настала межа в графіку (14:00) | `PowerBoundaryReceiver` за alarm-ом, див. scheduling-background-work |
| Дані змінює інший модуль (наприклад `core:update` для віджета стану) | Стартова задача функції збирає потік цих даних у `@ApplicationScope` і викликає `sync()` на кожну зміну (`HomeStartTask`) |
| Страховка | `updatePeriodMillis="3600000"` у provider XML, без `sync()` |

Оновлення при запуску потрібне, бо після примусової зупинки Android робить віджети сірими, а після оновлення додатка системний сигнал на цьому телефоні ненадійний.

Не став у чергу one-time роботу з `provideGlance` чи `onUpdate`: WorkManager перемикає системний receiver, це знову викликає `onUpdate`, і віджет блимає або зациклюється.

## Час

- Показуй абсолютний час, обчислений у момент малювання зі збереженого графіка: «Вимкнення о 14:00». Запізніле оновлення тоді все одно дає правду.
- Живий відлік — тільки системний `Chronometer` через `AndroidRemoteViews`. Він тікає сам, додаток спить.
- Не оновлюй віджет щохвилини.

```kotlin
AndroidRemoteViews(
    RemoteViews(context.packageName, R.layout.power_widget_countdown).apply {
        setChronometerCountDown(R.id.power_countdown, true)
        setChronometer(R.id.power_countdown, SystemClock.elapsedRealtime() + millisLeft, null, true)
        // Set in code: GlanceTheme does not reach into XML.
        setTextColor(R.id.power_countdown, palette.content.toArgb())
        setTextViewTextSize(R.id.power_countdown, TypedValue.COMPLEX_UNIT_SP, sizeSp.toFloat())
    },
    // Without a size the wrapper frame fills its parent and pushes everything below out of the widget.
    modifier = GlanceModifier.wrapContentSize(),
)
```

- `AndroidRemoteViews` завжди отримує розмір у `modifier`. Glance загортає його в рамку `glance_frame` (`match_parent` на `match_parent`) і змінює її розмір, тільки якщо в модифікаторі є ширина чи висота. Без них рамка в `Column` забирає всю решту висоти, і все, що нижче, зникає (так було у версії 0.3.0: під відліком не було рядка і смужки доби).

- `Chronometer` показує `ХХ:СС`, а від години — `Г:ХХ:СС`. Він збивається після перезавантаження до наступного оновлення і не зупиняється на нулі. Тому поруч завжди є абсолютний час і alarm на межу.
- `GlanceTheme` не діє всередині XML-розмітки. Для статичної розмітки без коду (запасне повідомлення про помилку) колір тексту бери із системного атрибута (`?android:attr/textColorPrimary`).
- Колір і розмір тексту `Chronometer` задаються в коді (`setTextColor`, `setTextViewTextSize`), бо `GlanceTheme` не діє всередині XML; розмітка `power_widget_countdown.xml` не задає ні того, ні іншого.
- Якщо наступна межа невідома, покажи статус без відліку.

## Обмеження розмітки

- Тільки composable з `androidx.glance.*`. `Text`, `Row`, `Column` з `androidx.compose.*` у віджеті не працюють — перевіряй імпорти.
- Не більше 10 дочірніх елементів у `Row` чи `Column`: решта мовчки зникає. Групуй у вкладені контейнери.
- Немає Canvas, анімацій, жестів, власних шрифтів.
- Картинки — ресурси або вектор. Великі bitmap кидають виняток, тому код малює лише малий bitmap з обмеженою шириною (смуга доби: `renderDayStrip`, `MAX_STRIP_WIDTH_PX`) і показує його через `Image(ImageProvider(bitmap))`; перемикач `SHOW_DAY_STRIP` вимикає смугу. Як цей bitmap поводиться на телефоні, **ще не перевірено**.

## Вигляд

- Рамку дає `NeoWidgetScaffold` з `core:widget`: `GlanceTheme`, фон `GlanceTheme.colors.widgetBackground`, кут `android.R.dimen.system_app_widget_background_radius`, внутрішній відступ. Зовнішніх відступів немає: вміст займає всю клітинку.
- Простий стан «немає даних» чи «помилка» — `WidgetMessage` з `core:widget`. Віджет «Світло» його не вживає: його сірі стани («Обери групу», «Завантажую графік…», «Графіка немає») — власна модель `powerWidgetModel(status)` з `WidgetTone` (`On`, `Off`, `Neutral`), а сам збій малювання ловить `onCompositionError`.
- Кольори — з теми, крім кольорів станів із `core:ui` (`NeoStateColors`): їх передають рамці як `NeoWidgetScaffold(background = ColorProvider(palette.background))`, а текст у віджеті бере `palette.content`.
- Розмітку вибирає чиста функція `widgetLayout(width, height, tone)` за `LocalSize.current` (`SizeMode.Exact`): вузький (`isNarrow`, ширина менша за `NARROW_LAYOUT_MAX_WIDTH`) і достатньо високий (`LARGE_LAYOUT_MIN_HEIGHT`) дає квадратну розкладку 2×2, широкий і високий з не сірим станом — велику (з добовою смугою), решта — малу. На вузьких розмірах текст короткий: `squareLine` має тільки час межі. `minResizeWidth` у `power_widget_info.xml` дозволяє стиснути віджет до двох клітинок.
- Як One UI малює кути, стоси й прозорість, у документації не описано. Кожен новий віджет перевіряється на самому телефоні.

## Натискання

- Відкрити екран функції — `actionStartActivity` з адресою `neo://power`, див. structuring-neo-modules.
- Дія без відкриття (оновити) — `actionRunCallback<T>()`, коротка, з `update()` наприкінці.
- Не запускай Activity з callback: система це блокує.

## Порожньо і помилки

- Власні стани в моделі віджета: «Обери групу» + «відкрий NeO», «Завантажую графік…», «Графіка немає». Порожній стан каже, що зробити.
- Останні відомі дані кращі за «завантаження».
- Перевизнач `onCompositionError`: запиши помилку в лог і покажи статичну розмітку (`power_widget_error.xml`) з текстом «Відкрий NeO». Інакше власник бачить «Can't show content».

## Маніфест і provider XML

```xml
<!-- features/power/src/main/AndroidManifest.xml -->
<receiver android:name=".widget.PowerWidgetReceiver" android:exported="false">
    <intent-filter>
        <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
    </intent-filter>
    <meta-data android:name="android.appwidget.provider" android:resource="@xml/power_widget_info" />
</receiver>

<!-- res/xml/power_widget_info.xml -->
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:targetCellWidth="4" android:targetCellHeight="2"
    android:minWidth="250dp" android:minHeight="110dp"
    android:resizeMode="horizontal|vertical"
    android:updatePeriodMillis="3600000"
    android:initialLayout="@layout/glance_default_loading_layout"
    android:previewLayout="@layout/power_widget_preview"
    android:description="@string/power_widget_description"
    android:widgetCategory="home_screen" />
```

Розміри в dp — відправна точка: підбери їх на телефоні. `previewImage` потрібен лише старим Android, тут його немає.

## Якщо віджет поводиться дивно

| Симптом | Причина |
|---|---|
| Застряг на завантаженні | `provideGlance` впав або завис до `provideContent` |
| Дані застарілі | Не викликано `sync()` після запису, або дані прочитано один раз |
| Статус не перемкнувся на межі | Час узято як `Instant.now()`, а не як стан; alarm не переставлено; або `sync()` не підняв `PowerRedrawSignal`, а сесія жива |
| Блимає | One-time робота з `onUpdate` чи `provideGlance` |
| Зникла частина елементів | Понад 10 дітей у контейнері |
| Зникло все, що нижче відліку | `AndroidRemoteViews` без розміру в `modifier`: рамка зайняла всю висоту |
| Сірий після зупинки додатка | Стартова задача не викликала `sync()` |

Стан віджетів на телефоні: `adb shell dumpsys appwidget`.
