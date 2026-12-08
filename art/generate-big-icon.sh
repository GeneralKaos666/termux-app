#!/bin/sh
set -e -u

echo "Generating $HOME/termux-icons/ic_launcher.png..."
mkdir -p "$HOME/termux-icons/"

vector2svg ../app/src/main/res/drawable/ic_launcher.xml "$HOME/termux-icons/ic_launcher.svg"

# Portable in-place edit: `sed -i` needs an argument on BSD sed and none on GNU sed.
sed 's/viewBox="0 0 108 108"/viewBox="18 18 72 72"/' "$HOME/termux-icons/ic_launcher.svg" \
	> "$HOME/termux-icons/ic_launcher.svg.tmp"
mv "$HOME/termux-icons/ic_launcher.svg.tmp" "$HOME/termux-icons/ic_launcher.svg"

SIZE=512
rsvg-convert \
	-w "$SIZE" \
	-h "$SIZE" \
	-o "$HOME/termux-icons/ic_launcher_$SIZE.png" \
	"$HOME/termux-icons/ic_launcher.svg"

rsvg-convert \
	-b black \
	-w "$SIZE" \
	-h "$SIZE" \
	-o "$HOME/termux-icons/ic_launcher_square_$SIZE.png" \
	"$HOME/termux-icons/ic_launcher.svg"
