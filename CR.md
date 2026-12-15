# FrostMost Privacy Policy / Политика конфиденциальности FrostMost

Effective date / Дата вступления в силу: 15 December 2026 / 15 декабря 2026 г.

Русская версия — ниже.

## English

FrostMost is an open-source Android client for proxy and VPN connections, based on v2rayNG. This policy covers the FrostMost app only. FrostMost is a separate project: the v2rayNG developers do not run it and are not responsible for it.

### In short

- The app has no account, advertising, analytics or crash reporting.
- The FrostMost developer runs no server that receives data from the app.
- FrostMost does not provide VPN servers. You add them yourself, and their operators have their own policies.

### What is stored on your device

Servers, subscriptions, routing rules, the list of apps that bypass the VPN, settings, and WebDAV details if you enter them. This data may contain passwords and access keys. It is kept in the app's private storage and is not additionally encrypted by the app.

If backup is enabled in Android, the system may copy app data to your backup account. You can turn this off in the Android settings.

### What the app connects to

Every service below sees your IP address or, when the request goes through the VPN, the address of the VPN server. It also receives ordinary request data.

- **Your VPN servers.** They carry the traffic you send through them. The server operator can see the addresses you connect to and any traffic that is not encrypted.
- **Your subscriptions.** The app requests the addresses you add, by hand and automatically (every 120 minutes by default for a new subscription). The provider receives the subscription address, which may contain your access token, and, unless you set another User-Agent, the app identifier and version.
- **DNS servers.** They receive the domain names being looked up. The servers are listed in the settings and can be changed; the defaults include Cloudflare and AliDNS.
- **Connection test.** The app opens a Google test page or the address you set, then asks api.ip.sb, or the service you set, for the country and IP address of the connection.
- **GitHub.** Used to check for and download app updates, download routing data files, and fetch an app list when you ask for automatic selection.
- **Addresses you provide.** The app list subscription, routing rule files, and WebDAV, where your backup is uploaded. A backup contains your servers and settings, so use storage you trust.

Each of these services handles data under its own policy.

### Permissions

- **VPN:** to route device traffic through the server you choose.
- **List of installed apps:** to let you choose which apps use or bypass the VPN. The list is not sent anywhere.
- **Camera:** to scan QR codes. Images are processed on the device and are not sent.
- **Installing apps:** to open the Android installer for a downloaded update. Android asks you to confirm.
- **Notifications, background work and start on boot:** to show the connection state, update subscriptions and restore the connection if you enabled that.
- **Network and local network access:** to connect and to follow network changes.

### Logs and messages to the developer

Logs stay on the device until you copy or send them yourself. They may contain server addresses and other sensitive data, so check them first. Issues on GitHub are public. If you write by email, your address and message are used only to reply and to fix the problem.

### Deleting data

You can delete servers and subscriptions in the app. Clearing the app data or uninstalling the app removes what it stores on the device. Delete exported backups, WebDAV copies and Android system backups separately.

### Children

The app is not directed at children, and the developer does not knowingly collect their data.

### Changes

Changes are published in this file. Its history is available in the project repository.

### Contact

frostmost@depworks.pro
https://github.com/FrostmonsterSP/frostmost/issues (public)

---

## Русский

FrostMost — Android-клиент с открытым кодом для прокси- и VPN-подключений, основанный на v2rayNG. Эта политика относится только к приложению FrostMost. Это отдельный проект: разработчики v2rayNG им не управляют и за него не отвечают.

### Коротко

- В приложении нет учётных записей, рекламы, аналитики и отправки отчётов о сбоях.
- У разработчика FrostMost нет сервера, который получал бы данные из приложения.
- FrostMost не предоставляет VPN-серверы. Вы добавляете их сами, и у их владельцев свои правила.

### Что хранится на устройстве

Серверы, подписки, правила маршрутизации, список приложений в обход VPN, настройки и данные WebDAV, если вы их указали. Среди этих данных могут быть пароли и ключи доступа. Они лежат во внутреннем хранилище приложения, дополнительно приложение их не шифрует.

Если в Android включено резервное копирование, система может сохранить данные приложения в вашей учётной записи для резервных копий. Это отключается в настройках Android.

### Куда обращается приложение

Каждый сервис ниже видит ваш IP-адрес или адрес VPN-сервера, если запрос идёт через VPN, а также обычные данные запроса.

- **Ваши VPN-серверы.** Через них идёт направленный туда трафик. Владелец сервера может видеть адреса, к которым вы подключаетесь, и незашифрованный трафик.
- **Ваши подписки.** Приложение запрашивает добавленные вами адреса вручную и автоматически (для новой подписки по умолчанию каждые 120 минут). Провайдер получает адрес подписки, в котором может быть ваш токен доступа, а также идентификатор и версию приложения, если вы не задали другой User-Agent.
- **DNS-серверы.** Получают имена запрашиваемых доменов. Серверы указаны в настройках, их можно изменить; среди серверов по умолчанию есть Cloudflare и AliDNS.
- **Проверка соединения.** Приложение открывает тестовую страницу Google или указанный вами адрес, затем запрашивает у api.ip.sb или указанного вами сервиса страну и IP-адрес подключения.
- **GitHub.** Используется для проверки и загрузки обновлений, загрузки файлов маршрутизации и получения списка приложений, когда вы запускаете автоматический выбор.
- **Указанные вами адреса.** Подписка на список приложений, файлы правил маршрутизации и WebDAV, куда выгружается резервная копия. В копии есть ваши серверы и настройки, поэтому используйте хранилище, которому доверяете.

Каждый из этих сервисов обрабатывает данные по своим правилам.

### Разрешения

- **VPN:** чтобы направлять трафик устройства через выбранный сервер.
- **Список установленных приложений:** чтобы вы могли выбрать, какие приложения работают через VPN или в обход. Список никуда не отправляется.
- **Камера:** чтобы сканировать QR-коды. Изображения обрабатываются на устройстве и не отправляются.
- **Установка приложений:** чтобы открыть установщик Android для скачанного обновления. Android попросит вас подтвердить установку.
- **Уведомления, работа в фоне и запуск при включении:** чтобы показывать состояние соединения, обновлять подписки и восстанавливать соединение, если вы это включили.
- **Доступ к сети и локальной сети:** чтобы подключаться и отслеживать смену сети.

### Журналы и обращения к разработчику

Журналы остаются на устройстве, пока вы сами их не скопируете или не отправите. В них могут быть адреса серверов и другие чувствительные данные, поэтому сначала проверьте их. Обращения на GitHub публичны. Если вы пишете на почту, ваш адрес и сообщение используются только для ответа и исправления проблемы.

### Удаление данных

Серверы и подписки можно удалить в приложении. Очистка данных или удаление приложения стирает то, что оно хранит на устройстве. Экспортированные копии, копии на WebDAV и системные резервные копии Android удаляйте отдельно.

### Дети

Приложение не предназначено для детей, и разработчик сознательно не собирает их данные.

### Изменения

Изменения публикуются в этом файле. Их история доступна в репозитории проекта.

### Контакты

frostmost@depworks.pro
https://github.com/FrostmonsterSP/frostmost/issues (публично)
