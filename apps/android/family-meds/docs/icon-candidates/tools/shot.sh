#!/bin/sh
# usage: shot.sh in.html out.png W H
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --default-background-color=00000000 --window-size=$3,$4 \
  --screenshot="$2" "file://$1" >/dev/null 2>&1
