# Subscription Chains Out Of The Editor Implementation Plan

Релиз `1.2`. Решение владельца от 26 декабря 2026 года: цепочку не убирать, а свернуть в один пункт «Расширенные».
Это заменяет вариант с показом только настроенной цепочки. Спецификация —
[№ 7.3 ревизии](../../2026-12-21-frostmost-audit.md#7-дополнительные-действия-с-подпиской).

## Реализация

- `ui/subscription/SubscriptionAdvancedSection.kt`: свёрнутый заголовок `CollapsiblePreferenceGroupHeader`
  «Расширенные», под ним поля входного и выходного прокси. Пункт стоит в конце редактора у каждой подписки.
- `prevProfile`, `nextProfile`, их сохранение и сборка конфигурации не менялись: свёрнутый пункт ничего не очищает.
- Новая строка `sub_section_advanced` в `values` и `values-ru`.
- Тест `SubscriptionAdvancedSectionTest`: поля скрыты, открываются нажатием и сворачиваются обратно.

Поиск профилей по имени и привязка по GUID остаются отдельной будущей задачей.

## Проверено, 2026-12-27

`SubscriptionAdvancedSectionTest`, `:app:testPlaystoreDebugUnitTest`, `:app:compilePlaystoreDebugKotlin` и
`:app:assemblePlaystoreDebug` прошли в рабочей копии до коммита.

## Не выполнено

- Not run — на устройстве: раскрытие пальцем, пультом и TalkBack, поворот, сохранение подписки с цепочкой.
