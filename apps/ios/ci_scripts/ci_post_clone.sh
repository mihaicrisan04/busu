#!/bin/sh
# Xcode Cloud runs this right after cloning (BUSU-168). The project is generated from project.yml and
# gitignored, so it has to exist before Xcode Cloud opens it. Packages come from the committed
# Package.resolved: Xcode Cloud turns automatic package resolution off.
set -eu

repo="$CI_PRIMARY_REPOSITORY_PATH"
export PATH="$HOME/.local/bin:$PATH"

command -v mise > /dev/null || curl -fsSL https://mise.run | MISE_VERSION=v2026.12.6 sh
mise trust "$repo/mise.toml"

cd "$repo/apps/ios"
mise install xcodegen # only the version mise.toml pins, none of its other tools
mise exec xcodegen -- xcodegen generate


