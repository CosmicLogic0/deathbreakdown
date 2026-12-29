#!/usr/bin/env bash
# Builds the client test mod (mc-runtime-test, MIT) for Minecraft versions it has no release for yet (26.4, 26.4.1),
# from its authors' own version branches, pinned to exact commits. Once they release it, drop the version here.
# Their Gradle build needs a plugin from a site that is often down, so the few files are compiled directly: Minecraft
# 26.x has readable names, so nothing has to be remapped.
# Usage: get-testmod.sh <minecraft> <fabric|forge|neoforge> <mods-dir>   (needs Java 25 in JAVA_HOME or on the path)
# Prints nothing and does nothing for versions that have a release.
set -euo pipefail
MC="$1"; LOADER="$2"; OUT="$(cd "$3" && pwd)"
case "$MC" in
  26.4.1) SHA=64aa284dfb648a138edd4d87d7863b9dbdfb59a0; DIR=versions/26_4 ;;
  26.4)   SHA=89079bf513bf48b28276e97b00582b6c689df1bb; DIR=versions/26_4 ;;
  *) exit 0 ;;
esac
case "$LOADER" in forge) SET=lexforge; PKG=net.minecraftforge.fml.common ;; neoforge) SET=neoforge; PKG=net.neoforged.fml.common ;; *) SET=fabric; PKG= ;; esac
[ -n "${JAVA_HOME:-}" ] && PATH="$JAVA_HOME/bin:$PATH"
get() { curl -fsSL --retry 5 --retry-delay 5 --retry-all-errors "$@"; }
W="$(mktemp -d)"; cd "$W"
git init -q src
git -C src fetch -q --depth 1 https://github.com/headlesshq/mc-runtime-test-mod "$SHA"
git -C src checkout -q FETCH_HEAD
# Minecraft and its libraries (compile only)
mkdir lib stub out
VJ=$(get https://piston-meta.mojang.com/mc/game/version_manifest_v2.json | jq -r --arg v "$MC" '.versions[]|select(.id==$v).url')
get "$VJ" > v.json
get -o lib/client.jar "$(jq -r .downloads.client.url v.json)"
jq -r '.libraries[].downloads.artifact.url | select(test("natives")|not)' v.json | sort -u > urls
echo https://repo1.maven.org/maven2/org/jetbrains/annotations/24.1.0/annotations-24.1.0.jar >> urls
echo https://repo1.maven.org/maven2/net/fabricmc/sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar >> urls
(cd lib && xargs -P 8 -n 1 curl -fsSLO --retry 5 --retry-delay 5 --retry-all-errors < ../urls)
# Only the @Mod annotation is needed from the loaders; this stand-in isn't put in the jar.
if [ -n "$PKG" ]; then
  mkdir -p "stub/${PKG//.//}"
  echo "package $PKG; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface Mod { String value(); }" > "stub/${PKG//.//}/Mod.java"
  javac -proc:none -d stub "stub/${PKG//.//}/Mod.java"
fi
V="src/$DIR/src"
find src/api/src/main/java "$V/main/java" "$V/$SET" -name '*.java' > files
javac -proc:none -nowarn --release 25 -encoding UTF-8 -cp "stub:$(ls lib/*.jar | paste -sd:)" -d out @files
cp -r "$V/main/resources/." "$V/$SET/resources/." out/
find out -name '*.toml' -o -name fabric.mod.json | xargs sed -i "s/\${version}/$MC-ci/"
cp src/LICENSE out/LICENSE_mc-runtime-test
CFG=mc_runtime_test.mixins.json; [ "$SET" = fabric ] || CFG="$CFG,mc_runtime_test.gametest.mixins.json"
printf 'Implementation-Title: MC-Runtime-Test\nMixinConfigs: %s\n' "$CFG" > mf
jar --create --file "$OUT/mc-runtime-test-$MC-$SET.jar" --manifest mf -C out .
ls -la "$OUT"
