#!/usr/bin/env bash
# Replaces the one unstable release, tagged `unstable`, with the build in FILES_DIR.
#
# Usage: publish-unstable.sh FILES_DIR
# FILES_DIR holds the APKs, their signatures, the public key and update.json.
# Environment: GH_TOKEN, GITHUB_REPOSITORY, GITHUB_REF_NAME, GITHUB_SHA; RETRY_DELAY in seconds is optional.
#
# The new release is complete as a draft before the published one is deleted, so a failed upload
# leaves the published release in place. Between the deletion and the publication the tag is missing
# for a few seconds; the updater then reads the stable release only.
set -euo pipefail

TAG=unstable
DRAFT_PREFIX=unstable-next-
FILES_DIR=${1:?usage: publish-unstable.sh FILES_DIR}
RELEASES="repos/$GITHUB_REPOSITORY/releases"

fail() {
  echo "::error::$1"
  exit 1
}

compgen -G "$FILES_DIR/*.apk" > /dev/null || fail "No APK in $FILES_DIR."
[ -f "$FILES_DIR/update.json" ] || fail "No update.json in $FILES_DIR."
VERSION=$(jq -er '.versionName | strings | select(length > 0)' "$FILES_DIR/update.json") ||
  fail "update.json has no versionName."
jq -e '.versionCode | numbers' "$FILES_DIR/update.json" > /dev/null || fail "update.json has no versionCode."
COMMIT_TIME=$(jq -er '.commitTime | numbers' "$FILES_DIR/update.json") || fail "update.json has no commitTime."

EXISTS=false
if RELEASE=$(gh api "$RELEASES/tags/$TAG" 2>&1); then
  EXISTS=true
  if jq -e 'any(.assets[]; .name == "update.json")' <<< "$RELEASE" > /dev/null; then
    PUBLISHED=$(gh release download "$TAG" --repo "$GITHUB_REPOSITORY" --pattern update.json --output -)
    PUBLISHED_TIME=$(jq -er '.commitTime | numbers' <<< "$PUBLISHED") ||
      fail "The published update.json has no commitTime; delete the release $TAG to publish again."
    # A re-run of an older build must not replace a newer one.
    if [ "$PUBLISHED_TIME" -ge "$COMMIT_TIME" ]; then
      echo "::notice::The published unstable release is not older than $VERSION; nothing to publish."
      exit 0
    fi
  fi
elif ! grep -q 'HTTP 404' <<< "$RELEASE"; then
  fail "Could not read the release $TAG: $RELEASE"
fi

# Drafts of failed runs. Published releases never carry this prefix.
DRAFTS=$(gh api --paginate "$RELEASES?per_page=100" \
  --jq ".[] | select(.draft and (.tag_name | startswith(\"$DRAFT_PREFIX\"))) | .id")
for id in $DRAFTS; do
  gh api -X DELETE "$RELEASES/$id"
done

# A draft creates no Git tag, so the temporary name never appears in the repository.
DRAFT_TAG="$DRAFT_PREFIX${GITHUB_SHA:0:8}"
ID=$(gh api -X POST "$RELEASES" -f tag_name="$DRAFT_TAG" -f target_commitish="$GITHUB_SHA" \
  -f name="FrostMost $VERSION (unstable)" -F draft=true -F prerelease=true --jq .id)
gh release upload "$DRAFT_TAG" "$FILES_DIR"/* --repo "$GITHUB_REPOSITORY"

# GitHub may refuse to publish a commit that is not the head of its branch when the commit changes a
# workflow. Such a refusal would come after the deletion, so leave the release to the newer push.
HEAD_SHA=$(gh api "repos/$GITHUB_REPOSITORY/commits/$GITHUB_REF_NAME" --jq .sha) ||
  fail "Could not read the head of $GITHUB_REF_NAME."
if [ "$HEAD_SHA" != "$GITHUB_SHA" ]; then
  gh api -X DELETE "$RELEASES/$ID"
  echo "::notice::$GITHUB_REF_NAME has moved on to $HEAD_SHA; its own run publishes the newer build."
  exit 0
fi

if [ "$EXISTS" = true ] && ! gh release delete "$TAG" --repo "$GITHUB_REPOSITORY" --cleanup-tag --yes; then
  # The release is deleted before its tag. A tag left behind does not stop the publication.
  if gh api "$RELEASES/tags/$TAG" > /dev/null; then
    fail "Could not delete the published release $TAG; it stays in place."
  fi
  echo "::warning::The tag $TAG was not deleted and may name an older commit."
fi

publish() { # TARGET
  gh api -X PATCH "$RELEASES/$ID" -f tag_name="$TAG" -f target_commitish="$1" \
    -F draft=false -F prerelease=true -f make_latest=false --jq .html_url
}

# No release is published from here on, so a refusal must not end the run at once.
for attempt in 1 2 3; do
  if publish "$GITHUB_SHA"; then
    exit 0
  fi
  echo "::warning::Publication attempt $attempt failed."
  sleep "${RETRY_DELAY:-10}"
done
# Unstable builds need the release more than its tag needs the right commit; update.json names the build.
DEFAULT_BRANCH=$(gh api "repos/$GITHUB_REPOSITORY" --jq .default_branch)
publish "$DEFAULT_BRANCH" || fail "The unstable release is missing. Publish the draft $DRAFT_TAG by hand with the tag $TAG."
echo "::warning::The tag $TAG names $DEFAULT_BRANCH instead of $GITHUB_SHA."
