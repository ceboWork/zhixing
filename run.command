#!/usr/bin/env bash
# Finder 双击入口：直接执行同目录下的 run.sh
exec "$(cd "$(dirname "$0")" && pwd)/run.sh"
