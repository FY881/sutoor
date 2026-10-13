#!/bin/sh
# Upload files as assets of an existing (draft) GitHub release — used when the Actions artifact quota is full.
# usage: release-upload.sh RELEASE_ID file...   (env GH_TOKEN, GITHUB_REPOSITORY)
rid=$1; shift
for f in "$@"; do
  [ -f "$f" ] || continue
  n=$(basename "$f")
  curl -sS -o /dev/null -w "$n %{http_code}\n" -X POST -H "Authorization: Bearer $GH_TOKEN" \
    -H "Content-Type: application/octet-stream" --data-binary @"$f" \
    "https://uploads.github.com/repos/$GITHUB_REPOSITORY/releases/$rid/assets?name=$n"
done
