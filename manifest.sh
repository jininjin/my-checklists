#!/bin/sh
# version.txt: version number, the app shell it needs, then a checksum for each file.
cd "$(dirname "$0")/www"; cp ../firestore.rules rules.txt; { echo "$1"; echo "shell 1"; find . -type f ! -name version.txt ! -name config.js | sed 's#^\./##' | LC_ALL=C sort | xargs sha256sum; } > /tmp/v.txt; mv /tmp/v.txt version.txt
