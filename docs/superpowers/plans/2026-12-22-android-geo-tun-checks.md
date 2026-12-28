# Android geo/TUN device checks — plan

> **For agentic workers:** steps use checkbox (`- [ ]`) syntax. Phases A and A2 need no app change and
> can run on the current debug build. Phases B–D need test builds made on throwaway branches.

**Goal:** answer on a real phone the questions the Linux bench left open. Does the current HEV default
beat Xray's built-in TUN on Android? Does HEV's jumbo mode work on a `VpnService` descriptor? Is a
Zeptun or xray-rust prototype worth building? And are routing decisions the same in every mode?

**Architecture:** the host runs `fmtarget.py`, a TCP source/sink and UDP echo target. The phone runs
`fmbench`, a static Go client, as the adb shell user, so its traffic enters the VPN like any app's.
`fmrun.py` on the host does five things:
- starts and stops the VPN through the quick-settings tile;
- confirms the TUN mode by reading the daemon's memory maps through `run-as`;
- runs the workloads and samples PSS, peak RSS and CPU of every app process;
- rejects any run whose bytes did not cross `tun`;
- writes one JSONL record per run, and summarises the records in the same shape as
  `deliver/measurements/summary.txt` and `pairs.txt`.

**Tech stack:** Python 3 stdlib (host), Go 1.27 (device client), adb.

**Tools:** `.tmp/geo-tun-research/android/`, run every command from there. Unit tests run with
`python3 -m unittest discover -s tests -v` (26 tests, they pass without a device).

**Spec:** `docs/superpowers/plans/2026-12-22-xray-geo-tun-research.md` (step 4 of «Как возобновить») and
`.tmp/geo-tun-research/research/notes/final_report_xray-geo-tun-7652f6.md`, section «Выбор для FrostMost
и проверка на Android».

## Global Constraints

- The app is the Play Store **debug** build of `pro.depworks.frostmost`. `run-as` must work, because
  mode detection reads `/proc/<pid>/maps` and `files/hev-socks5-tunnel.yaml`.
- Inside one series every variant uses the same geoip.dat and geosite.dat (record their SHA-256),
  the same MTU (1500, `AppConfig.VPN_MTU`), DNS, routing preset (Russia), server, transport and
  power mode.
- For the LAN target, «VPN bypass LAN» must be off, or the private-range target never enters `tun`.
  Restore the setting after the session.
- Core log level is `warning` for timed series and `info` only for `routecheck`. Logging every
  connection costs CPU.
- The phone runs on battery over wireless adb with the screen on. A run starts only below 38 °C
  battery temperature: `run` waits for it before every run (`--max-temp`, default 38, `0` turns the
  wait off) and stores the wait as `cooled_s`. The script records level, charge counter and
  temperature for every run.
- Results are labelled Android, device model, Android version and date. Never pool them with the
  Linux series.
- App code changes for test builds live only on `bench/*` branches and are never merged. Data stays
  in `.tmp/geo-tun-research/android/data/` until Task 9 moves it out.

## Review Focus

- **The shell user's traffic bypasses the VPN** (bypass LAN on, per-app allow-list mode, a ROM that
  exempts uid 2000). Expected: the run is rejected. Covered by `test_traffic_outside_tun_is_invalid`.
- **The HEV switch was not changed, or did not take effect before the restart.** Expected: the run is
  rejected and the operator is asked again. Covered by `test_wrong_switch_is_invalid`.
- **A bridge build that does not load its library**, so it silently runs built-in Xray. Expected:
  rejected. Covered by `test_required_library_separates_bridges`.
- **`cmd statusbar click-tile` missing on the ROM.** Expected: `--manual-start` still produces runs,
  without `startup_ms`. Covered by `test_manual_start_drops_startup_but_keeps_run`.
- **The Wi-Fi link is the bottleneck, so every variant shows the same MiB/s.** Expected: the link
  ceiling is measured with the VPN off (Task 3, step 2), and the comparison then rests on CPU s/GiB
  and memory. Not automatable, so it is a plan step.

---

### Task 1: Toolchain and preflight

**Files:** `client/main.go`, `fmrun.py`, `fmtarget.py` (all present).

- [ ] **Step 1: Unit tests on the host**

  Run: `python3 -m unittest discover -s tests -v`
  Expected: `Ran 26 tests ... OK`

- [ ] **Step 2: Build and push the client**

  ```bash
  (cd client && CGO_ENABLED=0 GOOS=linux GOARCH=arm64 go build -trimpath -o fmbench .)
  python3 fmrun.py --serial <serial> push
  ```
  Expected: `-rwxr-xr-x ... /data/local/tmp/fmbench`. Use `GOARCH=arm` for a 32-bit-only TV box.
  Read the serial from `adb devices` every session.

- [ ] **Step 3: Start the target on the LAN host** (a second terminal, same Wi-Fi as the phone)

  Run: `python3 fmtarget.py --port 17100`
  Expected: `fmtarget listening on 0.0.0.0:17100 tcp+udp`. Open TCP and UDP 17100 in the host firewall.

- [ ] **Step 4: Phone settings for phase A**

  Install the current debug APK and pick the test server. Set the routing preset to Russia, set VPN
  bypass LAN to off, keep the core log level at warning, and add the FrostMost tile to quick
  settings. Record the geo file hashes:
  `adb shell "run-as pro.depworks.frostmost sha256sum files/assets/geoip.dat files/assets/geosite.dat"`.
  If that path is empty, find the files with `run-as ... find files -name 'geo*.dat'`.

- [ ] **Step 5: Preflight**

  Run: `python3 fmrun.py --serial <serial> check --host <host-ip>`
  Expected: `check passed`, with `"first": {"ok": true, "startup_ms": ...}`, `"tun_moved"` > 0 and
  `"mode": {"hev_loaded": true, "jumbo": "default"}` on the default settings.

### Task 2: Routing correctness in both TUN modes (gate for every speed result)

**Files:** `probes.txt` (edit the commented LAN line to the host IP).

- [ ] **Step 1:** Set the core log level to info. With HEV on, run
  `python3 fmrun.py --serial <serial> routecheck --host <host-ip> --probes probes.txt --variant hev --out data/route-a.jsonl`.
  Expected: every line `ok`, exit code 0.
- [ ] **Step 2:** Switch HEV off and repeat with `--variant xray`. Expected: the same outbounds as
  step 1. Any difference between modes blocks the speed comparison until it is explained.
- [ ] **Step 3:** A `FAIL` on a category-ru name first gets a check of that name in the installed
  geosite.dat, then the probe or the finding is recorded. Both `udp ... 443 block` lines must
  pass, because QUIC tests depend on that rule.
- [ ] **Step 4:** Set the log level back to warning.

### Task 3: Phase A — HEV against built-in Xray, LAN target over Wi-Fi

- [ ] **Step 1: Series**

  Run: `python3 fmrun.py --serial <serial> run --host <host-ip> --variants variants-phase-a.json --series a1 --blocks 5 --out data/a1.jsonl`
  The script asks for each switch change: one at the start and one per block boundary, about 5 in
  all. Expected: 10 lines `valid=True`. A line `valid=False` with `expected hev=` is re-run once
  automatically.

- [ ] **Step 2: Link ceiling with the VPN off**

  ```bash
  adb -s <serial> shell am force-stop pro.depworks.frostmost
  for i in 1 2 3; do adb -s <serial> shell /data/local/tmp/fmbench -host <host-ip> -bytes 268435456 down; \
    adb -s <serial> shell /data/local/tmp/fmbench -host <host-ip> -bytes 268435456 up; done | tee data/a1-link.jsonl
  ```
  Expected: MiB/s at least as high as either variant. If both variants are within 10 % of the
  ceiling, record that throughput did not discriminate, and judge on CPU and memory.

- [ ] **Step 3: Energy series**

  The charge counter moves in coarse steps, so energy needs long transfers on battery:
  `run ... --series a1e --blocks 3 --bytes 1073741824 --par-flows 4 --par-bytes 268435456 --cool 0 --out data/a1e.jsonl`.
  Expected: `uah_per_gib` in the summary for every run. A run that was charging has no value.
  Use only `uah_per_gib` from a1e, and every other metric from a1.

- [ ] **Step 4: Summary**

  Run: `python3 fmrun.py summarize data/a1.jsonl data/a1e.jsonl | tee data/a1-summary.txt`
  Expected: `a1 hev n = 5`, `a1 xray n = 5`, and a `hev minus xray n = 5` block.

- [ ] **Step 5: Idle wakeups and drain**

  With the VPN on and messengers connected, let the phone sit untouched for 5 minutes, then count the context switches of
  the daemon over 60 s, twice per variant:

  ```bash
  A="adb -s <serial> shell run-as pro.depworks.frostmost"
  PID=$(adb -s <serial> shell pidof pro.depworks.frostmost:daemon)
  count() { $A sh -c "'cat /proc/$PID/task/*/status'" | awk '/ctxt_switches/{s+=$2} END{print s}'; }
  a=$(count); sleep 60; b=$(count); awk -v d=$((b - a)) 'BEGIN{print d / 60, "per second"}'
  ```
  Then compare the battery drain over one hour with the screen off, the same server and the same apps. A single hour is
  noisy, so take at least 3 per variant, in turns. Expected from Linux: about 4 per second more with HEV.

### Task 4: Phase A2 — real server path and mobile network

- [ ] **Step 1:** Run `python3 fmtarget.py --port 17100` on the test server and open the port there.
  Add `tcp <server-ip> 17100 proxy` to a copy of `probes.txt`, and confirm it with `routecheck`. A
  server in a geoip:ru range is routed direct, which makes the series useless for the proxy path.
- [ ] **Step 2:** Over Wi-Fi run `run --host <server-ip> --series a2 --blocks 5 --bytes 67108864 --par-flows 4,64 --par-bytes 2097152 --out data/a2.jsonl`.
- [ ] **Step 3:** Turn Wi-Fi off and repeat on the mobile network as series `a3`. Wireless adb
  needs Wi-Fi, so this one runs over USB with `--settle 10`. Every record then notes charging, so
  ignore battery numbers in a3. The smaller sizes keep the series under about 1.5 GiB of mobile data.

### Task 5: Lifecycle checks (manual, recorded with `sample`)

Each scenario starts with the VPN on and ends with
`python3 fmrun.py --serial <serial> sample --label "<scenario>" --out data/lifecycle.jsonl`, plus a short
`rr` probe: `adb shell /data/local/tmp/fmbench -host <host-ip> -count 20 rr`.

- [ ] Switch Wi-Fi to mobile and back during `fmbench -flows 64 -bytes 16777216 par`. Record failed
  flows and the time until `rr` succeeds again.
- [ ] Screen off for 10 minutes, then wake. `rr` must succeed within 5 s. Compare PSS with the value
  before sleep.
- [ ] Switch servers six times in the app, with a `sample` after each switch. PSS growth per switch
  must stay flat.
- [ ] Start another VPN app, so Android revokes FrostMost, then restart FrostMost. There must be no
  leftover `tun`, and `check` must pass.
- [ ] With IPv6 enabled in the app, run the IPv6 probe line in `routecheck`.
- [ ] Per-app exclusions: after a restart, `adb shell dumpsys connectivity | grep -i -A5 vpn` shows the
  VPN network's UID ranges. Every bypassed package's UID (`adb shell pm list packages -U <name>`) must
  be outside them, and the shell UID 2000 inside.
- [ ] QUIC: copy the Russia preset without the `Block udp443` rule into a custom routing set. In
  `routecheck`, `udp 1.1.1.1 443` must then be `proxy`. Run a short `udp` probe to the server target.
  Switch the preset back afterwards.

Run each scenario once in HEV mode and once in built-in mode.

### Task 6: Phase B — HEV with jumbo off (test build)

**Files:** on branch `bench/hev-nojumbo` from `develop`, modify
`FrostMost/app/src/main/java/pro/depworks/frostmost/service/TProxyService.kt`. Read
`FrostMost/app/src/main/java/pro/depworks/frostmost/service/AGENTS.md` first.

- [ ] **Step 1:** In `buildConfig()` add `appendLine("  offload:")` and `appendLine("    jumbo: false")`
  right after the `mtu` line. The key is `tunnel.offload.jumbo`, the same structure that
  `RootProxyManager` already writes for LAN sharing.
- [ ] **Step 2:** Build both APKs with the same debug key: `./gradlew :app:assemblePlaystoreDebug`
  on `develop` and on the bench branch. Check the file timestamps, take the names from
  `output-metadata.json`, and copy them to `apks/base.apk` and `apks/hev-nojumbo.apk`.
- [ ] **Step 3:** Create `variants-phase-b.json`:

  ```json
  [
    {"name": "hev", "hev": true, "jumbo": "default", "apk": "apks/base.apk"},
    {"name": "hev-nojumbo", "hev": true, "jumbo": "false", "apk": "apks/hev-nojumbo.apk"},
    {"name": "xray", "hev": false, "apk": "apks/base.apk"}
  ]
  ```

  Run: `python3 fmrun.py --serial <serial> run --host <host-ip> --variants variants-phase-b.json --series b1 --blocks 5 --out data/b1.jsonl`
  Expected: `adb install -r` before each APK change, and 15 valid runs. A run with jumbo off reports
  `"jumbo": "false"` in `raw.mode`.

### Task 7: Phase C — Zeptun prototype

Zeptun is the first candidate to replace HEV: on Linux it does not wake up with silent sessions (HEV: 4 times a second)
and costs less CPU per GiB. The prototype can be written without a phone. Whether it ships is decided by Task 9.

**Status: planned for release 1.3, moved there from 1.2 by the owner on 28 December 2026. Nothing is written yet.** Before step 1:

1. Start from a commit that contains `0a1f3ac1` (branch `feat/session-readiness` until it is merged): the prototype
   relies on `Tun2SocksControl.isTun2SocksRunning()` and on the order of a stop from there.
2. Look at the releases of [Zeptun](https://github.com/Noisemux/zeptun) and HEV since then. A newer Zeptun may already
   report its state (step 2), and a newer HEV may no longer wake up with silent sessions. Repeat the idle comparison with
   `.tmp/geo-tun-research/deliver/measurements/idle.py`; its README says how.
3. Steps 1–5 need no phone. Step 6 and the decision do.

The branch is `bench/zeptun`, Zeptun is pinned to `v1.1.3` or to the release chosen above. HEV stays the default and the
fallback.

- [ ] **Step 1: Library.** Build `libzeptun.so` and `libzeptun-jni.so` from the tag for the four ABIs, or take the release
  files and record their SHA-256. Record the size added to the APK.
- [ ] **Step 2: State of the engine.** The JNI of 1.1.3 cannot say whether the engine runs: `nativeStart` returns once the
  thread exists, the result of `zeptun_run` is dropped, and there is no query. `Tun2SocksControl.isTun2SocksRunning()`
  needs that answer, so patch the JNI to keep the result, and offer the patch to the project.
- [ ] **Step 3: Ownership of the descriptor.** Read `zeptun_destroy` and settle whether the library closes the descriptor.
  The JNI neither duplicates nor closes it, and `CoreVpnService` closes its own. `nativeStop` joins the thread.
- [ ] **Step 4: Adapter.** Implement `Tun2SocksControl` next to `TProxyService`: the same SOCKS5 port and credentials, MTU,
  IPv6 and idle timeouts as `buildConfig()` there. Upstream is loopback, so check that `protect()` is harmless for it.
- [ ] **Step 5: Host check.** Start, stop, stop during the start, a second start, a wrong SOCKS5 port, UDP and DNS, IPv6.
- [ ] **Step 6: Phone.** Run it as the variant
  `{"name": "zeptun", "hev": false, "requires_library": "libzeptun-jni.so", "apk": "apks/zeptun.apk"}`
  against `hev` and `xray` with the commands of Task 6, then Task 3 step 5 and all of Task 5.

### Task 8: Phase D — xray-rust core (only on a memory complaint)

A separate plan, because it replaces `libgojni.so` and every transport. First confirm that the
subscriptions' VLESS, REALITY and XHTTP settings are supported. For this tool it is a variant with
`requires_library` set to the Rust core's `.so`. Judge it mainly on `idle_pss_mib`,
`peak_hwm_mib`, the `sample` growth across six server switches, and `par_256_failed`.

### Task 9: Decision and write-up

Decision rules, fixed before the data. Every comparison uses one series and blocks paired in
`pairs`, with at least 5 blocks.

- **Built-in Xray replaces HEV as the default** only if all of these hold:
  - routing in Task 2 is identical;
  - `cpu_s_per_gib` is lower in at least 4 of 5 blocks;
  - the median `down_mibps` and `up_mibps` are no more than 5 % lower;
  - the median `after_pss_mib` is no more than 2 MiB higher;
  - the median `uah_per_gib` from a1e is no higher;
  - no Task 5 scenario fails in built-in mode only.
- **Jumbo matters on Android** if `hev minus hev-nojumbo` `down_mibps` is positive in at least 4 of 5
  blocks and its median exceeds 10 % of hev's median. Otherwise the Linux download lead of the
  bridges does not carry over, and Zeptun has to win on upload or on idle drain.
- **Zeptun replaces HEV** if it gains in at least one way: the median `up_mibps` beats hev in at least 4 of 5 blocks, or
  the hourly drain with the screen off is lower in every pair. It must not lose in any other: no more than 5 % of
  `down_mibps`, no higher `udp_p95_us`, `cpu_s_per_gib` or `par_*_failed`, identical routing in Task 2, no failure in
  Task 5. (Changed on 25 December 2026, before any Android data: idle drain was not a criterion.)

- [ ] Copy `data/` to `.tmp/geo-tun-research/deliver/measurements/android/` with the summaries and
  the device details (`raw.device` of any record). Add SHA256SUMS.
- [ ] Update the report section «Выбор для FrostMost и проверка на Android» with the measured rows.
  Label the device and Android version, and keep the Linux rows separate.
- [ ] Update the handoff note `docs/superpowers/plans/2026-12-22-xray-geo-tun-research.md`. Record
  device checks actually performed in `docs/superpowers/specs/2026-12-08-current-build.md` only if a
  default changes.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `tun counters moved ... bypassed the tunnel` | bypass LAN on, or the shell user excluded | Set VPN bypass LAN off; check per-app mode is bypass, not allow-list |
| `vpn did not answer after start` | tile not added, `click-tile` unsupported, VPN permission not granted | Open the app once and grant VPN; `cmd statusbar add-tile`; else `--manual-start` |
| `process maps unreadable` | release build, `run-as` refused | Install the debug build |
| `expected hev=...` on every run | switch changed but the app was not restarted | The script force-stops before every start; check the switch really saved |
| `no routing lines in GoLog` | log level warning | Set core log level to info for `routecheck` |
| `adb install` fails with signature mismatch | APKs built on different machines | Build both APKs with the same debug keystore |
| Only USB adb works | Wi-Fi off for the mobile series | Run a3 over USB, battery numbers excluded |
