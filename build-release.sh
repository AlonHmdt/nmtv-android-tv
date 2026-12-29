#!/bin/sh
set -eu
set +x
cd "$(dirname "$0")"

# Fetch the password only for an explicit release build. Never pass it as a command argument.
if [ -z "${NMTV_RELEASE_STORE_PASSWORD:-}" ] && [ "$(uname -s)" = Darwin ]; then
    NMTV_RELEASE_STORE_PASSWORD=$(/usr/bin/security find-generic-password -s 'NMTV Android Release' -a nmtv -w)
fi
: "${NMTV_RELEASE_STORE_PASSWORD:?Missing NMTV release password}"
export NMTV_RELEASE_STORE_PASSWORD
exec ./gradlew --no-daemon --no-configuration-cache :app:assembleRelease
