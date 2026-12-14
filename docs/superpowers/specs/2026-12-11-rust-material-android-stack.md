# Исследование: красивый Material-стек на Rust под Android

## Статус

Исследование проведено 2026-12-11. **Решение: оставить документацию, не внедрять Rust-UI.** UI приложения остаётся на Kotlin + Jetpack Compose + Material 3 (по AGENTS.md). Rust рассматривается только как возможное дополнение для нативного ядра (через JNI/UniFFI), а не замена Compose.

## Зачем исследование проводилось

Запрос: собрать информацию по «красивому материальному стеку Android на Rust», чтобы переписать проект с Kotlin на Rust.

## Главный вывод

**Полностью заменить Jetpack Compose + Material 3 на чистый Rust-UI в Android-приложении нельзя без потери всего существующего интерфейса.** Нет фреймворка, который позволял бы писать Material-UI на Rust и рендерить его как нативные Android-экраны внутри Compose-иерархии. Rust-UI работает отдельно, через собственное окно/поверхность.

Если цель — сохранить «красивый Material стек» Android, **UI остаётся на Kotlin**. Rust применим только для бизнес-логики, сети, прокси, шифрования, парсинга конфигов (через NDK + JNI/UniFFI).

## Rust-UI фреймворки с поддержкой Android

### 1. Slint — Material 3 на Rust (самый близкий к «красивому материалу»)

- Декларативный GUI-тулкит на Rust со своим `.slint` языком разметки. Разработан компанией SixtyFPS GmbH.
- **Официальная Material 3 компонентная библиотека** v1.1.0 (релиз 26 сентября 2025), требует Slint 1.18+.
- Полный набор компонентов: AppBar, BottomAppBar, Large/Medium/Small AppBar, NavigationBar, SearchBar, TabBar, Buttons (Filled, Tonal, Elevated, Outlined, Text, Icon, FAB, Segmented), Cards (Elevated/Filled/Outlined), Chips, Checkboxes, Dialogs, NavigationDrawer/ModalNavigationDrawer, Switch, TextField, Slider, SnackBar, Progress (Circular/Linear), ListTile, ModalBottomSheet, DatePicker, TimePicker, Tooltip, Divider, Grid, ScrollView и др.
- Есть Figma Kit от Google (Material Design 3).
- **Поддерживает Android** через фичу `backend-android-activity-06`, crate `android-activity`, входная точка `android_main`, сборка как `cdylib`. Упаковка APK через `cargo-apk`, `cargo-apk2`, `cargo-ndk` или `xbuild`.
- Шаблоны проектов: `material-rust-template` (Rust), также C++, Node.js, Python.
- Лицензия: коммерческая для проприетарных приложений, есть открытая версия.

Ресурсы:
- https://slint.dev/blog/material-comp-1.0 — анонс Material 3 в Slint
- https://material.slint.dev/getting-started/ — руководство и полный список компонентов
- https://docs.slint.dev/latest/docs/rust/slint/android/ — документация по Android-бэкенду
- https://github.com/slint-ui/material-rust-template — шаблон проекта
- https://github.com/slint-ui/slint — основной репозиторий

### 2. Cranpose — Jetpack Compose-подобный UI на Rust (не Material)

- Декларативный UI на Rust, вдохновлённый Jetpack Compose (composition locals, modifiers, состояние).
- Поддерживает Android, Wear OS, iOS, macOS, Windows, Linux, веб.
- Есть `cranpose-platform-android` для интеграции с Android.
- Может **встраиваться в существующее Compose-приложение** через `AndroidView` + UniFFI (Kotlin вызывает сгенерированный API Rust, поверхность размещается в `AndroidView`).
- Уже есть опубликованные приложения в Google Play/App Store (cranscan.dmitrysamoylenko.in, игра для Pixel Watch 3).
- Лицензия: Apache-2.0 или MIT.
- Активная разработка (9 477 коммитов, 75 звёзд).

**Но:** это не Material Design — материальный вид (цвета, тени, формы, компоненты) нужно создавать вручную из примитивов.

Ресурсы:
- https://github.com/samoylenkodmitry/Cranpose
- https://docs.rs/cranpose
- https://github.com/samoylenkodmitry/Cranpose/blob/main/crates/cranpose/android/README.md

### 3. Repose — Compose-подобный UI на Rust с repose-material

- Декларативный UI, вдохновлённый Jetpack Compose и Iced.
- Есть отдельный crate `repose-material` — Material-вдохновлённые компоненты (не полный Material 3).
- Поддерживает Android через `repose-platform`, рендеринг через wgpu, раскладка через Taffy.
- Лицензия: MPL-2.0.
- Очень маленький проект (13 звёзд, 2 контрибьютора, ~1 582 коммита). Сообщество микроскопическое.

Ресурсы:
- https://github.com/mlm-games/repose
- https://mlm-games.github.io/repose/

## Сравнение

| Критерий | Slint | Cranpose | Repose |
|----------|-------|----------|--------|
| Material Design | Официальные Material 3 компоненты | Нет (свой синтаксис, Material вручную) | `repose-material` (вдохновлённый, не полный M3) |
| Поддержка Android | Да (`backend-android-activity-06`) | Да (`cranpose-platform-android`) | Да (`repose-platform`) |
| Зрелость | Высокая (коммерческая поддержка) | Средняя (активная разработка, опубликованные 앱ы) | Низкая (мини-команда) |
| Лицензия | Коммерческая / открытая | Apache-2.0 / MIT | MPL-2.0 |
| Язык UI | `.slint` + Rust | Чистый Rust (Compose-подобный) | Чистый Rust (Compose-подобный) |
| Интеграция с существующим Kotlin/Compose | Сложно (отдельное окно) | Возможно (AndroidView + UniFFI) | Сложно |

## Рекомендуемая архитектура для этого проекта (гибрид)

Учитывая AGENTS.md (Kotlin, Compose, Material 3, WorkManager, MMKV, `AngApplication`, сервисы, `FrostSurface`, `FrostTypography`):

1. **UI остаётся на Kotlin + Compose + Material 3** — `Theme.kt`, `FrostSurface`, `FrostTypography`, экраны, навигация, ресурсы (`values/strings.xml`, `values-ru/`), манифест, сервисы, WorkManager, MMKV.
2. **Ядро переезжает на Rust через JNI/UniFFI** — сетевой стек, прокси (xray/v2ray уже нативно), шифрование, парсинг конфигов, валидация, работа с MMKV-blob'ами.
3. **Сборка:** Gradle + `externalNativeBuild` (Cargo/NDK), фильтры ABI из `V2rayNG/app/build.gradle.kts` и `.github/workflows/build.yml`.

## Почему не стоит переписывать весь стек на Rust

- `MaterialTheme.typography`, `FrostSurface`, `LocalContentColor` — Compose/Kotlin API, нет Rust-эквивалента.
- `AngApplication`, WorkManager, MMKV, сервисы, уведомления — Android-компоненты, недоступны из чистого Rust.
- AGENTS.md регламентирует Android-архитектуру; перевод на Rust нарушит WorkManager, MMKV-обработку, сервисные обратные вызовы, режим VPN/root.

## Вывод

Оставить документацию в проекте, но **не внедрять Rust-UI**. Если в будущем возникнет необходимость в нативном ядре на Rust — использовать гибридную схему (Kotlin UI + Rust ядро через JNI/UniFFI). Полный переход на Slint/Cranpose/Repose означает фактически новую приложение, а не рефакторинг существующего.

## Источники (собранные при исследовании)

- https://slint.dev/blog/material-comp-1.0
- https://material.slint.dev/getting-started/
- https://docs.slint.dev/latest/docs/rust/slint/android/
- https://github.com/slint-ui/material-rust-template
- https://github.com/slint-ui/slint
- https://github.com/samoylenkodmitry/Cranpose
- https://docs.rs/cranpose
- https://github.com/mlm-games/repose
- https://mlm-games.github.io/repose/
