# Home message and rows Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** closed. The one row of "Rules" and "Apps" is implemented; the dismissible message was cancelled on 2026-12-26 and
replaced by the bell and its window. Do not carry out the open boxes about the message.

**Goal:** The provider's message can be dismissed and never takes the picture's place; "Rules" and "Apps" are one row.

**Architecture:** "Dismissed" reuses the stored `readAnnounceHash`, so there is no new field. The page layout decides
whether the message fits, now counting the picture. The compact row becomes the only form of the rows.

**Tech Stack:** Kotlin, Compose foundation `draggable` (stable API), JUnit 5, Mockito.

**Spec:** `docs/superpowers/specs/2026-12-25-home-message-and-rows-design.md`

## Global Constraints

- Text contrast on the message at least 4.5:1. The picture keeps at least 112 dp beside a message.
- Visible text only in `values` and `values-ru`. No experimental Compose API.

## Review Focus

- A dismissal during a running subscription update must survive the update.
- A slow, short drag returns the message; a fling back towards the middle does not dismiss it.
- Dismissing with a remote must leave the focus on the page.
- The longest values ("Приложения не выбраны") at 320 dp and at font scale 1.5 must not be cut.
- A message dismissed on one subscription must stay on the others.

### Task 1: Dismissal state

**Files:** `handler/ProfileConfigManager.kt`, `ui/main/HomeModels.kt`; tests `HomeModelsTest`, `MainViewModelReadMessageTest`.

- [ ] Tests: `HomeCard.pageMessage` is the text while unread, null after; `ReadMessage` marks only its group and stores the hash.
- [ ] Implement `val HomeCard.pageMessage: String?`; the update keeps the stored `readAnnounceHash`.

### Task 2: The message and the picture

**Files:** create `ui/main/HomeProviderMessage.kt`; modify `ui/main/HomeScreen.kt`; tests `HomeWindowTest`, `ColourSchemeTest`.

- [ ] Tests: `providerMessageFits(messageHeight, gap, freeHeight, pictureRoom)`; `messageSwipeTarget(offset, velocity, width, fling): Float`; contrast at `HOME_MESSAGE_ALPHA`.
- [ ] Implement `ProviderMessage(message, onAccent, onDismiss)` with the close button and the swipe.

### Task 3: One row

**Files:** `ui/main/HomeConfiguration.kt`, `ui/main/HomeScreen.kt`; test `HomeWindowTest`.

- [ ] Tests: the steps of `HomeFit` with `rowsLow` (no second line for a value) in place of `rowsCompact`.
- [ ] Remove `SectionRow` and `HOME_PAIRED_ROWS_WIDTH`; a long value wraps to a second line unless `low`.

### Task 4: Documents and checks

- [ ] Update `AGENTS.md`, the design map and the current-build document.
- [ ] Unit tests, `:app:compilePlaystoreDebugKotlin`, renders on the JVM, `git diff --check`.
