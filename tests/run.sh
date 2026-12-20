#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

lib="${JENKINS_LIB_DIR:-../jenkins-lib}"
if [[ ! -d "$lib" ]]; then
    echo "Set JENKINS_LIB_DIR to the directory containing the Groovy, Jenkins and plugin jars." >&2
    exit 1
fi

work="$(mktemp -d "${TMPDIR:-/tmp}/modular-cicd.XXXXXXXX")"
trap 'rm -rf -- "$work"' EXIT

# Local fixtures only. No hooks, signing, remote fetches or Docker daemon.
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
for repo in frontend backend; do
    git init -q -b main "$work/$repo"
    if [[ "$repo" == frontend ]]; then
        git -C "$work/$repo" switch -q -c feature/web
    fi
    mkdir -p "$work/$repo/deployment/config/dev"
    printf 'FROM scratch\n# %s\n' "$repo" > "$work/$repo/Dockerfile"
    printf 'FROM_IMAGE=node:20\nPROJECT_DIR=.\n' > "$work/$repo/deployment/config/dev/build.env"
    git -C "$work/$repo" add Dockerfile deployment
    git -C "$work/$repo" -c user.name=Fixture -c user.email=fixture@example.invalid commit -qm fixture
done

java -cp "$lib/*" groovy.ui.GroovyMain tests/RunPipelineTests.groovy "$work"
