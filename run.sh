#!/bin/sh
# 従来のTODOアプリ。ポート8080・プロジェクト直下のtodos.dbを使います。
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
mkdir -p .build/todo
javac -encoding UTF-8 -cp 'lib/*' -d .build/todo App.java
exec java -cp '.build/todo:lib/*' App
