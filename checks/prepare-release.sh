#!/usr/bin/env bash
# Run in a clean checkout with the verified artifacts from this workflow run.
set -euo pipefail
version=$(sed -n 's/^pressShelfVersion=//p' gradle.properties)
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
test -s "docs/releases/v$version.md"
name="PressShelf-$version"
samples=reports/desktopApp/build/reports/installed
mkdir dist
cp "installers/$name.msi" dist/
cp installers/PressShelf.apk "dist/$name.apk"
unzip -p "dist/$name.apk" licenses/PressShelf-AGPL-3.0.txt | cmp - LICENSE
for notice in shared/src/commonMain/resources/licenses/*.txt; do
    unzip -p "dist/$name.apk" "licenses/$(basename "$notice")" | cmp - "$notice"
done

kit=$(mktemp -d)
trap 'rm -rf "$kit"' EXIT
mkdir -p "$kit/$name/samples"
cp dist/* "$kit/$name/"
cp -R LICENSE README.md docs shared/src/commonMain/resources/licenses "$kit/$name/"
cp "$samples"/{offline,sourced}.docx "$kit/$name/samples/"
git archive --format=zip --prefix=press-shelf/ --output="$kit/$name/PressShelf-source.zip" HEAD
dest="$PWD/dist"
(
    cd "$kit"
    (cd "$name" && sha256sum ./*.apk ./*.msi ./*.zip samples/*.docx > SHA256SUMS.txt)
    zip -qr "$dest/$name.zip" "$name"
)
(
    cd dist
    unzip -tq "$name.zip"
    sha256sum ./*.apk ./*.msi ./*.zip > SHA256SUMS.txt
    sha256sum -c SHA256SUMS.txt
    cat SHA256SUMS.txt
)
