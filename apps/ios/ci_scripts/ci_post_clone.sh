#!/bin/sh
# Xcode Cloud runs this right after cloning (BUSU-168). The project is generated from project.yml and
# gitignored, so it has to exist before Xcode Cloud opens it, with its packages resolved: Xcode Cloud
# turns automatic package resolution off and only builds from a Package.resolved.
set -eu

repo="$CI_PRIMARY_REPOSITORY_PATH"
export PATH="$HOME/.local/bin:$PATH"

command -v mise > /dev/null || curl -fsSL https://mise.run | MISE_VERSION=v2026.12.6 sh
mise trust "$repo/mise.toml"

cd "$repo/apps/ios"
mise install xcodegen # only the version mise.toml pins, none of its other tools
mise exec xcodegen -- xcodegen generate
# into Xcode Cloud's own DerivedData, so the build reuses these clones instead of fetching them again
xcodebuild -resolvePackageDependencies -project Busu.xcodeproj -scheme Busu \
  ${CI_DERIVED_DATA_PATH:+-derivedDataPath "$CI_DERIVED_DATA_PATH"}
