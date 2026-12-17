#!/usr/bin/env bash
# リリースのバージョン名（メジャー.マイナー.パッチ）を決めて出力する。
# - メジャー.マイナー は リポジトリ直下の VERSION ファイル（例：1.1）。機能追加や大きな変更のときに手で上げる
# - パッチ は、そのメジャー.マイナーで公開済みのタグ（v1.1.N）の最大 + 1。まだなければ 0
set -euo pipefail
BASE=$(tr -d ' \t\r\n' < "${1:-VERSION}")
if ! printf '%s' "$BASE" | grep -Eq '^[0-9]+\.[0-9]+$'; then
  echo "VERSION は「メジャー.マイナー」（例：1.1）で書いてください: '$BASE'" >&2
  exit 1
fi
LAST=$(git tag -l "v${BASE}.*" | sed "s/^v${BASE}\.//" | grep -E '^[0-9]+$' | sort -n | tail -1 || true)
echo "${BASE}.$(( ${LAST:--1} + 1 ))"
