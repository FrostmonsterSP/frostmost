# FrostMost

The [implementation plan](docs/superpowers/plans/2026-12-22-frostmost-legacy.md) covers the
[18 decisions on inherited features](docs/2026-12-21-frostmost-audit.md#legacy). The
[standalone client design](docs/superpowers/specs/2026-12-08-standalone-frostmost-design.md)
describes the proposed architecture.

[План переработки FrostMost](docs/superpowers/plans/2026-12-22-frostmost-legacy.md) объединяет
[18 решений по унаследованным функциям](docs/2026-12-21-frostmost-audit.md#legacy).
[Описание текущей сборки](docs/superpowers/specs/2026-12-08-current-build.md) фиксирует
уже реализованное поведение.

**FrostMost is an Android client that began as a fork of [v2rayNG](https://github.com/2dust/v2rayNG).**
It is developed independently and does not follow upstream; inherited code stays only where
FrostMost still needs it. The current development build changes the interface, default routing, subscription defaults and
per-app VPN bypass. A standalone client with direct library integration is still a design proposal.

**FrostMost — Android-клиент, начатый как форк [v2rayNG](https://github.com/2dust/v2rayNG).**
Он развивается самостоятельно и не следует за апстримом; унаследованный код остаётся только там,
где он ещё нужен FrostMost. Текущая сборка для разработки меняет интерфейс, правило маршрутизации по умолчанию, настройки
подписок и обход VPN для приложений. Самостоятельный клиент с прямым подключением библиотек пока
описан в проектной спецификации.

---

## What this fork changes / Чем этот форк отличается

### Changed / Изменено

- **Interface.** The screens are rebuilt on a shared design system (`ui/compose/Frost*.kt`): surfaces
  that always pair a background with its foreground, one typography scale, closed spacing, radius and
  elevation scales. Text can no longer end up invisible or black-on-black.
- **Branding.** Own app name (`FrostMost`), own launcher icon, own notification and quick-settings
  glyph, own brand mark in the picture of the home screen.
- **Application identity.** A different application id, so FrostMost installs **alongside** v2rayNG
  instead of replacing it. Deep links use its own scheme.
- **Locales.** Only English and Russian are built in.
- **Home screen.** Subscription cards with traffic and expiry rails, a picture of the connection state, and windows for
  servers, rules and apps. “Connected” appears only after the server has answered. Pulling the page down updates every
  subscription.
- **Routing and subscriptions.** Russia is the default routing preset. New subscriptions enable
  automatic updates every 120 minutes unless configured otherwise.
- **Own rules and apps.** Each subscription has its own routing rules and its own choice of apps, and so do the servers
  added by hand. Both lists can be loaded over HTTPS from an address you enter or one the provider sends in the
  `FrostMost-Routing-URL` and `FrostMost-Split-Apps-URL` headers. A list you changed yourself is not overwritten.
- **Subscriptions are read-only.** Their servers can be selected, tested and shared, not edited. Everything you add
  yourself is kept in “Manual”.
- **In-app updates.** The updater reads this repository's releases, downloads through the local proxy
  first and directly second, and shows the progress. A release installs only over an APK signed with
  the FrostMost release key; for any other build the app explains how to reinstall. An unstable build
  is offered every later unstable build and the stable release that replaces it. A new version found while the app is
  open is offered in a window.
- **Build version.** The latest release is `1.2.1`. Builds of `develop` are unstable: they use
  a name such as `1.2.2rc1+<short commit SHA>` as `versionName` and are published as one release with the tag `unstable`.

### Inherited from v2rayNG / Унаследовано от v2rayNG

- **Core.** The current build still packages the Xray and HEV native libraries used by the project.
- **Storage.** The current build continues to use the existing MMKV data store and server formats.
- **Compatibility.** Changes to routing and subscriptions need their own regression and device checks.

### Please / Пожалуйста

- **Report interface bugs here**, to this repository.
- **Report connectivity bugs here** when they affect FrostMost; include the app version and steps to
  reproduce. Upstream issues can also be relevant when the behavior reproduces in v2rayNG.
- **Do not treat a FrostMost build as official v2rayNG.** It is not released by, endorsed by, or
  signed with the keys of the v2rayNG project.

---

## Download / Скачать

FrostMost releases / Релизы FrostMost:

**https://github.com/FrostmonsterSP/frostmost/releases**

Pick the APK matching your device ABI (`arm64-v8a` for almost every phone). The `universal` APK runs
anywhere but is larger. Files with `-fdroid` in the name are the F-Droid-flavoured build; the in-app
updater selects the right one automatically.

Выбирайте APK под архитектуру устройства (`arm64-v8a` подходит почти любому телефону). `universal`
работает везде, но больше по размеру. Файлы с `-fdroid` в имени — сборка варианта F-Droid; встроенный
апдейтер выбирает нужный сам.

Every push to `master` publishes a stable release, and every push to `develop` replaces the one
unstable release, tagged [`unstable`](https://github.com/FrostmonsterSP/frostmost/releases/tag/unstable); earlier
unstable builds are not kept. Unstable builds carry the release signature and install over a release of
the same edition.

Каждый пуш в `master` публикует стабильный релиз, каждый пуш в `develop` заменяет единственный
нестабильный релиз с тегом [`unstable`](https://github.com/FrostmonsterSP/frostmost/releases/tag/unstable); прошлые
нестабильные сборки не хранятся. Нестабильные сборки подписаны релизным ключом и ставятся поверх релиза того же варианта.

> [!IMPORTANT]
> FrostMost has its own signing keys and is **not** signed with an upstream v2rayNG key.
> A FrostMost APK does not upgrade an installed v2rayNG, and a v2rayNG APK does not upgrade an
> installed FrostMost: they are separate applications with separate application ids.

> [!IMPORTANT]
> У FrostMost собственные ключи подписи, и он **не** подписан ключом апстрима v2rayNG.
> APK FrostMost не обновляет установленный v2rayNG, и наоборот — это разные приложения с разными
> application id.

For the upstream client and its releases, see [https://github.com/2dust/v2rayNG](https://github.com/2dust/v2rayNG).

Апстримный клиент и его релизы — здесь: [https://github.com/2dust/v2rayNG](https://github.com/2dust/v2rayNG).

---

## GPG Verification / Проверка подписи GPG

FrostMost release files are signed with a GPG key owned by this fork, to verify authenticity and
integrity and to protect against mirror, ISP or CDN tampering. It is **not** the upstream v2rayNG
key: a signature published here means "this file came from FrostMost" and nothing more.

Релизные файлы FrostMost подписаны GPG-ключом этого форка — для проверки подлинности и целостности
и для защиты от подмены на зеркале, у провайдера или в CDN. Это **не** ключ апстрима v2rayNG: подпись
здесь означает «файл выпущен FrostMost» и ничего больше.

### Fingerprint / Отпечаток ключа

```text
1CCA 33F5 E8A6 7CC3 62E2 14EC 77A5 DACA
C461 9451
```

Key: `FrostMost Releases <frostmost@depworks.pro>`, Ed25519, no expiry.

Ключ: `FrostMost Releases <frostmost@depworks.pro>`, Ed25519, без срока действия.

> [!CAUTION]
> This key signs release files only. Verify that the fingerprint printed by `gpg --verify` matches
> the block above character for character. The fork also has a **separate** Android signing key for
> the APK itself, and neither of them is the upstream v2rayNG key.
>
> Этот ключ подписывает только релизные файлы. Сверьте отпечаток, который печатает `gpg --verify`,
> с блоком выше посимвольно. У форка есть ещё **отдельный** ключ подписи Android для самого APK, и
> ни один из них не является ключом апстрима v2rayNG.

### Verifying a release / Как проверить релиз

Every APK is published next to a detached signature (`<apk>.sig`) and the fork's public key
(`frostmost-public-key.asc`).

Каждый APK публикуется вместе с отсоединённой подписью (`<apk>.sig`) и открытым ключом форка
(`frostmost-public-key.asc`).

```sh
gpg --import frostmost-public-key.asc
gpg --verify frostmost_1.2_arm64-v8a.apk.sig frostmost_1.2_arm64-v8a.apk
```

A good result prints `Good signature` and the fingerprint above. If the fingerprint differs, stop:
the file is not a FrostMost release.

Хороший результат печатает `Good signature` и отпечаток выше. Если отпечаток отличается —
остановитесь: файл не является релизом FrostMost.

This GPG signature is separate from the APK signing scheme. FrostMost APKs also carry the fork's own
Android signing key, which is why FrostMost cannot be installed over v2rayNG or updated by a v2rayNG
build.

Подпись GPG — отдельная от подписи APK. APK FrostMost подписаны ещё и собственным ключом Android
форка, поэтому FrostMost нельзя установить поверх v2rayNG или обновить сборкой v2rayNG.

---

## Geoip and Geosite / Geoip и Geosite

- geoip.dat and geosite.dat files are in `Android/data/pro.depworks.frostmost/files/assets` (the path may differ on some Android devices)
- the in-app download takes them from [runetfreedom/russia-v2ray-rules-dat](https://github.com/runetfreedom/russia-v2ray-rules-dat) by default; “Asset files” lets you choose another source
- the latest official [domain list](https://github.com/Loyalsoldier/v2ray-rules-dat) and [IP list](https://github.com/Loyalsoldier/geoip) can be imported manually
- a third-party dat file can be placed in the same folder, for example [h2y](https://guide.v2fly.org/routing/sitedata.html#%E5%A4%96%E7%BD%AE%E7%9A%84%E5%9F%9F%E5%90%8D%E6%96%87%E4%BB%B6)

- Файлы geoip.dat и geosite.dat лежат в `Android/data/pro.depworks.frostmost/files/assets` (на некоторых устройствах путь может отличаться)
- Загрузка в приложении по умолчанию берёт их из [runetfreedom/russia-v2ray-rules-dat](https://github.com/runetfreedom/russia-v2ray-rules-dat); другой источник выбирают в «Файлах ресурсов»
- Актуальные официальные [список доменов](https://github.com/Loyalsoldier/v2ray-rules-dat) и [список IP](https://github.com/Loyalsoldier/geoip) можно импортировать вручную
- В ту же папку можно положить сторонний dat-файл, например [h2y](https://guide.v2fly.org/routing/sitedata.html#%E5%A4%96%E7%BD%AE%E7%9A%84%E5%9F%9F%E5%90%8D%E6%96%87%E4%BB%B6)

The [v2rayNG wiki](https://github.com/2dust/v2rayNG/wiki) describes v2rayNG; FrostMost differs from it.

[Вики v2rayNG](https://github.com/2dust/v2rayNG/wiki) описывает v2rayNG; FrostMost от него отличается.

---

## Development guide / Разработка

- The Android project is under `FrostMost/` and builds with the Gradle wrapper or Android Studio.
- `FrostMost/app/libs/libv2ray.aar` is built from
  [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) and is not modified by this fork.
  For a quick start on rebuilding it, see [Go Mobile](https://github.com/golang/go/wiki/Mobile) and
  [Makefiles for Go Developers](https://tutorialedge.net/golang/makefiles-for-go-developers/).
- From the repository root, run `bash compile-hevtun.sh` and `cp -r libs FrostMost/app/`
  to build and copy the HEV libraries. Rebuild them after a package rename because the
  JNI library embeds the path to `TProxyService`.
- FrostMost runs on Android emulators. For WSA, grant the VPN permission with
  `appops set pro.depworks.frostmost ACTIVATE_VPN allow`.

- Android-проект находится в `FrostMost/` и собирается через Gradle wrapper или Android Studio.
- `FrostMost/app/libs/libv2ray.aar` собирается из
  [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) и этим форком не изменяется.
  Быстрый старт по его пересборке — [Go Mobile](https://github.com/golang/go/wiki/Mobile) и
  [Makefiles for Go Developers](https://tutorialedge.net/golang/makefiles-for-go-developers/).
- Из корня репозитория выполните `bash compile-hevtun.sh` и `cp -r libs FrostMost/app/`,
  чтобы собрать и скопировать библиотеки HEV. После переименования пакета пересоберите
  их, поскольку JNI-библиотека содержит путь к `TProxyService`.
- FrostMost запускается на эмуляторах Android. Для WSA выдайте разрешение VPN командой
  `appops set pro.depworks.frostmost ACTIVATE_VPN allow`.

---

## Community / Сообщество

FrostMost is developed independently of v2rayNG. Report FrostMost issues in this repository;
v2rayNG's own channels discuss v2rayNG, not FrostMost.

FrostMost развивается независимо от v2rayNG. О проблемах FrostMost сообщайте в этом репозитории;
каналы v2rayNG обсуждают v2rayNG, а не FrostMost.

---

## License / Лицензия

FrostMost began as a fork of v2rayNG and keeps its license (GPL-3.0, see [LICENSE](LICENSE)). Copyright in
the upstream code remains with the v2rayNG project and its contributors.

FrostMost начат как форк v2rayNG и сохраняет его лицензию (GPL-3.0, см. [LICENSE](LICENSE)). Авторские права
на апстримный код остаются у проекта v2rayNG и его участников.
