# Groups and Own Rules Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** implemented and published in `1.2rc4` on 2026-12-27; checked on the JVM only. The device checks are listed in
`docs/superpowers/specs/2026-12-08-current-build.md`.

**Goal:** servers of the user live only in "Manual", subscriptions are read-only, and every group has its own rules and apps.

**Architecture:** the storage of groups stays; one locked, repeatable migration moves what does not belong to a subscription.
Rules and apps get one JSON record per group in the settings store; a group without a record reads the former global keys.

**Tech Stack:** Kotlin, Compose, Material 3, MMKV, WorkManager, JUnit 5 with Mockito, Robolectric with JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-27-groups-and-own-rules-design.md`

## Global Constraints

- No server may be lost; the selected server stays selected.
- The former global keys are never removed or renamed.
- Addresses of lists are HTTPS only, redirects included. An address is never logged.
- Group ids and server GUIDs are the only identities.
- Every new text exists in `values` and `values-ru`.
- The version is `1.2rc4`, code 779. Nothing is pushed without the owner's word.

## Review Focus

- The process dies in the middle of the migration: the next start finishes it, no server is listed twice or lost (Task 1).
- The app is restored from a 1.1.1 backup while it runs: the groups are correct without a restart (Task 1).
- A QR code scanned from the launcher shortcut must not wipe the other manual servers (Task 2).
- The user edits the rules while the subscription downloads: the edit stays (Task 5).
- Another subscription is on the screen than the one connected: a change of its rules must not restart the VPN (Task 6).

---

### Task 1: Migration of groups

**Files:** Create `handler/ManualServers.kt`, test `handler/ManualServersMigrationTest.kt`. Modify `handler/MmkvManager.kt`,
`handler/SettingsManager.kt`, `ui/backup/BackupViewModel.kt`.

**Interfaces:** Produces `isManualGroup(id: String?): Boolean`; `MmkvManager.moveUserServersToManual(): Boolean`;
`SettingsManager.migrateStorage(context)`, called by `initApp` and after a restore.

- [x] Tests over the stored data of 1.1.1 and synthetic groups: a group without a link disappears and its servers are in
  Manual; a group server, a chain and a server newer than `lastUpdated` leave a subscription; `lastUpdated = -1` keeps all;
  the selection, the raw configuration and the delays stay; a policy group follows its members; a Manual with a link becomes
  a subscription; a second run changes nothing; a failed write leaves every server reachable and the next run finishes.
- [x] Implement, run `ManualServersMigrationTest`, `StoredDataTest`, `ReferenceConfigTest`.

### Task 2: Everything the user adds goes to Manual

**Files:** Modify `ui/main/MainViewModel.kt`, `ui/main/MainActivity.kt`, `ui/shortcut/ScScannerActivity.kt`, `ui/server/*`.
Test `ui/main/MainViewModelManualServersTest.kt`.

- [x] Test: with a subscription open, an imported link reaches `importBatchConfig(text, DEFAULT_SUBSCRIPTION_ID, true)` and
  the Manual card opens. Implement.

### Task 3: Subscriptions are read-only

**Files:** Modify `HomeModalGroups.kt`, `HomeDialogs.kt`, `HomeConfiguration.kt`, `MainViewModel.kt`,
`ProfileConfigManager.sortByTestResultsForSub`, `SubscriptionUpdateService.kt`, `SubEditActivity.kt`, `SubSettingActivity.kt`,
`SubscriptionsViewModel.kt`. Tests: `HomeModalStateTest`, `MainImportMenuTest`, `MainViewModelManualServersTest`, editor tests.

**Interfaces:** `serversCommands(isTesting, isRunning, isManual)`, `serverModalGroups(isComplexProfile, isManual)`.

- [x] Tests: no edit, delete, clean-up or sorting for a subscription; the view model refuses them too; a subscription without
  a link is not saved; Manual has no delete, no switch, no address and stays last after a drag. Implement. Commit.

### Task 4: One record of rules and one of apps per group

**Files:** Create `dto/entities/GroupRules.kt`, `dto/entities/GroupApps.kt`, `handler/GroupSettings.kt`,
test `handler/GroupSettingsTest.kt`. Modify `SettingsManager.kt`, `MmkvManager.kt`, `CoreConfigContextBuilder.kt`,
`CoreConfigContext.kt`, `CoreConfigManager.kt`, `CoreVpnService.kt`, `RootProxyManager.kt`.

**Interfaces:** Produces `GroupRules(rules, url, urlByUser, isProtected)`, `GroupApps(enabled, bypass, packages, url, urlByUser,
isProtected)`; `GroupSettings.rules(id)`, `.apps(id)`, `.updateRules(id) { }`, `.updateApps(id) { }`, `.activeGroupId()`,
`.remove(id)`. Every rule function of `SettingsManager` takes `groupId` first.

- [x] Tests: no record reads the global keys; a change of one group leaves the others; the configuration of a server uses the
  rules of its own group; the migration protects hand-made settings; a new subscription starts with Russia and all apps; a
  removed one leaves no record. The reference configurations do not change. Implement.

### Task 5: Lists from an address

**Files:** Create `handler/GroupLists.kt`, test `handler/GroupListsTest.kt`. Modify `ProfileConfigManager.kt`,
`SubscriptionUpdater.kt`.

**Interfaces:** Produces `GroupLists.offer(id, routingUrl, appsUrl)`, `GroupLists.refresh(id): Boolean` (true when a list
changed) and `refreshRules(id)`, `refreshApps(id)` returning `ListUpdate { APPLIED, UNCHANGED, FAILED }`.

- [x] Tests: only HTTPS is taken; a typed address stays; a protected list is not touched even when the protection is turned on
  during the download; an error, an empty and a broken answer keep the list; `locked` of a downloaded rule is dropped; the
  service restarts only for the active group. Implement.

### Task 6: Windows and screens of one group

**Files:** Modify `MainContract.kt`, `MainViewModel.kt`, `MainDataSource.kt`, `MainRepository.kt`, `HomeScreen.kt`,
`HomeConfiguration.kt`, `MainActivity.kt`, `FrostModal.kt`, `ui/perappproxy/*`, `ui/routing/*`, both `strings.xml`.
Tests: `HomeGroupListsTest` (Compose), the view-model tests, `PerAppProxyImportTest`.

- [x] Tests: both windows show the address, the button and the checkbox at once; the values follow the shown card; a change
  reaches only that group and restarts only the connected one; the screens of rules and apps open for the shown group.
  Implement. Commit.

### Task 7: Documents and version

- [x] Update the current-build document, the design map, the extension spec, `2026-12-08-split-subscription.md`; `AGENTS.md`
  in its own commit; version `1.2rc4` (779); full unit tests, compile, assemble.
