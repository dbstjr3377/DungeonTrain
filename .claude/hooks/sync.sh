#!/usr/bin/env bash
# 다른 세션이 새로 푸시한 커밋을 보여준다. 읽기만 하며 작업 파일은 건드리지 않는다.
cd "$(dirname "$0")/../.." || exit 0
seen="$(git rev-parse --absolute-git-dir)/sync-seen"

if ! timeout 10 git fetch -q --prune origin '+refs/heads/*:refs/remotes/origin/*' 2>/dev/null; then
  echo "[동기화] 원격을 확인하지 못했음. 최신 상태가 아닐 수 있음."
  exit 0
fi

# 이미 보여준 커밋과 내 브랜치에 있는 커밋은 뺀다.
exclude=(HEAD)
if [ -f "$seen" ]; then
  while read -r sha; do
    git cat-file -e "$sha^{commit}" 2>/dev/null && exclude+=("$sha")
  done < "$seen"
fi

new=$(git log --remotes=origin --max-count=20 --date=format:'%m-%d %H:%M' \
  --format='- %h %ad %s%d' --stat=100 --stat-count=8 --not "${exclude[@]}")
if [ -n "$new" ]; then
  echo "[동기화] 다른 세션이 새로 푸시한 내용 (최대 20개):"
  echo "$new"
fi

behind=$(git rev-list --count HEAD..origin/main 2>/dev/null || echo 0)
[ "$behind" -gt 0 ] && echo "[동기화] 이 브랜치에 없는 main 커밋: ${behind}개. 작업 전에 합칠 것."

git for-each-ref --format='%(objectname)' refs/remotes/origin | sort -u > "$seen"
exit 0
