#!/bin/bash
set -eu

echo "Generating feature graphics to $HOME/termux-icons/termux-feature-graphic.png..."
mkdir -p "$HOME/termux-icons/"
rsvg-convert feature-graphic.svg > "$HOME/termux-icons/feature-graphic.png"
