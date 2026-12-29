# Notification Speed Implementation Plan

> **Статус:** реализовано. Нынешнее поведение и открытые проверки на устройстве — в [описании сборки](../specs/2026-12-08-current-build.md).

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Уведомление подключения показывает состояние, имя сервера и одну строку общей скорости: `↓ 12,4 МБ/с  ↑ 1,2 МБ/с`.

**Architecture:** Расположение уже нужное: состояние в заголовке, скорость в тексте, сервер в `subText`. Меняются только подсчёт (сумма Proxy и Direct по направлениям) и сама строка: две чистые функции в `NotificationManager`.

**Tech Stack:** Kotlin, NotificationCompat, JUnit 5.

**Spec:** [№ 10 ревизии](../../2026-12-21-frostmost-audit.md#10-скорость-в-уведомлении). Релиз `1.2`.

## Global Constraints

- Одна строка скорости, без строк Proxy и Direct и без режимов отображения.
- Трафик `AppConfig.TAG_BLOCKED` и приложений в обход ядра не считается.
- Остаются: динамические значки и порог `NOTIFICATION_ICON_THRESHOLD`, пауза при выключенном экране, переключатель `pref_speed_enabled` и его значение.
- `stats` и `policy.system` пользовательского JSON, счётчики тарифа и оповещения о лимитах не меняются.
- Единицы — из `R.array.traffic_units`; новые строки только в `values` и `values-ru`. `Long.toTrafficString()` не менять: им пользуются другие экраны.
- Действие «Переподключить» остаётся: в решении названо только «Отключить», об удалении не сказано. Убирать его — отдельное решение владельца.
- Коммит и пуш — только по просьбе владельца. Пуш в `develop` публикует сборку: ей нужен код больше `777` и имя `1.2rcN+$commitSha`.

## Review Focus

- Несколько proxy-outbound (цепочка, балансировщик): все входят в сумму.
- Служебный `dns-out` считается, как сейчас, частью трафика прокси: значок не должен измениться.
- Простой: один раз `↓ 0,0 Б/с  ↑ 0,0 Б/с`, дальше уведомление не переотправляется.
- Русская локаль: запятая в числе и русские единицы в процессе `:daemon`.
- Длинное имя сервера в `subText` не прячет строку скорости.

---

### Task 1: Одна строка скорости

**Files:**
- Modify: `FrostMost/app/src/main/java/pro/depworks/frostmost/handler/NotificationManager.kt`
- Modify: `FrostMost/app/src/main/res/values/strings.xml`, `values-ru/strings.xml`
- Test: `FrostMost/app/src/test/java/pro/depworks/frostmost/handler/SpeedNotificationLineTest.kt`

**Interfaces (Produces):**
- `internal data class TrafficTotals(val proxyUp: Long, val proxyDown: Long, val directUp: Long, val directDown: Long)`
- `internal fun NotificationManager.trafficTotals(stats: List<OutboundTrafficStat>): TrafficTotals`
- `internal fun NotificationManager.speedAmount(bytesPerSecond: Long, units: Array<String>): String`

- [x] **Step 1: Write the failing tests**

```kotlin
@Test
fun totalsSeparateDirectAndSkipBlocked() {
    val stats = listOf(
        OutboundTrafficStat("proxy", AppConfig.UPLINK, 1),
        OutboundTrafficStat("proxy-2", AppConfig.UPLINK, 2),
        OutboundTrafficStat(AppConfig.TAG_DIRECT, AppConfig.DOWNLINK, 4),
        OutboundTrafficStat(AppConfig.TAG_BLOCKED, AppConfig.DOWNLINK, 8),
    )
    assertEquals(TrafficTotals(3, 0, 0, 4), NotificationManager.trafficTotals(stats))
}

@Test
fun amountUsesTheLocaleAndTheGivenUnits() {
    Locale.setDefault(Locale("ru"))
    assertEquals("1,2 МБ", NotificationManager.speedAmount(1_258_291, arrayOf("Б", "КБ", "МБ")))
}
```

Прежнюю локаль восстановить в `@AfterEach`.

- [x] **Step 2: Run** `./gradlew :app:testPlaystoreDebugUnitTest --tests '*SpeedNotificationLineTest'` — Expected: FAIL, функций нет.
- [x] **Step 3:** Реализовать обе функции; `speedAmount` строится на `trafficParts()`. Добавить строку `notification_speed_line`: EN `↓ %1$s/s  ↑ %2$s/s`, RU `↓ %1$s/с  ↑ %2$s/с`. В `updateSpeedNotificationOnce` передать в `updateNotification` одну строку: загрузка = `proxyDown + directDown`, отдача = `proxyUp + directUp`, делённые на прошедшие секунды. Удалить `appendSpeedString`.
- [x] **Step 4: Run** `./gradlew :app:testPlaystoreDebugUnitTest :app:assemblePlaystoreDebug` — Expected: BUILD SUCCESSFUL.
- [x] **Step 5: Commit** `feat: show one total speed line in the notification`.

**Выполнено 27 декабря 2026 года, до коммита.** Отличие от плана: `speedAmount` получает язык третьим параметром.
`Locale.getDefault()` в `:daemon` остаётся системным, и при другом языке приложения число и единицы разошлись бы.
Добавлены функция `speedLine` и `SpeedNotificationTest`: настоящая служба в режиме прокси с поддельным ядром показывает
состояние, сервер и одну строку. Неиспользуемая `Long.toSpeedString()` удалена.

### Task 2: Проверка на устройстве и документы

**Files:** `docs/superpowers/specs/2026-12-08-current-build.md`, `plans/2026-12-22-frostmost-legacy.md`.

- [ ] Проверить в режимах VPN, прокси и root: оба направления; одновременный трафик через прокси и напрямую; простой; блокировка и разблокировка экрана; значки; пользовательский JSON со своими `stats` и `policy`.
- [x] Записать выполненное и `Not run` в состояние сборки, отметить № 10 в плане Legacy.
