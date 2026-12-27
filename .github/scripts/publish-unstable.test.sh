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
  "api repos/o/r/commits/develop "*) cat "$CASE/head" ;;
  "api repos/o/r --jq .default_branch") echo master ;;
  "api repos/o/r/releases/tags/unstable")
    # After the deletion only a case that keeps the release still has it.
    if grep -q "^release delete" "$CASE/calls" && [ ! -f "$CASE/release-survives" ]; then
      echo 'gh: Not Found (HTTP 404)' >&2
      exit 1
    fi
    [ -f "$CASE/release.json" ] && { cat "$CASE/release.json"; exit 0; }
    cat "$CASE/release.error" >&2
    exit 1 ;;
  "release download unstable "*) cat "$CASE/published.json" ;;
  # The list of older builds goes through the script's own filter, the last argument.
  "api --paginate repos/o/r/releases"*prerelease*)
    [ ! -f "$CASE/list-fails" ] && jq -r "${!#}" "$CASE/releases.json" ;;
  "api --paginate repos/o/r/releases"*) cat "$CASE/drafts" ;;
  "api -X POST repos/o/r/releases "*) echo 42 ;;
  "release upload "*) [ ! -f "$CASE/upload-fails" ] ;;
  "release delete unstable "*) [ ! -f "$CASE/delete-fails" ] ;;
  "release delete "*) [ ! -f "$CASE/older-delete-fails" ] ;;
  "api -X PATCH "*)
    # Refuses as many publications as the case asks for.
    left=$(cat "$CASE/refusals")
    [ "$left" -eq 0 ] && exit 0
    echo $((left - 1)) > "$CASE/refusals"
    echo 'gh: Resource not accessible by integration (HTTP 403)' >&2
    exit 1 ;;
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
  echo '[]' > "$CASE/releases.json"
  echo 0 > "$CASE/refusals"
  echo bbbbbbbb00000000000000000000000000000000 > "$CASE/head"
  echo 'gh: Not Found (HTTP 404)' > "$CASE/release.error"
  echo '{"versionName":"1.0.2rc5+bbbbbbbb","versionCode":767,"commitTime":2000}' > "$CASE/files/update.json"
  touch "$CASE/files/frostmost_1.0.2rc5+bbbbbbbb_arm64-v8a.apk"
}

# published TIME: the release on GitHub carries a manifest of that time.
published() {
  echo '{"assets":[{"name":"update.json"}]}' > "$CASE/release.json"
  echo "{\"commitTime\":$1}" > "$CASE/published.json"
}

# Two older unstable builds next to releases that must stay: the new one (id 42), a stale entry of the replaced
# one, a stable one and a draft.
older_builds() {
  cat > "$CASE/releases.json" <<'JSON'
[{"id":42,"tag_name":"unstable","draft":false,"prerelease":true},
 {"id":41,"tag_name":"unstable","draft":false,"prerelease":true},
 {"id":40,"tag_name":"1.1.1","draft":false,"prerelease":false},
 {"id":39,"tag_name":"by-hand","draft":true,"prerelease":true},
 {"id":38,"tag_name":"1.0.2rc4+aaaaaaaa","draft":false,"prerelease":true},
 {"id":37,"tag_name":"1.0.2rc3+cccccccc","draft":false,"prerelease":true}]
JSON
}

run() {
  STATUS=0
  CASE="$CASE" PATH="$ROOT/bin:$PATH" GH_TOKEN=x GITHUB_REPOSITORY=o/r \
    GITHUB_SHA=bbbbbbbb00000000000000000000000000000000 GITHUB_REF_NAME=develop RETRY_DELAY=0 \
    bash "$SCRIPT" "$CASE/files" > "$CASE/out" 2>&1 || STATUS=$?
}

# The calls that change something, reduced to one word each.
writes() {
  sed -nE \
    -e 's/^api -X POST .*/draft/p' \
    -e 's/^release upload .*/upload/p' \
    -e 's/^release delete unstable .*--cleanup-tag.*/delete/p' \
    -e 's/^release delete .*--cleanup-tag.*/drop-older/p' \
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

# GitHub may refuse a commit that is no longer the head of its branch. The newer push has its own run.
new_case leaves-the-release-to-a-newer-push; published 1999; echo cccccccc > "$CASE/head"; run
expect 0 "draft upload drop-draft"
new_case stops-when-the-branch-is-unreadable; published 1999; rm "$CASE/head"; run; expect 1 "draft upload"
new_case repeats-a-refused-publication; published 1999; echo 2 > "$CASE/refusals"; run
expect 0 "draft upload delete publish publish publish"
# The release matters more than the commit of its tag: without it unstable builds get no updates.
new_case publishes-on-the-default-branch-at-last; published 1999; echo 3 > "$CASE/refusals"; run
expect 0 "draft upload delete publish publish publish publish"
sed -n '/^api -X PATCH /h; ${x;p}' "$CASE/calls" | grep -q -- "-f target_commitish=master " || { echo "FAIL $NAME: wrong target"; FAILED=1; }
new_case fails-when-nothing-is-published; published 1999; echo 9 > "$CASE/refusals"; run
expect 1 "draft upload delete publish publish publish publish"
new_case ignores-a-tag-that-was-not-deleted; published 1999; touch "$CASE/delete-fails"; run
expect 0 "draft upload delete publish"
new_case keeps-a-release-that-was-not-deleted; published 1999; touch "$CASE/delete-fails" "$CASE/release-survives"; run
expect 1 "draft upload delete"

# One unstable build stays in the repository.
new_case deletes-older-unstable-builds; published 1999; older_builds; run
expect 0 "draft upload delete publish drop-older drop-older"
[ "$(sed -n 's/^release delete \([^ ]*\) .*/\1/p' "$CASE/calls" | paste -sd' ' -)" = \
  "unstable 1.0.2rc4+aaaaaaaa 1.0.2rc3+cccccccc" ] || { echo "FAIL $NAME: wrong releases"; cat "$CASE/calls"; FAILED=1; }
new_case deletes-older-builds-after-the-last-attempt; published 1999; older_builds; echo 3 > "$CASE/refusals"; run
expect 0 "draft upload delete publish publish publish publish drop-older drop-older"
new_case keeps-older-builds-when-nothing-is-published; published 1999; older_builds; echo 9 > "$CASE/refusals"; run
expect 1 "draft upload delete publish publish publish publish"
new_case goes-on-when-an-older-build-stays; published 1999; older_builds; touch "$CASE/older-delete-fails"; run
expect 0 "draft upload delete publish drop-older drop-older"
new_case succeeds-when-older-builds-are-not-listed; published 1999; older_builds; touch "$CASE/list-fails"; run
expect 0 "draft upload delete publish"

exit "$FAILED"
