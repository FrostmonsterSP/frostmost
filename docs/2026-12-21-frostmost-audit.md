# Ревизия FrostMost Android · 21 декабря 2026

Ветка develop, коммит `6d292384`, [1.0.2rc1+SHA, код 762](../FrostMost/app/build.gradle.kts#L21). Сравнение с upstream/master `c149b06c`. Статический разбор исходников, манифеста, ресурсов, спецификаций и планов. Ссылки указывают на строки этого снимка. Наличие реализации не доказывает её работу на устройстве.

**Первыми исправить** запись значений заголовков в журнал, пересылку их на другой хост, запуск VPN кнопкой перезапуска и ошибочное обвинение сервера при сбое запуска. **Первыми убрать** внешний список 2dust, автоматику удаления серверов и остатки Promotion. Они отделимы от базового подключения.

## Как проведена граница

По заданию общее [«сохраняется полностью»](superpowers/specs/2026-11-07-friendly-fork-ui-design.md#L29) больше не даёт функции права остаться. Основание для сохранения — конкретный сценарий в [таблице функций](superpowers/specs/2026-11-07-friendly-fork-ui-design.md#L151), [текущем контракте](superpowers/specs/2026-12-08-current-build.md#L7), [матрице приёмки](superpowers/plans/2026-12-08-frostmost-compatibility-baseline.md#L37) или целевой спецификации. Упоминание в инвентаризации, заметке о переименовании или аудите цветов само по себе не считаю требованием. Поэтому Tasker попал в удаление, а виджет, WebDAV и цепочки остались. По решению № 11 поддержка root снималась, хотя в исходной матрице этот режим указан; 25 декабря 2026 года это отменено, root остаётся. Поздние решения по интерфейсу имеют приоритет над ранним макетом.

Единица ревизии — самостоятельная возможность пользователя или автоматическое действие. Для сетевых параметров «убрать» означает убрать отдельное управление и навязывание общих значений. Сохранить чтение старых настроек и исполнение явно заданных параметров профиля. Нужна проверка старого ZIP и подключения до удаления любой ветки, читающей сохранённые данные.

## Legacy

На 22 декабря 2026 года согласованы все 18 решений. [Единый план переработки](superpowers/plans/2026-12-22-frostmost-legacy.md) связывает их с этапами и проверками. Описания текущего поведения относятся к снимку кода, решения — к будущим изменениям.

### 1. Promotion и старое меню

**Согласовано — удалить полностью.** Удалить Promotion, старое боковое меню и связанные неиспользуемые ресурсы. Сохранить MainDestination и меню логотипа. Заменить тест исключения Promotion проверкой состава и порядка действующих команд. Видимое меню должно остаться прежним.

- **Что это** — Рекламная ссылка в прежнем боковом меню.
- **Как влияет на наш UX** — Сейчас пользователь её не видит. Удаление не изменит навигацию.
- **Почему следует убрать** — При изменении меню ссылку легко вернуть случайно. Отказ от рекламы уже согласован.
- **Объём изменений** — [Promotion в старом меню](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainDrawer.kt#L43), [переход](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainActivity.kt#L210) и [адрес](../FrostMost/app/src/main/java/pro/depworks/frostmost/AppConfig.kt#L141). [В текущем меню уже скрыт](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L42). Удалить и неиспользуемую разметку MainDrawerContent.
- **Что сохранить** — Перенести используемый enum MainDestination и сохранить [меню логотипа](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L288). [Прямое решение об удалении](superpowers/specs/2026-11-07-friendly-fork-ui-design.md#L169).

### 2. Автовыбор приложений по списку 2dust

**Согласовано — полностью удалить механизм 2dust.** Убрать команду, загрузку, адрес, [встроенную копию](../FrostMost/app/src/main/assets/proxy_package_name), особые правила Google и WebView и поиск по подстроке. Сохранить уже применённый выбор и URL пользователя. [Собственный список рекомендаций FrostMost включён в план](superpowers/plans/2026-12-08-split-subscription.md#рекомендуемый-список-frostmost).

- **Что это** — Клиент скачивает готовый список и отдельно обрабатывает приложения Google и WebView.
- **Как влияет на наш UX** — Команда заменяет ручной выбор. В режиме обхода отмечаются приложения вне списка проксирования. Поиск по подстроке может ошибочно включить пакет с похожим именем.
- **Почему следует убрать** — Один явно заданный источник и точное сравнение имён делают обход предсказуемым.
- **Объём изменений** — [Автовыбор приложений](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyViewModel.kt#L214) из [чужого proxy.txt](../FrostMost/app/src/main/java/pro/depworks/frostmost/AppConfig.kt#L135), особые правила для Google и WebView и [поиск пакета по подстроке](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AppSelection.kt#L43).
- **Что сохранить** — Ручной выбор, точное сопоставление, собственный HTTPS-список и fmost://split.

### 3. Массовый выбор и обмен списком через буфер

**Согласовано — сохранить массовые команды и переработать обмен через буфер.** «Выбрать всё» и инверсия действуют только на отображаемые приложения. Импорт и экспорт используют [формат подписки FrostMost](superpowers/plans/2026-12-08-split-subscription.md#подписка-на-обход-vpn) с одним полным именем пакета на строку и точным сопоставлением. Перед применением предложить «Дополнить» или «Заменить». Сохранить текущий режим include или bypass.

- **Что это** — Массовые команды меняют выделение только у видимых приложений. [Экспорт](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyViewModel.kt#L269) записывает режим первой строкой, но [импорт](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyViewModel.kt#L290) использует текущий режим.
- **Как влияет на наш UX** — В режиме обхода повторный импорт собственного списка может поменять выбор на противоположный.
- **Почему меняем формат** — Один список можно переносить между устройствами и использовать для подписки. Массовые команды экономят нажатия при выборе по фильтру.
- **Объём изменений** — [Команды выбора и обмена через буфер](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyActivity.kt#L82). Проверить повторный импорт после экспорта в обоих режимах, дополнение без дублей, замену и отмену без изменения выбора.
- **Что сохранить** — При миграции учитывать [старый формат](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L59). Режимы include и bypass явно нужны.

### 4. Автозапуск VPN

**Сделано 25 декабря 2026 года, на телефоне не проверено.** Ниже — исходное решение.

**Согласовано — восстанавливать последнее состояние VPN.** После перезагрузки устройства или обновления FrostMost возобновлять подключение, только если VPN работал до события. Если пользователь отключил VPN, оставить его выключенным.

- **Что это** — Сейчас одна настройка запускает подключение при загрузке устройства и после замены APK, если выбран сервер.
- **Как влияет на наш UX** — Пользователь сохраняет привычное подключение после перезагрузки, а ручное отключение остаётся в силе при обновлении.
- **Почему меняем** — Наличие выбранного сервера само по себе не означает, что VPN был включён.
- **Объём изменений** — Переработать [автозапуск](../FrostMost/app/src/main/java/pro/depworks/frostmost/receiver/BootReceiver.kt#L28) и проверить [события загрузки и обновления](../FrostMost/app/src/main/AndroidManifest.xml#L298). Отличать ручное отключение от остановки службы самой системой. Проверить оба состояния после каждого события и исключить повторный запуск при разблокировке.
- **Что сохранить** — Планирование обновлений [SubscriptionUpdater](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionUpdater.kt#L37) должно работать независимо от автозапуска VPN.

### 5. Tasker и Locale

**Удалено 25 декабря 2026 года.** Предупреждение не понадобилось: по словам владельца, таких пользователей нет. Ниже — исходное решение, ссылки на код ведут к удалённым файлам.

**Согласовано — удалить интеграцию Tasker и Locale.** В ближайшую очистку включить редактор действий и приёмник внешних команд. Заранее предупредить пользователей, что существующие сценарии перестанут управлять FrostMost. На будущее запланирована [встроенная автоматизация подключения](superpowers/plans/2026-12-21-connection-automation.md).

- **Что это** — Внешние сценарии выбирают профиль, запускают и останавливают службу.
- **Как влияет на наш UX** — Соединение может измениться по команде другого приложения. После удаления существующие сценарии перестанут работать.
- **Почему следует убрать** — Отдельная интеграция требует поддерживать внешние команды и привязки профилей. Для быстрого ручного управления уже есть системные кнопки.
- **Объём изменений** — [Tasker/Locale](../FrostMost/app/src/main/AndroidManifest.xml#L325), [выбор профиля и команды](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/shortcut/TaskerActivity.kt#L62), [внешний приёмник](../FrostMost/app/src/main/java/pro/depworks/frostmost/receiver/TaskerReceiver.kt#L21). [Заметка о перепривязке](superpowers/specs/2026-12-08-current-build.md#L15) описывает последствие переименования.
- **Что сохранить** — Четыре ярлыка, плитку, виджет и TV. Объявить прекращение поддержки существующих автоматизаций.

### 6. Автоматическая очистка и сортировка серверов

**Согласовано — по умолчанию сохранять порядок провайдера.** Провайдер может намеренно расставлять серверы по приоритету. При обновлении принимать новый порядок из подписки. Результаты замеров не должны менять исходную последовательность или состав группы.

- **Проверка** — оставить ручной замер и необязательную автоматическую проверку после обновления. Недоступность показывать в списке. Убрать автоматическое удаление во всех режимах, включая случаи, когда старый флаг сохранён.
- **Скрытие** — вместо удаления отдельных серверов управляемой подписки предложить «Скрыть сервер» с возможностью вернуть его. Массовое удаление не должно затрагивать серверы подписки. Для добавленных вручную профилей оставить обычное удаление.
- **Сортировка** — только в расширенных настройках конкретной подписки. Варианты — «В порядке провайдера» по умолчанию, «По задержке» и «По названию». При явном выборе автоматически пересортировывать только отображение. Не перезаписывать [список GUID](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L648), не менять выбранный сервер и привязки Auto Route.
- **Объём изменений** — переработать [обновление подписки](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/SubscriptionUpdateService.kt#L129), [завершение проверки](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/CoreTestService.kt#L165), [общие переключатели](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L252) и [ручную очистку](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainViewModel.kt#L1017). Сохранить расписание и оба уведомления. [Обновление всех](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubscriptionsViewModel.kt#L89) отвязать от общего флага.
- **Приёмка** — проверить две подписки с разными настройками, неудачный замер, обновление со сменой порядка у провайдера, восстановление скрытого сервера и возврат к последнему порядку провайдера после отключения сортировки.

### 7. Дополнительные действия с подпиской

**Согласовано — сохранить передачу подписки и ручную перестановку карточек. Управление цепочками переработать в отдельном этапе.**

- **7.1. Передача подписки.** Сохранить [QR-код и копирование ссылки](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubSettingActivity.kt#L214). До показа QR-кода или копирования предупреждать, что получатель получит доступ ко всей подписке. В будущем учитывать запрет провайдера на передачу. Отправка отдельного профиля остаётся самостоятельным действием.
- **7.2. Порядок карточек.** Сохранить [ручную перестановку подписок](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubscriptionsViewModel.kt#L81). Порядок карточек выбирает пользователь. Внутри каждой подписки по умолчанию действует порядок провайдера. [Служебная группа](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionGroupOrder.kt#L22) всегда последняя, в том числе после перетаскивания.
- **Название служебной группы.** На всех экранах заменить стандартное [Default](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SettingsManager.kt#L670) на «Manual» в EN и «Ручные сервера» в RU. Определять группу по [DEFAULT_SUBSCRIPTION_ID](../FrostMost/app/src/main/java/pro/depworks/frostmost/AppConfig.kt#L20). Сохранить идентификатор, серверы и пользовательские названия. На [карточке](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSubscriptionPager.kt#L371) не дублировать новое название подписью «Ручная группа». Проверить смену языка и обновление старой установки.
- **7.3. Цепочки прокси.** Убрать [входной и выходной прокси](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubEditActivity.kt#L270) из обычного редактора, сохранив работу существующих цепочек. В будущем перенести управление в расширенные настройки подписки, заменить [поиск профилей по именам](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigContextBuilder.kt#L217) привязкой по GUID и предусмотреть управление провайдером с учётом разрешений. Самостоятельный профиль Proxy Chain, фильтр, User-Agent и заголовки сохранить.

### 8. Две колонки и группа «Все»

**Согласовано — удалить оба переключателя и виртуальную группу «Все».** Убрать создание общей группы и передачу устаревшей настройки колонок на главный экран. При сохранённом выборе «Все» открывать группу выбранного сервера, а при её отсутствии — первую доступную. Сохранить выбор сервера, порядок подписок и команду «Обновить все подписки».

- **Что это** — Два переключателя управляют старым представлением списка серверов.
- **Как влияет на наш UX** — На главном экране переключение может не дать видимого результата.
- **Почему следует убрать** — Настройки обещают поведение, которое текущий экран не воспроизводит.
- **Объём изменений** — [Две колонки и псевдогруппу «Все»](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L266). Первое значение попадает в [состояние](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainContract.kt#L29), потребителя в Home не найдено. Второе [добавляется](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainRepository.kt#L148), но [исключается при выборе](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L135).
- **Что сохранить** — Адаптивную раскладку, реальные группы и отдельную команду обновления всех.

### 9. Геолокация IP и параметры теста

**Согласовано — убрать автоматический запрос IP и страны, сохранить адрес проверки в расширенных настройках и убрать ручное управление параллельностью.**

- **9.1. IP и страна.** Удалить [дополнительный запрос](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SpeedtestManager.kt#L56) после [замера задержки активного соединения](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreServiceManager.kt#L384) и [редактор адреса API](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L718). [Главный экран](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeScreen.kt#L120) использует только задержку. Проверить, что результат приходит без обращения к сервису геолокации.
- **9.2. Адрес проверки.** Оставить [выбор URL](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L705) в расширенных настройках. Сохранить пользовательское значение. При проверке учитывать, что этот адрес также [использует балансировщик](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L1270). Недоступность одного тестового адреса может исказить оценку серверов.
- **9.3. Параллельность.** Убрать ручной ввод количества одновременных проверок. Сохранить [ограничение параллелизма](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SettingsManager.kt#L421), TCPing и реальную проверку задержки.
- **В планах** — [диагностика по запросу, рекомендации провайдера и адаптивная параллельность](superpowers/plans/2026-12-22-connection-diagnostics.md).

### 10. Скорость в уведомлении

**Согласовано — уведомление со скоростью.** Показывать статус подключения, имя сервера, одну строку со скоростью загрузки и отдачи и действие «Отключить». Отдельные режимы отображения и строки Proxy/Direct не нужны.

- **Как влияет на наш UX** — Пользователь видит активность подключения без расшифровки технических обозначений. Пример строки — «↓ 12,4 МБ/с  ↑ 1,2 МБ/с».
- **Расчёт** — суммировать [учтённый ядром трафик](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/NotificationManager.kt#L246) Proxy и Direct отдельно для загрузки и отдачи. Не включать в показатель трафик приложений, которые обходят ядро.
- **Объём изменений** — пересмотреть [переключатель скорости](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L252) и [обновление уведомления](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/NotificationManager.kt#L47). Сохранить [динамические значки](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/NotificationManager.kt#L180) и [паузу при выключенном экране](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreServiceManager.kt#L550).
- **Приёмка** — проверить оба направления, одновременный трафик Proxy и Direct, простой и возврат после разблокировки. Сохранить пользовательские поля [stats и policy.system в Xray JSON](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L113), счётчики тарифа и оповещения о лимитах.

### 11. Раздача подключения в локальную сеть

**Изменено 25 декабря 2026 года: функции root остаются.** Пункт «Удалить» ниже отменён. Остальное в силе: логин и пароль локального прокси, раздача по явному выбору и приёмка.

**Исходное решение — удалить все функции root, сохранить раздачу прокси другим устройствам.** Для локального прокси FrostMost по умолчанию генерировать случайные логин и пароль. Авторизация действует и при работе только на самом устройстве.

- **Удалить (отменено)** — [режим root для телефона](../FrostMost/app/src/main/AndroidManifest.xml#L254), [ветку запуска](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/LauncherManager.kt#L112), [раздачу через root](../FrostMost/app/src/main/java/pro/depworks/frostmost/root/RootLanSharing.kt#L26), связанные команды, правила маршрутизации и [настройки root](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L744). При обновлении и восстановлении ZIP старые флаги не должны приводить к вызовам su или незаметному переключению режима.
- **Сохранить** — VPN, proxy-only и [доступ к прокси из сети](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L463). По умолчанию слушать только локальный адрес. Разрешать внешние подключения по явному выбору пользователя, независимо от root.
- **Что меняется для пользователя** — для подключения другого устройства понадобятся адрес, порт и учётные данные. Сейчас [при отсутствии любого поля](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L547) ядро получает noauth. Предлагается создавать уникальную пару один раз на установку, хранить её целиком, сохранять существующую полную пару и не открывать сетевой доступ при ошибке генерации или сохранения.
- **Приёмка** — проверить локальный доступ, второе устройство с верными, неверными и пустыми данными, повторный запуск и обновление старой установки. Проверить использование одной пары в [HEV](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/TProxyService.kt#L64), [подписках](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L560) и [обновляторе](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/UpdateCheckerManager.kt#L96). Проверить отсутствие секретов в журналах.

### 12. Локальный прокси и параметры VPN-интерфейса

**Согласовано — сохранить системный HTTP-прокси выключенным по умолчанию.** Управление локальным прокси вынести в отдельный раздел расширенных настроек. Системный HTTP-прокси и разрешение подключаться из локальной сети действуют независимо.

- **Доступ к прокси** — показывать фактический адрес, порт и логин с возможностью копирования, пароль скрывать до явного показа. Случайные логин и пароль генерировать один раз при первой установке. Сохранять между запусками, разрешить ручное изменение и повторную генерацию. Перед сменой предупредить о необходимости перенастроить другие устройства.
- **Порт и UDP** — сохранить [ручной выбор порта и переключатель случайного порта](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L471). По умолчанию использовать постоянный порт и [включить UDP](../FrostMost/app/src/main/java/pro/depworks/frostmost/AppConfig.kt#L183).
- **Параметры VPN** — сохранить [обход локальной сети](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L371). Адрес VPN-интерфейса и MTU оставить в расширенных настройках. Сохранить [выключенный по умолчанию переключатель HTTP-прокси](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L125) и явный выбор пользователя при обновлении.
- **Приёмка** — проверить оба положения переключателя с авторизацией. [Android получает адрес и порт](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/CoreVpnService.kt#L254), поэтому нужно отдельно проверить подключение приложений через системный HTTP-прокси. Проверить работу HEV и обновлятора после смены учётных данных.
- **В планах** — QR-код для подключения другого устройства к локальному прокси. Перед показом предупредить, что код содержит данные доступа.

### 13. DNS, IPv6 и журнал ядра

**Согласовано — сохранить сетевые настройки, добавить пресеты DNS, объединить переключатели IPv6 и перенести журнал ядра в диагностику.**

- **DNS** — оставить выбор DNS для прокси и прямых соединений. Сохранить [исходные значения](../FrostMost/app/src/main/java/pro/depworks/frostmost/AppConfig.kt#L154) Cloudflare DoH для прокси и 1.1.1.1 для прямых соединений и VPN. Предложить Cloudflare, Google, Quad9, Яндекс, AdGuard DNS и собственный сервер. В расширенные настройки перенести [DNS интерфейса VPN, локальный DNS, FakeDNS](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L340), [hosts и способ разрешения доменов серверов](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L522).
- **IPv6** — заменить [два переключателя](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L326) одной расширенной настройкой. Варианты — «Только IPv4» по умолчанию, «IPv4 + IPv6» и «Предпочитать IPv6». Проверить отдельно [маршруты VPN](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/CoreVpnService.kt#L222) и [выбор адреса сервера](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L1098). Выключенный IPv6 на интерфейсе сам по себе не гарантирует выбор IPv4 для подключения к серверу.
- **Журнал Xray** — перенести [настройку уровня](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L528) в «Диагностику». Оставить warning по умолчанию, включать подробный журнал временно и автоматически возвращать стандартный уровень.
- **Приёмка** — проверить чистую установку, переход со всех четырёх комбинаций старых флагов IPv6, сохранение пользовательского DNS, импорт профиля со своим DNS и восстановление ZIP. Не менять параметры подключения при миграции без явного выбора пользователя.
- **В планах** — наследование DNS от провайдера подписки с приоритетом пользовательского переопределения и автоматический режим IPv6 с проверкой доступности сети.

### 14. HEV и определение назначения трафика

**Согласовано — разместить выбор движка и его параметры в глубине расширенных настроек.** Предлагаемый путь — «Настройки → Расширенные → VPN → TUN». На основном экране настроек переключателя TUN не будет.

- **Движок VPN** — вместо [переключателя HEV](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L397) использовать выпадающий список HEV и Xray TUN. Сохранить [HEV по умолчанию](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SettingsManager.kt#L495) и прежний выбор при обновлении. Другие движки рассматривать по итогам [сравнительных испытаний](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L41).
- **Параметры движка** — показывать только применимые к выбранному движку. Для HEV оставить [тайм-ауты чтения и записи](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/TProxyService.kt#L88) TCP 300 с и UDP 60 с по умолчанию. [Уровень журнала HEV](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L410) перенести в «Диагностику», по умолчанию warn.
- **Расширенные настройки маршрутизации** — сохранить [определение домена и режим «Домен только для маршрутизации»](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L434). По умолчанию sniffing включён, routeOnly выключен. Сохранять параметры импортированных конфигураций.
- **Приёмка** — проверить оба движка, сохранение выбора, правила домена и IP с [FakeDNS](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L559) и без него. Для [маршрутизации Xray по приложениям](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SettingsManager.kt#L518) проверить Android 10+, встроенный Xray TUN и включённый routeOnly. Отдельно проверить обычный обход VPN приложениями.

### 15. Mux, фрагментация и Observatory

**Согласовано — убрать глобальные настройки Mux, фрагментации и Observatory.** Параметры транспорта задаются для профиля, проверки доступности — для правила или группы. Сохранять параметры провайдера в импортированном Xray JSON.

- **15.1. Mux** — убрать [общие настройки Mux, XUDP и QUIC](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L546). Для самостоятельно созданных профилей поместить их в глубокие расширенные настройки профиля. Учитывать [ограничения протокола и транспорта](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreOutboundBuilder.kt#L47), включая XHTTP.
- **15.2. Фрагментация** — перенести [выбор пакетов, длины, интервала и maxSplit](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L585) в тот же раздел ручного профиля. Проверить [применимость к TLS и REALITY](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreOutboundBuilder.kt#L617).
- **15.3. Observatory** — убрать [глобальную панель](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L629). Параметры проверки задавать для конкретной [группы балансировки](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreConfigManager.kt#L1264) или [правила Auto Route](superpowers/specs/2026-12-15-subscription-extensions-design.md#L105) с учётом выбранной стратегии.
- **Приёмка** — сравнить конфигурации старых профилей до и после миграции. Не копировать старые глобальные значения во все подписки. Проверить, что изменение одного профиля или интервала одной группы не затрагивает остальные, а повторный импорт сохраняет явные параметры провайдера.

### 16. Отпечаток сертификата и Browser Dialer

**Согласовано — сохранить закрепление сертификатов и Browser Dialer.** Получение отпечатка перенести из редактора в диагностику. Ручной ввод отпечатка и выбор Browser Dialer поместить в глубокие расширенные настройки профиля.

- **16.1. Отпечаток сертификата** — убрать [автозаполнение с сервера](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt#L403). Сохранить импорт и экспорт отпечатков, включая [Hysteria2](../FrostMost/app/src/main/java/pro/depworks/frostmost/fmt/Hysteria2Fmt.kt#L39), и [проверку закреплённого значения](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreOutboundBuilder.kt#L588). В [диагностике](superpowers/plans/2026-12-22-connection-diagnostics.md#сравнение-отпечатков-сертификатов) сравнивать полученный SHA-256 с ожидаемым без изменения профиля.
- **16.2. Browser Dialer** — по умолчанию выключен. Показывать [выбор механизма](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/BaseServerActivity.kt#L270) только для [WebSocket и XHTTP](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/server/ServerUiState.kt#L172). Сохранить [WebView и OkHttp](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/CoreServiceManager.kt#L202).
- **Приёмка** — проверить, что открытие и повторное сохранение прежнего профиля без изменения транспорта сохраняет отпечаток и режим Browser Dialer. Проверить подключение в обоих режимах и при выключенном Browser Dialer.

### 17. Вспомогательные переходы и экран переводчиков

**Согласовано — сохранить системные настройки VPN, заменить внешнюю справку пояснениями в интерфейсе и переработать раздел «О приложении».**

- **17.1. Настройки Android** — перенести [переход в системные настройки VPN](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L698) в расширенные настройки VPN. Сохранить системный запрос разрешения при подключении.
- **17.2. Режимы работы** — убрать [ссылку на Wiki Mode](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/settings/SettingsActivity.kt#L739). Под вариантами «VPN» и «Только прокси» объяснить, что первый создаёт VPN-подключение для приложений устройства, а второй запускает локальный прокси без VPN.
- **17.3. Авторство** — убрать [отдельный экран переводчиков](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/TranslatorsActivity.kt#L54). Сохранить сведения об авторах оригинального проекта и [участниках переводов](../FrostMost/app/src/main/assets/translators.json#L1) в «Благодарностях и авторах».
- **17.4. Поддержка** — разделить [обратную связь с разработчиками FrostMost](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AboutActivity.kt#L117) и поддержку провайдера на карточке подписки. Канал связи с разработчиками пока не выбран.
- **План раздела «О приложении»** — показывать название и версию. В «Помощи» разместить частые вопросы, обратную связь и сообщение об ошибке. В «О проекте» собрать исходный код, историю изменений, благодарности, лицензии и политику конфиденциальности. В «Обновлениях» оставить проверку обновлений.

### 18. Очистка хранилища, отправка журнала и QR для ресурсов

**Согласовано — перенести обслуживание хранилища в диагностику, сохранить просмотр и экспорт журнала с обязательным обезличиванием, удалить QR-импорт источников геофайлов.**

- **18.1. Хранилище** — перенести [ручную очистку](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/backup/BackupActivity.kt#L250) в «Диагностика → Обслуживание хранилища». Сначала показать число найденных записей без изменения данных. Удалять только после подтверждения. Сохранить [защиту выбранного профиля и недоступных для чтения данных](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/OrphanProfileCleaner.kt#L20). Не связывать очистку с проверкой доступности серверов.
- **18.2. Журнал** — сохранить просмотр. Для [экспорта](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/logcat/LogcatActivity.kt#L87) и [копирования](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/logcat/LogcatViewModel.kt#L54) удалять секреты и персональные данные. Перед передачей показывать обезличенное содержимое. Добавить [диагностический отчёт](superpowers/plans/2026-12-22-connection-diagnostics.md#отчёт-и-обслуживание-хранилища). Передача только по действию пользователя.
- **18.3. Геофайлы** — удалить [сканирование QR для источника ресурсов](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetActivity.kt#L193). Сохранить добавление по URL и из файла, а также QR для профилей и подписок. На будущее предусмотреть рекомендации источников геофайлов от провайдера подписки.

## Чего не хватает в текущем клиенте

| Приоритет и требование | Расхождение в коде | Критерий исправления |
|---|---|---|
| P0 · [секреты в логах](superpowers/specs/FrostMost-UX-UI-Change-Spec-v2.md#L48) | [HttpUtil](../FrostMost/app/src/main/java/pro/depworks/frostmost/util/HttpUtil.kt#L176) подставляет значение каждого пользовательского заголовка в debug-сообщение. [LogUtil](../FrostMost/app/src/main/java/pro/depworks/frostmost/util/LogUtil.kt#L55) передаёт разрешённый уровнем текст Android. [Загрузка файлов](../FrostMost/app/src/main/java/pro/depworks/frostmost/util/HttpUtil.kt#L303) пишет полный URL при ошибках, в том числе [для пользовательских ресурсов](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/userasset/UserAssetViewModel.kt#L119). | Проверить синтетическими маркерами в Authorization, query и пути при ошибках, перенаправлениях и debug. В журнале и тексте исключений маркеров нет. |
| P0 · [перенаправления](superpowers/specs/2026-12-15-subscription-extensions-design.md#L375) | [Цикл загрузки](../FrostMost/app/src/main/java/pro/depworks/frostmost/util/HttpUtil.kt#L156) заново добавляет пользовательские заголовки при переходе. [Разрешение Location](../FrostMost/app/src/main/java/pro/depworks/frostmost/util/HttpUtil.kt#L261) не ограничивает схему и хост. | Не пересылать секреты чужому origin. Для расширений и HTTPS-списка отклонять переход на HTTP. Проверить цепочку из нескольких переходов. |
| P0 · [независимость статусов](superpowers/specs/FrostMost-UX-UI-Change-Spec-v2.md#L23) | [Любая StateStartFailure](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainViewModel.kt#L180) приводит к [ServerUnreachable](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSwitchModel.kt#L165) и [«Сервер не отвечает»](../FrostMost/app/src/main/res/values-ru/strings.xml#L631). [Ошибка замера](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeModels.kt#L119) также перекрывает признак работающего VPN. | Ошибку локального запуска, остановку, доступность сервера и состояние VPN показывать независимо. Проверить отказ запуска без сетевой пробы и неудачную пробу при работающем VPN. |
| P1 · [перезапуск только активного соединения](superpowers/specs/FrostMost-UX-UI-Change-Spec-v2.md#L116) | [Меню выдаёт все команды](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L69), [обработчик](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainActivity.kt#L161) вызывает [restartServiceOrStart](../FrostMost/app/src/main/java/pro/depworks/frostmost/core/LauncherManager.kt#L68). Если служба не ответила, выполняется запуск. | При отключении команда недоступна с объяснением для TalkBack. Если служба остановилась между открытием меню и нажатием, VPN остаётся выключенным. |
| P0 · [имя подписки](superpowers/specs/FrostMost-UX-UI-Change-Spec-v2.md#L38) | [При создании](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L611) фрагмент URL становится именем. [Profile-Title](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L730) заменяет только «import sub». Точное совпадение полного URL уже обрабатывается. | Проверить импорт ссылки с #именем и отличающимся заголовком. При первом импорте приоритет у заголовка, затем у ручного переименования. |
| P1 · [WireGuard из файла](superpowers/plans/2026-12-08-frostmost-compatibility-baseline.md#L12) | [Файл](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainActivity.kt#L296) идёт через черновик. [Классификатор](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ImportClassifier.kt#L68) отправляет любой начальный символ «[» в JSON. Обычный [Interface] с [Peer] до [готового парсера](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L377) не доходит. | Сквозной тест «файл → классификация → профиль → повторный экспорт». Сохранить распознавание JSON-массивов и правил. |
| P1 · [восстановление после ошибки](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L20) | [performRestore](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/backup/BackupViewModel.kt#L188) пишет прямо в MMKV, считает любой count > 0 успехом и выставляет перезапуск даже при нуле. Полнота снимка и возврат старых данных не подтверждены. | Проверить частичный ZIP, повреждение одного хранилища и прерывание. При отказе сохранить исходные GUID, выбор, сырые профили, правила и настройки. |
| P2 · [время успешной синхронизации приложений](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L57) | Есть [ручной запуск](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyViewModel.kt#L105), [периодический](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionUpdater.kt#L102) и [запись набора и режима с откатом](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/MmkvManager.kt#L890). Общей отметки последнего успеха не нашёл. Пустая строка в ручном обновлении отвергается. | Сохранять время успешной проверки, в том числе неизменного списка. Дать отключить URL и фоновую задачу с сохранением выбора. |

## Отдельный этап Android по расширениям подписки

[План от 15 декабря](superpowers/plans/2026-12-15-subscription-extensions.md#L13) ограничен форматом в панели. В репозитории `frostmost-panel` на ревизии `2391443` см. отчёт `docs/acceptance/client-compatibility.md` и примеры `go/internal/subscriptions/testdata/`. [Условие передачи](superpowers/plans/2026-12-15-subscription-extensions.md#L245) включает сравнение на клиентах, оно остаётся открытым. Ниже работа на будущее, её отсутствие не означает провал этапа панели.

1. **Форматы.** [Сейчас](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L333) JSON определяется поиском строк inbounds, outbounds и routing. Нужен [структурный разбор](superpowers/specs/2026-12-15-subscription-extensions-design.md#L38) полного объекта, массива и одиночного outbound. Сохранить исходный конфиг, порядок и обычные URI/Base64. Проверить, что непригодный ответ не вытесняет рабочую группу.
2. **Auto Route.** Нужен [отдельный список](superpowers/specs/2026-12-15-subscription-extensions-design.md#L63) из заголовка и Xray JSON с именем, кандидатами, стратегией, интервалом и резервом. До фильтрации и сортировки разрешать номера в GUID внутри группы. Связи обновлять вместе с профилями. [Существующие группы политик и цепочки](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L17) этого импорта не дают.
3. **Период и обновление.** [Читаются пять заголовков](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L541), включая Announce. Добавить [Profile-Update-Interval](superpowers/specs/2026-12-15-subscription-extensions-design.md#L166) с переводом часов в минуты и сохранением явного выбора. Для [FrostMost-Period-Start](superpowers/specs/2026-12-15-subscription-extensions-design.md#L194) считать долю от пополнения. [Расчёт от второго числа](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainSubscriptionInfo.kt#L115) оставить запасным.
4. **Локальные правила и приложения.** В [SubscriptionItem](../FrostMost/app/src/main/java/pro/depworks/frostmost/dto/entities/SubscriptionItem.kt#L3) нет групповых источников, переопределений и политики объединения. [Добавление маршрутов](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/RoutingRulesetAdd.kt#L20) и [глобальный split](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainViewModel.kt#L727) решают другие задачи. Нужны [региональные пресеты, merge/replace и include/bypass](superpowers/specs/2026-12-15-subscription-extensions-design.md#L223), приоритет локального выбора, применение при смене активной группы и возврат общих настроек после удаления.
5. **Провайдер и доверие.** В [парсере метаданных](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionInfoParser.kt#L37) нет [идентичности, имени, обычного и тёмного логотипа](superpowers/specs/2026-12-15-subscription-extensions-design.md#L296). Нужны [согласие, режим «только серверы», отключение управления, доверенные ключи, проверка Detached JWS, актуальности и ревизии](superpowers/specs/2026-12-15-subscription-extensions-design.md#L363). При потере подписи сохранить последнюю доверенную версию. Регистрация, одноразовая активация, привязка устройства и отзыв требуют согласования с панелью.

## Что уже есть и должно остаться

- [Настройка подписки](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/subscription/SubEditActivity.kt#L209), [ручные протоколы, Policy Group, Proxy Chain, проверки и массовые действия](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/MainImportMenu.kt#L13), [экспорт профилей](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/ProfileConfigManager.kt#L66), [редактор и порядок правил](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/routing/RoutingSettingActivity.kt#L218) прямо перечислены в [дизайне](superpowers/specs/2026-11-07-friendly-fork-ui-design.md#L82). Перечень форматов см. в [матрице](superpowers/plans/2026-12-08-frostmost-compatibility-baseline.md#L10). Упоминание Hysteria в модели не обязывает добавлять схему hysteria://.
- [Inline-секции](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeConfiguration.kt#L77), [действия строки](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeServerRows.kt#L189), [оповещения об исчерпании и сроке](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionUsageAlerts.kt#L77), [подавление повторов](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionUsageAlerts.kt#L147) реализованы. Старые описания недостающих объявлений и уведомлений устарели. Возвращать шторку серверов и тумблер обхода на главную не требуется по [поздней карте](superpowers/specs/2026-11-08-fork-ui-design-map.md#L581).
- [Шесть хостов](../FrostMost/app/src/main/AndroidManifest.xml#L200) включают два прежних. [crypt](superpowers/specs/2026-12-08-current-build.md#L64) зарезервирован, шифрование сейчас не обещано. [Строгий и терпимый разбор split](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SplitAppList.kt#L10) относятся к разным входам. У routing [подтверждение уже говорит о добавлении](../FrostMost/app/src/main/java/pro/depworks/frostmost/ui/main/HomeSheets.kt#L119), устарела [фраза в описании](superpowers/specs/2026-12-08-current-build.md#L72).
- [VPN, proxy-only, TV, уведомления, ZIP/WebDAV и обновление](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L18) заданы явно. [StoreUpdateChecker](../FrostMost/app/src/main/java/pro/depworks/frostmost/handler/StoreUpdateChecker.kt#L71) остаётся заглушкой, [текущий контракт](superpowers/specs/2026-12-08-current-build.md#L111) предусматривает GitHub. Нативное обновление через магазины не ставлю в обязательный план.

## Незакрытая приёмка и самостоятельный клиент

- **Координатор сеанса.** [Первый срез волны 2](superpowers/plans/2026-12-08-standalone-frostmost-execution.md#L84) уже описывает снимок профиля. [HEV](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/TProxyService.kt#L46) игнорирует Boolean запуска, [остановка](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/TProxyService.kt#L105) тоже не проверяет результат. [VPN-служба](../FrostMost/app/src/main/java/pro/depworks/frostmost/service/CoreVpnService.kt#L105) не получает подтверждения готовности обоих компонентов. Нужны единое состояние для UI, плитки и уведомления, владение FD, защита от устаревших событий сети, проверка остановки во время запуска и повтора после сбоя.
- **Выбор TUN открыт.** [План эксперимента](superpowers/specs/2026-12-08-standalone-frostmost-design.md#L41) требует HEV, встроенный TUN Xray и tun2proxy на одном устройстве. Записать обрывы Telegram и длительного TCP, восстановление при Wi-Fi ↔ мобильная сеть, DNS/UDP/IPv6, память и размер APK. Причина симптома не установлена.
- **Not run** — в этой статической ревизии сборки и тесты не запускались. [Предыдущие 398/399](superpowers/specs/2026-12-08-current-build.md#L138) относятся к другому прогону. Повторить из FrostMost/ `./gradlew :app:testPlaystoreDebugUnitTest :app:testFdroidDebugUnitTest`, проверить [PendingSwitchTest](../FrostMost/app/src/test/java/pro/depworks/frostmost/ui/main/PendingSwitchTest.kt#L1) в полном наборе.
- **Not run** — для [проверок обновления](superpowers/specs/2026-12-08-current-build.md#L142) нужны подписанные APK и тестовая установка с данными. Пройти 1.0.1 → rc1 для обеих дистрибуций, universal и ABI, загрузку через прокси, чужую подпись, старый ZIP и WebDAV. Для следующего стабильного релиза учитывать [минимум 763](superpowers/specs/2026-12-08-current-build.md#L88).
- **Not run** — без прогона на телефоне и TV нет подтверждения [доступности, IME, поворота, D-pad и динамической палитры](superpowers/specs/2026-11-08-fork-ui-design-map.md#L605), фактического обхода VPN после ручного и периодического обновления, переходов по ссылкам, поведения при смене сети и импорта примеров панели. Для проверки обхода сравнить трафик двух приложений до и после обновления и после некорректного ответа.

## Порядок работ

[План переработки FrostMost](superpowers/plans/2026-12-22-frostmost-legacy.md) объединяет все 18 решений. Для реализации сначала подготовить регрессионные проверки на синтетических данных и устранить ошибки работы с секретами. Затем менять хранение, службы и интерфейс с проверкой обновления старых установок.
