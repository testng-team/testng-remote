#!/bin/sh
# Checks that Maven follows the coordinates before 2.0 to the new ones, for each relocated artifact.
# It installs the build in its own local repository: ~/.m2 may have artifacts of another build.
# Extra arguments go to Maven.
set -eu

cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

maven() {
  ./mvnw -B -q "-Dmaven.repo.local=$work/repository" "$@"
}

fail() {
  echo "FAILED: $1" >&2
  cat "$work/list" >&2
  exit 1
}

# check <artifact> <classifier> <expected artifact>...
check() {
  artifact=$1
  classifier=$2
  shift 2
  maven $options -f relocation/check/pom.xml dependency:list "-DoutputFile=$work/list" \
      "-Dartifact=$artifact" "-Dclassifier=$classifier" "-Dremote.version=$version"
  for expected in "$@"; do
    grep -Eq "^ *org\.testng:$expected:$version(:| |\$)" "$work/list" \
        || fail "$artifact $classifier does not give org.testng:$expected"
  done
  if grep -q "org\.testng\.testng-remote:" "$work/list"; then
    fail "$artifact $classifier still gives the old groupId"
  fi
  echo "OK: $artifact $classifier"
}

options="$*"
maven $options -DskipTests install
version=$(maven $options -N help:evaluate -Dexpression=project.version -DforceStdout)

check testng-remote "" testng-remote:jar
check testng-remote-dist "" testng-remote-dist:jar
check testng-remote-dist shaded testng-remote-dist:jar:shaded
for directory in relocation/testng-remote[0-9]*; do
  adapter=$(basename "$directory")
  # testng-remote7_9 is now testng-remote-7_9, and the core comes through its dependencies
  check "$adapter" "" "testng-remote-${adapter#testng-remote}:jar" testng-remote:jar
done
