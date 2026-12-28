# Честные состояния главного экрана: план реализации

> **Статус:** этапы 1–6 реализованы, этап 7 (оформление провайдера) отложен. Нынешнее поведение и открытые проверки на устройстве — в
> [описании сборки](../specs/2026-12-08-current-build.md).

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** главный экран честно показывает связь, не сдвигается от ошибок и рисует состояние над карточкой.

**Architecture:** решения о запуске, повторах, состоянии, рисунке и раскладке — чистые функции с JVM-тестами.
Служба сообщает коды причин и потерю связи, `HomeSwitchModel` превращает их в `HomeStatus`, карточка и сцена только
рисуют его. Сцены живут в отдельном пакете и не знают о подписках и службе.

**Tech Stack:** Kotlin, Compose, Material 3, coroutines, MMKV, JUnit.

**Spec:** [2026-12-25-home-honest-states-design.md](../specs/2026-12-25-home-honest-states-design.md)

## Global Constraints

- Карточка и питание остаются внизу. Страница не прокручивается. Сдвиг кнопки питания между состояниями — 0.
- Новые строки только в `values` и `values-ru`. Белый текст на акценте не ниже 4,5:1.
- Ветки VPN, прокси и root сохраняются. Ключи хранения не переименовываются.
- Данные конфигурации, адреса и имена серверов не попадают в сообщения о причинах, отчёт и журнал.
- Коммиты — только по просьбе владельца.

## Review Focus

- Успех запуска приходит после отмены: VPN должен выключиться, а экран остаться «Отключено».
- Два быстрых нажатия и повторный запуск при работающем ядре: одно ядро, интерфейс не пересоздаётся.
- Остановка во время повтора после смены сети: повтор не поднимает ядро.
- Ответ проверки опоздал или относится к прошлому серверу: состояние не меняется на чужое.
- Неизвестное сохранённое значение рисунка: показывается рисунок по умолчанию.

---

### Task 1: Запуск, отмена и причины сбоя

**Files:** Create `core/StartFailure.kt`, `core/StartDecision.kt`; Modify `AppConfig.kt`, `core/CoreServiceManager.kt`,
`core/LauncherManager.kt`, `service/CoreVpnService.kt`, `service/CoreProxyOnlyService.kt`, `service/CoreRootService.kt`,
`ui/main/MainRepository.kt`, `ui/main/MainServiceEvent.kt`; Test `core/StartDecisionTest.kt`

**Produces:** `enum class StartFailure { NO_SERVER, CONFIG_INVALID, CORE_FAILED, VPN_INTERFACE, PERMISSION, TIMEOUT, UNKNOWN }`
с `fromCode(String?)`; `startDecision(coreRunning, startInFlight): StartDecision { ALREADY_RUNNING, IGNORE, START }`;
ID попытки в `EXTRA_REQUEST_ID` сообщений `START_SUCCESS` и `START_FAILURE`.

- [x] Тест: неизвестный и пустой код дают `UNKNOWN`; таблица `startDecision`.
- [x] Служба шлёт код вместо пустого текста; `onStartCommand` действует по `startDecision`; блокировка снимается при любом исходе.

### Task 2: Повторы после смены сети и потеря VPN

**Files:** Create `core/ReloadRetry.kt`; Modify `core/CoreServiceManager.kt`, `handler/NotificationManager.kt`,
`service/CoreVpnService.kt`, `receiver/WidgetProvider.kt`; Test `core/ReloadRetryTest.kt`

**Produces:** `MSG_STATE_RELOADING`, `MSG_STATE_RELOADED`, `MSG_STATE_LOST`; `enum LostReason { RELOAD_FAILED, REVOKED }`;
`suspend fun retryReload(delays, stillCurrent, hasNetwork, reload): Boolean`.

- [x] Тест: успех с первого раза; успех с третьей попытки после 2 и 5 с; отказ после трёх; остановка между попытками; без сети попытка не тратится.
- [x] Отзыв и исчерпанные попытки шлют `MSG_STATE_LOST` и показывают уведомление. Обычная остановка — нет.

### Task 3: Модель состояний

**Files:** Modify `ui/main/HomeModels.kt`, `HomeSwitchModel.kt`, `MainContract.kt`, `MainViewModel.kt`, `MainActivity.kt`;
Test `HomeModelsTest.kt`, `HomeSwitchModelTest.kt`

**Produces:** `HomeStatus` с десятью значениями; `homeStatus(...)`; `ServerCheck { UNKNOWN, CHECKING, OK, FAILED }`;
`HomeIssue.StartFailed(reason)`, `HomeIssue.Lost(reason)`.

- [x] Тест: приоритет из 3.1; поздний успех отменённой попытки требует остановки; тайм-ауты 30 и 20 с; открытие при работающем ядре.

### Task 4: Карточка

**Files:** Modify `HomeSubscriptionPager.kt`, `HeroPowerControl.kt`, `HomeScreen.kt`, `MainSubscriptionInfo.kt`,
`extension/_Ext.kt`, `FrostRail.kt`; Create `HomeIssueWindows.kt`; Delete `HomeTelevisionSubscription.kt`;
Test `HomeModelsTest.kt`, `MainSubscriptionInfoTest.kt`, `ColourSchemeTest.kt`

- [x] Тест: остаток, безлимит, перерасход; контраст панели; локализованные единицы.
- [x] Высота чипа и строки — по самому высокому варианту. Полосы ошибок и плашки отмены нет. В кнопке меню нет логотипа.

### Task 5: Сцены

**Files:** Create `ui/main/scene/HomeScene.kt`, `SceneGeometry.kt`, `SceneBridge.kt`, `SceneArches.kt`, `SceneAurora.kt`,
`SceneCrystal.kt`; Modify `ui/compose/Motion.kt`; Test `ui/main/scene/HomeSceneTest.kt`

**Produces:** `enum HomeSceneKind`; `sceneTarget(status): SceneTarget`; `resolveScene(stored, provider): HomeSceneKind?`;
`sceneVisibleUnits(kind, heightDp)`; `@Composable HomeScene(kind, status, accent, dark, seed, modifier)`.

- [x] Тест: таблица 5.1; приоритет выбора; неизвестное значение; видимая высота на 48 и 200 dp.

### Task 6: Раскладка

**Files:** Modify `HomeScreen.kt`, `HomeConfiguration.kt`; Test `HomeWindowTest.kt`

- [x] Тест: `homeBesideCard` учитывает 112 dp; `homeSceneHeight` на 39, 40 и 1000 dp.
- [x] Рендер окон из раздела 6 во всех состояниях: координата кнопки питания одна.

### Task 7: Окна, настройки, плитка, разрешения

**Files:** Modify `HomeConfiguration.kt`, `ui/settings/SettingsActivity.kt`, `service/QSTileService.kt`, `AndroidManifest.xml`,
`handler/NotificationManager.kt`, `handler/SettingsManager.kt`, экран приложений и редактор подписки; Test рядом с изменённой логикой

- [x] Тест: три режима приложений и пустой список; умолчания уведомлений только для новой установки.

### Task 8: Документы и сборка

- [x] `AGENTS.md`, карта дизайна, обзор сборки, спека расширений подписки. Версия `1.0.2rc4`, код 766.
- [x] `:app:testPlaystoreDebugUnitTest`, `:app:compilePlaystoreDebugKotlin`, `:app:assemblePlaystoreDebug`, `:app:lintPlaystoreDebug`.

### Отложено

Оформление провайдера (этап 7 спеки) ждёт формата полей подписки. `resolveScene` уже принимает сцену провайдера.
