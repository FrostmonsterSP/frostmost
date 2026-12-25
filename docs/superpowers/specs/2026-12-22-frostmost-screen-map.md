# FrostMost — карта-макет интерфейса

Состояние на 2026-12-22, ветка `develop`; главный экран, настройки, плитка и уведомления — на 2026-12-25. Источник — код (`ui/`, `AndroidManifest.xml`) и строки
`values-ru/strings.xml`. Документ описывает **что есть**: какие экраны существуют, как между ними
переходят и как устроен каждый экран. Это не целевой дизайн.

Размеры, цвета и отступы здесь не повторяются: их меряет
[`2026-11-08-fork-ui-design-map.md`](2026-11-08-fork-ui-design-map.md). Целевой главный экран —
[`FrostMost-Design-Map-v2.md`](FrostMost-Design-Map-v2.md). Макеты ниже показывают порядок и
состав блоков, а не пропорции.

Условные обозначения: `[Кнопка]` — нажимаемый элемент, `( )` / `(•)` — радиовыбор,
`[=]` — переключатель `FrostSwitch`, `▾` — раскрывающийся заголовок, `⋮` — меню переполнения,
`…` — поле ввода `FrostTextField`.

---

## 1. Карта переходов

```text
ВХОДЫ                         ГЛАВНЫЙ ЭКРАН (MainActivity)
─────                         ────────────────────────────
Иконка лаунчера ───────────▶  ┌ Загрузка подписки (HomeDownloading)
Ярлыки лаунчера (4) ───────▶  ├ Первый запуск (HomeFirstRun)
Виджет, плитка QS ─────────▶  ├ «Групп пока нет» (HomeEmpty)
Уведомление VPN ───────────▶  └ Обычный экран ──┬─ окно «Добавить»
fmost://… (UrlSchemeActivity) ▶  Подтверждение   │    ├─ Импорт из QR-кода ─▶ Сканер
Поделиться текстом ────────▶     ссылки           │    ├─ Импорт из буфера / из файла
                                                  │    └─ Другие способы ▾ ─▶ Редактор сервера (11 типов)
                                                  ├─ окно «Меню» (кнопка ☰)
                                                  │    ├─ Обновить все подписки
                                                  │    ├─ Подписки ───────────▶ SubSettingActivity ─▶ SubEditActivity
                                                  │    ├─ Выбор приложений ──▶ PerAppProxyActivity
                                                  │    ├─ Маршрутизация ─────▶ RoutingSettingActivity ─▶ RoutingEditActivity
                                                  │    ├─ Файлы ресурсов ────▶ UserAssetActivity ─▶ UserAssetUrlActivity / Сканер
                                                  │    ├─ Настройки ─────────▶ SettingsActivity
                                                  │    ├─ Logcat ────────────▶ LogcatActivity
                                                  │    ├─ Проверить обновление ▶ CheckUpdateActivity
                                                  │    ├─ Резервирование и восстановление ▶ BackupActivity
                                                  │    ├─ О приложении ──────▶ AboutActivity ─▶ TranslatorsActivity
                                                  │    └─ Другие способы ▾ (весь список импорта)
                                                  ├─ «Настроить» на карте ──▶ SubEditActivity
                                                  ├─ «Приложения» ─▶ окно трёх вариантов ─▶ PerAppProxyActivity
                                                  ├─ «Кабинет» / «Поддержка» ▶ браузер
                                                  └─ строка сервера ⋮ «Изменить» ▶ Редактор сервера
```

Все вторичные экраны — отдельные `Activity` с верхней панелью «назад». Навигации через
`NavHost` нет; результат редактора возвращается через `ActivityResult`.

---

## 2. Главный экран (`HomeScreen.kt`)

### 2.1 Какое состояние показывается

| Условие | Что на экране |
|---|---|
| `importState == Downloading` | только «Скачиваю подписку…» с индикатором; страница не рисуется |
| серверов нет и карт нет (`shouldShowFirstRun`) | форма первого запуска (§2.4) |
| серверы есть, групп-карт нет | «Групп пока нет» + пояснение + `[Добавить]` |
| иначе | обычный экран (§2.2) |
| пришла ссылка `fmost://install-sub` | поверх — диалог «Добавить подписку «…»?» |

### 2.2 Обычный экран, телефон

```text
┌──────────────────────────────────────────┐
│ [☰]  FrostMost                [+ Добавить]│  HomeTopBar; ☰ → окно «Меню»
│ Сообщение провайдера                     │  если помещается целиком
│                                          │
│            рисунок состояния             │  HomeScene: «Мост», «Арки», «Сияние», «Кристалл»
│                                          │
│ Правила                     Россия     › │  → FrostChoiceModal
│ Приложения            Все через VPN    › │  → окно трёх вариантов
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │  HomeHeroCard; свайп = другая подписка
│ │ Название подписки ⌄ (i) [⚙ Настроить]│ │  имя → список подписок; (i), если сообщение скрыто
│ │ 87,6 ГБ  осталось из 100 ГБ          │ │
│ │ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬░░░                  │ │  обе полосы есть всегда,
│ │ до 02.01.2027                        │ │  0 — когда мерить нечего
│ │ ▬▬▬▬▬▬░░░░░░░░░░░░                   │ │
│ │  (⏻)  Подключено                     │ │  чип одного из десяти состояний
│ │       NL-1 · 84 мс ›                 │ │  сервер → окно «Серверы», или действие
│ └──────────────────────────────────────┘ │
│               • ○ ○                      │  точки — только при >1 подписке
│ [⟳ Обновить] [👤 Кабинет] [? Поддержка]  │  HomeActionRow
└──────────────────────────────────────────┘
```

Страница заливается цветом подписки только в состоянии «Подключено», блоки становятся полупрозрачными на нём.
Сбой, отмена и потеря VPN показаны внутри карты и её не сдвигают.

### 2.3 Варианты раскладки (`HomePageLayout`)

| Вариант | Когда | Раскладка |
|---|---|---|
| Вертикальный телефон | ширина до 600 dp и не больше высоты | блоки у нижнего края, рисунок над ними |
| Любое другое окно | планшет, большое окно | колонка до 720 dp, вместе с рисунком в середине; правила и приложения рядом, если хватает ширины |
| Рядом с картой | горизонтальное окно, где колонке и 112 dp под рисунок не хватает высоты | слева карта с точками, справа верхняя панель, сообщение, рисунок, правила, приложения и действия |
| Содержимое выше окна | низкое окно, крупный шрифт | рисунка нет; строки встают рядом, исчезают подписи, затем уменьшается вся страница; прокрутки нет |
| Надпись не помещается целиком (`HomeTextFit`) | узкое или низкое окно | уменьшается, переносится или исчезает второстепенное, слова не обрезаются |

От 600 dp рядом с разделом отображается FrostRail с раскрытием поверх страницы.
Внутри MainActivity стек разделов и редакторов сохраняет FrostNavigator. Выбор правила использует ruleId.
Ширина настроек после отступов определяет число колонок (две от 736 dp).

### 2.4 Первый запуск (`HomeFirstRun.kt`)

```text
┌──────────────────────────────────────────┐
│                                          │
│  Добавьте подписку                       │
│  ┌ Ссылка на подписку ─────── [Вставить]┐│
│  └──────────────────────────────────────┘│
│  Вставьте ссылку, которую дал ваш        │  при ошибке — текст ошибки красным
│  VPN-провайдер. Серверы появятся сами.   │
│                            [ Добавить ]  │  после ошибки — «Повторить»
│  Другие способы                          │  → окно «Меню» (§3.2)
│                                          │
└──────────────────────────────────────────┘
```

На ТВ ширина формы ограничена 640 dp.

---

## 3. Модальные окна главного экрана (`HomeSheets.kt`, `HomeDialogs.kt`)

Все окна — `FrostModal` (`ui/compose/FrostModal.kt`): на окне уже 600 dp — снизу, шире — по центру;
подтверждения — по центру всегда. Поверхность — страница темы, не акцент. Составы групп — данные в
`ui/main/HomeModalGroups.kt`. Раскрывающихся пунктов нет.

### 3.1 «Добавить» — кнопка `[+ Добавить]`, а также «Добавить свои правила»

```text
Добавить                                        [✕]
┌ Ссылка, конфигурация или правила ──────┐  до 4 строк
Это подписка                  [ Добавить ]  тип определяется на лету
ИМПОРТ          [QR-код] [Буфер обмена] [Файл]      результат возвращается в это же поле
СОЗДАТЬ ВРУЧНУЮ [VLESS] [VMess] [Trojan] [Shadowsocks] [Hysteria2]
                [WireGuard] [SOCKS] [HTTP] [Политика группы] [Цепочка прокси]
```

Первый запуск: «Другие способы» открывает то же окно без поля ввода (`HomeSheet.AddWithoutInput`)
и с группой «Сервис» → «Резервирование и восстановление». Если правила из поля заменяют или
дополняют текущие — `FrostConfirmModal`.

### 3.2 «Меню» — кнопка ☰

```text
Меню                                            [✕]
ПОДПИСКИ      [⟳ Обновить все подписки] [▤ Подписки]
ПОДКЛЮЧЕНИЕ   [▦ Выбор приложений] [⇄ Маршрутизация] [🗎 Файлы ресурсов] [⚙ Настройки]
СЕРВИС        [↺ Резервирование] [⤓ Проверить обновление] [≡ Logcat] [ⓘ О приложении] [+ Добавить…]
```

«Добавить…» закрывает «Меню» и открывает «Добавить» (`HomeMenuItem`).

### 3.3 Окна серверов

| Где | Что открывается |
|---|---|
| Вторая строка карты | «Серверы»: поиск, «Проверить все», список |
| `⋯` в окне «Серверы» | Проверка: TCP-задержка · Порядок: сортировать, найти выбранный · Подписка: обновить, экспорт в буфер · Очистка (опасные): удалить дубликаты, нерабочие, все · Служба: перезапуск |
| `⋮` у строки сервера | окно с именем сервера: Поделиться — QR-код, ссылка профиля, полная конфигурация (у составных — только последняя) · Профиль — изменить, удалить |
| «Удалить» | `FrostDeleteConfirmModal`, если `SettingsManager.confirmsRemoval` включён (по умолчанию да) |
| «QR-код» | `FrostQrModal` |

---

## 4. Вторичные экраны

Каркас у всех одинаковый: верхняя панель `← Заголовок  [действия] [⋮]`, ниже прокручиваемое
содержимое из карточек (`SettingsItem.kt`). У редакторов внизу закреплена `FrostSaveBar`
(«Сохранить»), «Удалить» — в верхней панели.

### 4.1 Подписки — `SubSettingActivity`

```text
← Подписки                           [⟳] [+]     обновить все · добавить → SubEditActivity
┌ Автопроверка после обновления    [=] ┐        общие флаги подписок
│ Автосортировка профилей          [=] │
└──────────────────────────────────────┘
┌ Название подписки                [=] [⋮]┐      [=] — подписка включена
│ https://…                             │      ⋮: Изменить · Поделиться (QR / ссылка) · Удалить
└──────────────────────────────────────┘
                                              «Поделиться»: предупреждение о полном доступе над выбором
```

### 4.2 Редактор подписки — `SubEditActivity` (также «Настроить» на карте)

```text
← Подписки                               [🗑]
Основное      … Название*  … URL (необязательно)  [=] Разрешать HTTP-адреса
Обновление    [=] Использовать обновление  [=] Автообновление  … Интервал, мин (≥15; по умолчанию 120)
Цепочка прокси  … Входной прокси  … Выходной прокси (с пояснениями)
Дополнительно … Фильтр названий (regex)  … User Agent  … Заголовки запроса (JSON)
[──────────────── Сохранить ────────────────]
```

### 4.3 Выбор приложений — `PerAppProxyActivity` (также «Приложения»)

```text
← Выбор приложений                 [🔍] [⋮]   ⋮: Выбрать все · Инвертировать ·
[=] Использовать выбор                            Импорт из буфера (Дополнить / Заменить) · Экспорт в буфер
[=] Обход                                       обход — выбранные идут мимо VPN
… Адрес списка приложений для обхода VPN (HTTPS)
[Обновить список обхода]                        ошибка загрузки — текстом под полем
☑ Приложение А   com.example.a                  список установленных приложений
☐ Приложение Б   com.example.b
```

`AppPickerActivity` — та же сетка без верхних настроек, для выбора пакета в правиле маршрутизации.

### 4.4 Маршрутизация — `RoutingSettingActivity` → `RoutingEditActivity`

```text
← Маршрутизация                     [+] [⋮]   ⋮: Импорт набора правил (5 пресетов) ·
… Доменная стратегия                             из буфера · из QR · Экспорт в буфер
Правила маршрутизации
┌ 🔒 Название правила   proxy      [=] ┐        🔒 — сохраняется при импорте набора
┌    Название правила   direct     [=] ┐        нажатие → редактор

← Правило                                   [🗑]
Основное  … Название*  … outboundTag (proxy / direct / block / <тег>)  [=] Постоянное
Условия   … domain  … ip  … process [выбор пакета → AppPickerActivity]  … port  … protocol  … network
[──────────────── Сохранить ────────────────]
```

### 4.5 Файлы ресурсов — `UserAssetActivity` → `UserAssetUrlActivity`

```text
← Файлы ресурсов                    [⤓] [+]    + : Добавить файлы · Добавить URL · Сканировать QR
… Источник геофайлов (необязательно)
┌ geoip.dat    дата · размер     [✎] [🗑] ┐
┌ geosite.dat  дата · размер     [✎] [🗑] ┐

← Добавить URL ресурса                      [🗑]
Основное  … Название*  … URL
[──────────────── Сохранить ────────────────]
```

### 4.6 Настройки — `SettingsActivity`

Вверху поле «Найти настройку»: запрос показывает совпадения из всех разделов, в том числе свёрнутых.

| Раздел | Содержимое |
|---|---|
| Подключение | автоподключение при загрузке, системные настройки VPN |
| Уведомления | показывать скорость, заканчивается трафик, истекает срок |
| Вид | тема, динамические цвета, рисунок на главном экране, язык |
| Остальное | подтверждать удаление, вернуть настройки по умолчанию |
| Для опытных (свёрнут) | VPN: IPv6, DNS, HTTP-прокси, обход LAN, адрес, MTU, Hev TUN · Ядро: sniffing, локальный прокси, порт и вход, DNS, журнал · Мультиплексирование · Фрагментация · Контроль соединений · Проверка серверов · Режим, root, раздача VPN |

### 4.7 Остальные экраны

| Экран | Состав |
|---|---|
| `BackupActivity` — Резервирование и восстановление | выбор места: Локально / WebDAV; «Резервирование», «Восстановление», «Поделиться конфигурацией», «Исправить хранилище профилей»; диалог настроек WebDAV (URL, пользователь, пароль, путь) |
| `LogcatActivity` | верхняя панель: поиск, обновить, копировать, поделиться, очистить; ниже — моноширинный журнал |
| `CheckUpdateActivity` | переключатель «Проверять предварительные версии», найденная версия, прогресс загрузки, «Скачать APK» / «Установить» / «Обновить»; предупреждение о чужом ключе подписи |
| `AboutActivity` | версия, уведомление о форке, Исходный код, Лицензии, Переводчики (→ `TranslatorsActivity`), Обратная связь, Политика конфиденциальности |
| `ScannerActivity` | превью камеры, фонарик, выбор изображения из галереи, старт/стоп сканера |

---

## 5. Редакторы серверов (`ui/server/`)

Общий каркас `ServerEditorScaffold` (`BaseServerActivity.kt`): верхняя панель с типом и `[🗑]`,
карточки-разделы, внизу «Сохранить».

```text
← VLESS                                     [🗑]
Основное    … Название*  … Адрес*  … Порт*
Протокол    … ID*  … Шифрование  … Режим потока (flow)          — поля зависят от типа
Транспорт   … Сеть (tcp/ws/grpc/xhttp/h2/kcp/httpupgrade) + поля выбранной сети
TLS         … TLS (none/tls/reality)  … SNI  … Отпечаток  … ALPN  [=] allowInsecure
            … echConfigList  … SHA-256 сертификата [Получить]  (Reality: ключ, ShortID, SpiderX)
[──────────────── Сохранить ────────────────]
```

| Экран | Отличие от общего каркаса |
|---|---|
| VMess, VLESS, Trojan, Shadowsocks, SOCKS, HTTP, Hysteria2, WireGuard | свой набор полей раздела «Протокол»; у SOCKS/HTTP нет транспорта |
| `ServerGroupActivity` — Политика группы | Название, тип политики, группа подписки, фильтр примечаний, тестировать исходящие, резервное подключение |
| `ServerProxyChainActivity` — Цепочка прокси | список участников с выбором профиля, «добавить» и «удалить» у каждого звена |
| `ServerCustomConfigActivity` — Своя конфигурация | Название и многострочное поле «Данные» (JSON) |

---

## 6. Поверхности вне приложения

| Поверхность | Что делает |
|---|---|
| Ярлыки лаунчера | FrostMost (переключить), импорт из QR (`ScScannerActivity`), запуск (`ScStartActivity`), остановка (`ScStopActivity`) |
| Виджет (`WidgetProvider`) | кнопка включения/выключения и состояние |
| Плитка быстрых настроек (`QSTileService`) | переключение VPN; название всегда «FrostMost», с API 29 под ним состояние или имя сервера |
| Уведомление службы | заголовок — состояние, текст — сервер, скорость (если включена); «Отключить» и «Переподключить»; значок меняется на `ic_stat_proxy` / `ic_stat_direct` по трафику |
| «VPN отключился» (отдельный канал) | причина, идёт ли трафик напрямую, «Включить» |
| Уведомления подписки | заканчивается трафик, истекает срок |
| Ссылки `fmost://` (`UrlSchemeActivity`) | `install-config`, `install-sub`, `add`, `crypt`, `routing`, `split`; также «Поделиться» текстом в приложение |
| Tasker (`TaskerActivity`, `TaskerReceiver`) | внешнее управление; удаляется по Legacy-плану |
| Android TV | баннер в лаунчере, главный экран по тем же правилам (§2.3) |

---

## 7. Замечания, найденные при составлении карты

Оба замечания закрыты: окна `HomeSheet.Ways` в коде больше нет, источники в
[карте размеров](2026-11-08-fork-ui-design-map.md) приведены к нынешним файлам.

---

## 8. Карта для исполнителей: где что в коде

Ссылки ведут на строку объявления на 2026-12-22. Планируемые изменения —
[`2026-12-22-frostmost-adaptive-ui-design.md`](2026-12-22-frostmost-adaptive-ui-design.md).

### 8.1 Главный экран

| Блок | Код | Что изменится по дизайну |
|---|---|---|
| Сборка экрана и выбор состояния | [HomeScreen.kt:98](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L98) | хост разделов, классы ширины |
| Раскладка зон | HomeFixedZoneLayout, FrostWindowClass, FrostRailHost | — |
| Верхняя панель, меню, «Добавить» | HomeTopBar, MenuButton в FrostRail.kt, AddButton | — |
| Рисунок | `HomeScene`, `HomeSceneModel.kt` и четыре сцены в `ui/main/scene/` | логотип провайдера |
| Пейджер и список подписок | `HomeSubscriptionPager.kt`: `HomeSubscription`, `SubscriptionsWindow` | — |
| Карта, трафик и срок, статус и сервер | `HomeHeroCard.kt`: `HomeHeroCard`, `SubscriptionFigures`, `StatusPanel` | — |
| Состояния и вторая строка | `HomeModels.kt` (`HomeStatus`, `HomeLine`), `HomeSwitchModel.kt` | — |
| Окно причины сбоя | `HomeIssueWindows.kt`: `IssueWindow`, `issueReport` | — |
| Кнопка включения, «Настроить» | `HeroPowerControl.kt`: `FrostPowerControl`, `ConfigureChip` | — |
| Ряд действий | [HomeActionRow, HomeScreen.kt:693](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L693) | — |
| «Приложения» | SectionRow и AppsWindow в HomeConfiguration.kt | — |
| Сообщение провайдера | ProviderMessage в HomeScreen.kt | — |
| Список конфигурации | [HomeConfigurationList, HomeConfiguration.kt:77](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L77) | без раскрытий |
| Секция «Правила» | RulesRow и SectionRow в HomeConfiguration.kt | — |
| Окно «Серверы» | StatusPanel (вход) и ServersWindow | — |
| Заголовок секции | heading в HomeConfigurationList | — |
| Строки серверов | ServerRow в HomeServerRows.kt | — |
| Первый запуск, загрузка, подтверждение ссылки | [HomeFirstRun.kt:55](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L55), [HomeDownloading :160](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L160), [HomeLinkConfirm :177](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L177) | «Другие способы» → окно «Добавить» |
| Нижние окна | [HomeSheetHost, HomeSheets.kt:75](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L75), [AddSheetContent :203](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L203), [MoreSheetContent :276](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L276), [WaysSheetContent :306](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L306) | `FrostModal`; `Ways` удаляется |
| Пункты меню и импорта | [MainDestination.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDestination.kt), [HOME_MORE_ITEMS, HomeModels.kt:42](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L42), [ImportMenuAction, MainImportMenu.kt:13](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L13), [MainMoreMenuAction :29](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L29), [ServerMenuAction :42](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L42) | группы окон |
| Диалоги главного | [rememberHomeDialogs, HomeDialogs.kt:72](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeDialogs.kt#L72), [MainDialogs.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDialogs.kt), [ShareMethodDialog, MainImportMenu.kt:76](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L76) | `FrostConfirmModal` / `FrostModal` |
| Переходы на экраны | [MainActivity.navigateTo :199](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainActivity.kt#L199) | хост разделов |

### 8.2 Дизайн-система

| Компонент | Код |
|---|---|
| Поверхность и пара цветов | [FrostSurface.kt:81](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostSurface.kt#L81), [FrostSurfaceColors :33](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostSurface.kt#L33) |
| Кнопки | [FrostPrimaryButton, FrostComponents.kt:47](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostComponents.kt#L47), [FrostTextButton :120](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostComponents.kt#L120) |
| Структура экранов | [FrostSectionTitle, FrostStructure.kt:40](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostStructure.kt#L40), [FrostSaveBar :62](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostStructure.kt#L62), [FrostEmptyNote :89](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostStructure.kt#L89) |
| Поле ввода | [FrostTextField, FormFields.kt:102](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FormFields.kt#L102) |
| Переключатель, строки настроек | [FrostSwitch, SettingsItem.kt:488](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/SettingsItem.kt#L488) |
| Тема, шкалы | [Theme.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/Theme.kt), [FrostShapes.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostShapes.kt), [FrostSpacing.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostSpacing.kt), [FrostTypography.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FrostTypography.kt), [Motion.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/Motion.kt) |
| Каркас `Activity` | [BaseComponentActivity.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/base/BaseComponentActivity.kt), [HelperBaseComponentActivity.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/base/HelperBaseComponentActivity.kt) (файлы, документ, сканер, разрешения) |
| Каркас редактора сервера | [ServerEditorScaffold, BaseServerActivity.kt:497](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt#L497) |
| Тесты контраста | [ColourSchemeTest.kt](../../../FrostMost/app/src/test/java/pro/depworks/frostmost/ui/compose/ColourSchemeTest.kt), [HomeModelsTest.kt](../../../FrostMost/app/src/test/java/pro/depworks/frostmost/ui/main/HomeModelsTest.kt) |

### 8.3 `FrostModal`: перенос выполнен

Все места, перечисленные здесь до 2026-12-22, переведены на `FrostModal` и его варианты
(`FrostConfirmModal`, `FrostDeleteConfirmModal`, `FrostInputModal`, `FrostChoiceModal`,
`FrostActionModal`, `FrostQrModal`). `Dialog.kt` и `Menu.kt` удалены; в `ui/` нет `AlertDialog`,
`DropdownMenu`, `ExposedDropdownMenu` и `ModalBottomSheet`. Поле-селектор форм (`FormDropdownField`)
открывает `FrostChoiceModal`; редактируемое поле открывает список отдельной кнопкой «Выбрать из списка».

### 8.4 Экраны: `Activity` и функция экрана

Функции экрана уже отделены от `Activity`, поэтому хост разделов может показывать их напрямую.

| Экран | Функция | Привязка к `Activity` |
|---|---|---|
| Настройки | [SettingsScreen, SettingsActivity.kt:105](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L105) | системные настройки VPN |
| Подписки / редактор | [SubSettingScreen :119](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L119), [SubEditScreen :120](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubEditActivity.kt#L120) | id подписки — `subId` |
| Выбор приложений / пакета | [PerAppProxyScreen :141](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyActivity.kt#L141), [AppPickerScreen :118](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/apppicker/AppPickerActivity.kt#L118) | результат выбора пакета |
| Маршрутизация / правило | RoutingSettingScreen, RoutingEditScreen по ruleId | — |
| Файлы ресурсов / URL | [UserAssetScreen :260](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetActivity.kt#L260), [UserAssetUrlScreen :135](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetUrlActivity.kt#L135) | выбор файла, сканер; id — `assetId` |
| Logcat | [LogcatScreen :140](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/logcat/LogcatActivity.kt#L140) | — |
| Обновление | [CheckUpdateScreen :103](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/checkupdate/CheckUpdateActivity.kt#L103) | установщик APK |
| Резервирование | [BackupScreen :187](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/backup/BackupActivity.kt#L187) | выбор и создание файла |
| О приложении / переводчики | [AboutScreen :65](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AboutActivity.kt#L65), [TranslatorsScreen :54](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/TranslatorsActivity.kt#L54) | — |
| Сканер | [ScannerScreen :157](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/ScannerActivity.kt#L157) | камера; остаётся отдельной `Activity` |
| Редакторы серверов | [ServerGroupScreen :214](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerGroupActivity.kt#L214), [ProxyChainScreen :192](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerProxyChainActivity.kt#L192), [ServerCustomConfigScreen :206](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerCustomConfigActivity.kt#L206), остальные — через [BaseServerActivity](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt) | GUID — `guid`, группа — `subscriptionId` |

### 8.5 Тесты UI-логики

[`app/src/test/java/.../ui/main/`](../../../FrostMost/app/src/test/java/pro/depworks/frostmost/ui/main/): `HomeWindowTest`, `FrostRailTest`, `FrostSectionHostTest`,
`HomeRoutingTest`, `MainImportMenuTest` (группы окон — уже проверяет `HomeModalGroups.kt`),
`HomeModelsTest`, `HomeServerRowModelsTest`, `HomeSwitchModelTest`, `PendingSwitchTest`.
