---
name: scheduling-background-work
description: Use when adding or changing background work in NeO - WorkManager workers, periodic refresh, alarms at an exact clock time, notifications, or the self-update check and install - or when background work does not run, runs late, is killed on the Samsung phone, or a notification does not appear.
---

# Фонова робота в NeO

Фон ненадійний за задумом системи. Правильність ніколи не залежить від того, що задача чи alarm спрацюють вчасно: стан обчислюється зі збережених даних і поточного часу, а фон лише приносить свіжі дані раніше.

## Що чим робити

| Потреба | Інструмент |
|---|---|
| Регулярно оновлювати дані | Унікальна періодична робота WorkManager, інтервал від 15 хв |
| Власник натиснув «оновити» на екрані | Прямий виклик `repository.refresh()` у ViewModel, без WorkManager |
| Довга дія, яка має пережити закриття екрана | One-time робота, expedited з `RUN_AS_NON_EXPEDITED_WORK_REQUEST`. Завантаження APK до неї не належить: воно йде в `viewModelScope` екрана «Налаштування NeO» (`SettingsViewModel`), бо далі все одно потрібна відповідь власника у вікні Play Protect |
| Дія в точний час (статус змінюється о 14:00) | `AlarmManager.setExactAndAllowWhileIdle` → `BroadcastReceiver` |
| Живий відлік | Системний `Chronometer` у віджеті чи сповіщенні, без пробуджень |
| Foreground service | У NeO не потрібен. Спершу запитай власника |

## Зразок

```kotlin
private const val MAX_RETRIES = 3

/** Pure part of the worker: a network failure is worth a few quick retries, anything else waits for the next run. */
internal fun shouldRetry(result: RefreshResult, runAttemptCount: Int): Boolean =
    result == RefreshResult.Retryable && runAttemptCount < MAX_RETRIES

@HiltWorker
internal class PowerRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val result = repository.refresh()
        // Whatever the result: the "now" mark and the stale-data mark move with time, not with data.
        surfaces.sync()
        return if (shouldRetry(result, runAttemptCount)) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "power-refresh"
        private const val INTERVAL_MINUTES = 15L

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<PowerRefreshWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // UPDATE keeps the original enqueue time, so calling this on every app start does not reset the timer.
            workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

// Everything outside the screen that shows this feature. An interface, so that view-model tests can fake it.
internal interface PowerSurfaces {
    suspend fun sync()
}

internal class DefaultPowerSurfaces @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarm: PowerBoundaryAlarm,
    private val notifier: PowerNotifier,
    private val redrawSignal: PowerRedrawSignal
) : PowerSurfaces {

    override suspend fun sync() {
        // A live session ignores updateAll() for its clock, so it needs the signal; updateAll() is
        // still needed to start a session when none is alive.
        redrawSignal.bump()
        try {
            PowerWidget().updateAll(context)
            notifier.sync()
        } finally {
            // A widget or notification that fails must not also cost the next boundary's alarm.
            alarm.scheduleNext()
        }
    }
}

internal class PowerBoundaryAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val clock: Clock
) {
    suspend fun scheduleNext() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PowerBoundaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = nextRedrawAfter(repository.observePower().first(), clock.instant())
        when {
            next == null -> alarms.cancel(intent)
            alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
            // Late is better than never: the widget computes its state itself, the alarm only speeds up the redraw.
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
        }
    }
}

@AndroidEntryPoint
internal class PowerBoundaryReceiver : BroadcastReceiver() {
    @Inject lateinit var surfaces: PowerSurfaces
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()              // keeps the process alive until the coroutine ends
        scope.launch {
            try { surfaces.sync() } finally { pending.finish() }
        }
    }
}

// Restores the periodic work, the alarm and the widget after every process start.
internal class PowerStartTask @Inject constructor(/* context, repository, notifier, surfaces, @ApplicationScope scope */) : AppStartTask {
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
```

## WorkManager

- Worker тонкий: викликає репозиторій і `surfaces.sync()` після КОЖНОГО результату (час і позначка «дані застаріли» рухаються без нових даних). `Result.retry()` — тільки через чисту функцію `shouldRetry(result, runAttemptCount)` (мережева помилка, до трьох спроб); інакше `Result.success()`. Логіки в ньому немає. Сповіщення стану оновлює не worker напряму, а `surfaces.sync()` через `PowerNotifier`.
- `schedule()` викликає стартова задача функції (`PowerStartTask`) при кожному запуску додатка, див. structuring-neo-modules.
- Політика періодичної роботи — завжди `UPDATE`. `REPLACE` застаріла і скидає таймер; `KEEP` мовчки ігнорує зміни інтервалу чи умов, які приїхали з оновленням додатка.
- Інтервал — це мінімальна пауза, а не час на годиннику.
- `Result.failure()` у періодичній роботі не зупиняє наступні запуски.
- Тест: через чисту функцію (`shouldRetry`), бо в проєкті немає Robolectric, а `TestListenableWorkerBuilder` без нього не працює.

## Точний час

- У маніфесті функції `USE_EXACT_ALARM`: видається автоматично й не відкликається. Обмеження на цей дозвіл накладає лише політика Google Play, а NeO туди не потрапляє.
- Один alarm — на найближчий із моментів: наступна межа графіка, північ за Києвом, мить, коли дані стануть застарілими (`nextRedrawAfter`). Коли він спрацював, `sync()` перемальовує віджети, оновлює сповіщення й ставить наступний.
- `sync()` ставить alarm у `finally`: збій перемальовування віджета чи сповіщення не коштує наступного alarm-а. Перед `updateAll` він піднімає `PowerRedrawSignal`, див. building-glance-widgets.
- Після перезавантаження alarm відновлює `BootReceiver` у `app`: сам він нічого не робить, а лише до 8 с чекає, поки стартові задачі (`NeoApplication.startJob`) завершаться.
- Alarm зникає після перезавантаження, примусової зупинки й оновлення додатка, а межа зсувається, коли змінились дані. Тому `sync()` викликають стартова задача, worker після нових даних і ViewModel після змін з екрана.
- Alarm лише прискорює оновлення. Якщо він запізнився, віджет і екран усе одно показують правду, бо рахують її самі.

## Сповіщення

Функція «Світло» має одне сповіщення: постійне сповіщення зі станом і відліком для Now bar. Сповіщень-попереджень про відключення немає. Сповіщення про нову версію живе в `core:update` (`UpdateNotifier`) і відкриває `neo://settings`.

`PowerNotifier` (`work/PowerNotifier.kt`): канал створює `createChannels()` у стартовій задачі (`PowerStartTask`); показ, оновлення чи зняття сповіщення робить `sync()` з `DefaultPowerSurfaces` за збереженим перемикачем і графіком. Чиста функція `powerNotice(enabled, model)` вирішує, що показати, і дає `null` для сірих станів. Вимоги Live Update: `setRequestPromotedOngoing(true)`, дозвіл `POST_PROMOTED_NOTIFICATIONS` у маніфесті функції, без `RemoteViews` і без `setColorized`, відлік рахує система (`setChronometerCountDown`). За повідомленнями, на Samsung для Now bar потрібна опція розробника «Live notifications for all apps»: на телефоні власника це не перевірено.

Загальні правила сповіщень функції:

- Усе про сповіщення функції живе в `PowerNotifier`: канали, тексти, перевірки, відправка.
- `createChannels()` викликає стартова задача. У worker-і канали не створюються.
- Перед відправкою notifier перевіряє перемикач сповіщень функції (зберігається в її DataStore) і `areNotificationsEnabled()`.
- Дозвіл `POST_NOTIFICATIONS` просить екран у момент, коли власник вмикає перемикач, без окремого пояснення перед запитом. Відмовив — перемикач лишається вимкненим; підказка під карткою з'являється лише коли перемикач увімкнений. Сповіщення про нову версію перемикача не має, тому цей дозвіл уже просить головний екран при відкритті.
- Відправка: `notify("power", id, notification)`. Тег — назва функції, id — стала константа на вид сповіщення: нове замінює старе, а функції не зачіпають одна одну.
- Натискання відкриває екран адресою `neo://power`. Кожен `PendingIntent` — з `FLAG_IMMUTABLE`. Єдиний виняток — статусний `PendingIntent` сесії `PackageInstaller` у `core:update`: система дописує в нього результат, тому він `FLAG_MUTABLE`.
- Відлік у сповіщенні: `setWhen(target)`, `setUsesChronometer(true)`, `setChronometerCountDown(true)`.
- Тексти — зі `strings.xml`.

## Samsung

One UI присипляє додатки, якими не користуються: задачі й alarm-и обмежуються, у «глибокому сні» не працює нічого.

- На телефоні NeO має бути в списку «Never sleeping apps», режим батареї — «Unrestricted». Точні назви пунктів у One UI 9 звір на самому телефоні.
- В «Налаштування NeO» є рядок «Робота у фоні»: він показує тільки стан оптимізації батареї (`PowerManager.isIgnoringBatteryOptimizations()`) і відкриває сторінку додатка в налаштуваннях телефона (`ACTION_APPLICATION_DETAILS_SETTINGS`), де має бути пункт про батарею (точну назву пункту звір на телефоні). Часу останнього завантаження даних (`syncedAt`) він не показує.

## Самооновлення (`core:update`)

1. Перевірка нової версії: при відкритті додатка і періодичною роботою.
2. Є новіша — сповіщення (воно відкриває `neo://settings`) і кнопка «Оновити» в екрані «Налаштування NeO». Завантаження APK іде в `viewModelScope` `SettingsViewModel`. Без натискання власника нічого не встановлюється.
3. Завантаження APK, звірка контрольної суми, сесія `PackageInstaller`.
4. Обробка відповіді системи (`EXTRA_STATUS`):

| Відповідь | Дія |
|---|---|
| `STATUS_PENDING_USER_ACTION` | Показати системне вікно підтвердження з `EXTRA_INTENT` |
| `STATUS_FAILURE_ABORTED`, у `EXTRA_STATUS_MESSAGE` є `INSTALL_FAILED_VERIFICATION_FAILURE` | Вікно Play Protect лишилось без відповіді близько 30 с. Запропонувати повторити |
| Інша помилка | Показати зрозумілий текст і кнопку повтору |
| Відповідь так і не прийшла (системне вікно не відкрилось, бо NeO не на екрані) | Стан «Встановлення…» має кнопку «Спробувати ще раз»: стара сесія скасовується, нова починається. Відповіді чужих сесій ігноруються за `EXTRA_SESSION_ID` |

   Про кожну версію сповіщення показується один раз (`BackgroundUpdateCheck`), а після її встановлення прибирається при запуску.

5. Перший запуск після оновлення визначається порівнянням збереженої версії з поточною, не сигналом `MY_PACKAGE_REPLACED`. Роботи, alarm-и й віджети після оновлення відновлюють стартові задачі функцій — окремого коду для цього не треба.

Перевірка без GitHub: `scripts/local-update-test.sh` (Mac роздає `update.json` і APK через `adb reverse`; HTTP до `127.0.0.1` дозволено тільки в debug-збірці).

## Якщо фон не працює

| Перевірка | Команда |
|---|---|
| Чи є задачі в системі | `adb shell dumpsys jobscheduler \| grep dev.neo` |
| У якій «кошику» додаток | `adb shell am get-standby-bucket dev.neo` |
| Чи стоїть alarm | `adb shell dumpsys alarm \| grep dev.neo` |
| Чому зупинили worker | `WorkInfo.stopReason` у логах |

## Типові помилки

| Помилка | Як правильно |
|---|---|
| `enqueue` без унікального імені | `enqueueUniquePeriodicWork` з `UPDATE` |
| Статус змінюється тільки коли спрацює alarm | Статус рахується при малюванні |
| Після нових даних alarm стоїть на старій межі | `surfaces.sync()` |
| Оновлення віджета щохвилини | `Chronometer` і alarm на межу |
| Корутина в receiver без `goAsync()` | `goAsync()` + `@ApplicationScope` |
| Канал створюється у worker | У стартовій задачі |
| Сповіщення з новим id щоразу | Тег функції і сталий id на вид |
