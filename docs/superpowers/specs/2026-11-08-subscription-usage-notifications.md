# Уведомления об окончании трафика и срока подписки

Реализовано в ноябре 2026 года; ниже — исходная спецификация. С тех пор уведомления по умолчанию включены только у новой
установки, см. [описание сборки](2026-12-08-current-build.md).

## Что есть сейчас

Панель подписки (3x-ui, Marzban, Remnawave, …) отдаёт данные аккаунта в заголовках ответа на URL
подписки. Их разбирает `handler/SubscriptionInfoParser.kt` в `dto/entities/SubscriptionUsageInfo`:

- `used` — потрачено байт (`upload + download`);
- `total` — квота в байтах, `0` означает безлимит;
- `expire` — секунды Unix, `0` означает «бессрочно».

Результат сохраняется в `SubscriptionItem.usageInfo` в `AngConfigManager.updateConfigViaSub()` —
то есть только при обновлении подписки. Дальше `MainViewModel.setupGroupTab()` раздаёт его в
`GroupMapItem.usageInfo`, а карточка (`MainSubscriptionInfo.kt`) считает `trafficFraction` и
`expired`. Никаких уведомлений сейчас нет: пользователь видит проблему, только открыв приложение.

## Решение

Уведомление ставится там же, где и обновляется `usageInfo` — в `updateConfigViaSub()`, сразу после
`MmkvManager.encodeSubscription(...)`. Это единственная точка, где данные панели становятся свежими,
и она уже работает во всех путях обновления (автообновление по WorkManager, ручное обновление из
списка подписок, обновление из карточки на главном экране).

### Пороги и виды уведомлений

| Триггер | Условие | Текст |
| --- | --- | --- |
| трафик почти кончился | `total > 0` и `used / total >= 0.90` | «Трафик подписки X почти закончился: осталось R» |
| трафик исчерпан | `total > 0` и `used >= total` | «Трафик подписки X закончился» |
| срок истекает | `expire > 0` и до `expire` осталось ≤ 3 суток | «Срок подписки X истекает D» |
| срок истёк | `expire > 0` и `expire <= now` | «Срок подписки X истёк» |

`0` в `total`/`expire` означает «без лимита/бессрочно» и никогда не порождает уведомления.

### Подавление повторов

Одно и то же состояние не повторяется при каждом автообновлении (раз в сутки при 1440 мин,
но пользователь может выставить и меньше):

- состояние подписки — тройка флагов «трафик почти кончился», «трафик исчерпан», «срок истекает
  или истёк»;
- уведомление отправляется только для флага, который поднялся **сейчас**, а не был поднят при
  прошлой проверке;
- проверенное состояние хранится в `SettingsManager` под ключом с GUID подписки, поэтому оно
  переживает перезапуск процесса и не зависит от порядка обновлений;
- `used` сбрасывается панелью при новом периоде — флаг сам опускается и следующий цикл снова
  сможет уведомить.

### Что остаётся пользователю

Два независимых переключателя, оба выключены по умолчанию (уведомление — это выход из приложения
наружу, навязывать его нельзя):

- `PREF_SUBSCRIPTION_TRAFFIC_NOTIFICATION` — «Заканчивается трафик»;
- `PREF_SUBSCRIPTION_EXPIRY_NOTIFICATION` — «Истекает срок подписки».

Оба доступны в диалоге обновления подписок (`SubSettingActivity`, кнопка с иконкой
`ic_restore_24dp`) под уже существующими переключателями, в той же `SettingsSwitchItem`.

### Канал и права

- Отдельный канал `SUBSCRIPTION_ALERT` (`subscription_alert_channel`, id 14) с `IMPORTANCE_DEFAULT`:
  это важное событие, а не тихий отчёт о прогрессе, поэтому в отличие от канала
  `SUBSCRIPTION_UPDATE` он звучит.
- Уведомление показывает канал `SUBSCRIPTION_UPDATE` во время обновления. Перед показом алерта
  основной нотификации `NotificationChannel` для канала `SUBSCRIPTION_ALERT` создаёт
  `NotificationHelper.ensureNotificationChannel`.
- Начиная с Android 13 `POST_NOTIFICATIONS` — runtime-разрешение (уже объявлено в манифесте и
  запрашивается главным экраном при включении VPN). Если разрешения нет, `notify()` ничего не
  покажет: не запрашивать его из фонового воркера и не логировать как ошибку, только `LogUtil.w`.

## Слои и файлы

### Ядро — `handler/SubscriptionUsageAlerts.kt`

Чистые функции + тонкая оболочка для показа. Всё, что решает, проверяется JVM-тестом без Android.

```kotlin
enum class SubscriptionUsageAlertKind { TRAFFIC_ALERT, TRAFFIC_DEPLETED, EXPIRY_SOON, EXPIRED }

data class SubscriptionUsageAlertState(
    val trafficAlert: Boolean = false,
    val trafficDepleted: Boolean = false,
    val expiryAlert: Boolean = false,
)
```

- `fun evaluate(info: SubscriptionUsageInfo, nowMillis: Long): Set<SubscriptionUsageAlertKind>` —
  какие уведомления положены подписке при текущем состоянии; пусто, если данных нет;
- `fun toState(kinds: Set<...>) -> SubscriptionUsageAlertState`;
- `fun newKinds(previous: SubscriptionUsageAlertState, next: SubscriptionUsageAlertState) -> Set<...>`
  — только перешедшие из `false` в `true`;
- `fun thresholdDigits(remaining: Long, total: Long): Long` — не нужен, пишется форматирование
  прямо в тексте ресурса (`%1$s` для названия, `%2$s` для остатка);
- константы: `TRAFFIC_ALERT_FRACTION = 0.90`, `EXPIRY_SOON_DAYS = 3`, `EXPIRY_SOON_MILLIS`.

Порог «почти закончился» совпадает с `SubscriptionInfoUiModel.TRAFFIC_WARNING_FRACTION` на карточке:
расхождение в цифрах между карточкой и уведомлением читается как баг.

### Состояние — `SettingsManager`

- `fun readSubscriptionUsageAlertState(subId: String): SubscriptionUsageAlertState`
- `fun writeSubscriptionUsageAlertState(subId: String, state: SubscriptionUsageAlertState)`

Ключ: `PREF_SUBSCRIPTION_USAGE_ALERT_PREFIX + subId`, значение — строка `"1"/"0"` для трёх флагов
через запятую. Разбирать через `decodeSettingsString`, писать через `encodeSettings(key, value)`.
Никаких новых зависимостей.

### Показ — `NotificationHelper` / `NotificationManager`-путь

Показ делает сама `SubscriptionUsageAlerts` (`object`), а не `handler/NotificationManager` (тот объект
живёт вокруг foreground-сервиса и его `mBuilder`, `getService()` вернёт null в воркере):

```kotlin
fun notifyAlerts(
    context: Context,
    subRemarks: String,
    kinds: Set<SubscriptionUsageAlertKind>,
    info: SubscriptionUsageInfo,
    nowMillis: Long,
)
```

Тексты — через `AppLocaleManager.localizedContext(context).getString(...)`, иначе фон-воркер возьмёт
язык устройства, а не выбранный в приложении. Остаток трафика — `Long.toTrafficString()`, дата —
`Utils.formatTimestamp(..., "yyyy-MM-dd")`.

### Точка вызова — `AngConfigManager.updateConfigViaSub()`

Сразу после `MmkvManager.encodeSubscription(it.guid, it.subscription)` вызвать один метод
`SubscriptionUsageAlerts.report(this-контекст-не-доступен ...)`; контекст берётся через
`AngApplication.application` (он уже `lateinit`) либо передаётся параметром — выбрать существующий
в `AngConfigManager` способ доступа к контексту, не вводить новый.

`usageInfo == null` — ничего не делать и не трогать сохранённое состояние.
Уведомления не показывать, если обновление вызвано самим пользователем из открытого приложения?
— **Показывать**. Проверки «сейчас на экране» добавят зависимость на lifecycle и не нужны:
подавление повторов уже гарантирует не больше одного уведомления на эпизод.

## Правила, которые нельзя нарушать

- Все тексты — только в `values/strings.xml` и `values-ru/strings.xml`; другие локали не трогать.
  Плейсхолдеры сохранять во всех языках.
- Логи — через `LogUtil`, с GUID подписки и исключением, без URL подписки.
- Ни новой persisted-структуры без миграции: читаем отсутствующий ключ как «всё `false`».
- Работа с MMKV и форматированием — на `Dispatchers.IO`/внутри `CoroutineWorker`, не на main.
- Новые константы — в `AppConfig` рядом с остальными `PREF_*`, если это ключ настройки; пороги —
  приватными `const` в `SubscriptionUsageAlerts`.
- `SubscriptionUsageAlertKind` не попадает в persisted-данные: сохраняется только
  `SubscriptionUsageAlertState` (три булевых флага).
