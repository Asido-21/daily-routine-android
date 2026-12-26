#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
repo="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"
branch="$(git branch --show-current)"
commit="$(git rev-parse HEAD)"
version="$(sed -nE 's/^[[:space:]]*versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)"
if [[ -z "$branch" || -z "$version" ]]; then
    echo "Check out a versioned feature branch before downloading."
    exit 1
fi
run=""
for attempt in {1..12}; do
    run="$(gh run list --repo "$repo" --workflow android.yml --branch "$branch" --commit "$commit" --event push --limit 3 --json databaseId --jq '.[0].databaseId // empty')"
    if [[ -n "$run" ]]; then break; fi
    echo "Waiting for the workflow for ${commit:0:7} to appear…"
    sleep 5
done
if [[ -z "$run" ]]; then
    echo "No push build found for this commit. Push the branch first."
    exit 1
fi
gh run watch "$run" --repo "$repo" --exit-status
destination="${HOME}/Downloads/Daily-Routine-v${version}-${commit:0:7}"
mkdir -p "$destination"
gh run download "$run" --repo "$repo" -n Daily-Routine-debug -D "$destination"
echo "APK downloaded to $destination"
