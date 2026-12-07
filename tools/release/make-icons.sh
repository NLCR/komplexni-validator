#!/bin/bash
# Vygeneruje ikony aplikace pro jpackage ze zdroje modules/guiModule/src/main/resources/img/appIcon/appIcon.svg:
#   appIcon.icns (macOS, iconutil), appIcon.ico (Windows, 16 az 256 px), appIcon.iconset/*.png (zdroj pro icns)
#   a appIcon-16 az 256.png (ikony okna aplikace; 256 take Linux, jpackage --icon). Velikosti 16 a 24 px (iconset i .ico) se renderuji ze zjednoduseneho
#   appIcon-small.svg (bez prstence, silnejsi zatrzitko), aby byly citelne.
# Potrebuje ImageMagick s podporou SVG pres librsvg (vlastni renderer ImageMagicku kresli zatrzitko spatne; na macOS
# balicek imagemagick-full, jinak lze cestu zadat promennou MAGICK=...) a na macOS iconutil. Spoustet z korene repa: tools/release/make-icons.sh
set -euo pipefail
cd "$(dirname "$0")/../.."
MAGICK="${MAGICK:-magick}"
if ! "$MAGICK" -list format | grep -q "RSVG"; then
    FULL="$(brew --prefix imagemagick-full 2>/dev/null || true)/bin/magick"
    if [ -x "$FULL" ] && "$FULL" -list format | grep -q "RSVG"; then
        MAGICK="$FULL"
    else
        echo "ImageMagick bez podpory SVG pres librsvg (RSVG), nainstaluj imagemagick-full nebo nastav MAGICK" >&2
        exit 1
    fi
fi
DIR=modules/guiModule/src/main/resources/img/appIcon
SVG="$DIR/appIcon.svg"
SET="$DIR/appIcon.iconset"
SVG_SMALL="$DIR/appIcon-small.svg"
# velikost 24 px a mensi: zjednodusena varianta
render() {
    local src="$SVG"
    if [ "$1" -le 24 ]; then src="$SVG_SMALL"; fi
    "$MAGICK" -background none -density 1024 "$src" -resize "$1x$1" "$2"
}

TMP=$(mktemp -d)

# macOS: dlazdice zabira asi 80 % platna a kolem je pruhledny okraj jako u ostatnich ikon v Docku a prepinaci aplikaci;
# dlazdice do kraje by vedle nich pusobila vetsi
render_mac() {
    local inner=$(( ($1 * 805 + 500) / 1000 ))
    render "$inner" "$TMP/mac-inner.png"
    "$MAGICK" "$TMP/mac-inner.png" -background none -gravity center -extent "$1x$1" "$2"
}

rm -rf "$SET"; mkdir -p "$SET"
for s in 16 32 128 256 512; do
    render_mac "$s" "$SET/icon_${s}x${s}.png"
    render_mac "$((s*2))" "$SET/icon_${s}x${s}@2x.png"
done

# ikony okna aplikace (Main.addIconIfFound) a Linux (jpackage --icon): dlazdice do kraje
for s in 16 32 48 128 256; do
    render "$s" "$DIR/appIcon-$s.png"
done
# dokument s razitkem bez dlazdice pro svetly podklad (uvodni obrazovka hlavniho okna, main.fxml)
"$MAGICK" -background none -density 1024 "$DIR/appIcon-document.svg" -resize 256x256 "$DIR/appIcon-document-256.png"

if command -v iconutil >/dev/null; then
    iconutil -c icns "$SET" -o "$DIR/appIcon.icns"
else
    echo "iconutil neni k dispozici (jen macOS), appIcon.icns nezmenen" >&2
fi

for s in 16 24 32 48 64 128 256; do render "$s" "$TMP/$s.png"; done
"$MAGICK" "$TMP"/16.png "$TMP"/24.png "$TMP"/32.png "$TMP"/48.png "$TMP"/64.png "$TMP"/128.png "$TMP"/256.png "$DIR/appIcon.ico"
rm -rf "$TMP"
ls -la "$DIR" "$SET"
