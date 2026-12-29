#!/usr/bin/env bash
# Builds the client test mod (mc-runtime-test) for Minecraft versions it has no release for yet (26.4 and 26.4.1),
# from its authors' own version branches, pinned to exact commits. Once they release it, drop the version here.
# Usage: get-testmod.sh <minecraft> <fabric|forge|neoforge> <mods-dir>   (needs JAVA_HOME = Java 25)
# Prints nothing and does nothing for versions that have a release.
set -euo pipefail
MC="$1"; LOADER="$2"; OUT="$(cd "$3" && pwd)"
case "$MC" in
  26.4.1) SHA=64aa284dfb648a138edd4d87d7863b9dbdfb59a0; DIR=versions/26_4 ;;
  26.4)   SHA=89079bf513bf48b28276e97b00582b6c689df1bb; DIR=versions/26_4 ;;
  *) exit 0 ;;
esac
case "$LOADER" in forge) TASK=lexforge ;; *) TASK="$LOADER" ;; esac
# The workflow keeps finished test mods in ./testmod-cache: the site their build plugin comes from is often down.
CACHE="$(pwd)/testmod-cache"; mkdir -p "$CACHE"
if ls "$CACHE"/*.jar >/dev/null 2>&1; then echo "test mod from the cache"; cp "$CACHE"/*.jar "$OUT/"; exit 0; fi
SRC="$(mktemp -d)"
git -C "$SRC" init -q
git -C "$SRC" fetch -q --depth 1 https://github.com/headlesshq/mc-runtime-test-mod "$SHA"
git -C "$SRC" checkout -q FETCH_HEAD
cd "$SRC/$DIR"
chmod +x gradlew
for try in 1 2 3 4; do
  ./gradlew "${TASK}ShadowJar" --no-daemon && break
  [ "$try" = 4 ] && exit 1
  echo "test mod build failed (try $try), waiting 60 s"; sleep 60
done
cp build/libs/*"-${TASK}-release.jar" "$CACHE/"
cp build/libs/*"-${TASK}-release.jar" "$OUT/"
ls -la "$OUT"
