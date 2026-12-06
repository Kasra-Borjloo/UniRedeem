#!/usr/bin/env sh
set -eu
# Run from the server directory, after the previous server process has stopped.
server_jar=${1:-server.jar}
for pending in plugins/*.jar.pending; do
  [ -f "$pending" ] || continue
  expected=$(tr -d '\r\n' < "$pending.sha512")
  actual=$(sha512sum -- "$pending" | cut -d ' ' -f 1)
  [ "$expected" = "$actual" ] || { echo "Pending update checksum mismatch" >&2; exit 1; }
  mv -f -- "$pending" "${pending%.pending}"
  rm -- "$pending.sha512"
done
exec java -Xms512M -Xmx2G -jar "$server_jar"
