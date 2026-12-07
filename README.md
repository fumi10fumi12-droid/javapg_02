# Javaアプリ

このフォルダーには、Java標準のHTTPサーバーで動くTODOアプリがあります。

| アプリ | URL | 起動コマンド | データ |
| --- | --- | --- | --- |
| TODO | http://localhost:8080/ | `./run.sh` | `todos.db` |

停止するときは起動したターミナルでCtrl+Cを押してください。

ソースから起動する場合は、このフォルダーで次を実行します。

```sh
javac -encoding UTF-8 App.java
java -cp '.:lib/*' App
```

MY-BLOOMの実行コードは削除済みです。過去のデータベースと資料は`MY-BLOOM`に保管しています。

改修前のTODOデータは`backups/before-my-bloom-20261207.db`に保存しています。
