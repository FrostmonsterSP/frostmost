# Common Interface Style Implementation Plan

> **Статус:** реализовано. Нынешнее поведение и открытые проверки на устройстве — в [описании сборки](../specs/2026-12-08-current-build.md).

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One native list for menus, settings and windows, and the provider's message as an overlay under the top bar.

**Architecture:** `FrostList.kt` wraps Material 3's `SegmentedListItem` and replaces four hand-made rows. `FrostModal` keeps
its API and gains two forms: a native bottom sheet on a phone and a window hung under an anchor. `AppTopBar` keeps its API
over a native `TopAppBar`.

**Tech Stack:** Kotlin, Compose, Material 3 1.5.0, Robolectric with Compose UI tests.

**Spec:** `docs/superpowers/specs/2026-12-26-common-interface-style-design.md`

## Global Constraints

- No local Gradle: GitHub compiles, tests and lints. Work on a branch, start the build by hand, then merge to `develop`.
- `ModalBottomSheet` behind one private function; `@OptIn` on that function only; a comment with the reevaluation condition.
- Colours, corners and gaps only from the `Frost*` scales. Strings unchanged; no new visible text.
- Roles: switch = `Role.Switch`, choice = `Role.RadioButton`, command = `Role.Button`; one node per row.
- Version `1.2rc1`, code 776.

## Review Focus

1. The message opens while the page is squeezed (phone on its side): the page must stay the same → Task 3.
2. A long message on a TV: the remote must scroll it → Task 3.
3. The first letter typed in the servers window: the window and the keyboard stay → Task 2.
4. A two-column window with an odd number of commands: no hole in the group → Task 1.
5. A disabled choice ("own rules"): readable, announced, not selectable → Task 1.

### Task 1: The native list

**Files:** create `ui/compose/FrostList.kt`; modify `ui/compose/{FrostModal,SettingsItem,FrostShapes,Components}.kt`,
`ui/main/{HomeServerRows,HomeConfiguration}.kt`, `ui/settings/SettingsActivity.kt`,
`ui/{AboutActivity,TranslatorsActivity}.kt`, `ui/backup/BackupActivity.kt`, `ui/checkupdate/CheckUpdateActivity.kt`,
`ui/perappproxy/PerAppProxyActivity.kt`, `ui/routing/RoutingSettingActivity.kt`, `ui/userasset/UserAssetActivity.kt`,
`ui/subscription/SubSettingActivity.kt`; test `ui/compose/FrostListTest.kt`.

**Produces:** `FrostListGroup(modifier, columns = 1, content)`;
`FrostListItem(title, onClick: (() -> Unit)?, modifier, note, icon: Painter?, danger, enabled, selected: Boolean?,
checked: Boolean?, titleWeight, inset, trailing)`; `frostGridSpans(count, columns): List<Int>`.

- [x] Tests: `frostGridSpans(3, 2) == [1, 1, 2]`, `(4, 2) == [1, 1, 1, 1]`, `(3, 1) == [1, 1, 1]`, `(0, 2) == []`; on
  Robolectric: a switch row is one node with `Role.Switch` and toggles once; a disabled choice has `Role.RadioButton`, is not
  enabled and does not call `onClick`.
- [x] Implement; delete `SettingsRow`, `SettingsCard`, `SettingsDivider`, `SettingsCardGap`, `ChoiceRow`, `ModalGrid`,
  `PerAppSwitchRow`, `PerAppInfoRow`, `ContributorRow`. `FrostCardGroup` stays for free content only.

### Task 2: The sheet

**Files:** modify `ui/compose/{FrostModal,FrostModalLayout}.kt`, `ui/main/HomeConfiguration.kt`; test
`ui/compose/FrostModalLayoutTest.kt`.

**Produces:** `FrostModal(title, onDismiss, keepsInput = false, hasTextField = keepsInput, anchor: Rect? = null, content)`;
`frostModalIsSheet(placement: FrostModalPlacement, hasTextField: Boolean): Boolean`.

- [x] Tests: a sheet only for `Bottom` without a field; never for `Center`, `Top` or with a field.
- [x] Implement `FrostSheet` (private, opted in) and move the header and body to `ModalBody`, shared by both forms.

### Task 3: The message over the page

**Files:** modify `ui/compose/{FrostModal,FrostModalLayout}.kt`, `ui/main/HomeScreen.kt`; test
`ui/main/HomeMessageWindowTest.kt`; `app/build.gradle.kts`, `gradle/libs.versions.toml` (Compose test libraries, tests only).

**Produces:** `FrostModalPlacement.Top`, `FrostModalKind.Message`.

- [x] Tests on the whole `HomeScreen`, phone upright, phone on its side and tablet: the bounds of the picture, the card and "Rules"
  are equal before, during and after the message; the message starts at or below the bottom of the top bar; ✕ closes it.
- [x] Implement; the arrow keys scroll the text, and leave it at its ends.

### Task 4: The top bar

**Files:** modify `ui/compose/Components.kt`.

- [x] `AppTopBar` on `TopAppBar`; drop the `navigationIcon` parameter nobody passes; keep search, progress and title focus.

### Task 5: Documents and the release candidate

**Files:** `docs/superpowers/specs/{2026-11-08-fork-ui-design-map,2026-12-08-current-build,2026-12-22-frostmost-adaptive-ui-design}.md`,
`docs/superpowers/plans/2026-12-22-frostmost-legacy.md`, `AGENTS.md` (own commit), `app/build.gradle.kts`.

- [x] Look at rendered screens (light, dark, phone, tablet) before merging.
- [x] Published in a candidate of `1.2`. The plan named `1.2rc1` / 776; the work is part of `1.2rc2` and later builds.
