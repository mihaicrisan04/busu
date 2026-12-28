#!/bin/bash
# xcodebuild for Busu with its Swift packages in a folder every worktree on the same Package.resolved shares.
set -euo pipefail
cd "$(dirname "$0")/.."

readonly CACHE="$HOME/Library/Caches/busu-spm"
readonly RESOLVED=Busu.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved
readonly UNUSED_DAYS=30
readonly MARKER=.last-used # written once a folder is complete, touched by every build

PACKAGES="$CACHE/$(shasum -a 256 "$RESOLVED" | cut -c1-12)"
readonly PACKAGES

busu_xcodebuild() {
  xcodebuild -project Busu.xcodeproj -scheme Busu \
    -clonedSourcePackagesDirPath "$PACKAGES" -onlyUsePackageVersionsFromResolvedFile "$@"
}

# The kernel drops the lock when its last holder dies, so a killed build never leaves it behind.
lock_cache() {
  mkdir -p "$CACHE"
  exec 9> "$CACHE/.lock"
  lockf -s -t 0 9 && return
  echo "Waiting for another build to finish with $CACHE" >&2
  lockf 9
}

unlock_cache() { exec 9>&-; }

fill_packages() {
  echo "Fetching Swift packages into $PACKAGES" >&2
  rm -rf "$PACKAGES" # what a killed fetch left
  busu_xcodebuild -derivedDataPath .build -resolvePackageDependencies >&2
}

remove_unused_packages() {
  local folder
  for folder in "$CACHE"/*/; do
    [ -z "$(find "$folder$MARKER" -mtime "-$UNUSED_DAYS" 2> /dev/null)" ] || continue
    echo "Removing unused Swift packages: $folder" >&2
    rm -rf "$folder"
  done
}

lock_cache
[ -e "$PACKAGES/$MARKER" ] || fill_packages
touch "$PACKAGES/$MARKER"
remove_unused_packages
unlock_cache

busu_xcodebuild "$@"
