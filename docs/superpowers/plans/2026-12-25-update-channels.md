# Update Channels Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** implemented, with the boxes below left as they were written. `1.0.2rc5` was never published: the change went out in
`1.1`, and the single `unstable` release is in use since then. The open device checks are listed in
`docs/superpowers/specs/2026-12-08-current-build.md`.

**Goal:** The app reads one release per channel, offers it when its commit is newer than the installed build, and leaves store-installed copies to their store.

**Architecture:** Every new release carries `update.json`; the app compares it with two values compiled into the APK. Stable is GitHub's "Latest" release, unstable is one release with the permanent tag `unstable`, which CI replaces. The app change ships first through the old CI scheme, then CI switches.

**Tech Stack:** Kotlin, Gradle Kotlin DSL, Compose, OkHttp, Gson, JUnit 5, GitHub Actions, bash, `gh`.

**Spec:** `docs/superpowers/specs/2026-12-25-update-channels-design.md`

## Global Constraints

- Follow the root `AGENTS.md`; for Task 4 also `ui/AGENTS.md`.
- Paths: `M` = `FrostMost/app/src/main/java/pro/depworks/frostmost`, `T` = `FrostMost/app/src/test/java/pro/depworks/frostmost`.
- Gradle runs from `FrostMost/` with the environment from "Build in this worktree" in `AGENTS.md`; `GW` below means that command prefix with `./gradlew --offline`.
- `update.json`: `{"versionName": String, "versionCode": Int, "commitTime": Long}`; base version code, commit time in seconds.
- Requests go through the local proxy first, then directly. Do not swap the order.
- New text goes to `values/strings.xml` and `values-ru/strings.xml` only.
- Work on the branch `feat/update-channels`. Stage paths explicitly. Commit messages use the format from `AGENTS.md`; guide changes (`AGENTS.md`) get their own commit.
- A push to `develop` publishes a release. Push, merge and delete releases only after the owner confirms that step.

## Review Focus

- GitHub answers 403 (rate limit): the check reports an error, never "latest version installed" (Task 2).
- `unstable` is missing while CI replaces it: an unstable build falls back to "Latest" and is not offered an older release (Task 2).
- `update.json` is malformed or lacks a field: the release is skipped without a crash (Task 1).
- A release has `"body": null`: the update is still offered, with empty notes (Task 2).
- CI finds no APK, or a draft left by a failed run: the published release stays untouched and the old draft is removed (Task 6).

---

### Task 1: Release manifest and the rule for "newer"

**Files:**
- Create: `M/dto/ReleaseManifest.kt`, `M/handler/ReleaseChannel.kt`
- Modify: `FrostMost/app/build.gradle.kts`
- Test: `T/handler/ReleaseChannelTest.kt`

**Interfaces:**
- Produces: `BuildConfig.COMMIT_TIME: long`, `BuildConfig.BASE_VERSION_CODE: int`
- Produces: `data class ReleaseManifest(val versionName: String, val versionCode: Int, val commitTime: Long)` with `companion fun parse(json: String?): ReleaseManifest?`
- Produces, in `internal object ReleaseChannel`: `fun newest(manifests: List<ReleaseManifest>): ReleaseManifest?` and `fun isUpdate(versionCode: Int, commitTime: Long, installedCode: Int, installedCommitTime: Long): Boolean`

- [ ] **Step 1: Write the failing tests** in `ReleaseChannelTest`

```kotlin
private val rc = ReleaseManifest("1.0.2rc5+aaaaaaaa", 767, 2_000)
private val hotfix = ReleaseManifest("1.0.1-2", 761, 3_000)
private val stable = ReleaseManifest("1.0.2", 768, 4_000)
private fun offered(m: ReleaseManifest, code: Int, time: Long) =
    ReleaseChannel.isUpdate(m.versionCode, m.commitTime, code, time)

@Test fun aHotfixOfThePreviousVersionDoesNotReplaceTheUnstableBuild() =
    assertEquals(rc, ReleaseChannel.newest(listOf(hotfix, rc)))

@Test fun aStableReleaseSupersedesItsCandidates() =
    assertEquals(stable, ReleaseChannel.newest(listOf(rc, stable)))

@Test fun ofEqualCodesTheLaterCommitWins() {
    val next = rc.copy(versionName = "1.0.2rc5+bbbbbbbb", commitTime = 2_500)
    assertEquals(next, ReleaseChannel.newest(listOf(next, rc)))
    assertNull(ReleaseChannel.newest(emptyList()))
}

@Test fun onlyALaterCommitWithoutADowngradeIsAnUpdate() {
    assertTrue(offered(rc, 767, 1_999))
    assertTrue(offered(rc, 766, 1_999))
    assertFalse(offered(rc, 767, 2_000)) // the installed build itself
    assertFalse(offered(rc, 767, 2_001)) // a newer local build
    assertFalse(offered(hotfix, 767, 2_000)) // Android would refuse the lower code
}

@Test fun aManifestWithoutUsableFieldsIsNoManifest() {
    assertEquals(rc, ReleaseManifest.parse("""{"versionName":"1.0.2rc5+aaaaaaaa","versionCode":767,"commitTime":2000}"""))
    listOf(
        null, "", "not json", "[]", "{}",
        """{"versionCode":767,"commitTime":2000}""",
        """{"versionName":"1.0.2","commitTime":2000}""",
        """{"versionName":"1.0.2","versionCode":768}""",
    ).forEach { assertNull(ReleaseManifest.parse(it), "$it") }
}

@Test fun theBuildKnowsItsCommitAndBaseCode() {
    assertTrue(BuildConfig.COMMIT_TIME > 1_700_000_000L)
    assertTrue(BuildConfig.BASE_VERSION_CODE in 1..999_999) // no ABI offset
}
```

- [ ] **Step 2: Run and see it fail to compile.** `GW :app:testPlaystoreDebugUnitTest --tests '*ReleaseChannelTest'`
- [ ] **Step 3: Implement.** Read the commit time next to `commitSha` with `git show -s --format=%ct HEAD`. Set `BASE_VERSION_CODE` from `versionCode` in `defaultConfig`. `parse` returns null for a blank name or a non-positive number. `newest` orders by `versionCode`, then `commitTime`.
- [ ] **Step 4: Run the test for both variants** (`testPlaystoreDebugUnitTest`, `testFdroidDebugUnitTest`). Expected: PASS.
- [ ] **Step 5: Commit** `feat: decide by commit time whether a release is newer`

### Task 2: Read one release per channel

**Files:**
- Modify: `M/util/HttpUtil.kt`, `M/handler/UpdateCheckerManager.kt`, `M/dto/GitHubRelease.kt`, `M/dto/CheckUpdateResult.kt`
- Rename: `M/handler/StoreUpdateChecker.kt` → `M/handler/InstallSourceResolver.kt`; delete `StoreUpdateChecker` from it
- Test: `T/handler/ReleaseLookupTest.kt` (new), `T/handler/UpdateApkSelectionTest.kt`, `T/util/HttpUtilSecretsTest.kt`

**Interfaces:**
- Consumes: Task 1.
- Produces: `sealed interface UrlContent { data class Body(val text: String); data class HttpError(val code: Int); data object Unreachable }` and `HttpUtil.fetchUrl(request: UrlContentRequest, httpsOnly: Boolean = false): UrlContent`. `getUrlContent` keeps its signature and delegates to it.
- Produces, in `UpdateCheckerManager`: `internal data class UpdateCandidate(val release: GitHubRelease, val manifest: ReleaseManifest)` and `internal fun findCandidate(source: UpdateSource, channel: UpdateChannel, load: (String) -> UrlContent): UpdateCandidate?`
- Produces: `UpdateSource.isStore: Boolean`; `CheckUpdateResult.versionCode: Int = 0`, `CheckUpdateResult.commitTime: Long = 0`
- Changes: `isExpectedUpdate(installedPackage: String, installedVersionCode: Long, candidatePackage: String, candidateVersionCode: Long, expectedVersionName: String, candidateVersionName: String?): Boolean`

- [ ] **Step 1: Write the failing tests** in `ReleaseLookupTest`. `load` is a map from URL to `UrlContent`; an unlisted URL fails the test. URLs: `${AppConfig.APP_API_URL}/latest`, `${AppConfig.APP_API_URL}/tags/unstable`, and the `browser_download_url` of the asset named `update.json`.

| Test | Given | Expected |
|---|---|---|
| `stableReadsOnlyLatest` | STABLE, `latest` = 768 | candidate `1.0.2`; `tags/unstable` never requested |
| `unstableTakesTheNewerOfBoth` | UNSTABLE, `unstable` = 767, `latest` = 761 with a later commit | the `unstable` release |
| `unstableMovesToTheStableReleaseThatSupersedesIt` | UNSTABLE, 767 and 768 | the `latest` release |
| `aMissingUnstableReleaseLeavesLatest` | `tags/unstable` = `HttpError(404)` | the `latest` release |
| `aReleaseWithoutAManifestIsSkipped` | neither release has `update.json` | null |
| `aRefusedRequestIsAnError` | `HttpError(403)`, `HttpError(500)`, `Unreachable`, each for a release and for `update.json` | throws `IOException` |
| `aReleaseWithoutNotesIsRead` | `"body": null` | candidate with `release.body == null` |
| `aManifestOutsideTheRepositoryIsIgnored` | asset URL on another host or repository | null, URL never requested |
| `aStoreCopyNeverAsksGitHub` | `GOOGLE_PLAY`, `FDROID` | null, `load` never called |

- [ ] **Step 2: Update the existing tests.** In `UpdateApkSelectionTest` delete the three `pickRelease`/label tests and rewrite the `isExpectedUpdate` ones:

```kotlin
private fun accepts(code: Long, name: String?, pkg: String = "app") =
    UpdateCheckerManager.isExpectedUpdate("app", 767, pkg, code, "1.0.2rc5+bbbbbbbb", name)

@Test fun acceptsExactlyThePublishedBuildWithoutADowngrade() {
    assertTrue(accepts(767, "1.0.2rc5+bbbbbbbb"))
    assertTrue(accepts(768, "1.0.2rc5+bbbbbbbb"))
    assertFalse(accepts(766, "1.0.2rc5+bbbbbbbb"))
    assertFalse(accepts(768, "1.0.2rc5+aaaaaaaa"))
    assertFalse(accepts(768, "1.0.2rc5"))
    assertFalse(accepts(768, null))
    assertFalse(accepts(768, "1.0.2rc5+bbbbbbbb", pkg = "app.fdroid"))
}
```

In `HttpUtilSecretsTest`, using its existing server setup, assert that `fetchUrl` returns `Body` for 200, `HttpError(404)` for 404 and `Unreachable` for a closed port.

- [ ] **Step 3: Run and see them fail.** `GW :app:testPlaystoreDebugUnitTest --tests '*ReleaseLookupTest' --tests '*UpdateApkSelectionTest' --tests '*HttpUtilSecretsTest'`
- [ ] **Step 4: Implement.**
  - `load` in `checkForUpdate` tries the routes in order. `Body` with text and `HttpError(404)` are final; anything else tries the next route, and the last answer is returned.
  - Fetch `update.json` with `httpsOnly = true`. Validate its URL with the rules of `isReleaseApkUrl`, generalised to `isReleaseAssetUrl(url, fileName)`.
  - `checkForUpdate` calls `findCandidate`, then `ReleaseChannel.isUpdate` with `BuildConfig.BASE_VERSION_CODE` and `BuildConfig.COMMIT_TIME`. `latestVersion` is `manifest.versionName`; `isPreRelease` is `release.prerelease`.
  - `GitHubRelease`: `body` becomes `String?`; delete `publishedAt`, `name`, `isUnstable` and the label.
  - Delete `pickRelease` and `RELEASE_PAGE_SIZE`. Keep `compareVersions` and the String `isUpdate` until Task 3.
- [ ] **Step 5: Run the tests of Step 3, then the whole suite for both variants.** Expected: PASS.
- [ ] **Step 6: Commit** `feat: read one release per update channel`

### Task 3: The reminder remembers a release, not a version order

**Files:**
- Modify: `M/dto/AppUpdateOffer.kt`, `M/handler/AppUpdateReminder.kt`, `M/handler/UpdateCheckerManager.kt`, `M/ui/main/MainRepository.kt`
- Delete: `T/handler/VersionComparisonTest.kt`
- Test: `T/handler/AppUpdateReminderTest.kt`, `T/handler/UpdateApkSelectionTest.kt`

**Interfaces:**
- Consumes: `ReleaseChannel.isUpdate`, `CheckUpdateResult.versionCode/commitTime`, `UpdateSource.isStore`.
- Produces: `AppUpdateOffer(version, notes = null, isPreRelease = false, versionCode: Int = 0, commitTime: Long = 0)`, serialized as `versionCode` and `commitTime`; existing names stay.
- Produces: `AppUpdateReminder.pendingOffer(context: Context): AppUpdateOffer?`
- Produces: `visibleOffer(offer, source: UpdateSource, installed: ReleaseManifest, dismissedVersion: String?, acceptedVersion: String?, includeUnstable: Boolean): AppUpdateOffer?`

- [ ] **Step 1: Rewrite `AppUpdateReminderTest`** around `installed = ReleaseManifest("1.0.2rc5+aaaaaaaa", 767, 2_000)` and `offer = AppUpdateOffer("1.0.2rc5+bbbbbbbb", isPreRelease = true, versionCode = 767, commitTime = 2_500)`. Assert:
  - `offer` is visible; with `commitTime = 2_000` or `versionCode = 766` it is not;
  - dismissed or accepted `"1.0.2rc5+bbbbbbbb"` hides it, `"1.0.2rc5+cccccccc"` does not;
  - an installed `1.0.1` (760, 1_000) sees it only with `includeUnstable = true`;
  - `GOOGLE_PLAY` and `FDROID` sources hide it;
  - `shouldNotify` is false for the same version, true for another version or null;
  - the stored JSON `{"version":"99.0.0"}`, written by an older build, is not offered;
  - `store` followed by a read keeps `versionCode` and `commitTime`; a result without an update clears the offer.
- [ ] **Step 2: Run and see it fail.** `GW :app:testPlaystoreDebugUnitTest --tests '*AppUpdateReminderTest'`
- [ ] **Step 3: Implement.** Versions compare by equality only. Update both callers of `pendingOffer`.
- [ ] **Step 4: Delete the version comparison:** `compareVersions`, `comparePreRelease`, `parseVersion`, `ParsedVersion`, `buildOf`, the String `isUpdate`, their regexes, `VersionComparisonTest` and `numericSuffixIsARevisionNotAPreRelease`. `isReleaseVersion` becomes a match of `^\d+(\.\d+)*(-\d+)?$`, the rule CI uses; `releaseBuildsReadStableAndOtherBuildsReadUnstable` stays unchanged.
- [ ] **Step 5: Run the whole suite for both variants** and `git grep -n compareVersions -- FrostMost`. Expected: PASS and no matches.
- [ ] **Step 6: Commit** `refactor: remember offered releases instead of comparing versions`

### Task 4: Store-installed copies open their store

**Files:**
- Modify: `M/handler/InstallSourceResolver.kt`, `M/ui/checkupdate/CheckUpdateViewModel.kt`, `M/ui/checkupdate/CheckUpdateActivity.kt`, both `strings.xml`
- Test: `T/handler/InstallSourceTest.kt`

**Interfaces:**
- Produces: `data class InstallSource(val kind: UpdateSource, val installer: String?)`; `InstallSourceResolver.resolve(context): InstallSource` (callers of the old return type use `.kind`)
- Produces: `internal fun storePageUri(packageName: String): String`
- Produces: `CheckUpdateViewModel.installSource: StateFlow<InstallSource?>`, null until resolved

| Key | en | ru |
|---|---|---|
| `update_open_google_play` | Open in Google Play | Открыть в Google Play |
| `update_open_fdroid` | Open in F-Droid | Открыть в F-Droid |
| `update_from_store_hint` | The store checks for updates and installs them | Магазин сам проверяет и устанавливает обновления |
| `update_store_unavailable` | Could not open the app\'s page in the store | Не удалось открыть страницу приложения в магазине |

- [ ] **Step 1: Write the failing test.** Move `installerSelectsTheUpdateSource` here; assert `isStore` is true for `GOOGLE_PLAY` and `FDROID` and false for `GITHUB`, and `storePageUri("pro.depworks.frostmost") == "market://details?id=pro.depworks.frostmost"`.
- [ ] **Step 2: Run and see it fail.** `GW :app:testPlaystoreDebugUnitTest --tests '*InstallSourceTest'`
- [ ] **Step 3: Implement the ViewModel.** Resolve the source on `Dispatchers.IO` inside the first `launchLoading`, before the check. For a store source make no request and show no toast. `installWhenFound()` must still lead to the download for a GitHub copy.
- [ ] **Step 4: Implement the screen.** For a store source replace the switch and the check row with one `SettingsMenuItem` (label by source, `update_from_store_hint` as its description). It starts `ACTION_VIEW` with `storePageUri(packageName)` and `setPackage(installer)`. `ActivityNotFoundException` and `SecurityException` show `update_store_unavailable`, with no fallback to GitHub. While the source is null show only the version block.
- [ ] **Step 5: Run the whole suite, `:app:compilePlaystoreDebugKotlin`, `:app:assemblePlaystoreDebug` and `:app:assembleFdroidDebug`.** Expected: PASS and fresh APK timestamps.
- [ ] **Step 6: Commit** `feat: leave updates of store copies to the store`

### Task 5: Ship 1.0.2rc5 through the old scheme

**Files:**
- Modify: `FrostMost/app/build.gradle.kts` (`versionCode = 767`, `versionName = "1.0.2rc5+$commitSha"`), `docs/superpowers/specs/2026-12-08-current-build.md`, `AGENTS.md`

- [ ] **Step 1: Raise the version and commit** `build: raise the version to 1.0.2rc5`
- [ ] **Step 2: Update the update section of the build overview** for Tasks 1–4 and list the device checks as `Not run`. Commit `docs: describe update checks by commit time`
- [ ] **Step 3: Update `AGENTS.md`** in its own commit: the updater bullets, and `1.0.2` needs a code above the last `rc` (768 or higher).
- [ ] **Step 4: Verify.** Whole suite for both variants, `git diff --check develop...HEAD`.
- [ ] **Step 5: Ask the owner to approve merging into `develop` and pushing.** Then check that CI published `1.0.2rc5+<sha>` under its own tag and that an installed `rc4` is offered it.

### Task 6: CI replaces one unstable release

Do not push this task before Task 5 is published.

**Files:**
- Create: `.github/scripts/publish-unstable.sh`, `.github/scripts/publish-unstable.test.sh`
- Modify: `.github/workflows/build.yml`, `README.md`, `AGENTS.md`, the build overview

**Interfaces:**
- Produces: `publish-unstable.sh <files-dir>`; environment `GH_TOKEN`, `GITHUB_REPOSITORY`, `GITHUB_SHA`. It reads `<files-dir>/update.json`.

- [ ] **Step 1: Write the failing test.** The script puts a stub `gh` first on `PATH`; the stub logs its arguments and answers from fixture files. Cases:

| Case | Expected |
|---|---|
| no `unstable` release (404) | draft, upload, publish; no delete |
| published `commitTime` is lower | order: draft → upload → delete `unstable` with its tag → publish |
| published `commitTime` is equal or higher | exit 0, no writing call |
| published release has no `update.json` | replaced |
| reading the release fails with 500 | exit 1, no writing call |
| the upload fails | exit 1, no delete |
| no `*.apk` or no `update.json` in the directory | exit 1, no writing call |
| a draft `unstable-next-*` is left over | that draft is deleted first; published releases are not |

- [ ] **Step 2: Run and see it fail.** `bash .github/scripts/publish-unstable.test.sh`
- [ ] **Step 3: Implement the script** with `set -euo pipefail`. Create the draft with the temporary tag `unstable-next-<short sha>`: a draft creates no Git tag. Upload everything, run `gh release delete unstable --cleanup-tag --yes`, then `PATCH` the draft by its id with `tag_name=unstable`, `target_commitish=$GITHUB_SHA`, `prerelease=true`, `make_latest=false`, `draft=false`. Title: `FrostMost <versionName> (unstable)`.
- [ ] **Step 4: Run the test.** Expected: every case passes.
- [ ] **Step 5: Change the workflow.**
  - Workflow-level `concurrency`: group `build-develop` for a push to `develop`, otherwise a group unique to the run; `cancel-in-progress: false`.
  - Write `release-files/update.json` with `jq` from the resolved version, the `versionCode` in `build.gradle.kts` and `git show -s --format=%ct HEAD`. Fail if `versionCode` is not a number.
  - Run the script when the channel is `unstable`; keep `upload-release-action` for `stable`. The "release already exists" check applies to `stable` only.
  - Run `publish-unstable.test.sh` before publishing.
  - Rewrite the comments about the title label: the channel is now the tag `unstable` or "Latest".
- [ ] **Step 6: Verify locally.** Parse the workflow as YAML, run `bash -n` on both scripts, run the `update.json` step in a scratch directory and compare it with `git show`.
- [ ] **Step 7: Commit** `ci: publish unstable builds as one release`, then the README and overview as `docs:`, then `AGENTS.md` separately (channels, `update.json`, a hotfix code stays below the code in `develop`).
- [ ] **Step 8: Ask the owner to approve the push.** Then check: one release tagged `unstable`, on the pushed commit, with 10 APKs, their 10 signatures, the key and `update.json`; "Latest" still points to `1.0.1`. A second push replaces it.

### Task 7: Device checks and cleanup

- [ ] **Step 1: Read `adb devices`** and check on a device: `rc5` from GitHub updates to the `unstable` build; that build updates to the next one; "Not now" hides one build and not the next; the update runs through the working proxy.
- [ ] **Step 2: Check a store copy** with `adb install -i com.android.vending <apk>` and `adb install -i org.fdroid.fdroid <apk>`: no switch, the store row opens the store or shows the error, no notification. Uninstall the test copy only if it held no user data.
- [ ] **Step 3: Record the results** in the build overview, set the spec status to implemented, and commit. List what was not run under `Not run`.
- [ ] **Step 4: Ask the owner before deleting** the releases `1.0.2rc1`–`1.0.2rc4` from GitHub. Keep `rc5` until `1.0.2` is published.
