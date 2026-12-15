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
        // Read once before provideContent: the widget never flashes "loading" over known data.
        val initial = repository.observeSchedule().first()

        provideContent {
            // Keep observing: update() does not restart a live session, so a single read goes stale.
            val schedule by repository.observeSchedule().collectAsState(initial)
            // Time is state too. On a live session update() re-runs nothing whose inputs did not change,
            // so a plain Instant.now() here would keep the old status after a boundary.
            val now by produceState(clock.instant(), schedule) {
                while (true) {
                    val next = schedule?.nextChangeAfter(value) ?: break
                    delay(Duration.between(clock.instant(), next).toMillis().coerceAtLeast(0) + 1)
                    value = clock.instant()
                }
            }
            GlanceTheme { PowerWidgetContent(schedule, now) }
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
}
```

Поведінку живої сесії (час як стан) взято з вихідного коду Glance і ще не перевірено на телефоні. Перший віджет перевір так: онови дані, і менш ніж за 45 секунд до межі подивись, чи статус перемкнувся.

Composable вмісту (`PowerWidgetContent`) — окрема функція поза класом. Статус рахують ті самі чисті функції з `model/`, що й на екрані.

**Не перейменовуй і не переміщуй клас Receiver після того, як версія з ним потрапила на телефон: уже розміщені віджети зникнуть.**

## Дані

- У `provideGlance` немає мережі й довгої роботи. Після `provideContent` сесія живе близько 45 секунд.
- Стан Glance (`updateAppWidgetState`) — лише для налаштувань конкретного екземпляра віджета. Після запису завжди викликай `update()`: сам запис нічого не перемальовує.

## Хто оновлює віджет

Усі шляхи ведуть в одне місце: `PowerSurfaces.sync()` викликає `PowerWidget().updateAll(context)` і переставляє alarm.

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
    },
)
```

- `Chronometer` показує `ХХ:СС`, а від години — `Г:ХХ:СС`. Він збивається після перезавантаження до наступного оновлення і не зупиняється на нулі. Тому поруч завжди є абсолютний час і alarm на межу.
- `GlanceTheme` не діє всередині XML-розмітки: колір тексту там бери із системного атрибута (`?android:attr/textColorPrimary`).
- Якщо наступна межа невідома, покажи статус без відліку.

## Обмеження розмітки

- Тільки composable з `androidx.glance.*`. `Text`, `Row`, `Column` з `androidx.compose.*` у віджеті не працюють — перевіряй імпорти.
- Не більше 10 дочірніх елементів у `Row` чи `Column`: решта мовчки зникає. Групуй у вкладені контейнери.
- Немає Canvas, анімацій, жестів, власних шрифтів.
- Картинки — ресурси або вектор. Великі bitmap на Android 17 кидають виняток.

## Вигляд

- Рамку дає `NeoWidgetScaffold` з `core:widget`: `GlanceTheme`, фон `GlanceTheme.colors.widgetBackground`, кут `android.R.dimen.system_app_widget_background_radius`, внутрішній відступ. Зовнішніх відступів немає: вміст займає всю клітинку.
- Стани «немає даних» і «помилка» — `WidgetMessage` з `core:widget`.
- Кольори тільки з теми.
- Як One UI малює кути, стоси й прозорість, у документації не описано. Кожен новий віджет перевіряється на самому телефоні.

## Натискання

- Відкрити екран функції — `actionStartActivity` з адресою `neo://power`, див. structuring-neo-modules.
- Дія без відкриття (оновити) — `actionRunCallback<T>()`, коротка, з `update()` наприкінці.
- Не запускай Activity з callback: система це блокує.

## Порожньо і помилки

- Власні стани в розмітці: «Обери групу в NeO», «Немає даних». Порожній стан каже, що зробити.
- Останні відомі дані кращі за «завантаження».
- Перевизнач `onCompositionError`: запиши помилку в лог і покажи статичну розмітку з текстом «Відкрий NeO». Інакше власник бачить «Can't show content».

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
| Статус не перемкнувся на межі | Час узято як `Instant.now()`, а не як стан; або alarm не переставлено |
| Блимає | One-time робота з `onUpdate` чи `provideGlance` |
| Зникла частина елементів | Понад 10 дітей у контейнері |
| Сірий після зупинки додатка | Стартова задача не викликала `sync()` |

Стан віджетів на телефоні: `adb shell dumpsys appwidget`.
