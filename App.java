import com.sun.net.httpserver.HttpServer; // Java標準の簡単なWebサーバー機能を読み込む
import java.net.InetSocketAddress; // 接続先のポート番号を指定する機能を読み込む
import java.net.URLDecoder; // URL形式の文字を元に戻す機能を読み込む
import java.nio.charset.StandardCharsets; // UTF-8など文字の形式を指定する機能を読み込む
import java.util.ArrayList; // ArrayList（項目を追加できるリスト）を使うために読み込む
import java.util.List; // List（項目を並べて扱う入れ物）を使うために読み込む
public class App { // Appという名前のクラス（プログラムのまとまり）を作る
    static List<Todo> todos = new ArrayList<>(); // ★変更 Todoを保存するList（項目を並べる入れ物）をクラスで共有する
    static int nextId = 1; // ★変更 次にTodoへ割り当てる番号を1から始める
    public static void main(String[] args) throws Exception { // mainメソッド（実行開始場所）を作り、例外（実行時の問題）を呼び出し元へ渡す
        todos.add(new Todo(nextId++, "牛乳を買う")); // ★変更 起動時のサンプルTodoを番号1で追加する
        todos.add(new Todo(nextId++, "パンを買う")); // ★変更 起動時のサンプルTodoを番号2で追加する
        Todo egg = new Todo(nextId++, "卵を買う"); // ★変更 起動時のサンプルTodoを番号2でeggに作る
        egg.setDone(true); // ★変更 卵を買うTodoを完了済みにする
        todos.add(egg); // ★変更 卵を買うTodoをListに追加する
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
                    todos.add(new Todo(nextId, title)); // ★変更 次の番号とtitleでTodoを作ってListに追加する
                    nextId++; // ★変更 次に使う番号を1つ増やす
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
                                todo.setDone(true); // ★追加 一致したTodoを完了済みにする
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
                        todos.removeIf(todo -> todo.getId() == id); // ★追加 番号が一致するTodoをListから取り除く
                    } catch (NumberFormatException e) { // ★追加 idが数字でないときは何も変更しない
                    } // ★追加 数字への変換処理を閉じる
                } // ★追加 idがある場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", "/"); // ★追加 戻り先をトップページにする
                exchange.sendResponseHeaders(303, -1); // ★追加 303（別のページへ移動する応答）を送る
                return; // ★追加 この分岐を終えてハンドラを抜ける
            } else if (path.equals("/")) { // pathがトップページ「/」と同じか調べる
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
