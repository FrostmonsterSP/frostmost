#!/usr/bin/env bash
# Tests of publish-unstable.sh against a stub `gh`: no network and no GitHub account needed.
set -euo pipefail

SCRIPT="$(cd "$(dirname "$0")" && pwd)/publish-unstable.sh"
ROOT=$(mktemp -d)
trap 'rm -rf "$ROOT"' EXIT
FAILED=0

mkdir -p "$ROOT/bin"
# Logs every call as one line; answers from the files of the current case.
cat > "$ROOT/bin/gh" <<'STUB'
#!/usr/bin/env bash
echo "$*" >> "$CASE/calls"
case "$*" in
  "api repos/o/r/releases/tags/unstable")
    [ -f "$CASE/release.json" ] && { cat "$CASE/release.json"; exit 0; }
    cat "$CASE/release.error" >&2
    exit 1 ;;
  "release download unstable "*) cat "$CASE/published.json" ;;
  "api --paginate repos/o/r/releases"*) cat "$CASE/drafts" ;;
  "api -X POST repos/o/r/releases "*) echo 42 ;;
  "release upload "*) [ ! -f "$CASE/upload-fails" ] ;;
esac
STUB
chmod +x "$ROOT/bin/gh"

# case NAME: a directory with one APK and a manifest of time 2000, and no release on GitHub.
new_case() {
  NAME=$1
  CASE="$ROOT/$NAME"
  mkdir -p "$CASE/files"
  : > "$CASE/calls"
  : > "$CASE/drafts"
  echo 'gh: Not Found (HTTP 404)' > "$CASE/release.error"
  echo '{"versionName":"1.0.2rc5+bbbbbbbb","versionCode":767,"commitTime":2000}' > "$CASE/files/update.json"
  touch "$CASE/files/frostmost_1.0.2rc5+bbbbbbbb_arm64-v8a.apk"
}

# published TIME: the release on GitHub carries a manifest of that time.
published() {
  echo '{"assets":[{"name":"update.json"}]}' > "$CASE/release.json"
  echo "{\"commitTime\":$1}" > "$CASE/published.json"
}

run() {
  STATUS=0
  CASE="$CASE" PATH="$ROOT/bin:$PATH" GH_TOKEN=x GITHUB_REPOSITORY=o/r \
    GITHUB_SHA=bbbbbbbb00000000000000000000000000000000 \
    bash "$SCRIPT" "$CASE/files" > "$CASE/out" 2>&1 || STATUS=$?
}

# The calls that change something, reduced to one word each.
writes() {
  sed -nE \
    -e 's/^api -X POST .*/draft/p' \
    -e 's/^release upload .*/upload/p' \
    -e 's/^release delete unstable .*--cleanup-tag.*/delete/p' \
    -e 's/^api -X DELETE .*/drop-draft/p' \
    -e 's/^api -X PATCH .*/publish/p' "$CASE/calls" | paste -sd' ' -
}

expect() { # STATUS WRITES
  if [ "$STATUS" = "$1" ] && [ "$(writes)" = "$2" ]; then
    echo "ok   $NAME"
  else
    echo "FAIL $NAME: exit $STATUS, writes '$(writes)'; expected exit $1, writes '$2'"
    sed 's/^/     /' "$CASE/out" "$CASE/calls"
    FAILED=1
  fi
}

new_case first-release; run; expect 0 "draft upload publish"
grep -q -- "-f tag_name=unstable " "$CASE/calls" && grep -q -- "-f target_commitish=bbbbbbbb0" "$CASE/calls" &&
  grep -q -- "-F prerelease=true" "$CASE/calls" && grep -q -- "-f make_latest=false" "$CASE/calls" &&
  grep -qF -- "FrostMost 1.0.2rc5+bbbbbbbb (unstable)" "$CASE/calls" ||
  { echo "FAIL $NAME: wrong release fields"; cat "$CASE/calls"; FAILED=1; }

new_case replaces-an-older-build; published 1999; run; expect 0 "draft upload delete publish"
new_case keeps-the-same-build; published 2000; run; expect 0 ""
new_case keeps-a-newer-build; published 2001; run; expect 0 ""
new_case replaces-a-release-without-manifest; echo '{"assets":[]}' > "$CASE/release.json"; run
expect 0 "draft upload delete publish"
new_case stops-when-github-fails; echo 'gh: Server Error (HTTP 500)' > "$CASE/release.error"; run; expect 1 ""
new_case stops-when-the-manifest-is-unreadable; published '"x"'; run; expect 1 ""
new_case keeps-the-release-when-the-upload-fails; published 1999; touch "$CASE/upload-fails"; run
expect 1 "draft upload"
new_case needs-an-apk; rm "$CASE"/files/*.apk; run; expect 1 ""
new_case needs-a-manifest; rm "$CASE/files/update.json"; run; expect 1 ""
new_case needs-a-complete-manifest; echo '{"versionName":"1.0.2"}' > "$CASE/files/update.json"; run; expect 1 ""
new_case removes-a-draft-of-a-failed-run; echo 7 > "$CASE/drafts"; run; expect 0 "drop-draft draft upload publish"
grep -q "api -X DELETE repos/o/r/releases/7" "$CASE/calls" || { echo "FAIL $NAME: wrong draft"; FAILED=1; }

exit "$FAILED"
