import com.sun.net.httpserver.HttpServer; // Java標準の簡単なWebサーバー機能を読み込む
import java.net.InetSocketAddress; // 接続先のポート番号を指定する機能を読み込む
import java.net.URLDecoder; // URL形式の文字を元に戻す機能を読み込む
import java.nio.charset.StandardCharsets; // UTF-8など文字の形式を指定する機能を読み込む
import java.nio.file.Files; // ファイルを読み書きする標準機能を読み込む
import java.nio.file.Path; // ファイルの場所を表す標準機能を読み込む
import java.sql.Connection; // SQLiteとの接続を表す機能を読み込む
import java.sql.DriverManager; // JDBC接続を開始する機能を読み込む
import java.sql.PreparedStatement; // SQLへ安全に値を渡す機能を読み込む
import java.sql.ResultSet; // SQLの検索結果を読む機能を読み込む
import java.sql.SQLException; // データベース処理の例外を扱う機能を読み込む
import java.sql.Statement; // SQL文を実行する機能を読み込む
import java.util.ArrayList; // ArrayList（項目を追加できるリスト）を使うために読み込む
import java.util.List; // List（項目を並べて扱う入れ物）を使うために読み込む
public class App { // Appという名前のクラス（プログラムのまとまり）を作る
    static final String DB_URL = "jdbc:sqlite:todos.db"; // プロジェクト直下のSQLiteファイルへ接続するURL
    static List<Todo> todos = new ArrayList<>(); // ★変更 Todoを保存するList（項目を並べる入れ物）をクラスで共有する
    static int nextId = 1; // ★変更 次にTodoへ割り当てる番号を1から始める
    public static void main(String[] args) throws Exception { // mainメソッド（実行開始場所）を作り、例外（実行時の問題）を呼び出し元へ渡す
        initializeDatabase(); // todosテーブルを準備し、初回だけ既存CSVを移行する
        todos = findAllTodos(); // SQLiteに保存済みのTodoを一覧へ読み込む
        for (Todo todo : todos) { // 読み込んだTodoを1件ずつ調べる
            nextId = Math.max(nextId, todo.getId() + 1); // 最大idの次の番号を設定する
        } // 次の番号を決める繰り返しを閉じる
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0); // 8080番ポート（通信の入口）でWebサーバーを用意する
        server.createContext("/", exchange -> { // 「/」へのアクセスを受け取る処理を直接書く
            String path = exchange.getRequestURI().getPath(); // アクセスされたパス（URLの一部）を取り出す
            String method = exchange.getRequestMethod(); // リクエストの方法（GETやPOST）を取り出す
            String message; // 分岐（条件によって処理を分ける書き方）で決める返答を入れる場所を用意する
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8"); // 通常の返答形式をUTF-8のテキストにする
            if (path.equals("/add") && method.equals("POST")) { // POST（送信方法）で/addに来たか調べる
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); // 送られた内容をUTF-8の文字列として受け取る
                String value = body.substring(5); // 先頭のtodo=を除いて値を取り出す
                String title = URLDecoder.decode(value, StandardCharsets.UTF_8); // ★変更 URL形式の日本語を元に戻してtitleに入れる
                if (!title.isEmpty()) { // ★変更 titleが空文字でない場合だけ追加する
                    Todo todo = new Todo(nextId, title); // 次の番号とtitleでTodoを作る
                    insertTodo(todo); // TodoをSQLiteへ登録する
                    todos.add(todo); // 画面表示用の一覧にもTodoを追加する
                    nextId++; // 次に使う番号を1つ増やす
                } // 空でない場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", "/"); // 戻り先をトップページに指定する
                exchange.sendResponseHeaders(303, -1); // 303（別のページへ移動する応答）を送る
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この分岐を終えてハンドラを抜ける
            } else if (path.equals("/done") && method.equals("GET")) { // ★追加 GET（ページを開く方法）で/doneに来たときの処理
                String query = exchange.getRequestURI().getQuery(); // ★追加 URLの?以降にあるidを受け取る
                if (query != null && query.startsWith("id=") && query.length() > 3) { // ★追加 idがあり、値が空でないことを確認する
                    try { // ★追加 idを数に変える処理を試す
                        int id = Integer.parseInt(query.substring(3)); // ★追加 id=の後ろを数に変える
                        for (Todo todo : todos) { // ★追加 Todoを1件ずつ調べる
                            if (todo.getId() == id) { // ★追加 Todoの番号が指定された番号と一致するか調べる
                                updateTodoDone(id, true); // SQLite上のTodoを完了済みに更新する
                                todo.setDone(true); // 画面表示用の一覧も完了済みにする
                                break; // ★追加 一致したTodoが見つかったので繰り返しを終える
                            } // ★追加 番号の確認を閉じる
                        } // ★追加 Todoを調べる繰り返しを閉じる
                    } catch (NumberFormatException e) { // ★追加 idが数字でないときは何も変更しない
                    } // ★追加 数字への変換処理を閉じる
                } // ★追加 idがある場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", "/"); // ★追加 戻り先をトップページにする
                exchange.sendResponseHeaders(303, -1); // ★追加 303（別のページへ移動する応答）を送る
                return; // ★追加 この分岐を終えてハンドラを抜ける
            } else if (path.equals("/delete") && method.equals("GET")) { // ★追加 GETで/deleteに来たときの処理
                String query = exchange.getRequestURI().getQuery(); // ★追加 URLの?以降にあるidを受け取る
                if (query != null && query.startsWith("id=") && query.length() > 3) { // ★追加 idがあり、値が空でないことを確認する
                    try { // ★追加 idを数に変える処理を試す
                        int id = Integer.parseInt(query.substring(3)); // ★追加 id=の後ろを数に変える
                        if (deleteTodo(id)) { // 指定番号のTodoをSQLiteから削除する
                            todos.removeIf(todo -> todo.getId() == id); // 画面表示用の一覧からも削除する
                        } // Todoが削除された場合の処理を閉じる
                    } catch (NumberFormatException e) { // ★追加 idが数字でないときは何も変更しない
                    } // ★追加 数字への変換処理を閉じる
                } // ★追加 idがある場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", "/"); // ★追加 戻り先をトップページにする
                exchange.sendResponseHeaders(303, -1); // ★追加 303（別のページへ移動する応答）を送る
                return; // ★追加 この分岐を終えてハンドラを抜ける
            } else if (path.equals("/")) { // pathがトップページ「/」と同じか調べる
                todos = findAllTodos(); // 表示するTodoをSQLiteから取得する
                String html = "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>エンジニア小林のTodo</title><style>body { max-width: 640px; margin: 32px auto; padding: 0 16px; font-size: 16px; }</style></head><body><h1>エンジニア小林のTodo</h1><form method='post' action='/add'><input name='todo'><button>追加</button></form>"; // ページの見出し、最小限の見た目、入力フォームを用意する
                if (todos.isEmpty()) { // 一覧が空かどうかを調べる
                    html += "<p>やること待ってまーす！！</p>"; // Todoが0件のときの案内を表示する
                } else { // Todoが1件以上ある場合
                    html += "<ul>"; // Todo一覧を開始する
                    for (Todo todo : todos) { // ★変更 todosからTodoを1件ずつ取り出して繰り返す
                        String mark = ""; // ★変更 完了済みの印を入れる文字列を用意する
                        if (todo.isDone()) { // ★変更 Todoが完了済みか調べる
                            mark = " ✔"; // ★変更 完了済みならチェック印を入れる
                        } // ★変更 完了状態の確認を閉じる
                        html += "<li>" + todo.getTitle() + mark + " <a href='/done?id=" + todo.getId() + "'>完了</a> <a href='/delete?id=" + todo.getId() + "'>削除</a></li>"; // ★追加 Todo番号付きの完了・削除リンクを一覧に加える
                    } // for文（同じ処理を繰り返す書き方）を閉じる
                    html += "</ul>"; // HTMLの一覧を閉じる
                } // Todoの有無による表示を閉じる
                html += "</body></html>"; // HTMLページを閉じる
                message = html; // 組み立てたHTMLを返答にする
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8"); // トップページの返答形式をUTF-8のHTMLにする
            } else { // どちらにも当てはまらない場合の受け皿
                message = "ページが見つかりません"; // それ以外のパスへの返答を入れる
            } // パスによる分岐を閉じる
            byte[] body = message.getBytes("UTF-8"); // 文字列をUTF-8のデータ（byte配列）に変える
            exchange.sendResponseHeaders(200, body.length); // 正常（200）の応答とデータの長さを送る
            exchange.getResponseBody().write(body); // データをブラウザへ書き送る
            exchange.getResponseBody().close(); // 送信を終えて応答を閉じる
        }); // 「/」へのアクセス処理を登録する
        server.start(); // Webサーバーの待ち受けを始める
        System.out.println("サーバー起動: http://localhost:8080 （止めるときは Ctrl+C）"); // 指定された起動メッセージをターミナルに表示する
    } // mainメソッド（実行する処理）を閉じる
    static void initializeDatabase() throws Exception { // SQLiteファイルとTodoテーブルを準備する
        try (Connection connection = DriverManager.getConnection(DB_URL)) { // todos.dbへ接続する
            boolean tableExisted; // 初回移行が必要か記録する
            try (Statement statement = connection.createStatement(); // SQL実行用の道具を作る
                 ResultSet result = statement.executeQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='todos'")) { // todosテーブルの有無を調べる
                tableExisted = result.next(); // 既にテーブルがあれば初回ではないと記録する
            } // テーブル確認用の道具を閉じる
            try (Statement statement = connection.createStatement()) { // テーブル作成用の道具を作る
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS todos (id INTEGER PRIMARY KEY, done INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL)"); // Todo保存用テーブルを作る
            } // テーブル作成用の道具を閉じる
            Path csvFile = Path.of("todos.csv"); // 以前のTodoデータファイルの場所を指定する
            if (!tableExisted && Files.exists(csvFile)) { // テーブルが初めて作られ、CSVもある場合だけ移行する
                try (PreparedStatement insert = connection.prepareStatement("INSERT INTO todos (id, done, title) VALUES (?, ?, ?)")) { // 移行用のSQLを準備する
                    for (String line : Files.readAllLines(csvFile, StandardCharsets.UTF_8)) { // CSVをUTF-8で1行ずつ読む
                        String[] columns = line.split(",", 3); // id、done、titleに分ける
                        if (columns.length == 3) { // 3項目ある行だけ移行する
                            insert.setInt(1, Integer.parseInt(columns[0])); // 1列目をidに設定する
                            insert.setInt(2, Integer.parseInt(columns[1])); // 2列目を完了状態に設定する
                            insert.setString(3, columns[2]); // 3列目をタイトルに設定する
                            insert.executeUpdate(); // 1件をSQLiteへ登録する
                        } // 有効な行の処理を閉じる
                    } // CSV行の繰り返しを閉じる
                } // CSV移行用のSQLを閉じる
            } // 初回CSV移行の条件を閉じる
        } // SQLite接続を閉じる
    } // initializeDatabaseメソッドを閉じる
    static List<Todo> findAllTodos() { // SQLiteからTodo全件を取得する
        List<Todo> result = new ArrayList<>(); // 取得したTodoを入れるリストを作る
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             Statement statement = connection.createStatement(); // SQL実行用の道具を作る
             ResultSet rows = statement.executeQuery("SELECT id, done, title FROM todos ORDER BY id")) { // 全件をid順に取得する
            while (rows.next()) { // 結果を1件ずつ読む
                Todo todo = new Todo(rows.getInt("id"), rows.getString("title")); // idとtitleでTodoを作る
                todo.setDone(rows.getInt("done") == 1); // done列から完了状態を設定する
                result.add(todo); // 取得したTodoをリストへ入れる
            } // 結果を読む繰り返しを閉じる
            return result; // 取得した全件を返す
        } catch (SQLException e) { // 読み込みに失敗した場合を受け取る
            throw new IllegalStateException("Todoの取得に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの読み込み処理を閉じる
    } // findAllTodosメソッドを閉じる
    static void insertTodo(Todo todo) { // TodoをSQLiteへ登録する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             PreparedStatement insert = connection.prepareStatement("INSERT INTO todos (id, done, title) VALUES (?, ?, ?)")) { // 登録SQLを準備する
            insert.setInt(1, todo.getId()); // Todoのidを設定する
            insert.setInt(2, todo.isDone() ? 1 : 0); // 完了状態を0または1で設定する
            insert.setString(3, todo.getTitle()); // Todoのタイトルを設定する
            insert.executeUpdate(); // Todoをデータベースへ登録する
        } catch (SQLException e) { // 登録に失敗した場合を受け取る
            throw new IllegalStateException("Todoの登録に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの登録処理を閉じる
    } // insertTodoメソッドを閉じる
    static boolean updateTodoDone(int id, boolean done) { // Todoの完了状態をSQLiteで更新する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             PreparedStatement update = connection.prepareStatement("UPDATE todos SET done = ? WHERE id = ?")) { // 更新SQLを準備する
            update.setInt(1, done ? 1 : 0); // 新しい完了状態を設定する
            update.setInt(2, id); // 更新するTodoのidを設定する
            return update.executeUpdate() > 0; // 更新した行があればtrueを返す
        } catch (SQLException e) { // 更新に失敗した場合を受け取る
            throw new IllegalStateException("Todoの更新に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの更新処理を閉じる
    } // updateTodoDoneメソッドを閉じる
    static boolean deleteTodo(int id) { // TodoをSQLiteから削除する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             PreparedStatement delete = connection.prepareStatement("DELETE FROM todos WHERE id = ?")) { // 削除SQLを準備する
            delete.setInt(1, id); // 削除するTodoのidを設定する
            return delete.executeUpdate() > 0; // 削除した行があればtrueを返す
        } catch (SQLException e) { // 削除に失敗した場合を受け取る
            throw new IllegalStateException("Todoの削除に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの削除処理を閉じる
    } // deleteTodoメソッドを閉じる
} // Appクラス（プログラムのまとまり）を閉じる
class Todo { // ★変更 Todo1件の番号・タイトル・完了状態をまとめるクラスを作る
    private final int id; // ★変更 Todoの番号を保存する変更しないフィールド（データの置き場所）
    private final String title; // ★変更 やることを保存する変更しないフィールド
    private boolean done; // ★変更 完了したかどうかを保存するフィールド
    Todo(int id, String title) { // ★変更 番号とタイトルを受け取ってTodoを作るコンストラクタ（作成時の処理）
        this.id = id; // ★変更 受け取った番号を保存する
        this.title = title; // ★変更 受け取ったタイトルを保存する
        this.done = false; // ★変更 完了状態を未完了から始める
    } // ★変更 Todoのコンストラクタを閉じる
    int getId() { return id; } // ★変更 Todoの番号を読み出すメソッド（処理）
    String getTitle() { return title; } // ★変更 Todoのタイトルを読み出すメソッド
    boolean isDone() { return done; } // ★変更 完了状態を読み出すメソッド
    void setDone(boolean done) { this.done = done; } // ★変更 完了状態を書き換えるメソッド
} // ★変更 Todoクラスを閉じる
