# FrostMost Privacy Policy / Политика конфиденциальности FrostMost

Effective date / Дата вступления в силу: 28 December 2026 / 28 декабря 2026 г.

Русская версия — ниже.

## English

FrostMost is an open-source Android client for proxy and VPN connections, based on v2rayNG. This policy covers the FrostMost app and the project's page on GitHub. FrostMost is a separate project: the v2rayNG developers do not run it and are not responsible for it.

### In short

- The app has no account, advertising or analytics, and it sends no crash reports.
- The FrostMost developer runs no server that receives data from the app. Using the app tells the developer nothing about you.
- FrostMost does not provide VPN servers. You add them yourself, and their operators have their own policies.
- The developer learns something about you only if you write to the project on GitHub.

### What is stored on your device

- Servers, subscriptions, routing rules, the apps chosen to use or bypass the VPN, settings, and WebDAV details if you enter them. This data may contain passwords and access keys.
- What your subscription provider sends: servers, traffic used and left, the expiry date, messages and links.
- Service data: results of server tests, whether the connection was on, the last update found.

All of this is kept in the app's private storage and is not additionally encrypted by the app.

The app does not take part in Android's cloud backup. A backup is made only when you export it to a file, share it or send it to WebDAV. It is a file without encryption that contains everything listed above, passwords and keys included, so keep it in a place you trust.

### What the app connects to

Every service below receives an IP address and ordinary request data. Which IP address it is depends on the route:

- While the VPN is on, the app first sends its requests for subscriptions, lists, updates and routing data files through the VPN server. The service then sees the address of that server.
- If this does not work, or the VPN is off, the app sends them directly. The service then sees your own IP address.
- WebDAV requests, loading a list from an `fmost://` link and some server tests go directly even when the VPN is on.

The services are:

- **Your VPN servers.** They carry the traffic you send through them. The server operator can see your IP address, the addresses you connect to and any traffic that is not encrypted. The app also contacts servers to test them when you ask for it, after a subscription update if you turned that on, and regularly while a group with automatic server choice is connected.
- **Your subscriptions.** The app requests the addresses you add, by hand and automatically (every 120 minutes by default for a new subscription; you can turn this off). The provider receives the subscription address, which may contain your access token, the headers you set and, unless you set another User-Agent, the app identifier and version. When you open a subscription link, the app may contact its address before asking you to confirm.
- **Rule and app lists.** A subscription can have addresses of a routing rule list and an app list. You enter them, or the subscription provider sends them. The app loads these lists over HTTPS together with the subscription, and those of servers added by hand about every 120 minutes, until you turn on protection from updates. An `fmost://` link that you open can also load a list, and the app asks you before it applies one. The site of a list does not receive the headers or User-Agent you set for the subscription. If the address itself contains a token, the site sees it.
- **DNS servers.** They receive the domain names being looked up. The servers are listed in the settings and can be changed; by default all of them belong to Cloudflare. The names of your VPN servers, and of sites the app contacts directly, are looked up through the DNS of your network.
- **Connection test.** After connecting and when you test servers, the app opens the test address from the settings, by default a Google page (`www.gstatic.com`). If it does not answer after connecting, the app also tries `www.google.com`, even when you set another address. The request goes through the server being tested. The app does not ask any service for your IP address or country.
- **GitHub.** The app checks there for a new version together with the automatic update of the subscription you use (every 120 minutes by default), or about once a day if that subscription does not update by itself. It also checks when you update subscriptions from the home screen or its menu. You can turn all of this off on the update screen; the app then checks only when you open that screen. It downloads an update or routing data files from GitHub only when you ask for it. These requests carry no identifier of you or your device. A copy installed from Google Play or an F-Droid client does not check GitHub for updates: its store does that.
- **Addresses you provide.** Other sources of routing data files, and WebDAV, where your backup is uploaded when you ask for it.

Each of these services handles data under its own policy, and you choose most of them yourself. They may be in other countries: GitHub, Google and Cloudflare are based in the United States. If you install the app from a store, the store also has its own policy and may show the developer general statistics, such as the number of installs and crashes.

Requests over plain HTTP can be read on the way. The app uses HTTP only for a subscription where you allowed it or whose address is in your local network, or when an address you open or enter for WebDAV, routing rules, data files or the connection test starts with `http://`.

### Traffic outside the VPN

Not all traffic goes through the VPN server. The rules decide this, and you can change them. The starting rules send Russian sites and addresses, the local network and BitTorrent directly. Those sites see your own IP address. The same is true of the apps you chose to bypass the VPN.

### Permissions

- **VPN:** to route device traffic through the server you choose.
- **List of installed apps:** to let you choose which apps use or bypass the VPN. The list is not sent anywhere. The apps you chose are saved with the settings and are part of a backup.
- **Camera:** to scan QR codes. Images are processed on the device and are not sent.
- **Installing apps:** to open the Android installer for a downloaded update. Android asks you to confirm.
- **Notifications and background work:** to show the connection state and update subscriptions.
- **Start on boot:** to restore the connection after a restart if it was on. You can turn this off in the settings.
- **Network and local network access:** to connect and to follow network changes.
- **Root access:** only if you turn on root mode, to route traffic without Android's VPN service.

### Logs

The app and its connection core write to the Android system log on your device. The log may contain the addresses of servers. Every connection of your apps, with the address of the site or service, is recorded only if you choose the log level `info` or `debug`, or if your own JSON configuration asks for it. At other levels an error message may still name a single address. You can clear the log in the app.

Logs stay on the device until you copy or share them yourself. Check them first.

### Messages to the developer

The project receives messages through GitHub issues. You choose whether to write and what to include; the app works fully without it.

- **What the developer sees:** your GitHub name and profile, and what you post. The problem report that the app prepares contains the versions of the app and Android, the connection mode, an error code and the time. It is not sent until you post it yourself.
- **What it is used for:** to answer you and to fix the app. It is not used for advertising, sold, or used for automated decisions about you.
- **Who else sees it:** everyone, because issues are public. GitHub stores them under its own privacy statement. Do not post passwords, access keys, subscription addresses or unchecked logs there.
- **How long it is kept:** until you or the developer delete it. You can edit or delete your own comments yourself and ask the developer to delete a whole issue. Copies that other people or sites have made may remain.

### Your rights

**Data on your device** is in your hands: you can view, change, export and delete it in the app. The developer has no copy and cannot show it, correct it or delete it for you.

**Data held by a service** (a server operator, a subscription provider, GitHub, Google, Cloudflare): send your request to that service.

**What you wrote to the project:** you can ask the developer for access to it, for its correction or deletion, to limit its use, or object to its use. Write in the project's issues from the same GitHub account, so that it is clear that the message is yours. The answer is free and comes within the time set by the law that applies to you.

You can also complain to the data protection authority of your country or go to court.

### If you live in the EEA or a country with a similar law

This applies, for example, to Moldova, Serbia, Montenegro, Bosnia and Herzegovina, North Macedonia, Albania, Kosovo, Georgia and Turkey. The developer uses the messages described above on the basis of a legitimate interest: to answer users and to keep the app working. You can object to this at any time. Where the law gives you the right to receive your data in a portable form, it applies as well.

### Deleting data

You can delete servers and subscriptions in the app. When you share a backup or a log, a copy stays in the app's cache. The app removes it when you open it an hour or more later. To remove it at once, clear the cache in the Android settings for the app. Clearing the app data or uninstalling the app removes what it stores on the device. Delete exported backups and WebDAV copies separately.

### Children

The app is not directed at children, and the developer does not knowingly collect their data. If a child has posted personal data in the project's issues, a parent or guardian can ask for its deletion there.

### Changes

Changes are published in this file. Its history is available in the project repository.

### Contact

The FrostMost developer, GitHub issues (public): https://github.com/FrostmonsterSP/frostmost/issues

Do not put personal data in the first message: say what your request is about.

---

## Русский

FrostMost — Android-клиент с открытым кодом для прокси- и VPN-подключений, основанный на v2rayNG. Эта политика относится к приложению FrostMost и странице проекта на GitHub. Это отдельный проект: разработчики v2rayNG им не управляют и за него не отвечают.

### Коротко

- В приложении нет учётных записей, рекламы и аналитики, отчёты о сбоях оно не отправляет.
- У разработчика FrostMost нет сервера, который получал бы данные из приложения. Пока вы просто пользуетесь приложением, разработчик ничего о вас не узнаёт.
- FrostMost не предоставляет VPN-серверы. Вы добавляете их сами, и у их владельцев свои правила.
- Разработчик узнаёт что-то о вас, только если вы сами пишете в проект на GitHub.

### Что хранится на устройстве

- Серверы, подписки, правила маршрутизации, выбор приложений для работы через VPN или в обход, настройки и данные WebDAV, если вы их указали. Среди этих данных могут быть пароли и ключи доступа.
- То, что присылает провайдер подписки: серверы, израсходованный и оставшийся трафик, срок действия, сообщения и ссылки.
- Служебные данные: результаты проверки серверов, было ли включено подключение, последнее найденное обновление.

Всё это лежит во внутреннем хранилище приложения, дополнительно приложение эти данные не шифрует.

Приложение не участвует в облачном резервном копировании Android. Копия создаётся, только когда вы сами выгружаете её в файл, делитесь ею или отправляете на WebDAV. Это файл без шифрования, в нём есть всё перечисленное выше, включая пароли и ключи, поэтому храните его там, где доверяете.

### Куда обращается приложение

Каждый сервис ниже получает IP-адрес и обычные данные запроса. Какой это адрес, зависит от пути:

- Пока VPN включён, запросы подписок, списков, обновлений и файлов маршрутизации приложение сначала отправляет через VPN-сервер. Тогда сервис видит адрес этого сервера.
- Если так не получилось или VPN выключен, приложение отправляет их напрямую. Тогда сервис видит ваш собственный IP-адрес.
- Запросы к WebDAV, загрузка списка по ссылке `fmost://` и часть проверок серверов идут напрямую даже при включённом VPN.

Вот эти сервисы:

- **Ваши VPN-серверы.** Через них идёт направленный туда трафик. Владелец сервера может видеть ваш IP-адрес, адреса, к которым вы подключаетесь, и незашифрованный трафик. Приложение также обращается к серверам, чтобы их проверить: по вашей команде, после обновления подписки, если вы это включили, и регулярно, пока подключена группа с автоматическим выбором сервера.
- **Ваши подписки.** Приложение запрашивает добавленные вами адреса вручную и автоматически (для новой подписки по умолчанию каждые 120 минут, это можно выключить). Провайдер получает адрес подписки, в котором может быть ваш токен доступа, заданные вами заголовки, а также идентификатор и версию приложения, если вы не задали другой User-Agent. Когда вы открываете ссылку на подписку, приложение может обратиться к её адресу до того, как попросит подтверждение.
- **Списки правил и приложений.** У подписки могут быть адреса списка правил маршрутизации и списка приложений. Их вводите вы или присылает провайдер подписки. Приложение загружает эти списки по HTTPS вместе с подпиской, а для серверов, добавленных вручную, — примерно каждые 120 минут, пока вы не включите защиту от обновлений. Список может загрузить и открытая вами ссылка `fmost://`, но применит его приложение только после вашего согласия. Сайт списка не получает заголовки и User-Agent, заданные для подписки. Если токен есть в самом адресе, сайт его видит.
- **DNS-серверы.** Получают имена запрашиваемых доменов. Серверы указаны в настройках, их можно изменить; по умолчанию все они принадлежат Cloudflare. Имена ваших VPN-серверов и сайтов, к которым приложение обращается напрямую, определяются через DNS вашей сети.
- **Проверка соединения.** После подключения и при проверке серверов приложение открывает проверочный адрес из настроек, по умолчанию это страница Google (`www.gstatic.com`). Если после подключения она не ответила, приложение пробует ещё `www.google.com`, даже если вы указали другой адрес. Запрос идёт через проверяемый сервер. Ваш IP-адрес и страну приложение ни у кого не запрашивает.
- **GitHub.** Приложение проверяет там, нет ли новой версии, вместе с автообновлением подписки, которой вы пользуетесь (по умолчанию каждые 120 минут), а если она сама не обновляется — примерно раз в сутки. Ещё оно проверяет это, когда вы обновляете подписки на главном экране или в его меню. Всё это можно выключить на экране обновлений; тогда проверка идёт, только когда вы открываете этот экран. Обновление и файлы маршрутизации оно загружает с GitHub только по вашей команде. В этих запросах нет идентификатора, который указывал бы на вас или ваше устройство. Копия из Google Play или клиента F-Droid не ищет обновления на GitHub: этим занимается её магазин.
- **Указанные вами адреса.** Другие источники файлов маршрутизации и WebDAV, куда по вашей команде выгружается резервная копия.

Каждый из этих сервисов обрабатывает данные по своим правилам, и большинство из них выбираете вы сами. Они могут находиться в других странах: GitHub, Google и Cloudflare — компании из США. Если вы установили приложение из магазина, у магазина тоже свои правила, и он может показывать разработчику общую статистику, например число установок и сбоев.

Запросы по незащищённому HTTP можно прочитать по пути. Приложение использует HTTP, только если вы разрешили его для подписки, если её адрес находится в локальной сети или если с `http://` начинается адрес, который вы открыли или указали для WebDAV, правил маршрутизации, файлов маршрутизации или проверки соединения.

### Трафик мимо VPN

Через VPN-сервер идёт не весь трафик. Это определяют правила, и вы можете их изменить. Начальные правила отправляют напрямую российские сайты и адреса, локальную сеть и BitTorrent. Такие сайты видят ваш собственный IP-адрес. То же относится к приложениям, которые вы пустили в обход VPN.

### Разрешения

- **VPN:** чтобы направлять трафик устройства через выбранный сервер.
- **Список установленных приложений:** чтобы вы могли выбрать, какие приложения работают через VPN или в обход. Список никуда не отправляется. Выбранные приложения сохраняются вместе с настройками и попадают в резервную копию.
- **Камера:** чтобы сканировать QR-коды. Изображения обрабатываются на устройстве и не отправляются.
- **Установка приложений:** чтобы открыть установщик Android для скачанного обновления. Android попросит вас подтвердить установку.
- **Уведомления и работа в фоне:** чтобы показывать состояние соединения и обновлять подписки.
- **Запуск при включении:** чтобы после перезагрузки вернуть подключение, если оно было включено. Это можно выключить в настройках.
- **Доступ к сети и локальной сети:** чтобы подключаться и отслеживать смену сети.
- **Права root:** только если вы включили режим root, чтобы направлять трафик без VPN-службы Android.

### Журналы

Приложение и его ядро подключения пишут в системный журнал Android на вашем устройстве. В журнале могут быть адреса серверов. Каждое соединение ваших приложений с адресом сайта или сервиса записывается, только если вы выбрали уровень журнала `info` или `debug` или этого требует ваша собственная конфигурация JSON. На других уровнях отдельный адрес может попасть в сообщение об ошибке. Журнал можно очистить в приложении.

Журналы остаются на устройстве, пока вы сами их не скопируете или не отправите. Сначала проверьте, что в них есть.

### Обращения к разработчику

Проект принимает обращения через GitHub. Писать или нет и что указать, решаете вы: приложение полностью работает и без этого.

- **Что видит разработчик:** ваше имя и профиль на GitHub и то, что вы написали. В отчёте о проблеме, который готовит приложение, есть версии приложения и Android, режим подключения, код ошибки и время. Он никуда не уходит, пока вы сами его не опубликуете.
- **Для чего это нужно:** чтобы ответить вам и исправить приложение. Эти данные не используются для рекламы, не продаются, и на их основе не принимаются автоматические решения о вас.
- **Кто ещё это видит:** все, потому что обращения публичны. GitHub хранит их по своим правилам конфиденциальности. Не публикуйте там пароли, ключи доступа, адреса подписок и непроверенные журналы.
- **Сколько это хранится:** пока вы или разработчик это не удалите. Свои комментарии вы можете изменить или удалить сами, а удалить обращение целиком можно попросить разработчика. Копии, которые сделали другие люди или сайты, могут остаться.

### Ваши права

**Данные на устройстве** в ваших руках: вы можете посмотреть, изменить, выгрузить и удалить их в приложении. У разработчика нет их копии, поэтому он не может показать, исправить или удалить их за вас.

**Данные у сервиса** (владельца сервера, провайдера подписки, GitHub, Google, Cloudflare): обращайтесь к этому сервису.

**То, что вы написали в проект:** вы можете попросить у разработчика доступ к этим данным, их исправление или удаление, ограничить их использование или возразить против него. Напишите в обращениях проекта с того же аккаунта GitHub, чтобы было понятно, что сообщение ваше. Ответ бесплатный и приходит в срок, который установлен применимым к вам законом.

Вы также можете пожаловаться в орган по защите персональных данных своей страны или обратиться в суд.

### Если вы живёте в ЕЭЗ или стране с похожим законом

Это относится, например, к Молдове, Сербии, Черногории, Боснии и Герцеговине, Северной Македонии, Албании, Косову, Грузии и Турции. Описанные выше обращения разработчик использует на основании законного интереса: отвечать пользователям и поддерживать приложение в рабочем состоянии. Вы можете в любой момент возразить против этого. Если закон даёт вам право получить свои данные в переносимом виде, оно тоже действует.

### Удаление данных

Серверы и подписки можно удалить в приложении. Когда вы делитесь резервной копией или журналом, их копия остаётся в кэше приложения. Приложение удалит её, когда вы откроете его через час или позже. Чтобы удалить её сразу, очистите кэш в настройках Android для этого приложения. Очистка данных или удаление приложения стирает то, что оно хранит на устройстве. Экспортированные копии и копии на WebDAV удаляйте отдельно.

### Дети

Приложение не предназначено для детей, и разработчик сознательно не собирает их данные. Если ребёнок опубликовал личные данные в обращениях проекта, родитель или опекун может там же попросить их удалить.

### Изменения

Изменения публикуются в этом файле. Их история доступна в репозитории проекта.

### Контакты

Разработчик FrostMost, обращения на GitHub (публичные): https://github.com/FrostmonsterSP/frostmost/issues

Не указывайте личные данные в первом сообщении: напишите, о чём ваш запрос.
