#!/bin/bash
# Take README screenshots of the main screens, light and dark.
# Files go to build/screenshots. Accepts the settings of Scripts/demo.sh and
# APPEARANCES="light" to take only one of the two.
#
#   bash Scripts/screenshots.sh [ROUTE...]
set -euo pipefail
cd "$(dirname "$0")/.."

if [ $# -eq 0 ]; then
  set -- menu/navigator messages/users profile menu/feed menu/tasks menu/group \
    menu/teachers menu/diary menu/semester-progress schedule
fi

for route in "$@"; do
  for appearance in ${APPEARANCES:-light dark}; do
    APPEARANCE=$appearance bash Scripts/demo.sh "$route"
    export SKIP_BUILD=1
    unset FRESH
  done
done
echo "All screenshots are in build/screenshots."
