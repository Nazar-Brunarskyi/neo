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
| Довга дія, яка має пережити закриття екрана | One-time робота, expedited з `RUN_AS_NON_EXPEDITED_WORK_REQUEST`. Завантаження APK до неї не належить: воно йде в `viewModelScope` головного екрана, бо далі все одно потрібна відповідь власника у вікні Play Protect |
| Дія в точний час (статус змінюється о 14:00) | `AlarmManager.setExactAndAllowWhileIdle` → `BroadcastReceiver` |
| Живий відлік | Системний `Chronometer` у віджеті чи сповіщенні, без пробуджень |
| Foreground service | У NeO не потрібен. Спершу запитай власника |

## Зразок

```kotlin
@HiltWorker
internal class PowerRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: PowerRepository,
    private val surfaces: PowerSurfaces,
    private val notifier: PowerNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (val result = repository.refresh()) {
        is RefreshResult.Updated -> {
            surfaces.sync()
            if (result.changed) notifier.scheduleChanged()
            Result.success()
        }
        RefreshResult.Skipped -> Result.success()
        RefreshResult.Retryable -> if (runAttemptCount < 3) Result.retry() else Result.failure()
        RefreshResult.Failed -> Result.failure()
    }

    companion object {
        private const val NAME = "power-refresh"

        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<PowerRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build()
            // UPDATE keeps the original enqueue time, so calling this on every app start does not
            // reset the timer, and a changed interval shipped in an app update takes effect.
            workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

// Everything outside the screen that shows this feature. Call after any change of data or settings.
internal class PowerSurfaces @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarm: PowerBoundaryAlarm,
) {
    suspend fun sync() {
        PowerWidget().updateAll(context)
        alarm.scheduleNext()
    }
}

internal class PowerBoundaryAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PowerRepository,
    private val clock: Clock,
) {
    suspend fun scheduleNext() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, PowerBoundaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = repository.observeSchedule().first()?.nextChangeAfter(clock.instant())
        when {
            next == null -> alarms.cancel(intent)
            alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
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
```

## WorkManager

- Worker тонкий: викликає репозиторій, `surfaces.sync()` і notifier. Логіки в ньому немає.
- `schedule()` викликає стартова задача функції (`PowerStartTask`) при кожному запуску додатка, див. structuring-neo-modules.
- Політика періодичної роботи — завжди `UPDATE`. `REPLACE` застаріла і скидає таймер; `KEEP` мовчки ігнорує зміни інтервалу чи умов, які приїхали з оновленням додатка.
- Інтервал — це мінімальна пауза, а не час на годиннику.
- `Result.failure()` у періодичній роботі не зупиняє наступні запуски.
- Тест: `TestListenableWorkerBuilder` з `FakePowerRepository`.

## Точний час

- У маніфесті функції `USE_EXACT_ALARM`: видається автоматично й не відкликається. Обмеження на цей дозвіл накладає лише політика Google Play, а NeO туди не потрапляє.
- Один alarm — на найближчу межу. Коли він спрацював, `sync()` перемальовує віджети й ставить наступний.
- Alarm зникає після перезавантаження, примусової зупинки й оновлення додатка, а межа зсувається, коли змінились дані. Тому `sync()` викликають стартова задача, worker після нових даних і ViewModel після змін з екрана.
- Alarm лише прискорює оновлення. Якщо він запізнився, віджет і екран усе одно показують правду, бо рахують її самі.

## Сповіщення

- Усе про сповіщення функції живе в `PowerNotifier`: канали, тексти, перевірки, відправка.
- `createChannels()` викликає стартова задача. У worker-і канали не створюються.
- Перед відправкою notifier перевіряє перемикач сповіщень функції (зберігається в її DataStore) і `areNotificationsEnabled()`.
- Дозвіл `POST_NOTIFICATIONS` просить екран у момент, коли власник вмикає перемикач, з одним реченням навіщо. Відмовив — перемикач лишається вимкненим. Сповіщення про нову версію перемикача не має, тому цей дозвіл уже просить головний екран при відкритті.
- Відправка: `notify("power", id, notification)`. Тег — назва функції, id — стала константа на вид сповіщення: нове замінює старе, а функції не зачіпають одна одну.
- Натискання відкриває екран адресою `neo://power`. Кожен `PendingIntent` — з `FLAG_IMMUTABLE`. Єдиний виняток — статусний `PendingIntent` сесії `PackageInstaller` у `core:update`: система дописує в нього результат, тому він `FLAG_MUTABLE`.
- Відлік у сповіщенні: `setWhen(target)`, `setUsesChronometer(true)`, `setChronometerCountDown(true)`.
- Тексти — зі `strings.xml`.

## Samsung

One UI присипляє додатки, якими не користуються: задачі й alarm-и обмежуються, у «глибокому сні» не працює нічого.

- На телефоні NeO має бути в списку «Never sleeping apps», режим батареї — «Unrestricted». Точні назви пунктів у One UI 9 звір на самому телефоні.
- В екрані налаштувань NeO є рядок стану фону: `PowerManager.isIgnoringBatteryOptimizations()` і час останнього успішного завантаження даних (`syncedAt`) кожної функції. Так власник бачить, що систему придушено.

## Самооновлення (`core:update`)

1. Перевірка нової версії: при відкритті додатка і періодичною роботою.
2. Є новіша — сповіщення і кнопка «Оновити» в додатку. Без натискання власника нічого не встановлюється.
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
