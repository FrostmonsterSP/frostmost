# FrostMost — карта-макет интерфейса

Состояние на 2026-12-22, ветка `develop`. Источник — код (`ui/`, `AndroidManifest.xml`) и строки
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
                                                  ├─ окно «Меню» (знак бренда)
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
                                                  ├─ «Приложения с обходом» ▶ PerAppProxyActivity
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
│ [◆]  FrostMost                [+ Добавить]│  HomeTopBar; ◆ — знак бренда → окно «Меню»
│      Отключено                            │  под названием — статус VPN
├──────────────────────────────────────────┤ ─┐
│ ┌──────────────────────────────────────┐ │  │
│ │ Название подписки       [⚙ Настроить]│ │  │  HomeHeroCard в HorizontalPager:
│ │ Ручная группа (только у ручной)      │ │  │  свайп влево/вправо = другая подписка
│ │ 12,4 ГБ                              │ │  │
│ │ ▬▬▬▬▬▬▬▬▬▬▬▬░░░░░░  трафик           │ │  │  обе полосы рисуются всегда,
│ │ из 50 ГБ / Без лимита                │ │  │  0 — когда мерить нечего
│ │ ▬▬▬▬▬▬░░░░░░░░░░░░  срок             │ │  │
│ │ до 02.01.2027 / срока нет            │ │  │  неподвижная
│ │ ┌────────┐  Отключено                │ │  │  зона
│ │ │  ⏻     │  Сервер «NL-1» · 84 мс    │ │  │  подключения
│ │ │Включить│                           │ │  │
│ │ └────────┘                           │ │  │
│ └──────────────────────────────────────┘ │  │
│               • ○ ○                      │  │  точки — только при >1 подписке
│ [⟳ Обновить] [🏠 Кабинет] [? Поддержка]  │  │  HomeActionRow, «Кабинет»/«Поддержка» — если URL есть
│ Приложения с обходом        Выключено  › │  │  → PerAppProxyActivity
│ ⚠ Сервер не отвечает…   [Другой сервер]  │  │  HomeIssueStrip, если есть проблема
│ ✉ Сообщение провайдера (2 строки)…       │  │  HomeAnnounceStrip, нажатие разворачивает
├──────────────────────────────────────────┤ ─┘
│ Правила ▾                 Россия         │  ─┐ HomeConfigurationList — один LazyColumn,
│   (•) Россия                             │   │ единственный владелец прокрутки
│   ( ) Всё через VPN                      │   │
│   ( ) Иран                               │   │ строки — только когда секция раскрыта
│   ( ) Китай, белый список                │   │
│   ( ) Китай, чёрный список               │   │ «Свои правила» появляется, если
│   [Добавить свои правила]                │   │ текущий набор не совпал ни с одним
├──────────────────────────────────────────┤   │
│ Серверы ▾        NL-1   [▶ Проверить] [⋮]│   │ прокручивается
│   … Поиск серверов                       │   │
│   NL-1                        [84 мс] [⋮]│   │ выбранная строка — тоном выше
│   vless/tcp · nl1.example:443            │   │
│   DE-2                        [ — ]   [⋮]│   │
└──────────────────────────────────────────┘ ─┘
  [Переключаюсь на «…»            Отменить]    HomeUndoBar, поверх низа после смены подписки
```

Пока VPN включён, подключается или идёт отмена переключения, вся страница (и системные бары)
окрашивается в акцент подписки, знак бренда становится белым, блоки — полупрозрачными на акценте.

### 2.3 Варианты раскладки (`HomeZonePolicy`)

| Политика | Когда | Раскладка |
|---|---|---|
| `Fixed` | обычное окно | как в §2.2: верх неподвижен, ниже прокручивается список |
| `ScrollAll` | высота окна `< 480 dp` | прокручивается вся страница, список рисуется без `LazyColumn` |
| `TelevisionColumns` | ТВ, окно от `840×360 dp` | общая верхняя панель, под ней две колонки: слева карта и действия (`HomeTelevisionSubscription`, подписки — меню для пульта), справа правила и серверы |
| открыта клавиатура (поиск серверов) | любая, кроме открытого окна | неподвижная зона прячется, чтобы результатам поиска хватило места |
| `LARGE_FONT_SCALE` и крупнее | крупный шрифт | три действия карты — по строке на каждое; у «Добавить» остаётся только значок |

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

## 3. Нижние окна главного экрана (`HomeSheets.kt`)

Все окна — `ModalBottomSheet`, раскрытые полностью, на обычной поверхности темы (не на акценте).

### 3.1 «Добавить» — кнопка `[+ Добавить]`, а также «Добавить свои правила»

```text
Добавить
┌ Ссылка, конфигурация или правила ──────┐  до 4 строк
└────────────────────────────────────────┘
Это подписка                                тип определяется на лету:
                              [ Добавить ]  подписка / конфигурации / правила / не распознано
┌ Импорт из QR-кода ─────────────────────┐
┌ Импорт из буфера обмена ───────────────┐  результат QR, буфера и файла
┌ Импорт из файла ───────────────────────┐  возвращается в это же поле
┌ Другие способы                       ▾ ┐
   Политика группы · Цепочка прокси ·       раскрывается: ручное создание профиля
   VMess · VLESS · Shadowsocks · SOCKS ·    → редактор сервера (§5)
   HTTP · Trojan · WireGuard · Hysteria2
```

Если правила из поля заменяют или дополняют текущие — подтверждающий диалог.

### 3.2 «Меню» — знак бренда и «Другие способы» первого запуска

```text
Меню
┌ ⟳ Обновить все подписки ───────────────┐
┌ ▤ Подписки ────────────────────────────┐
┌ ▦ Выбор приложений ────────────────────┐
┌ ⇄ Маршрутизация ───────────────────────┐
┌ 🗎 Файлы ресурсов ──────────────────────┐
┌ ⚙ Настройки ───────────────────────────┐
┌ ≡ Logcat ──────────────────────────────┐
┌ ⤓ Проверить обновление ────────────────┐
┌ ↺ Резервирование и восстановление ─────┐
┌ ⓘ О приложении ────────────────────────┐
┌ + Другие способы                     ▾ ┐  раскрывает все 13 способов импорта
```

Пункт `Promotion` в меню не попадает (`HOME_MORE_ITEMS`).

### 3.3 Меню и диалоги серверов

| Где | Что открывается |
|---|---|
| `⋮` в заголовке «Серверы» | Перезапуск службы · Удалить профили · Удалить дубликаты · Удалить нерабочие · Экспорт в буфер · Найти выбранный · Сортировать по тесту · TCP-задержка · Реальная задержка · Обновить подписку |
| `⋮` у строки сервера | QR-код · Копировать ссылку профиля · Копировать полную конфигурацию · Изменить · Удалить (у составных профилей нет первых двух) |
| «Удалить» | подтверждение, если `SettingsManager.confirmsRemoval` включён (по умолчанию да) |
| «QR-код» | диалог с картинкой QR |

---

## 4. Вторичные экраны

Каркас у всех одинаковый: верхняя панель `← Заголовок  [действия] [⋮]`, ниже прокручиваемое
содержимое из карточек (`SettingsItem.kt`). У редакторов внизу закреплена `FrostSaveBar`
(«Сохранить»), «Удалить» — в верхней панели.

### 4.1 Подписки — `SubSettingActivity`

```text
← Подписки                           [⟳] [+]     обновить все · добавить → SubEditActivity
┌ Автопроверка после обновления    [=] ┐        общие флаги подписок
│ Автоудаление нерабочих после теста [=]│
│ Автосортировка профилей          [=] │
│ Уведомлять: заканчивается трафик [=] │
│ Уведомлять: истекает срок        [=] │
└──────────────────────────────────────┘
┌ Название подписки                [=] [⋮]┐      [=] — подписка включена
│ https://…                             │      ⋮: Изменить · Поделиться (QR / ссылка) · Удалить
└──────────────────────────────────────┘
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

### 4.3 Выбор приложений — `PerAppProxyActivity` (также «Приложения с обходом»)

```text
← Выбор приложений                 [🔍] [⋮]   ⋮: Выбрать все · Инвертировать · Автовыбор ·
[=] Использовать выбор                            Импорт из буфера · Экспорт в буфер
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

Одна длинная прокручиваемая страница из карточек-разделов:

| Раздел | Содержимое |
|---|---|
| Настройки интерфейса | показывать скорость, подтверждать удаление, профили в два столбца, вкладка «Все», динамические цвета, язык, тема |
| Настройки VPN | IPv6, предпочитать IPv6, локальный DNS, FakeDNS, VPN DNS, дополнительный HTTP-прокси, обход LAN, адрес интерфейса, MTU, Hev TUN и его журнал/таймаут |
| Настройки ядра | sniffing, routeOnly, локальный прокси, доступ из LAN, динамический порт, порт/логин/пароль, SOCKS5 UDP, удалённый и прямой DNS, DNS hosts, журнал, определение доменов |
| Мультиплексирование | включение, TCP- и XUDP-соединения, QUIC |
| Фрагментирование | включение, пакеты, длина, интервал, максимум фрагментов |
| Контроль соединений | интервалы и параметры leastPing / leastLoad |
| Расширенные | автоподключение при загрузке, системные настройки VPN, сервис реальной задержки, параллельность тестов, сервис проверки соединения |
| Режим | режим (VPN / только прокси), справка, root-режим, раздача VPN по точке доступа (root) |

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
| Плитка быстрых настроек (`QSTileService`) | переключение VPN |
| Уведомление службы | имя сервера, скорость (если включена); значок меняется на `ic_stat_proxy` / `ic_stat_direct` по трафику |
| Уведомления подписки | заканчивается трафик, истекает срок |
| Ссылки `fmost://` (`UrlSchemeActivity`) | `install-config`, `install-sub`, `add`, `crypt`, `routing`, `split`; также «Поделиться» текстом в приложение |
| Tasker (`TaskerActivity`, `TaskerReceiver`) | внешнее управление; удаляется по Legacy-плану |
| Android TV | баннер в лаунчере, двухколоночный главный экран (§2.3) |

---

## 7. Замечания, найденные при составлении карты

- `HomeSheet.Ways` (окно «Другие способы» с QR, файлом, резервной копией и ручной настройкой)
  описано в `HomeSheets.kt`, но ни один путь его не открывает: «Другие способы» первого запуска
  ведёт в «Меню» (`HomeScreen.kt`, `onOtherWays = { sheet = HomeSheet.More }`). Пункт
  «Резервирование и восстановление» там тоже есть, поэтому человек не застревает, но окно —
  мёртвый код.
- `MainDrawerContent` (`MainDrawer.kt`) нигде не вызывается: бокового меню нет, из файла
  используется только `enum MainDestination`.
- Пункт `Promotion` остаётся в `MainDestination` и в `MainActivity`, но в меню не показывается;
  убирается Legacy-планом.
- Карта размеров `2026-11-08-fork-ui-design-map.md` в шапке и §3.7 ещё ссылается на удалённые
  `HomeCardPager.kt`, `HomeStrips.kt`, `MainServerPager.kt`, `MainBottomBar.kt` и на шторку
  серверов; сейчас эти роли у `HomeSubscriptionPager.kt`, `HomeScreen.kt` и `HomeConfiguration.kt`.

---

## 8. Карта для исполнителей: где что в коде

Ссылки ведут на строку объявления на 2026-12-22. Планируемые изменения —
[`2026-12-22-frostmost-adaptive-ui-design.md`](2026-12-22-frostmost-adaptive-ui-design.md).

### 8.1 Главный экран

| Блок | Код | Что изменится по дизайну |
|---|---|---|
| Сборка экрана и выбор состояния | [HomeScreen.kt:98](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L98) | хост разделов, классы ширины |
| Раскладка зон | [HomeFixedZoneLayout, HomeScreen.kt:594](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L594), [homeZonePolicy, :577](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L577) | `TelevisionColumns` → класс ширины `Expanded` |
| Верхняя панель, знак, «Добавить» | [HomeTopBar :366](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L366), [BrandMark :425](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L425), [AddButton :512](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L512) | — |
| Пейджер и карта подписки | [HomeSubscriptionPager :169](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L169), [HomeHeroCard :272](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L272) | строка сообщения провайдера |
| Полосы трафика и срока | [SubscriptionFigures :439](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L439) | — |
| Кнопка включения, «Настроить» | [FrostPowerControl, HeroPowerControl.kt:81](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HeroPowerControl.kt#L81), [ConfigureChip :151](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HeroPowerControl.kt#L151) | компактный вид для мини-кнопки |
| Статус и сервер | [StatusPanel :555](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L555), [ServerAndPing :636](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L636) | — |
| Ряд действий | [HomeActionRow, HomeScreen.kt:693](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L693) | — |
| «Приложения с обходом» | [HomeBypassAppsRow :460](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L460) | — |
| Полоса проблемы | [HomeIssueStrip :855](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L855) | «Другой сервер» прокручивает к списку |
| Сообщение провайдера | [HomeAnnounceStrip :916](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L916), данные — [HomeCard.announce, HomeModels.kt:19](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L19) | удаляется, переезжает в карту |
| Полоса отмены | [HomeUndoBar :964](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L964) | — |
| Список конфигурации | [HomeConfigurationList, HomeConfiguration.kt:77](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L77) | без раскрытий |
| Секция «Правила» | [RoutingSectionHeader :367](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L367), [RoutingSectionRows :394](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L394), [RoutingRow :707](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L707), [OwnRulesRow :757](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L757) | одна строка + `FrostChoiceModal` |
| Секция «Серверы» | [ServersSectionHeader :421](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L421), [ServersSectionRows :453](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L453), [ServerSearchField :799](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L799) | всегда открыта |
| Заголовок секции | [SectionHeader :568](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L568), состояние — [HomeSectionState, HomeSections.kt:15](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSections.kt#L15) | шеврон и `HomeSectionState` удаляются |
| Строки серверов | [ServerRowList, HomeServerRows.kt:51](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeServerRows.kt#L51), [ServerRow :81](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeServerRows.kt#L81), [ServerRowMenu :189](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeServerRows.kt#L189) | меню → окно |
| ТВ-вариант карты | [HomeTelevisionSubscription.kt:31](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeTelevisionSubscription.kt#L31) | меню подписок → окно |
| Первый запуск, загрузка, подтверждение ссылки | [HomeFirstRun.kt:55](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L55), [HomeDownloading :160](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L160), [HomeLinkConfirm :177](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L177) | «Другие способы» → окно «Добавить» |
| Нижние окна | [HomeSheetHost, HomeSheets.kt:75](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L75), [AddSheetContent :203](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L203), [MoreSheetContent :276](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L276), [WaysSheetContent :306](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L306) | `FrostModal`; `Ways` удаляется |
| Пункты меню и импорта | [MainDestination, MainDrawer.kt:37](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDrawer.kt#L37), [HOME_MORE_ITEMS, HomeModels.kt:42](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L42), [ImportMenuAction, MainImportMenu.kt:13](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L13), [MainMoreMenuAction :29](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L29), [ServerMenuAction :42](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L42) | группы окон |
| Диалоги главного | [rememberHomeDialogs, HomeDialogs.kt:72](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeDialogs.kt#L72), [MainDialogs.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDialogs.kt), [ShareMethodDialog, MainImportMenu.kt:76](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L76) | `FrostConfirmModal` / `FrostModal` |
| Переходы на экраны | [MainActivity.navigateTo :199](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainActivity.kt#L199) | хост разделов |
| Неиспользуемое боковое меню | [MainDrawerContent, MainDrawer.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDrawer.kt) | удалить вместе с переносом `MainDestination` |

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

### 8.3 Что переезжает в `FrostModal`: полный список

Системные диалоги ([Dialog.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/Dialog.kt): `ConfirmDialog` :101, `DeleteConfirmDialog` :167, `InputDialog` :198, `QRCodeDialog` :274, `SelectListDialog` :310):

| Экран | Места |
|---|---|
| Главный | [HomeSheets.kt:117](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L117), [HomeFirstRun.kt:178](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeFirstRun.kt#L178), [HomeDialogs.kt:65](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeDialogs.kt#L65), [MainDialogs.kt:37–58](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDialogs.kt#L37), [MainImportMenu.kt:88](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L88) |
| Подписки | [SubSettingActivity.kt:216, 232, 239, 260](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L216), [SubEditActivity.kt:299](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubEditActivity.kt#L299) |
| Маршрутизация | [RoutingSettingActivity.kt:329](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingSettingActivity.kt#L329), [RoutingEditActivity.kt:317](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingEditActivity.kt#L317) |
| Выбор приложений | [PerAppProxyActivity.kt:317](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyActivity.kt#L317) |
| Файлы ресурсов | [UserAssetActivity.kt:367](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetActivity.kt#L367), [UserAssetUrlActivity.kt:215](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetUrlActivity.kt#L215) |
| Резервирование | [BackupActivity.kt:266, 278, 290, 297, 340](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/backup/BackupActivity.kt#L266) |
| Обновление, О приложении | [CheckUpdateActivity.kt:165](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/checkupdate/CheckUpdateActivity.kt#L165), [AboutActivity.kt:154](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AboutActivity.kt#L154) |
| Редакторы серверов | [BaseServerActivity.kt:547](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt#L547), [ServerGroupActivity.kt:337](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerGroupActivity.kt#L337), [ServerProxyChainActivity.kt:362, 370](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerProxyChainActivity.kt#L362), [ServerCustomConfigActivity.kt:525](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerCustomConfigActivity.kt#L525) |
| Строки настроек | [SettingsItem.kt:360, 409](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/SettingsItem.kt#L360) |

Выпадающие меню (`DropdownMenu`, [AppDropdownMenuItems, Menu.kt](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/Menu.kt), `ExposedDropdownMenuBox`):

| Экран | Места |
|---|---|
| Главный | [HomeConfiguration.kt:697](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L697) (список серверов), [HomeServerRows.kt:205](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeServerRows.kt#L205) (строка), [HomeTelevisionSubscription.kt:61](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeTelevisionSubscription.kt#L61) |
| Вторичные экраны | [SubSettingActivity.kt:407](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L407), [RoutingSettingActivity.kt:246](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingSettingActivity.kt#L246), [PerAppProxyActivity.kt:208](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyActivity.kt#L208), [AppPickerActivity.kt:174](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/apppicker/AppPickerActivity.kt#L174), [UserAssetActivity.kt:291](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetActivity.kt#L291) |
| Поля-селекторы форм | [FormFields.kt:207](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/compose/FormFields.kt#L207) |
| Нижние окна | [HomeSheets.kt:85](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L85) (`ModalBottomSheet`) |

### 8.4 Экраны: `Activity` и функция экрана

Функции экрана уже отделены от `Activity`, поэтому хост разделов может показывать их напрямую.

| Экран | Функция | Привязка к `Activity` |
|---|---|---|
| Настройки | [SettingsScreen, SettingsActivity.kt:105](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L105) | системные настройки VPN |
| Подписки / редактор | [SubSettingScreen :119](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L119), [SubEditScreen :120](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubEditActivity.kt#L120) | id подписки — `subId` |
| Выбор приложений / пакета | [PerAppProxyScreen :141](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyActivity.kt#L141), [AppPickerScreen :118](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/apppicker/AppPickerActivity.kt#L118) | результат выбора пакета |
| Маршрутизация / правило | [RoutingSettingScreen :199](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingSettingActivity.kt#L199), [RoutingEditScreen :111](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingEditActivity.kt#L111) | сканер QR; **правило открывается по `position`** ([:59](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingEditActivity.kt#L59)) — перевести на id |
| Файлы ресурсов / URL | [UserAssetScreen :260](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetActivity.kt#L260), [UserAssetUrlScreen :135](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetUrlActivity.kt#L135) | выбор файла, сканер; id — `assetId` |
| Logcat | [LogcatScreen :140](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/logcat/LogcatActivity.kt#L140) | — |
| Обновление | [CheckUpdateScreen :103](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/checkupdate/CheckUpdateActivity.kt#L103) | установщик APK |
| Резервирование | [BackupScreen :187](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/backup/BackupActivity.kt#L187) | выбор и создание файла |
| О приложении / переводчики | [AboutScreen :65](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AboutActivity.kt#L65), [TranslatorsScreen :54](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/TranslatorsActivity.kt#L54) | — |
| Сканер | [ScannerScreen :157](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/ScannerActivity.kt#L157) | камера; остаётся отдельной `Activity` |
| Редакторы серверов | [ServerGroupScreen :214](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerGroupActivity.kt#L214), [ProxyChainScreen :192](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerProxyChainActivity.kt#L192), [ServerCustomConfigScreen :206](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerCustomConfigActivity.kt#L206), остальные — через [BaseServerActivity](../../../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt) | GUID — `guid`, группа — `subscriptionId` |

### 8.5 Тесты UI-логики

[`app/src/test/java/.../ui/main/`](../../../FrostMost/app/src/test/java/pro/depworks/frostmost/ui/main/): `HomeZonePolicyTest` (заменится тестом классов ширины),
`HomeSectionsTest` (уйдёт вместе с `HomeSectionState`), `MainImportMenuTest` (группы окон),
`HomeModelsTest`, `HomeServerRowModelsTest`, `HomeSwitchModelTest`, `PendingSwitchTest`.
