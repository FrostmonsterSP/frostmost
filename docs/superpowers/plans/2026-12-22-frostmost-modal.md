# FrostModal — план реализации (часть 1 из 3)

> **Статус:** выполнено, документ остался как история. Нынешний интерфейс описан в [карте дизайна](../specs/2026-11-08-fork-ui-design-map.md) и
> [карте экранов](../specs/2026-12-22-frostmost-screen-map.md).

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** заменить все системные `AlertDialog`, `DropdownMenu`, `ExposedDropdownMenu` и `ModalBottomSheet` в `ui/` одним модальным окном FrostMost.

**Architecture:** новый файл `ui/compose/FrostModal.kt` — окно на стабильном `androidx.compose.ui.window.Dialog`, форма по ширине окна (снизу < 600 dp, иначе по центру), пункты — `FrostSurface`. Решения о форме и колонках — чистые функции с JVM-тестами. Составы окон главного экрана — данные в `ui/main/HomeModalGroups.kt`, тоже с тестами. Затем все места вызова переводятся по экранам, старые `Dialog.kt` и `Menu.kt` удаляются.

**Tech Stack:** Kotlin, Compose, Material 3, JUnit 5 (только JVM-тесты; Compose UI-тестов в проекте нет).

**Spec:** [`docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md`](../specs/2026-12-22-frostmost-adaptive-ui-design.md), §5 и §8. Места в коде — [`2026-12-22-frostmost-screen-map.md`](../specs/2026-12-22-frostmost-screen-map.md) §8.3.

Части 2 (главный экран без раскрытий, §6) и 3 (широкая раскладка, §7) — отдельные планы; они используют `FrostModal` и `FrostChoiceModal` из этого.

## Global Constraints

- Пути ниже — от `FrostMost/app/src/main/java/pro/depworks/frostmost/` (код) и `FrostMost/app/src/test/java/pro/depworks/frostmost/` (тесты), если не сказано иное.
- Каждая новая и изменённая строка — в `res/values/strings.xml` и `res/values-ru/strings.xml`; остальные `values-*` не трогать.
- Цвета только парами `FrostSurfaceColors`; радиусы — `FrostRadius`, отступы — `FrostSpacing`, шрифты — `MaterialTheme.typography`, длительности — `Motion.kt`.
- Радиус окна — `FrostRadius.card` (28 dp). В спецификации написано 24 dp, такого шага в шкале нет, а новые радиусы спецификация запрещает (§3, не-цели); Task 8 правит диаграмму спецификации.
- Порог формы окна — 600 dp ширины окна приложения. `FrostConfirmModal` — всегда по центру.
- Без нового экспериментального API и без `@OptIn` в новом коде; удаление `ModalBottomSheet` снимает `@OptIn` в `HomeSheetHost`.
- Опасный пункт — цвет `MaterialTheme.colorScheme.error`; удаление всегда через подтверждение или через `SettingsManager.confirmsRemoval`, где он действует сейчас.
- Пункт и строка с одним действием — одна семантическая нода, роль `Button` (в выборе — `RadioButton`), локализованное имя.
- Окно не пишет в `MmkvManager`/`SettingsManager`: действия уходят в `MainAction` или в колбэки экрана, как сейчас.
- Работа идёт в отдельном worktree от `develop` (Task 0): в основном дереве лежат чужие незакоммиченные изменения. Индексировать только пути задачи; `git add .`/`-A`/`commit -a` запрещены.
- Формат коммита — из корневого `AGENTS.md` (`<type>: <gist>`, тело, `## Changes`, `## Verification`), в конце строка `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Сборка в этом окружении:

```sh
cd FrostMost
JAVA_HOME=/home/frostmonster/claude-general-sessions/.dsh-tmp/jdk21 \
GRADLE_USER_HOME=/home/frostmonster/Projects/Personal/v2rayNG/.tmp/gradle-home \
./gradlew <task> --offline
```

## Review Focus

1. **Окно с вводом и открытая клавиатура на телефоне в альбомной ориентации** — первое и последнее поле достижимы, «Сохранить» нажимается без закрытия клавиатуры (Task 2: `imePadding` + прокрутка; проверка на устройстве в Task 8).
2. **Поворот с открытым окном** — окно и его ввод остаются (`rememberSaveable` у владельца окна, как сейчас у `sheet`); для импорта — `importDraft` переживает поворот (Task 5, проверка на устройстве).
3. **Нажатие на затемнение при несохранённом вводе** — окно не закрывается (Task 2: `dismissOnScrimTap` = `false` у `FrostInputModal`; тест `inputModalKeepsScrimDismissOff` в Task 1).
4. **Пульт ТВ: фокус при открытии и возврат при закрытии** — первый пункт в фокусе, после закрытия фокус на вызвавшей кнопке (Task 2; D-pad проверка в Task 8).
5. **Удаление из меню строки сервера при `confirmsRemoval = off`** — удаляет сразу, без окна; при `on` — `FrostConfirmModal` (Task 5 сохраняет `HomeDialogs.remove`; тест `serverModalDeleteIsDangerous` в Task 4 закрепляет пункт как опасный).

---

### Task 0: Закоммитить спецификацию и открыть ветку

**Files:**
- Commit: `docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md`, `docs/superpowers/plans/2026-12-22-frostmost-modal.md`

- [ ] **Step 1:** `git diff --check` по двум файлам — пусто.
- [ ] **Step 2:** коммит инструкций отдельно от кода:

```bash
git add docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md docs/superpowers/plans/2026-12-22-frostmost-modal.md
git commit   # docs: settle the collapsible rail, rule ids and the FrostModal plan
```

- [ ] **Step 3:** worktree от `develop`: `git worktree add .tmp/wt-frost-modal -b feature/frost-modal develop`. Скопировать `FrostMost/local.properties` в worktree (не отслеживается). Все дальнейшие задачи — в нём.
- [ ] **Step 4:** проверить, что основа собирается: `:app:compilePlaystoreDebugKotlin` — `BUILD SUCCESSFUL`.

---

### Task 1: Решения формы окна — чистые функции

**Files:**
- Create: `ui/compose/FrostModalLayout.kt`
- Test: `ui/compose/FrostModalLayoutTest.kt`

**Interfaces:**
- Produces:
  - `enum class FrostModalPlacement { Bottom, Center }`
  - `internal val FROST_MODAL_CENTER_MIN_WIDTH: Dp = 600.dp`
  - `internal val FROST_MODAL_MAX_WIDTH: Dp = 560.dp`
  - `internal const val FROST_MODAL_MAX_HEIGHT_FRACTION = 0.9f`
  - `internal fun frostModalPlacement(windowWidth: Dp, alwaysCenter: Boolean): FrostModalPlacement`
  - `internal fun frostModalColumns(windowWidth: Dp): Int` — 1 при < 600 dp, иначе 2
  - `internal enum class FrostModalKind(val alwaysCenter: Boolean, val dismissOnScrimTap: Boolean) { Menu(false, true), Choice(false, true), Confirm(true, true), Input(false, false), Qr(false, true) }`

- [ ] **Step 1: Тесты**

```kotlin
class FrostModalLayoutTest {
    @Test fun narrowWindowOpensFromTheBottom() =
        assertEquals(FrostModalPlacement.Bottom, frostModalPlacement(599.dp, alwaysCenter = false))
    @Test fun wideWindowOpensInTheCentre() =
        assertEquals(FrostModalPlacement.Center, frostModalPlacement(600.dp, alwaysCenter = false))
    @Test fun confirmationIsCentredOnAPhone() =
        assertEquals(FrostModalPlacement.Center, frostModalPlacement(360.dp, FrostModalKind.Confirm.alwaysCenter))
    @Test fun itemsTakeTwoColumnsFrom600dp() {
        assertEquals(1, frostModalColumns(599.dp)); assertEquals(2, frostModalColumns(600.dp))
    }
    @Test fun inputModalKeepsScrimDismissOff() = assertFalse(FrostModalKind.Input.dismissOnScrimTap)
    @Test fun everyOtherKindClosesOnScrim() =
        assertTrue(FrostModalKind.entries.filter { it != FrostModalKind.Input }.all { it.dismissOnScrimTap })
}
```

- [ ] **Step 2:** `./gradlew :app:testPlaystoreDebugUnitTest --tests '*FrostModalLayoutTest'` — FAIL (нет объявлений).
- [ ] **Step 3:** реализовать объявления из Interfaces в `FrostModalLayout.kt`.
- [ ] **Step 4:** тот же запуск — PASS.
- [ ] **Step 5:** коммит `feat: decide FrostModal placement by window width`.

---

### Task 2: `FrostModal`, группа и пункт

**Files:**
- Create: `ui/compose/FrostModal.kt`
- Modify: `res/values/strings.xml`, `res/values-ru/strings.xml` (только если нужна строка, которой нет; «Закрыть» — существующая `action_close`)

**Interfaces:**
- Consumes: Task 1.
- Produces:

```kotlin
@Composable fun FrostModal(
    title: String,
    onDismiss: () -> Unit,
    kind: FrostModalKind = FrostModalKind.Menu,
    content: @Composable FrostModalScope.() -> Unit,
)
class FrostModalScope internal constructor(val columns: Int)
@Composable fun FrostModalScope.FrostModalGroup(title: String?, content: @Composable FrostModalScope.() -> Unit)
@Composable fun FrostModalScope.FrostModalItem(
    label: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
)
```

Правила реализации (спецификация §5.1, все обязательны):

- `Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false))`. Стабильный API, без `@OptIn`. Затемнение рисуем сами: полноэкранный `Box` цвета `MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)`, нажатие по нему → `onDismiss()` только если `kind.dismissOnScrimTap`; системное «назад» закрывает всегда.
- Ширину окна читать через `LocalWindowInfo.current.containerSize` в dp (стабильный API) — ширина окна приложения, а не экрана.
- `Bottom`: окно прижато к низу, во всю ширину, но не шире `FROST_MODAL_MAX_WIDTH`, радиус `FrostRadius.card` только сверху (`RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)` — значение берётся из `FrostRadius.card`, не цифрой), отступ под навигационную панель — `navigationBarsPadding()`. `Center`: по центру, ширина ≤ `FROST_MODAL_MAX_WIDTH`, радиус `FrostRadius.card`.
- Поверхность — `FrostSurface(frostPageColors(), elevation = FrostElevation.overlay)`.
- Шапка: `title` — `titleLarge`, `semantics { heading() }`; справа `IconButton` 48 dp, существующий `drawable/ic_close_24dp.xml`, `contentDescription = stringResource(R.string.action_close)`.
- Содержимое — одна `Column(Modifier.verticalScroll(...).imePadding())`, высота окна ≤ `FROST_MODAL_MAX_HEIGHT_FRACTION` высоты окна приложения.
- `FrostModalGroup`: подпись `labelMedium`, цвет `onSurfaceVariant`, `heading()`; при `columns == 2` пункты раскладываются парами (`Row` из двух `Modifier.weight(1f)`; нечётный последний — на половину ширины).
- `FrostModalItem`: `FrostSurface(frostInnerColors(), shape = FrostRadius.tile, onClick, onClickLabel = label, enabled)`, высота ≥ `FrostSpacing.touchTarget`, значок 22 dp с `contentDescription = null`, текст `bodyLarge`, до 2 строк, многоточие. `danger` → текст и значок `colorScheme.error`. Нода одна: `semantics(mergeDescendants = true)` на поверхности.
- Фокус: `FocusRequester` первого пункта получает фокус в `LaunchedEffect(Unit)`; при закрытии фокус возвращается сам, если вызвавшая кнопка не удалена — проверить на устройстве, при потере фокуса добавить `FocusRequester` вызывающему в Task 5.
- Анимация: `Bottom` — `slideInVertically` + `fadeIn`, `Center` — `fadeIn` + `scaleIn(0.96f)`, длительность `HOME_MOTION_STANDARD_MS`.

- [ ] **Step 1:** реализовать.
- [ ] **Step 2:** `:app:compilePlaystoreDebugKotlin` — `BUILD SUCCESSFUL`.
- [ ] **Step 3:** коммит `feat: add the FrostModal window, group and item`.

---

### Task 3: Варианты окна

**Files:**
- Modify: `ui/compose/FrostModal.kt`
- Test: `ui/compose/FrostModalLayoutTest.kt` (добавить)

**Interfaces:**
- Consumes: Task 2; `InputField` переносится из `Dialog.kt` в `FrostModal.kt` без изменений (поля `label`, `value`, `keyboardType`, `isSecret`).
- Produces:

```kotlin
@Composable fun FrostConfirmModal(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    confirmLabel: String = stringResource(R.string.action_ok),
    dismissLabel: String? = stringResource(R.string.action_cancel),
    danger: Boolean = false,
    itemName: String? = null,
)
@Composable fun FrostDeleteConfirmModal(message: String, onConfirm: () -> Unit, onDismiss: () -> Unit, itemName: String? = null)
@Composable fun FrostInputModal(
    title: String, fields: List<InputField>, onFieldChange: (Int, String) -> Unit,
    confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
)
@Composable fun <T> FrostChoiceModal(
    title: String, options: List<T>, optionLabel: @Composable (T) -> String,
    selected: T?, onSelected: (T) -> Unit, onDismiss: () -> Unit,
    optionEnabled: (T) -> Boolean = { true },
    footer: (@Composable FrostModalScope.() -> Unit)? = null,
)
@Composable fun FrostQrModal(bitmap: Bitmap?, onDismiss: () -> Unit)
internal fun <T> choiceFocusIndex(options: List<T>, selected: T?): Int
```

Правила:

- `FrostConfirmModal` — `kind = Confirm`; без заголовка шапка показывает только ✕. Внизу ряд: `FrostTextButton(dismissLabel)` и основная кнопка — `FrostPrimaryButton(confirmLabel)`, при `danger` — текст/значок `ic_delete_24dp` цвета `error` (поведение `DialogAction` из `Dialog.kt` переносится). `onConfirm()` затем `onDismiss()`, как в `ConfirmDialog`. Фокус при открытии — на «Отмена», если она есть (как сейчас). `itemName` — отдельной строкой `titleMedium` под сообщением.
- `FrostDeleteConfirmModal` = `FrostConfirmModal(danger = true, confirmLabel = action_delete)`.
- `FrostInputModal` — `kind = Input`; поля `FrostTextField`, маскирование секретов и кнопка показа — как в `InputDialog`. Ряд кнопок — `FrostSaveBar`-подобный ряд внутри окна (`FrostTextButton` «Отмена» + `FrostPrimaryButton`).
- `FrostChoiceModal` — `kind = Choice`; строка — `selectable(role = RadioButton)`, декоративный `RadioButton(onClick = null)`, одна нода; неактивная опция (`optionEnabled == false`) — `enabled = false`, но с отметкой, если выбрана (нужна части 2: «Свои правила»). Выбор → `onSelected(option)` и закрытие. Фокус при открытии — на `choiceFocusIndex` (выбранная, иначе 0).
- `FrostQrModal` — `kind = Qr`; заголовок `acc_qr_code`, картинка квадратом, `clip(FrostRadius.inner)`.

- [ ] **Step 1: Тест**

```kotlin
@Test fun choiceFocusesTheSelectedOption() = assertEquals(2, choiceFocusIndex(listOf("a", "b", "c"), "c"))
@Test fun choiceFocusesTheFirstWithoutSelection() = assertEquals(0, choiceFocusIndex(listOf("a", "b"), null))
@Test fun choiceFocusesTheFirstWhenSelectionIsGone() = assertEquals(0, choiceFocusIndex(listOf("a", "b"), "z"))
```

- [ ] **Step 2:** запуск `--tests '*FrostModalLayoutTest'` — FAIL.
- [ ] **Step 3:** реализовать.
- [ ] **Step 4:** PASS; `:app:compilePlaystoreDebugKotlin` — успешно.
- [ ] **Step 5:** коммит `feat: add confirm, input, choice and QR variants of FrostModal`.

---

### Task 4: Составы окон главного экрана — данные

**Files:**
- Create: `ui/main/HomeModalGroups.kt`
- Modify: `res/values/strings.xml`, `res/values-ru/strings.xml`
- Test: `ui/main/MainImportMenuTest.kt` (дополнить)

**Interfaces:**
- Produces:

```kotlin
internal data class HomeModalGroup<T>(@StringRes val titleRes: Int, val items: List<T>)
internal fun addModalGroups(): List<HomeModalGroup<ImportMenuAction>>
internal enum class HomeMenuItem { UpdateAll, Subscriptions, PerAppProxy, Routing, UserAssets, Settings, BackupRestore, CheckUpdate, Logcat, About, Add }
internal fun menuModalGroups(): List<HomeModalGroup<HomeMenuItem>>
internal fun serversModalGroups(): List<HomeModalGroup<MainMoreMenuAction>>
internal fun serverModalGroups(isComplexProfile: Boolean): List<HomeModalGroup<ServerMenuAction>>
internal val MainMoreMenuAction.isDanger: Boolean   // DeleteAll, DeleteDuplicate, DeleteInvalid
internal val ServerMenuAction.isDanger: Boolean     // Delete
```

Новые строки (en / ru), заголовки групп §5.2:

| Ключ | en | ru |
|---|---|---|
| `modal_group_import` | Import | Импорт |
| `modal_group_manual` | Create manually | Создать вручную |
| `modal_group_subscriptions` | Subscriptions | Подписки |
| `modal_group_connection` | Connection | Подключение |
| `modal_group_service` | Service | Сервис |
| `modal_group_check` | Check | Проверка |
| `modal_group_order` | Order | Порядок |
| `modal_group_subscription` | Subscription | Подписка |
| `modal_group_cleanup` | Clean up | Очистка |
| `modal_group_service_restart` | Service | Служба |
| `modal_group_share` | Share | Поделиться |
| `modal_group_profile` | Profile | Профиль |
| `home_menu_add` | Add… | Добавить… |

- [ ] **Step 1: Тесты** (в `MainImportMenuTest`; существующие четыре теста `serverMenuActions` остаются)

```kotlin
@Test fun addModalHasImportThenManualInSpecOrder() {
    val g = addModalGroups()
    assertEquals(listOf(R.string.modal_group_import, R.string.modal_group_manual), g.map { it.titleRes })
    assertEquals(listOf(ImportMenuAction.QRCode, ImportMenuAction.Clipboard, ImportMenuAction.LocalFile), g[0].items)
    assertEquals(listOf(ImportMenuAction.Vless, ImportMenuAction.Vmess, ImportMenuAction.Trojan,
        ImportMenuAction.Shadowsocks, ImportMenuAction.Hysteria2, ImportMenuAction.WireGuard,
        ImportMenuAction.Socks, ImportMenuAction.Http, ImportMenuAction.PolicyGroup, ImportMenuAction.ProxyChain), g[1].items)
}
@Test fun menuModalHasNoImportAndEndsWithAdd() {
    val items = menuModalGroups().flatMap { it.items }
    assertEquals(HomeMenuItem.Add, items.last())
    assertEquals(HomeMenuItem.entries.toSet(), items.toSet())
}
@Test fun menuModalGroupsInSpecOrder() = assertEquals(
    listOf(R.string.modal_group_subscriptions, R.string.modal_group_connection, R.string.modal_group_service),
    menuModalGroups().map { it.titleRes })
@Test fun serversModalCoversEveryListActionOnce() =
    assertEquals(MainMoreMenuAction.entries.sorted(), serversModalGroups().flatMap { it.items }.sorted())
@Test fun serversModalCleanupIsTheOnlyDangerGroup() =
    assertEquals(listOf(R.string.modal_group_cleanup),
        serversModalGroups().filter { g -> g.items.any { it.isDanger } }.map { it.titleRes })
@Test fun serverModalHidesLinkSharesForComplexProfiles() = assertEquals(
    listOf(ServerMenuAction.ShareFullContent, ServerMenuAction.Edit, ServerMenuAction.Delete),
    serverModalGroups(isComplexProfile = true).flatMap { it.items })
@Test fun serverModalDeleteIsDangerous() {
    assertTrue(ServerMenuAction.Delete.isDanger)
    assertEquals(listOf(ServerMenuAction.Delete), ServerMenuAction.entries.filter { it.isDanger })
}
```

Состав «Серверы»: Проверка [`TestAll`, `TestAllRealPing`] · Порядок [`SortByTestResults`, `LocateSelected`] · Подписка [`UpdateSubscriptions`, `ExportAll`] · Очистка [`DeleteDuplicate`, `DeleteInvalid`, `DeleteAll`] · Служба [`RestartService`]. Состав «Меню»: Подписки [`UpdateAll`, `Subscriptions`] · Подключение [`PerAppProxy`, `Routing`, `UserAssets`, `Settings`] · Сервис [`BackupRestore`, `CheckUpdate`, `Logcat`, `About`, `Add`]. `HomeMenuItem` → `MainDestination` и иконка — функция `HomeMenuItem.destination: MainDestination?` (null у `UpdateAll`, `Add`); `Promotion` в «Меню» не входит (как `HOME_MORE_ITEMS` сейчас).

- [ ] **Step 2:** запуск `--tests '*MainImportMenuTest'` — FAIL.
- [ ] **Step 3:** реализовать; строки в обе локали.
- [ ] **Step 4:** PASS.
- [ ] **Step 5:** коммит `feat: describe the groups of the home modals`.

---

### Task 5: Главный экран на `FrostModal`

**Files:**
- Modify: `ui/main/HomeSheets.kt`, `ui/main/HomeScreen.kt`, `ui/main/HomeConfiguration.kt`, `ui/main/HomeServerRows.kt`, `ui/main/HomeTelevisionSubscription.kt`, `ui/main/HomeDialogs.kt`, `ui/main/MainDialogs.kt`, `ui/main/HomeFirstRun.kt`, `ui/main/MainImportMenu.kt`, `res/values*/strings.xml`

**Interfaces:**
- Consumes: Tasks 2–4.
- Produces: `internal enum class HomeSheet { Add, AddWithoutInput, More, Servers }` — `Ways` удаляется; `Servers` — окно `⋯` списка серверов. `HomeDialogs.serverTarget: Pair<String, ProfileItem>?` заменяет `shareTarget: Triple<…>` (окно сервера одно: «Поделиться» + «Профиль»).

Изменения:

- `HomeSheetHost`: `ModalBottomSheet`, `rememberModalBottomSheetState` и `@OptIn` с комментарием удаляются; каждое состояние — `FrostModal`. Правило «сначала закрыть, потом действовать» сохраняется.
- «Добавить» (`HomeSheet.Add`): поле, подпись типа, кнопка — как сейчас, затем группы `addModalGroups()`; строка «Другие способы ▾» и `showOther` удаляются. `HomeSheet.AddWithoutInput` — то же без поля и кнопки, плюс группа «Сервис» с одним пунктом `MainDestination.BackupRestore` (первый запуск, §5.2).
- `HomeFirstRun`: `onOtherWays` открывает `HomeSheet.AddWithoutInput` (сейчас — `More`). `WaysSheetContent` удаляется. Подтверждение ссылки (`HomeLinkConfirm`, `HomeFirstRun.kt:178`) — `FrostConfirmModal`.
- «Меню» (`HomeSheet.More`): `menuModalGroups()`; `Add` закрывает «Меню» и открывает `HomeSheet.Add`; `UpdateAll` → `MainAction.UpdateGroupSubscription(ALL_SUBSCRIPTIONS_ID)`. Вложенного импорта нет. `HOME_MORE_ITEMS` удаляется, если больше не используется.
- `SheetRow` заменяется на `FrostModalItem` и удаляется. Строка `home_add_other` остаётся: ею подписана кнопка первого запуска (`HomeFirstRun.kt:146`). `HOME_MORE_ITEMS` удаляется (единственный вызов — `HomeSheets.kt:291`). В `MainImportMenu.kt` удаляются `ImportMenuContent`, `MoreMenuContent`, `ShareMethodDialog`.
- `ServersListMenuButton` (`HomeConfiguration.kt`): `DropdownMenu` → кнопка поднимает `HomeSheet.Servers` через новый колбэк `onOpenServersMenu: () -> Unit`; окно строит `serversModalGroups()`, опасные — `danger = true`, действие — существующий `HomeDialogs.onMenu`.
- `ServerRowMenu` (`HomeServerRows.kt`): `DropdownMenu` → `dialogs.serverTarget = row.guid to row.profile`. `HomeDialogs.Show` рисует `FrostModal(title = profile.remarks)` с `serverModalGroups(profile.configType.isComplexType())`; `Delete` → `remove(confirmRemove, guid, remarks)` (поведение `confirmsRemoval` не меняется); остальные — как в нынешнем `ShareMethodDialog`.
- `MainDialogs`: `DeleteConfirmDialog` → `FrostDeleteConfirmModal`; `QRCodeDialog` → `FrostQrModal`; подтверждение правил (`HomeSheets.kt:117`) → `FrostConfirmModal`.
- `HomeTelevisionSubscription`: `DropdownMenu` → `FrostChoiceModal(title = home_subscriptions, options = cards, optionLabel = { it.name }, selected = card)`; ключи — `card.id`.
- Сохраняемое: `sheet` уже `rememberSaveable` (enum) — добавленные значения сохраняются так же. `serverTarget` — `rememberSaveable` не был у `shareTarget`; оставить как есть (вне задачи), но не по индексу.

- [ ] **Step 1:** выполнить изменения.
- [ ] **Step 2:** проверка грепом: `grep -rnE "DropdownMenu|ModalBottomSheet|AlertDialog|ExperimentalMaterial3Api" app/src/main/java/pro/depworks/frostmost/ui/main` — пусто.
- [ ] **Step 3:** `:app:testPlaystoreDebugUnitTest` и `:app:compilePlaystoreDebugKotlin` — успешно.
- [ ] **Step 4:** коммит `feat: open every home menu and dialog in FrostModal`.

---

### Task 6: Вторичные экраны

**Files:**
- Modify: `ui/subscription/SubSettingActivity.kt`, `ui/subscription/SubEditActivity.kt`, `ui/routing/RoutingSettingActivity.kt`, `ui/routing/RoutingEditActivity.kt`, `ui/perappproxy/PerAppProxyActivity.kt`, `ui/apppicker/AppPickerActivity.kt`, `ui/userasset/UserAssetActivity.kt`, `ui/userasset/UserAssetUrlActivity.kt`, `ui/backup/BackupActivity.kt`, `ui/checkupdate/CheckUpdateActivity.kt`, `ui/AboutActivity.kt`

Отображение (по одному на место из карты экранов §8.3):

| Было | Стало |
|---|---|
| `⋮` + `DropdownMenu` + `AppDropdownMenuItems(XxxMenuAction.entries)` | `⋮` открывает `FrostModal(title = заголовок экрана)` с одной группой без подписи, пункты — те же `entries` в том же порядке |
| `⋮` строки подписки (`SubSettingActivity.kt:407`) | `FrostModal(title = имя подписки)`: «Изменить», «Поделиться» (если `url` не пуст), «Удалить» (`danger`) |
| `SelectListDialog` без радио (поделиться, место резервной копии) | `FrostModal` с пунктами |
| `SelectListDialog(showRadio = true)` | `FrostChoiceModal` |
| `DeleteConfirmDialog` / `ConfirmDialog` | `FrostDeleteConfirmModal` / `FrostConfirmModal` |
| `WebDavInputDialog` → `InputDialog` | `FrostInputModal` |
| `QRCodeDialog` | `FrostQrModal` |
| `AlertDialog` обновления подписок (`SubSettingActivity.kt:260`) | `FrostModal(title = title_sub_update)`, содержимое — те же `SettingsSwitchItem`, закрытие — ✕ |
| `AlertDialog` новой версии (`CheckUpdateActivity.kt:165`) | `FrostModal`: прогресс/заметки, кнопки — как сейчас, через `FrostPrimaryButton`/`FrostTextButton` |
| `AlertDialog` лицензий (`AboutActivity.kt:154`) | `FrostModal` с `AndroidView(WebView)` высотой ≥ 300 dp |

Тексты, порядок пунктов и действия не меняются.

- [ ] **Step 1:** выполнить по экранам.
- [ ] **Step 2:** грепом по каждому из файлов — нет `DropdownMenu`, `AlertDialog`, `SelectListDialog`, `ConfirmDialog`, `InputDialog`, `QRCodeDialog`, `AppDropdownMenuItems`.
- [ ] **Step 3:** `:app:testPlaystoreDebugUnitTest`, `:app:compilePlaystoreDebugKotlin` — успешно.
- [ ] **Step 4:** коммит `feat: move secondary-screen menus and dialogs to FrostModal`.

---

### Task 7: Общие поля и редакторы серверов

**Files:**
- Modify: `ui/compose/FormFields.kt`, `ui/compose/SettingsItem.kt`, `ui/server/BaseServerActivity.kt`, `ui/server/ServerGroupActivity.kt`, `ui/server/ServerProxyChainActivity.kt`, `ui/server/ServerCustomConfigActivity.kt`
- Test: `ui/compose/FrostModalLayoutTest.kt` (добавить)

**Interfaces:**
- Produces: `FormDropdownField` с той же сигнатурой (18 мест вызова не меняются); `internal fun formChoiceSelected(options: List<String>, value: String): String?`.

Правила:

- `FormDropdownField(editable = false)`: поле `readOnly`, вся строка — одна нода с ролью `Button`, нажатие, Enter и центр пульта открывают `FrostChoiceModal(title = label, options, selected = formChoiceSelected(options, value))`. Значок в конце — `ic_expand_more_24dp`, декоративный. `ExposedDropdownMenuBox`, `menuAnchor`, `@OptIn(ExperimentalMaterial3Api::class)` и обход «фокус открывает меню» удаляются: фокус больше ничего не открывает.
- `FormDropdownField(editable = true)` (5 мест: `RoutingEditActivity.kt:240`, `ServerProxyChainActivity.kt:325`, `ServerGroupActivity.kt:327`, `SubEditActivity.kt:277, 286`): поле остаётся редактируемым; в конце — `IconButton` с именем `form_choose_from_list` («Choose from list» / «Выбрать из списка»), он открывает тот же `FrostChoiceModal`. Выбор подставляет значение через `onValueChange`.
- `SettingsEditItem` → `FrostInputModal`; `SettingsListItem` → `FrostChoiceModal` (выбор по `values`, подпись — `entries`, как сейчас).
- Редакторы серверов: `DeleteConfirmDialog` → `FrostDeleteConfirmModal`.

- [ ] **Step 1: Тесты**

```kotlin
@Test fun formChoiceMarksTheCurrentValue() = assertEquals("tcp", formChoiceSelected(listOf("tcp", "udp"), "tcp"))
@Test fun formChoiceMarksNothingForATypedValue() = assertNull(formChoiceSelected(listOf("tcp", "udp"), "quic"))
```

- [ ] **Step 2:** FAIL → реализовать → PASS.
- [ ] **Step 3:** `:app:testPlaystoreDebugUnitTest`, `:app:compilePlaystoreDebugKotlin` — успешно.
- [ ] **Step 4:** коммит `feat: open form selectors and settings choices in FrostModal`.

---

### Task 8: Удаление старых диалогов, документы, полная проверка

**Files:**
- Delete: `ui/compose/Dialog.kt`, `ui/compose/Menu.kt`
- Modify: `docs/superpowers/specs/2026-12-22-frostmost-adaptive-ui-design.md` (§5.1: радиус 24 → `FrostRadius.card`, 28 dp), `docs/superpowers/specs/2026-12-22-frostmost-screen-map.md` (§3, §8.3: окна, места), `docs/superpowers/specs/2026-11-08-fork-ui-design-map.md` (новый блок «Модальное окно»: размеры, радиус, цвета), `docs/superpowers/specs/2026-12-08-current-build.md` (поведение окон и выполненные проверки)

- [ ] **Step 1:** удалить файлы; `grep -rnE "AlertDialog|DropdownMenu|ExposedDropdownMenu|ModalBottomSheet|SelectListDialog|ConfirmDialog\(|InputDialog\(|QRCodeDialog" FrostMost/app/src/main/java/pro/depworks/frostmost/ui` — пусто (кроме `FrostConfirmModal`, `FrostDeleteConfirmModal`).
- [ ] **Step 2:** `:app:testPlaystoreDebugUnitTest`, `:app:compilePlaystoreDebugKotlin`, `:app:assemblePlaystoreDebug`, `:app:lintPlaystoreDebug` — успешно (lint — потому что снят `@OptIn`). APK проверить по времени файла.
- [ ] **Step 3:** устройство (`adb devices`, пакет `pro.depworks.frostmost`) — по каждому пункту записать результат в `current-build.md`, невыполненное — под `Not run`:
  - телефон, портрет: «Добавить», «Меню», `⋯` серверов, `⋯` сервера, удаление с `confirmsRemoval` вкл/выкл, подтверждение правил, QR;
  - телефон, альбом + клавиатура: «Добавить» и WebDAV — первое и последнее поле, «Сохранить» при открытой клавиатуре;
  - поворот с открытым «Добавить» и введённым текстом;
  - затемнение: закрывает меню, не закрывает WebDAV;
  - TalkBack: заголовок окна, пункты (одна нода, имя), ✕ «Закрыть», радио-выбор, поле-селектор;
  - клавиатура/D-pad (эмулятор ТВ): фокус на первом пункте, возврат фокуса на вызвавшую кнопку, выбор подписки на ТВ;
  - планшет или окно ≥ 600 dp: окно по центру, пункты в две колонки;
  - светлая и тёмная тема, динамический цвет вкл/выкл — на одном редакторе сервера (общий компонент `FormDropdownField`).
- [ ] **Step 4:** коммиты: код — `refactor: remove the system dialogs and menus`; документы отдельно — `docs: record FrostModal in the screen and design maps`.
- [ ] **Step 5:** `superpowers:requesting-code-review` по всей ветке, затем `superpowers:finishing-a-development-branch`.
