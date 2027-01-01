#!/bin/bash
# Commits what this run found to the scratch branch; another job may be doing the same.
cd "$(dirname "$0")/.."
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add results
git commit -qm "perf: run $GITHUB_RUN_NUMBER [results]" || exit 0
for _ in 1 2 3 4 5; do
  git pull -q --rebase origin perf/rust-ui && git push -q origin HEAD:perf/rust-ui && exit 0
  sleep 5
done
exit 1
