# Как коммитить во FrostMost

Памятка для тех, кто вносит изменения в репозиторий. Правила задаёт [AGENTS.md](../AGENTS.md); здесь порядок
действий. Если документы расходятся, верен `AGENTS.md`.

## Коротко

1. Один коммит — одно законченное изменение. Код и правки `AGENTS.md` идут разными коммитами.
2. Файлы добавляются поимённо. `git add .`, `git add -A` и `git commit -a` запрещены.
3. До коммита пройдены проверки из таблицы ниже.
4. Сообщение на английском: заголовок, 1–2 предложения, `## Changes`, `## Verification`.
5. Отправка в `develop` или `master` публикует релиз. Коммит и отправка — два отдельных решения.

## 1. Посмотреть, что изменилось

```sh
git status --short
git diff
```

В коммит не попадают:

- `.tmp/`, черновики и личные файлы;
- ключи, пароли, ссылки подписок, выгруженные конфигурации;
- `FrostMost/local.properties`;
- `libv2ray.aar` и библиотеки HEV, если задача не в обновлении нативной зависимости;
- попутные переименования, форматирование и чужие правки, не относящиеся к задаче.

## 2. Проверить

Команды Gradle запускаются из `FrostMost/`. Подходят все строки, которые относятся к изменению.

| Что изменено | Что запустить |
|---|---|
| Только документы | `git diff --check` |
| Код Kotlin или Java | тест на изменённое поведение, затем `./gradlew :app:testPlaystoreDebugUnitTest :app:compilePlaystoreDebugKotlin` |
| Ресурсы, манифест, Gradle, зависимости, нативная упаковка | `./gradlew :app:assemblePlaystoreDebug` |
| Проверка версии API, `@OptIn`, подавление lint | `./gradlew :app:lintPlaystoreDebug` |
| Только F-Droid | те же задачи с `Fdroid` вместо `Playstore` |
| Общий код, который ведёт себя по-разному в сборках | оба варианта |
| Сервис, разрешения, нативный код, фокус, доступность, восстановление состояния | ещё и проверка на устройстве или эмуляторе |

Проверку, которую выполнить не удалось, не пропускают молча: её записывают в сообщение как `Not run` с причиной.

## 3. Добавить файлы

```sh
git add -- путь/к/файлу путь/к/другому
git diff --cached --stat
git diff --cached --check
```

`git add -- путь` добавляет и удаление файла. Если в одном файле смешаны две задачи, нужные куски выбирает
`git add -p -- путь`. Перед коммитом список в `--stat` должен совпадать с тем, что будет в `## Changes`.

## 4. Написать сообщение

```
<type>: <gist>

Что изменено и зачем, 1–2 предложения.
## Changes
- путь — added / modified / deleted / renamed: что сделано.
## Verification
- команда — результат
- Not run: проверка — причина
```

- `type`: `feat`, `fix`, `docs`, `chore`, `refactor`, `test`, `build`, `ci`, `perf`, `security`.
- `gist` — в повелительном наклонении, без точки: `fix: keep the selected server after an update`.
- Во втором абзаце важнее причина: само изменение видно в diff.
- `## Verification` содержит только то, что действительно запускалось на этом коде.
- Для кода, взятого из v2rayNG, указываются исходный коммит и путь.
- Коммит, подготовленный ИИ-агентом, заканчивается строкой `Co-Authored-By`.

Пример:

```
fix: keep the selected server after an update

An update rebuilt the list and dropped the selection, because it was looked up by position.
The server is now found by its GUID.
## Changes
- FrostMost/app/src/main/java/pro/depworks/frostmost/handler/Example.kt — modified: lookup by GUID.
- FrostMost/app/src/test/java/pro/depworks/frostmost/handler/ExampleTest.kt — added: selection after an update.
## Verification
- :app:testPlaystoreDebugUnitTest — passed
- :app:compilePlaystoreDebugKotlin — successful
- Not run: device check — no device connected
```

Многострочное сообщение удобнее писать в редакторе (`git commit`) или взять из файла (`git commit -F файл`).

## 5. Проверить результат

```sh
git show --stat HEAD
git status --short
```

Ошибку в последнем, ещё не отправленном коммите исправляет `git commit --amend`. Отправленный коммит не
переписывают: исправление идёт новым.

## 6. Отправить

Отправка запускает CI и публикует релиз с тегом, равным `versionName`:

| Ветка | Что публикуется |
|---|---|
| `develop` | нестабильная сборка с меткой `(unstable)` |
| `master` | стабильный релиз |

Поэтому перед отправкой проверяют `versionName` и `versionCode` в `FrostMost/app/build.gradle.kts`: код версии
должен быть больше, чем у предыдущего выпуска.

```sh
git log --oneline origin/develop..develop
git push origin develop
```

В `upstream` и `upstream-mirror` не отправляют ничего: они нужны только для сравнения и переноса кода.
