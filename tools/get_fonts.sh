#!/usr/bin/env bash
# Gets Synonym, the app's own text font, straight from Fontshare, so that your build looks like the app on Play.
#     bash tools/get_fonts.sh
# Synonym (c) Indian Type Foundry is free to use but may not be passed on, so it is not in this repository. By running
# this you get your own copy under the ITF Free Font License: https://www.fontshare.com/licenses/itf-ffl
# git ignores the files. Never commit them. Without them the app builds with Hind, an open font.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
curl -fsSL --retry 3 -o "$tmp/synonym.zip" https://api.fontshare.com/v2/fonts/download/synonym
mkdir -p fonts/brand
sum() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }
while read -r want from to; do
  unzip -p "$tmp/synonym.zip" "Synonym_Complete/Fonts/OTF/$from" > "$tmp/$to"
  [ "$(sum "$tmp/$to")" = "$want" ] || { echo "$from is not the version this app was made with. Nothing was changed for it." >&2; exit 1; }
  mv "$tmp/$to" "fonts/brand/$to"
done <<'LIST'
5cf888321b56c2b8e9a95f1ad5b2a16b776a05e35f060261d27d71d0f7a1444e Synonym-Regular.otf synonym_regular.otf
27d475cea044ca62944d0fc1ce218d3df82c81448f98a02f4b67a19c76852410 Synonym-Medium.otf synonym_medium.otf
47b3c93ac86fdc91bb331518ed7fea67768fdd9a0ce9e7f9a55dd08ef3671516 Synonym-Semibold.otf synonym_semibold.otf
1f186eada4186201c49b225b81ee497a97fd62dcba87e2fc23530dd71862e746 Synonym-Bold.otf synonym_bold.otf
LIST
unzip -p "$tmp/synonym.zip" Synonym_Complete/License/FFL.txt > fonts/brand/FFL.txt
echo "Synonym is in fonts/brand. The next build uses it."
