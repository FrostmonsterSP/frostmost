# Справка для ревью: секреты в HttpUtil и независимость от v2rayNG

22 декабря 2026

## Что изменено и зачем

Изменение закрывает первый пункт этапа 1 плана Legacy:
- значения заголовков и URL больше не пишутся в журнал;
- пользовательские заголовки подписки не уходят на другой origin после перенаправления;
- HTTPS-список приложений больше не загружается по HTTP.

Попутно инструкции и документация переведены на цель плана: FrostMost не зависит от v2rayNG напрямую.

База — `develop` на `abfcf3f5`. Справка описывает первые два коммита. Последующие исправления обработки заголовков и учётных данных прокси вошли в `6746097b` и `2272dee2`.

- `bbe947ca security: keep subscription secrets out of logs and other origins` — код и тест;
- `b6e72fb6 docs: make FrostMost independent of v2rayNG in guides and docs` — инструкции и документация.

Весь дифф: `git diff abfcf3f5..b6e72fb6`. Только код: `git show bbe947ca`.

| Файл | Часть | Что изменено |
| --- | --- | --- |
| `FrostMost/app/src/main/java/pro/depworks/frostmost/util/HttpUtil.kt` | Код | Журнал без значений заголовков и без URL. Заголовки уходят только на исходный origin. Новый параметр `httpsOnly` у `getUrlContent` и `buildOkHttpClient`. |
| `FrostMost/app/src/main/java/pro/depworks/frostmost/handler/SubscriptionUpdater.kt` | Код | Фоновая загрузка HTTPS-списка с `httpsOnly = true`. |
| `FrostMost/app/src/main/java/pro/depworks/frostmost/ui/perappproxy/PerAppProxyViewModel.kt` | Код | Ручная загрузка HTTPS-списка с `httpsOnly = true`. |
| `FrostMost/app/src/test/java/pro/depworks/frostmost/util/HttpUtilSecretsTest.kt` | Тест, новый | 7 тестов с синтетическим маркером и локальными HTTP-серверами. |
| `AGENTS.md` | Инструкции | Пути `FrostMost/`. Синхронизация с upstream и блок LOCAL INSTRUCTIONS убраны. Новые разделы «Relationship to v2rayNG» и «Cloud storage». Путь к JDK 21. |
| `README.md` | Документация | FrostMost описан как самостоятельный проект. Убраны слова «следует за апстримом» и каналы 2dust. |
| `.github/workflows/build.yml` | CI, комментарий | `upstream-mirror` описан как справочная копия, которая не сливается. Логика сборки не изменена. |
| `docs/superpowers/specs/2026-12-08-current-build.md` | Документация | Новый раздел «Загрузка подписок и секреты». Ограничение HTTPS для списка приложений. |
| `docs/superpowers/plans/2026-12-22-frostmost-legacy.md` | Документация | Цель плана, отчёт о сделанном, проверки и ограничения. |

## Порядок чтения диффа

Начинайте с теста: он задаёт контракт, а код его выполняет.

1. **`HttpUtilSecretsTest.kt`.** Семь сценариев с маркером `fm-synthetic-7f3a` и журналом на уровне debug. Журнал перехватывается через `mockStatic(Log)`. Уровень журнала задаётся через заглушку настроек из `MmkvStorageTestCase`.
2. **`HttpUtil.getUrlContentWithUserAgent`.** Новые `configuredOrigin`, `sendCustomHeaders` и функция `originOf`. Проверьте, что после первого выхода за origin пользовательские заголовки больше не добавляются.
3. **`HttpUtil.buildOkHttpClient` и `getUrlContent`.** `httpsOnly` выключает `followSslRedirects`. HTTP-адрес отклоняется ещё до запроса.
4. **`HttpUtil.downloadToFile`.** Вместо собственного `newBuilder()` теперь общий `httpsOnly`. Из двух сообщений журнала убран URL.
5. **Два вызова с `httpsOnly = true`:** `SubscriptionUpdater.SplitAppListTask.doWork` и `PerAppProxyViewModel.updateSplitSubscription`.
6. **`AGENTS.md`, разделы «Agent-guide ownership», «Cloud storage» и «Relationship to v2rayNG».** Здесь меняется политика, а не только текст.
7. **Остальная документация:** `README.md`, `current-build.md`, план Legacy, комментарий в `build.yml`.

## Решения, которые стоит оспорить

Десять решений приняты без отдельного согласования. Каждое можно поменять, не трогая остальные.

| № | Решение | Альтернатива | Почему выбрано |
| --- | --- | --- | --- |
| 1 | Origin — это схема, хост и фактический порт. User info в сравнение не входит. | Сравнивать только хост, как curl без `--location-trusted`. | Порт и схема меняют получателя. Переход с HTTPS на HTTP на том же хосте тоже считается чужим origin. |
| 2 | Отброшенные заголовки не возвращаются, даже если цепочка пришла обратно на исходный origin. | Сравнивать каждый переход с исходным origin заново. | Возврат на исходный адрес выбирает чужой сервер. Проще и строже ему не доверять. |
| 3 | User-Agent и `Proxy-Authorization` отправляются на любом переходе. | Отбрасывать и их. | User-Agent не секрет, панели на него опираются. `Proxy-Authorization` уходит локальному прокси, а не origin. |
| 4 | `Authorization` из user info строится по URL текущего перехода. | Отбрасывать вместе с пользовательскими заголовками. | Относительный `Location` наследует user info, но остаётся на том же origin. Абсолютный `Location` несёт только свою user info. Этот довод стоит проверить. |
| 5 | Подписка, перенаправленная с HTTPS на HTTP, загружается, но без заголовков. | Отклонять такой переход. | По аудиту запрет нужен для расширений и HTTPS-списка. Запрет для всех подписок может сломать работающие панели. |
| 6 | `httpsOnly` реализован через `followSslRedirects(false)`: ответ 3xx считается неуспешным, возвращается `null`. | Собственный цикл перенаправлений, как в `getUrlContentWithUserAgent`. | Тот же механизм уже работал в `downloadToFile` для APK обновления. |
| 7 | `httpsOnly` передаётся явно в двух вызовах, общей функции загрузки HTTPS-списка нет. | `SplitAppList.download(url)` в `handler/`. | Минимальный дифф. Минус: проверка `https://` перед вызовом по-прежнему продублирована. |
| 8 | В журнале остались имена пользовательских заголовков. | Убрать сообщение целиком. | Имя помогает в отладке и секретом не является. Имя, в котором спрятан токен, — теоретический случай. |
| 9 | Блок LOCAL INSTRUCTIONS и синхронизация с `upstream/master` убраны. Заметки стали обычным разделом «FrostMost notes». | Оставить механизм и только исправить пути. | Без upstream-базы правило «не коммитить локальный текст» теряет смысл, а проверка `upstream/master...HEAD` падала бы всегда. Минус: в отслеживаемом `AGENTS.md` теперь лежит путь к JDK на машине разработки. |
| 10 | Из README убраны Telegram-каналы 2dust. | Оставить их как ссылки на v2rayNG. | Ссылки отправляли пользователей FrostMost за поддержкой в чужое сообщество. Собственный канал обратной связи — открытый вопрос плана. |

## Выполненные проверки

Все проверки выполнялись на JVM, на коде, который затем без изменений вошёл в `bbe947ca`. На устройстве ничего не проверялось. В полном наборе падает один тест, и это падение было известно до изменения.

| Проверка | Результат |
| --- | --- |
| `HttpUtilSecretsTest` до исправления, без вызова с `httpsOnly` | 6 из 7 падают по ожидаемой причине: маркер в журнале, заголовок на чужом origin, запрос по HTTP. `sameOriginChainKeepsTheHeaders` проходит: он закрепляет поведение, которое было и раньше. |
| `HttpUtilSecretsTest` после исправления | 7 из 7 |
| `HttpUtilTest`, уже существовавший | 2 из 2 |
| `:app:testPlaystoreDebugUnitTest` | 406 тестов, 1 падение: `PendingSwitchTest.canStartAgainAfterCommitAndAfterCancel` |
| `:app:compilePlaystoreDebugKotlin` | Прошёл |
| `git diff --check` | Чисто. Новый тестовый файл проверен отдельно. |

**О падении `PendingSwitchTest`.** Это `UncaughtExceptionsBeforeTest`: корутина на `Dispatchers.IO` переходит на `Dispatchers.Main` и упирается в незамоканный `Looper.myLooper`. Проблема была записана в `AGENTS.md` до этого изменения, а новые тесты корутины не используют. Полный набор без изменения не прогонялся, поэтому связь с ним исключена только по стеку.

**Сценарии `HttpUtilSecretsTest`:**
- `customHeaderValueIsNotLogged` — значение заголовка доходит до сервера, но не попадает в журнал.
- `secretsAreNotForwardedToAnotherOrigin` — заголовок и `Authorization` из user info не уходят на другой порт.
- `secretsStayDroppedWhenTheChainReturnsToTheOrigin` — в цепочке A → B → A при втором запросе к A заголовок не отправляется.
- `sameOriginChainKeepsTheHeaders` — три запроса внутри одного origin, заголовок на каждом.
- `failureCarriesNoMarker` — ответ 500, маркер в пути и query: маркера нет ни в журнале, ни в исключении.
- `httpsOnlyContentDoesNotFollowADowngrade` — при `httpsOnly` HTTP-адрес не запрашивается.
- `failedDownloadDoesNotLogTheUrl` — ответ 404 при загрузке файла: URL в журнал не попадает.

## Что не проверено и известные ограничения

Самое слабое место — отказ при переходе с HTTPS на HTTP. Он держится на настройке OkHttp, и тестом это не покрыто.

**Not run**
- **Переход с HTTPS на HTTP** для HTTPS-списка приложений и APK обновления. Нужен TLS-сервер в JVM-тесте или проверка на устройстве. В зависимостях проекта нет `okhttp-tls` и `mockwebserver`.
- **Загрузка HTTPS-списка на устройстве:** ручная в `PerAppProxyViewModel` и фоновая в `SplitAppListTask`. В каждом вызове изменена одна строка, ветки обработки ответа прежние.
- **F-Droid-вариант** (`:app:testFdroidDebugUnitTest`). Изменённый код от дистрибуции не зависит.
- **Lint.** Подавлений, проверок версии API и opt-in в изменении нет.

**Ограничения поведения**
- Исключения сторонних библиотек проверены только на путях из тестов, то есть на ответах 500 и 404. Другие исключения OkHttp, например при неверном `Location`, на маркер не проверялись.
- В `getUrlContent` OkHttp сам следует за перенаправлениями. Пользовательских заголовков там нет, а `Authorization` OkHttp снимает при смене хоста сам. Отдельным тестом это не закреплено.

**Замечено, но не исправлено (вне задачи)**
- `if (currentUrl == null) continue` в `getUrlContentWithUserAgent` молча тратит попытки и заканчивается ошибкой «Too many redirects».
- `maxRedirects = 3` означает три запроса, то есть не больше двух переходов. Тест цепочки внутри origin делает три запроса и два перехода, то есть упирается ровно в эту границу.
- Ветка `upstream-mirror` и remote `upstream` не удалены. По новым правилам они остаются справочными, а удаление — отдельное решение.

## Как воспроизвести проверки

Команды запускаются из `FrostMost/`. Для воспроизведения укажите JDK 21 и Android SDK. Кэш Gradle лежит внутри рабочего дерева, потому что `$HOME/.gradle` смонтирован только для чтения.

```sh
cd FrostMost
export JAVA_HOME=$HOME/claude-general-sessions/.dsh-tmp/jdk21
export ANDROID_HOME=$HOME/claude-general-sessions/.dsh-tmp/android-sdk
export GRADLE_USER_HOME=$PWD/../.tmp/gradle-home

# Новый и уже существовавший тесты HttpUtil
./gradlew :app:testPlaystoreDebugUnitTest --offline \
  --tests 'pro.depworks.frostmost.util.HttpUtilSecretsTest' \
  --tests 'pro.depworks.frostmost.HttpUtilTest'

# Полный набор и компиляция
./gradlew :app:testPlaystoreDebugUnitTest :app:compilePlaystoreDebugKotlin --offline --continue

# Пробелы в диффе
cd .. && git diff --check
```

Результаты лежат в `FrostMost/app/build/test-results/testPlaystoreDebugUnitTest/`.
