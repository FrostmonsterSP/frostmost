# FrostMost agent guide

## Scope and precedence

This file applies to the entire repository. Read the applicable scoped guide before editing any
listed path, including when the agent starts at the repository root:

- Read `FrostMost/app/src/main/java/pro/depworks/frostmost/service/AGENTS.md` for
  `FrostMost/app/src/main/java/pro/depworks/frostmost/service/`,
  `FrostMost/app/src/test/java/pro/depworks/frostmost/service/`, and these paths under
  `FrostMost/app/src/main/java/pro/depworks/frostmost/`: `core/CoreServiceManager.kt`,
  `core/LauncherManager.kt`, `root/`, `contracts/ServiceControl.kt`,
  `contracts/Tun2SocksControl.kt`, `handler/NotificationManager.kt`,
  `helper/MessageHelper.kt`, and `helper/NotificationHelper.kt`.
- Read `FrostMost/app/src/main/java/pro/depworks/frostmost/ui/AGENTS.md` for
  `FrostMost/app/src/main/java/pro/depworks/frostmost/ui/` and
  `FrostMost/app/src/test/java/pro/depworks/frostmost/ui/`.

Follow both guides in scoped paths. A scoped rule overrides a root rule only when they require
incompatible actions; every other root rule remains active.

## Requirement language

- `must`, `must not`, `only`, and `never` are mandatory. Only the current user request or linked
  acceptance criteria can state an exception; agent inference cannot.
- `Task scope` is the named files and behavior plus dependency, test, or build edits that a
  compiler or required validation proves necessary. Every other change is outside scope.
- `Changed behavior` includes direct and downstream build-time or runtime effects through callers,
  consumers, storage, IPC, and resources.
- `Supported` versions, ABIs, distributions, and locales are exactly those declared by
  `FrostMost/app/build.gradle.kts` and `.github/workflows/build.yml` inputs.
- A behavior is `verified` only when its named check passed on branch HEAD. Otherwise list the
  exact unrun check and blocker, and do not call the behavior verified.

## Existing code is not a compliance baseline

- These guides define the target state; they do not claim that this checkout, an older commit, or
  another worktree complies. Existing code shows current behavior and is not permission to repeat
  a pattern.
- A `touched declaration` is any function, property, class, composable, resource entry, manifest
  element, or Gradle block containing an added or removed line. Inspect it and every caller or
  consumer whose contract changes against all applicable rules before editing.
- Every new declaration and changed behavior must comply. Inspect a helper or pattern before
  reusing it. Tests prove only their assertions; names, green builds, and prior approval prove
  nothing else.
- Do not repair unrelated violations. Fix a violation left on a task-changed execution path in the
  same branch; if that would change behavior outside scope, request approval first. Report any
  remaining violation that blocks required validation.

## Agent-guide ownership

- `AGENTS.md` files are the only rule source. `CLAUDE.md`, `GEMINI.md`, and
  `.github/copilot-instructions.md` are routing shims and must only load or point to applicable
  `AGENTS.md` files.
- FrostMost owns these guides. They have no upstream baseline: never synchronize them with,
  compare them against, or restore them from v2rayNG.
- A change that moves a path, an owner, a build step, or a contract a guide names must update that
  guide in the same branch. Commit instruction changes separately from code changes.
- The worktree holds untracked material (`.tmp/`, research drafts). Stage task paths explicitly;
  never use `git add .`, `git add -A`, or `git commit -a`.

## Cloud storage

- Never publish to claude.ai artifacts or Claude Docs. Keep reports, review briefs, plans, and
  other write-ups in the chat or in repository files. The owner does not want work stored in cloud
  services beyond what the task requires.

## Relationship to v2rayNG

FrostMost began as a fork of [v2rayNG](https://github.com/2dust/v2rayNG) and is becoming a
standalone client; the target is `docs/superpowers/specs/2026-12-08-standalone-frostmost-design.md`.
v2rayNG is a source of code, not a dependency.

- Never merge, rebase onto, or routinely cherry-pick upstream. Never add a build, CI, or runtime
  step that depends on the v2rayNG repository, its releases, its servers, or its lists.
- Port v2rayNG code only when a task needs it: take only the code required, move it into its
  FrostMost owner and package, keep the GPL-3.0 license and copyright notices, and name the
  upstream commit and path in the commit body.
- The `upstream` remote and the `upstream-mirror` branch, where present, are read-only references
  for comparison and porting. Never push to them.
- Inherited code is FrostMost code. Once touched, it follows these guides; coming from upstream is
  not a reason to keep a behavior or a pattern.
- Remove the remaining upstream ties through
  `docs/superpowers/plans/2026-12-22-frostmost-legacy.md`, not ad hoc. Root mode stays: do not
  remove it as an upstream tie. Replacing the `AndroidLibXrayLite` submodule with a FrostMost-owned
  core integration is a separate decision.

## Project boundaries

- The Android project is under `FrostMost/` and uses Kotlin, Gradle Kotlin DSL, Compose, Material 3,
  coroutines, and AndroidX lifecycle. Read dependency versions from
  `FrostMost/gradle/libs.versions.toml`, SDK levels from `FrostMost/app/build.gradle.kts`, and CI tools
  from `.github/workflows/build.yml`; never copy those numbers into a guide.
- `FrostMostApplication` initializes MMKV, app locales, WorkManager, defaults, and theme state. Persist
  application data through `MmkvManager`, `SubscriptionStore` or `SettingsManager`; do not create
  `SharedPreferences` or another path for data they own.
- `core/` owns native configuration and lifecycle, `handler/` data and application operations,
  `service/` Android services, and `ui/` Compose activities, components, and ViewModels. Put new
  code in its owner unless a scoped guide names a narrower owner.
- Shared lifecycle and configuration code must retain VPN, proxy-only, and root-mode branches.
  Change one mode only when task scope names it; gate the change and preserve the other modes.
- `AndroidLibXrayLite` is native-core source. `FrostMost/app/libs/libv2ray.aar` and the HEV libraries
  are generated inputs; do not modify or commit them unless task scope upgrades a native dependency.
  Such a PR must identify the source revision and verify every app-declared ABI.

## Build and validation

Before building a clean checkout, initialize submodules recursively and reproduce the HEV and AAR
steps in `.github/workflows/build.yml`. The AAR revision must match the `AndroidLibXrayLite` gitlink
from `git ls-tree HEAD AndroidLibXrayLite`. Take build-tool versions from that workflow and
`FrostMost/gradle/libs.versions.toml`.

Run Gradle from `FrostMost/`, using `gradlew.bat` in Windows PowerShell or `./gradlew` on POSIX. Use
the Play Store debug variant unless task scope names another distribution.

Apply every matching validation rule:

- Documentation only: run `git diff --check`; no Gradle task is required.
- Kotlin/Java production code: run the test class that asserts each changed behavior, then
  `:app:testPlaystoreDebugUnitTest` and `:app:compilePlaystoreDebugKotlin`.
- Resources, manifest, Gradle, dependencies, or native packaging: run
  `:app:assemblePlaystoreDebug`.
- F-Droid only: replace `Playstore` with `Fdroid`. Run both variants when shared code branches on a
  flavor, `BuildConfig.DISTRIBUTION`, or a flavor-specific resource or dependency.
- Android service lifecycle, framework callback, native interaction, permission, accessibility,
  focus, or state restoration: also run an emulator or physical-device check.

Add or update JUnit tests under `FrostMost/app/src/test/java/` for changed deterministic logic. Report
an unavailable required check under the exact label `Not run`, with its command or scenario and
reason. A compile or assembled APK does not verify runtime behavior.

There is no enforced Kotlin formatter. Preserve local indentation and import order. Do not change
whitespace outside touched declarations or reorder imports except as the diff requires.

## Repository-wide coding rules

- Keep the diff inside task scope; exclude unrelated refactors, upgrades, generated files,
  translation cleanup, renames, and formatting-only changes.
- Use server GUIDs and group IDs for persistence, asynchronous work, and UI state. Never use a
  list index, adapter position, or paging position as server or group identity.
- Run disk, network, package-manager, native, bitmap, and CPU-intensive work off the main thread.
  Own each asynchronous operation with a named lifecycle or ViewModel scope and cancel it when the
  owner ends or newer work supersedes it.
- Put all visible and accessibility text in Android resources. Update every locale in
  `androidResources.localeFilters` for each changed key, preserving placeholders, plurals, and
  formatting tags.
- Never rename or delete a persisted, serialized, routing, import, or export field without a
  backward-compatible migration and a regression test reading the preceding released format.
  Multi-record writes must complete together or restore/remove partial writes on every failure.
- Log recoverable failures through `LogUtil`, including operation, mode/component, non-secret
  stable ID when available, and exception. Never log credentials, full proxy URLs, private keys,
  or exported configurations.
- Before adding a constant, helper, manager, repository, or state holder, search its owner. Extend
  an owner that controls the same data or lifecycle. Create a new abstraction only for different
  ownership or lifetime, and state that distinction in code or the PR.
- A platform workaround needs a comment naming its Android/API or vendor boundary, prevented
  failure, and exact removal condition.

## Deprecated, experimental, and version-gated APIs

- Introduce a deprecated API only for a supported-version fallback lacking the replacement, a
  required deprecated callback/interface member, or a documented platform/vendor defect that
  blocks acceptance criteria. The defect requires a test or linked upstream issue.
- Isolate each permitted deprecated call in one compatibility function or adapter. Comment the
  reason and an exact removal trigger. Use the stable API wherever available.
- Scope `@Suppress("DEPRECATION")` or `@SuppressLint("<IssueId>")` to the containing expression or function.
  Class scope is allowed only when every member implements the same required deprecated interface;
  file, package, and module scope is forbidden. Never suppress permission, background-execution,
  lifecycle, or security requirements.
- Guard every API above `minSdk` by SDK or extension version in the same function, or use
  `@RequiresApi` only when every entry point is guarded. Mark reusable guards
  `@ChecksSdkIntAtLeast`. Lower versions must use an
  existing API, return explicit unsupported status, or hide/disable the feature; never crash or
  report false success.
- Add or expand an experimental API only when no stable API meets named acceptance criteria, its
  dependency is pinned in `libs.versions.toml`, a project-owned stable interface contains it and
  excludes it from persisted data, IPC payloads, and public shared contracts, a regression test
  covers it, and a comment names the opt-in marker and exact reevaluation condition.
- Put `@OptIn` on the direct function/property, or on a class only when multiple members need it.
  File and module opt-ins are forbidden. Existing experimental use outside scope does not permit a
  new call site.
- A preview/canary SDK or alpha dependency is allowed in production only when the request or linked
  issue requires it. Keep a stable path for supported non-preview devices, gate by runtime API or
  feature availability, and test both paths. After an API guard, opt-in, or lint suppression, run
  `:app:lintPlaystoreDebug` and also `:app:lintFdroidDebug` when behavior differs by distribution.

## Commit format

Every commit message must contain two parts:

1. **Short description of changes** — a header in the format `<type>: <gist>` in the imperative mood,
   e.g. `docs: clarify NED routing snapshot`. The body is 1–2 sentences about what was changed and why.
2. **Historical record of changes made** — a `## Changes` section listing affected paths and what was
   done with each (added / modified / deleted / renamed).

Example:

```
docs: clarify NED routing snapshot
Update the NED routing section of the migration baseline to reflect the
reconciled decision from D-SEC26 (session TTL/revoke).
## Changes
- docs/migration/3x-ui-mapping.md — clarified the correspondence between old and new routing rules for NED nodes.
- docs/decisions/2026-12-09-open-decisions.md — added a link to the updated routing section.
## Verification
- gofmt -l . — empty
- go vet ./... — clean
- go test ./... — all packages passed
```

Commit types: `feat`, `fix`, `docs`, `chore`, `refactor`, `test`, `build`, `ci`, `perf`, `security`. Pull requests must identify affected nodes, explain the changes, list validation performed, and reference an issue if one exists.

# FrostMost notes

Nothing here overrides the rules above. These notes record how the development worktree is set up
and what FrostMost has already changed. The build section describes the development machine.

## Build in this worktree

`$HOME/.gradle` is mounted read-only here, so the wrapper fails while unpacking its distribution
lock, and `/tmp` does not survive between commands. Build with a Gradle home inside the worktree:

```sh
cd FrostMost
JAVA_HOME=<JDK 21> ANDROID_HOME=<Android SDK> \
GRADLE_USER_HOME=/home/frostmonster/Projects/Personal/v2rayNG/.tmp/gradle-home \
./gradlew :app:testPlaystoreDebugUnitTest --offline
```

`java` is not on `PATH`. JDK 21 is `/home/frostmonster/claude-general-sessions/.dsh-tmp/jdk21`; the
`build-env.sh` next to it still names `/usr/lib/jvm/java-17-openjdk`, which does not exist here.

The former `fork-toolchain` directory no longer exists. `FrostMost/local.properties` is untracked and its
`sdk.dir` overrides `ANDROID_HOME`, so a stale path there fails the build.

The machine is short of memory. Run only the test classes of the change, in one fork, and stop the Gradle and Kotlin daemons
you started when the run ends. The whole suite and lint run on GitHub; until they pass, list them as `Not run`.

`.tmp/` holds that cache and the screenshots of device runs. It is not tracked; leave it out of
commits and delete it only when no device check needs it.

## Fork design references

- `docs/superpowers/specs/2026-11-07-friendly-fork-ui-design.md` and `2026-11-07-friendly-fork-ui-mockup.html` — the first design
  and its mockup. They are history: the look and the texts have changed since, and the two maps below are what holds.
- `docs/superpowers/specs/2026-11-08-fork-ui-design-map.md` — what the screen actually is: colors, scales, blocks and states,
  taken from the code. Update it with the same diff whenever a change moves a size, a color, or a block. It describes only the
  present: replace what changed instead of adding a dated section, git keeps the history.
- `docs/superpowers/specs/2026-12-22-frostmost-screen-map.md` — which screens and windows exist, what is on them and how they
  lead to each other. Update it with the same diff whenever an item, a window or a transition changes.
- `docs/superpowers/specs/2026-12-08-current-build.md` — implemented behavior and outstanding device
  checks. The standalone-client design and execution plan are proposals.

Only Russian and English are supported locales (`localeFilters`). New or changed visible text needs
`values/strings.xml` and `values-ru/strings.xml`. The other translation folders are inherited and not
shipped; leave them alone, since removing them is a separate decision. One exception: a `plurals` deleted from
`values` must be deleted from those folders too, or lint fails on GitHub (`MissingDefaultResource`).

## The FrostMost design system (ui/compose/Frost*.kt)

The interface was rebuilt from scratch; the previous components (`HomeTile`, `OnBackgroundColors`,
`homeNeutralSurface`, `warnColors`, the servers bottom sheet) are **deleted**. Do not reintroduce
them, and do not write a new clickable-plus-background combination by hand.

- `FrostSurface.kt` — `FrostSurfaceColors(container, content)` and `FrostSurface`. The background and
  its foreground are created together and pushed down through `LocalContentColor`, which is why text
  can no longer end up black-on-black. Every coloured block goes through this.
  A container whose colour is animated is passed as `containerAt`, never read in the composition: there it builds the
  whole block again on every frame (`HomeRecompositionTest`).
- `FrostTypography.kt` — Manrope (OFL, Cyrillic verified in the packaged APK), an 8-step scale.
  Do not set font sizes ad hoc; use `MaterialTheme.typography`.
- `FrostShapes.kt` / `FrostSpacing.kt` — closed scales for radii, elevation and spacing. Every gap and
  corner comes from here.
- `FrostComponents.kt` — buttons and chips. `FrostStructure.kt` — `FrostSectionTitle`, `FrostSaveBar`
  (the pinned Save of every editor) and `FrostEmptyNote`. `SettingsItem.kt` — settings rows and
  `FrostSwitch`, the one switch of the app. `FrostSearchField.kt` — the one search field (servers, settings).
  `FrostChoiceModal` can draw a preview per option (`optionPicture`).
- `FrostList.kt` — `FrostListGroup` and `FrostListItem`, the one list of the app: settings, choices, commands
  and servers are Material's `SegmentedListItem` through it. A row that only commands, chooses or switches must be a
  `FrostListItem`; `FrostCardGroup` holds free content (forms, texts), not rows. A lazy list uses `frostListPlate`.
- `FrostModal.kt` — the one window. On a phone it is Material's bottom sheet, closed by a swipe; a window with a text
  field (`hasTextField`), a confirmation and every window from 600 dp are a `Dialog`. The experimental `ModalBottomSheet`
  stays inside the private `FrostSheet`. `hasTextField` must not change while the window is open: the window would be
  replaced and the keyboard would close. Commands in a window are `FrostModalItem` rows. The one exception is the menu of a
  narrow window (`HomeMenu.kt`, `branded`): the colour of the page and the chosen picture at its foot fill it, and it has large
  type with no cards, lines or handle. Do not bring a list back into it. `LocalFrostOpenWindows` counts the open windows; only
  a window nobody asked for reads it.
- `FrostWindowColors.kt` / `FrostWindowHead.kt` — the colours and the head of every window and of the open rail. Everything that
  opens looks like the home page behind it: the light or dark page of the theme, where only the marks are of the accent
  (`frostNeutralWindowColors`), or the accent itself while that page is filled with it (`homeWindowScheme`). The home screen
  provides them in `LocalFrostWindowColors`, and `SectionPage` those of a screen behind it. A window asks for theme roles only.
- `ui/main/SectionPage.kt` — every screen behind the home one, by the same rule and following the connection while it is open. In
  the accent, a screen about one subscription (`FrostNavigator.group`) takes its own, any other the one of the app. An activity
  opened from outside the app does not know the connection and keeps the page of the theme. A screen asks for theme roles only:
  a colour made for a grey page is unreadable on the accent, and no red is readable there at all.
- `FrostHead.kt` and `AppTopBar` — the large title that folds into the bar. The page listens to the scroll, so a screen does
  nothing for it. Only the shown one of its two texts may be a semantic node.
- `FrostBackdrop.kt` / `main/scene/SceneBackdrop.kt` — the picture chosen in "Appearance" as a quiet drawing behind heads and at the
  foot of the menu; nothing for "no picture". Do not draw another decoration there. On the accent no part may be lighter
  than `BACKDROP_HEAD_LIGHT` and `BACKDROP_FOOT_LIGHT`, on a neutral page none may take more of the accent than `NEUTRAL_SHARE`,
  or the text over it fails the contrast (`SectionPageTest`).
- Nothing separates the rows of a list, and no bar has a line or a plate of its own: the owner wants no stripes.
- `material3` is pinned apart from the Compose BOM in `libs.versions.toml`, because the BOM's version has no
  `SegmentedListItem`. The comment there names when to drop the pin.
- `FrostTextField` in `FormFields.kt` is the one labelled text field. Do not go back to a filled
  `OutlinedTextField`: its label cuts a gap that shows the page colour, and a two-line label covers
  the value. A button that acts on the text of a field is its `action` (`FrostFieldAction`), on the same line; never put it
  under the field.
- `Icon` tints with `LocalContentColor` unless told otherwise, so a white vector outside a
  `FrostSurface` comes out in the page's `onBackground`.
- Theme wiring lives in `Theme.kt` (`FrostTypography`, `FrostShapesForComposition`, `LocalStatusColors`).
- Dynamic colour is on by default and gives `surface` and `background` one tone.
  `ColorScheme.withCardStep` restores the step; without it every card disappears into the page.
- `ColourSchemeTest` asserts the contrast thresholds. A colour that fails it is not a fix.

## Home screen state that is easy to break

- A subscription's identity is its group id and a server's is its GUID. A card stores an index into
  the accent palette (`HomeCard.accent`), never a colour: the palette is chosen per theme by
  `accentColor(accent, dark)`, so a stored index survives a palette change.
- White on an accent must stay at 4.5:1 or better, including over `HOME_ON_ACCENT_OVERLAY`. Both
  palettes are checked by `HomeModelsTest` and `ColourSchemeTest`.
- A status label never sits directly on a saturated accent: it travels in a chip with its own
  background (measured 1.08–1.29:1 otherwise, at every hue).
- The menu button carries only the menu glyph, in the top bar and in the rail; the brand mark lives in the picture and in the
  head of the open menu.
  It opens the compact menu or expands the wide rail. Both have the same items (`railScreens` is made of the destinations of
  the menu): the closed rail shows every screen, the open one adds the two commands of the menu after them. The rail has no VPN
  control, and no item may change its place in a section or when the rail opens (`FrostRailHostTest`). The settings page does not
  list what the menu has: "Appearance" is a screen of its own, and only the search of the settings still finds its rows. Neither repeats what the page has a button for: the name in the
  card leads to the subscriptions, "Rules" to an own rule and the routing settings (the asset files are a row there),
  "Apps" to the list of apps. Rules and Apps open windows. There is no Servers row: the
  second line of the card's panel opens the servers window or does what it says (cancel, choose another server,
  explain the failure). The subscription name opens the list of subscriptions. The rest of the card, the power glyph
  included, toggles the VPN. So does a tap on the picture; a long press on it opens the servers window in every state
  (`homePictureControl`). Its spoken name must differ from the one of the card's line, which has another action.
- `HomeStatus` has ten values, decided in one place (`HomeSwitchModel`, `HomeModels`). "Connected" means that the
  server has answered: a running core alone is `CHECKING`, and no answer is `UNREACHABLE`. Do not map
  "the service started" to "connected".
- An error is shown inside the thing it is about (the panel, a caption, "Update"), never as a strip, a bar or a
  new row. The card has one height in every state: each text it can show is measured and the tallest one holds the
  place. A new state or text must join that measurement.
- The accent fills the home page only in `CONNECTED`.
- Every window has the same page: the top bar over the full width, the picture, and
  one column up to 720 dp with the rows, the card and its actions. `homeBlocksAtBottom` picks only the place of that
  column. When it does not fit a wide window together with `HOME_PICTURE_ROOM` for the picture (`homeBesideCard`), the card with
  its actions takes the right half and the picture with the rows the left one, under the same top bar; both end on one line. A
  television keeps the column, a phone on its side has the halves (`HomePageLayoutTest`). The measured height decides, not the
  device and not whether a picture is chosen: do not add an arrangement for one kind of device.
- "Rules" and "Apps" are two compact buttons in one row in every window, each with its value under the name.
- No label of this page is cut. A block measures its text with `HomeTextFit` and drops or moves its least important
  part; a new label must do the same. Only a subscription or server name too long for two lines may end in an ellipsis.
- The picture (`ui/main/scene/`) is shown wherever 40 dp are free and is the first of the blocks to give way. A scene gets only
  `SceneTarget`, a size and colours, and knows nothing of subscriptions or the service. It allocates nothing per frame,
  and endless animation runs only in the waiting states; the one exception is the slow light of the logo button (`LogoScene`),
  which stands in the place of the picture for "no picture" and works as it does. A logo is drawn as a path (`SceneMark`), never through a
  `Painter`: that one keeps a bitmap in the small units of the scene, and the canvas enlarges it into a blur. An unknown stored scene reads as the default one.
- The navigation stack, the search text and the shown group must survive rotation; keys are domain ids
  (group id, server GUID), never list positions.
- A phone held upright keeps the rows, the card and its actions at the bottom edge; every other window
  centres them together with the picture. The page never scrolls, in any window. What gives way, in order: the
  picture, the gaps, the blocks move beside the card (`homeBesideCard`), then the steps of
  `HomeFit` (the second line of the values of "Rules" and "Apps", the label of "Configure", the large figure, the labels
  of three actions; one or two keep theirs, which take no height), and last the
  whole page is drawn smaller (`homeShrink`). A new block must fit through these steps; do not add a scroll.
- "Add" on this page, in its window and on the first run shows its name only where `homeAddIsLabelled` allows it (the width
  divided by the font scale is 720 dp or more), otherwise an icon with a spoken name. Read `LocalHomeAddLabelled`; do not
  decide it anew in a component.
- Gaps shrink in a low window through `homeGap`; a new block on this page must use it.
- The provider's message is never on the page. The bell in the top bar is always there; it opens the shown
  subscription's message, or says there is none, and a dot marks a text nobody has opened (`readAnnounceHash`). The
  message is a window that comes out from under the top bar and lies over the page: nothing on the page, the picture
  first of all, may move or change its size for it (`HomeMessageWindowTest`). The
  card carries no control for it. An update that brings a new text posts one notification per subscription
  (`ProviderMessageNotice`) and tells the open screen to read the subscriptions again; the first download and an
  already read text are not notified.

## Group order and the card's rails (learned the hard way)

- The app has no groups for the user: there are subscriptions and "Manual". Everything the user adds goes to Manual
  (`isManualGroup`, `handler/ManualServers.kt`), whatever card is open. The servers of a subscription are selected, tested
  and shared, never edited, deleted or sorted: the next update would erase the change.
- The internal default group (`AppConfig.DEFAULT_SUBSCRIPTION_ID`, remarks `"Default"`) is the storage of Manual,
  not a group the user added, and must sort **last**. The rule lives in
  `handler/SubscriptionGroupOrder.kt` and is applied where a group is **added**
  (`SubscriptionStore.encodeSubscription`). Applying it only where the default group is *created* does not
  work: on a fresh install it is the only group, and the import that breaks the order happens later.
  Do not delete the group — `decodeAllServerList`, `OrphanProfileCleaner` and the server migration read
  it.
- The default group's stored remarks stay `"Default"`. Screens show a localized name through
  `subscriptionDisplayName` (`handler/SubscriptionGroupName.kt`); never write that name to storage. A
  name the user gave is kept.
- The expiry rail measures the subscription's own period, not a fixed window: the anchor is the 2nd of
  the current month (the 2nd of the previous one before the 2nd), and the share is
  `remaining / (expire - anchor)`. A fixed 30-day window pins the rail at 1.0 for every subscription
  longer than a month, which is all of them. The traffic rail and its number show what is **left**, like the
  expiry rail; an unlimited plan shows the used amount and an empty rail, because it has no denominator.
- **Both rails are drawn on every card**, `0f` when there is nothing to measure. Skipping a rail
  changed the card's height between subscriptions and read as a different widget.
- `MMKV` handles are static, so JVM suites that touch `MmkvManager` must share one stubbing of them —
  extend `MmkvStorageTestCase`, which installs the handles once. Two suites that each `reset` and
  re-stub the same mocks in `@BeforeEach` silently cancel each other, and the failure shows up as a
  different suite breaking depending on run order. A test that needs a storage that remembers what was written uses
  `InMemoryStorage.install()`, and only on Robolectric: in a JUnit 5 suite it takes the handles from every suite after it.

## Device checks in this worktree

Wireless adb devices can drop off between sessions; do not hardcode a serial — read `adb devices`
each time. The app under test is `pro.depworks.frostmost`; the
APK filename follows `versionName`. Find it in
`FrostMost/app/build/outputs/apk/playstore/debug/output-metadata.json`. `adb shell
pm clear` gives a true fresh install, and the stored index can be read without root through
`adb shell "run-as pro.depworks.frostmost cat files/mmkv/MAIN" | strings`.

`./gradlew :app:assemblePlaystoreDebug` can report success while leaving an older APK in place; check
the file's timestamp before installing it.

## Tests of the services

- `ServiceLifecycleTest` (every scenario in the three run modes) and `ServiceModeTest` run the real services on the JVM
  with Robolectric, which needs JUnit 4: extend `ServiceTestCase`, and use `org.junit.Test` only there. They do not
  replace the device checks of the service guide.
- `src/test/java/libv2ray/` and `go/` stand in for the core library in every unit test, and `src/test/bin/su` for `su`.
  A method the app starts to call on the core must be added to the stand-in, or the tests fail with
  `NoSuchMethodError`. The stand-in must never run the command it is given.
- Robolectric downloads its Android image to `~/.m2` on the first run, outside of Gradle and `--offline`.

## Tests of the interface

- `FrostListTest`, `FrostModalWindowTest`, `FrostFieldActionTest`, `HomeMessageWindowTest` and others run Compose on the JVM with Robolectric and JUnit 4:
  extend `ComposeTestCase`. `captureToImage` sees only one window; a dialog or a sheet is a window of its own.

## Current fork behavior and versioning

- Rules, the mode of the apps and their list belong to a subscription or to Manual (`GroupSettings`, one record each per
  group). Those of the selected server's group are in force; a change of another group must not restart the VPN. The common
  keys of 1.1.1 are only read, for a group without a record: never write or delete them. Create a subscription through
  `SettingsManager.createSubscription`, which gives it the preset Russia and the VPN for all apps.
- `GroupLists` loads both lists, over HTTPS only. The provider names them in `FrostMost-Routing-URL` and
  `FrostMost-Split-Apps-URL`; an address the user typed is never replaced. Every change of a list by the user sets `isProtected`,
  which keeps only automatic updates away. The address, "Update" and the protection are three separate things: saving an address
  loads nothing, "Update" loads a protected list too, and none of them changes another. There is no merge and no common setting on top.
- Traffic and expiry alerts are on by default only for a new install (`SettingsManager.ensureDefaultSettings`);
  an existing install keeps what it had. A setting of a screen is declared once, in
  `AppSettings`, with whether it restarts the core and whether “Reset settings” clears it; the reset, the first start
  and the restart read that list. Data (subscriptions, servers, rules, chosen apps) is never declared there.
- A failed reload after a network change is retried after 2 and 5 seconds; then the service stops fully and reports
  `MSG_STATE_LOST`. Start failures carry a `StartFailure` code, never the text of an exception.
- A start runs off the main thread (`CoreServiceManager.launchStart`), and a session is announced only when it carries
  traffic: in root mode after its rules. A switch outside the app asks `isTurnedOn()`, never `isRunning()`: a session
  that waits for a network is on, though its core is down.
- The local proxy has a random login and password, created by a new installation (`ensureDefaultSettings`) and never by an
  update. Read them through `SettingsManager.getProxyCredentials`; opening the proxy to the LAN requires them. HEV with a
  pair refuses an inbound without one, so every inbound HEV connects to must carry it, custom JSON included.
- The dynamic proxy port is chosen only where the daemon accepts a start (`CoreServiceManager.acceptStart`) and stored
  for all processes. Never keep it in memory or refresh it elsewhere: the running core would be on another port.
- New server subscriptions default to automatic updates every 120 minutes. An explicit user choice
  must survive save/load. A list of apps supplies exact Android package names, one per line. A rejected or empty
  response of either list must retain the former one. An applied list of apps enables bypass, and a running VPN of that
  group must get the change through a service restart.
- Deleting a server or a subscription asks first by default (`SettingsManager.confirmsRemoval`). A
  stored "off" must be kept.
- The latest release is `1.2.1` (code 791); `1.0.2` was never released. The next build in `develop` needs a code of 792 or
  higher and an `rc` name: `develop` does not publish a release name. A hotfix of an older version
  needs a code below the one in `develop`, or unstable builds are offered it.
- The updater reads one release per channel: GitHub's "Latest", and the release tagged `unstable` for unstable builds.
  It compares `commitTime` and `versionCode` of the release's `update.json` (`ReleaseManifest`) with
  `BuildConfig.COMMIT_TIME` and `BASE_VERSION_CODE`. Do not bring back a comparison of version names, and do not use
  `BuildConfig.VERSION_CODE` here: it carries the ABI offset. A failed request is an error, never "no update".
- The app looks for its update together with the automatic update of the subscription in use (`checkWithSubscription`); the
  daily task does it only when that subscription has none. `PREF_APP_UPDATE_AUTO` turns off both and the check of "Update".
- An app on the screen shows a found release in a window instead of the notification (`AppUpdateHost`): the check may run in
  another process, so it asks with the ordered `MSG_APP_UPDATE_FOUND` and notifies when no visible activity answers. The window
  comes under the top bar of any screen, after the open window and the keyboard are gone.
- "Not now" on an update offer lasts seven days (`AppUpdateReminder.storeRefusal`), then one more notification comes. It
  silences only automatic checks: "Update" on the card, in the menu and on the subscriptions screen forgets it (`checkAsked`).
  Do not make it permanent: a swiped notification would leave the user on the old version until the next release.
- Every update the user asks for on the home page goes through `HomeUpdateModel.updateSubscriptions`: the button of the card, the
  command of the menu and the pull of the page (`HomePullToUpdate`). What came of it is told once, by `updateNotice`, inside the
  app and never as a notification; an update found is told by its window alone. A message lets the touches through and must
  not cover the card. The pull is not a scroll: the page itself still never scrolls.
- A copy installed by Google Play or an F-Droid client (`InstallSourceResolver`) must not read GitHub; its store
  updates it.
- `gh` picks the v2rayNG repository in this checkout. Name ours in every call: `gh -R FrostmonsterSP/frostmost`.
- `CR.md` is the privacy policy the app opens from `master`. A change of what is stored, sent or requested must update both of
  its languages; the owner sets its effective date with the release.
- CI runs the unit tests and lint of both distributions (job `check`) next to the build; without either nothing is
  published.
- CI publishes every push to `master` as a stable release tagged with `versionName`, and every push to `develop`
  replaces the release tagged `unstable` and then deletes every other prerelease with its tag
  (`.github/scripts/publish-unstable.sh`; its test needs no network): never mark a release to keep as a prerelease. Both
  carry `update.json`; change its fields together with `ReleaseManifest`. Builds up to
  `1.0.2rc4` do not know the tag `unstable`: they are offered only a release whose tag equals its `versionName`. `rc5`
  was never published; `1.1` is the release that moves them on.
- The updater tries the local proxy before a direct connection, because the app is excluded from its own
  VPN; do not swap the order. `fork.releaseCertSha256` must match the release keystore. A debug build
  cannot be updated to a release: Android reports a package conflict.
- In a version a numeric `-N` is a release revision, not a pre-release. Commit
  changes before making a distributable APK: the commit time decides which build is newer.
  Do not mistake the revision for an Android `versionCode` increment.
- The current behavior is documented in `docs/superpowers/specs/2026-12-08-current-build.md`.
  Update that file when these contracts change and record device checks actually performed.

## Brand assets in the app

Five places draw the brand mark and they must all show one shape:
`docs/superpowers/specs/brand-kit-v2/icons/frostmost-symbol.svg` (the kit), the launcher
`mipmap-*/ic_launcher*.png`, `drawable/ic_brand_mark.xml` (the medallion of the home picture),
`drawable/ic_brand_mark_on_accent.xml` (the launcher shortcut icon) and
`drawable-*/ic_stat_name.png` (notification and quick-settings tile).

- `.tmp/logo/gen_logo.py` reads the two paths out of the kit's SVG and rewrites the two vector
  drawables and the five `ic_stat_name` bitmaps. Change the mark in the kit and re-run it; do not
  hand-edit those files. The script lives in `.tmp/` on purpose — it is a tool, not shipped code.
- `ic_stat_name` is the **monochrome** glyph: the status bar tints it, so only its alpha matters, and
  a coloured icon there turns into a white blob. It is 24 dp at every density.
- `ic_stat_proxy` / `ic_stat_direct` are the traffic glyphs the running VPN notification switches to
  once traffic passes `NOTIFICATION_ICON_THRESHOLD` (`NotificationManager.updateNotification`).
  They are FrostMost marks now, generated by `.tmp/logo/gen_traffic_icons.py`; do not hand-edit.
  The pair is distinguished by two different markers, because a single one does not work:
  `proxy` makes the peak an up-arrow, `direct` leaves the peak and cuts an 8-unit slot through
  the arch. Tried and rejected, by rendering at 24 px: an arrow or globe *beside* the mark
  (no room — the mark alone uses 18 of 24 dp), a badge disc in the corner (loses the mark), and
  distinguishing only the arch (made `proxy` pixel-identical to `ic_stat_name`, so proxy traffic
  and no traffic looked the same). All three glyphs share one ink bounding box, so the icon does
  not change size when it swaps.

## The TV banner and the store icon

Two more surfaces carry the brand mark. Both were still upstream's v2rayNG artwork (a black "V"
plus the old wordmark) inside the FrostMost package until they were replaced from the kit.

- `mipmap-xhdpi/ic_banner.png` (leanback banner, referenced by `android:banner` in the manifest)
  and `mipmap-xhdpi/ic_banner_foreground.png` (the same banner's adaptive layer) come from the
  kit's `frostmost-wordmark-horizontal.svg`. Regenerate with `.tmp/logo/gen_banner.py`; do not
  hand-edit the PNGs. The foreground layer must keep a transparent ground and carry the mark in
  `#3D57B2`, because `mipmap-anydpi-v26/ic_banner.xml` paints `@color/ic_banner_background`
  (`#FFFFFF`) behind it — a white mark there would vanish.
- `fastlane/metadata/android/en-US/images/icon.png` (store listing, 512×512) is rasterised
  straight from the kit's `frostmost-app-icon.svg`, which already carries the rounded-square
  ground and safe margins.

## Open work

- `1.2.1` is released. `1.2.x` follows: the fixes and the open device checks in the section on 1.2.x of
  `docs/superpowers/plans/2026-12-22-frostmost-legacy.md`. `1.3` starts after them.
- Changes of design, layout and UX are discussed with the owner first (`docs/roadmap.md`, "Дизайн, разметка и UX"). Do not
  start one before it has a release number there.
- The common interface style of 2026-12-26 (`2026-12-26-common-interface-style-design.md`) was checked on the JVM only.
  Its device checks are listed at the end of the current-build document.
- The changes of the 2026-12-15 design review were rendered on the JVM only. Their device checks are
  listed in section 7 of the design map.
- The home screen of 2026-12-25 (`2026-12-25-home-honest-states-design.md`) is implemented except provider branding
  (stage 7) and was checked on the JVM only. Its device checks are listed at the end of the current-build document.

- The interface changes of 1.2.1 (update window, halves, rail, colours by the connection) were checked on the JVM only. Their
  device checks are listed at the end of the current-build document.

The tasks in `docs/superpowers/plans/2026-11-08-post-rebuild-tasks.md` are implemented.

The UI rework landed in `friendly-fork-ui` commits before this note. The previous backlog
(`2026-11-08-ui-polish-backlog.md`) is closed by the rebuild (`2026-11-08-frostmost-rebuild-plan.md`).
Treat a spec under `docs/superpowers/specs/` whose header says "целевая" as a proposal, not as
implemented behavior.
