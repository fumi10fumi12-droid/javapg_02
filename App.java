import com.sun.net.httpserver.HttpServer; // Java標準の簡単なWebサーバー機能を読み込む
import java.net.InetSocketAddress; // 接続先のポート番号を指定する機能を読み込む
import java.net.URLDecoder; // URL形式の文字を元に戻す機能を読み込む
import java.net.URLEncoder; // URLへ安全に文字列を入れる機能を読み込む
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
                String title = formValue(body, "todo"); // URL形式のtitleを元に戻して取り出す
                String deadline = formValue(body, "deadline"); // フォームから締め切り日を取り出す
                String category = normalizeCategory(formValue(body, "category")); // フォームからカテゴリを取り出して確認する
                if (!title.isEmpty()) { // ★変更 titleが空文字でない場合だけ追加する
                    Todo todo = new Todo(nextId, title, deadline.isEmpty() ? null : deadline, category); // 番号、タイトル、締め切り日、カテゴリでTodoを作る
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
            } else if (path.equals("/delete-completed") && method.equals("POST")) { // POSTで完了済みTodoを一括削除する
                deleteCompletedTodos(); // doneが1のTodoをすべてSQLiteから削除する
                todos.removeIf(Todo::isDone); // 画面表示用の一覧からも完了済みTodoを削除する
                exchange.getResponseHeaders().set("Location", "/"); // 削除後の戻り先を一覧にする
                exchange.sendResponseHeaders(303, -1); // 一覧へ移動する応答を返す
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この分岐を終えてハンドラを抜ける
            } else if (path.equals("/edit") && method.equals("POST")) { // POSTで/editに来たときTodoタイトルを保存する
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); // フォーム内容をUTF-8で受け取る
                String idValue = formValue(body, "id"); // 編集対象のidをフォームから取り出す
                String title = formValue(body, "title"); // 新しいタイトルをフォームから取り出す
                String deadlineValue = formValue(body, "deadline"); // 新しい締め切り日をフォームから取り出す
                String deadline = deadlineValue.isEmpty() ? null : deadlineValue; // 未入力の日付は未設定として扱う
                String category = normalizeCategory(formValue(body, "category")); // 新しいカテゴリをフォームから取り出す
                try { // idを数値に変換して更新する
                    int id = Integer.parseInt(idValue); // 文字列のidを数値にする
                    if (!title.isEmpty() && updateTodo(id, title, deadline, category)) { // Todoの更新に成功したか確認する
                        for (Todo todo : todos) { // 画面表示用の一覧も更新する
                            if (todo.getId() == id) { // 編集したTodoか確認する
                                todo.setTitle(title); // 一覧内のタイトルを新しい内容にする
                                todo.setDeadline(deadline); // 一覧内の締め切り日を新しい内容にする
                                todo.setCategory(category); // 一覧内のカテゴリを新しい内容にする
                                break; // 対象が見つかったので繰り返しを終える
                            } // Todo番号の確認を閉じる
                        } // 一覧を更新する繰り返しを閉じる
                    } // 入力とDB更新の確認を閉じる
                } catch (NumberFormatException e) { // idが数字でないときは更新しない
                } // idの変換処理を閉じる
                exchange.getResponseHeaders().set("Location", "/"); // 保存後の戻り先を一覧にする
                exchange.sendResponseHeaders(303, -1); // 一覧へ移動する応答を返す
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この分岐を終えてハンドラを抜ける
            } else if (path.equals("/edit") && method.equals("GET")) { // GETで/editに来たとき編集フォームを表示する
                String query = exchange.getRequestURI().getQuery(); // URLからTodo番号を受け取る
                Todo editingTodo = null; // 編集対象を入れる場所を用意する
                if (query != null && query.startsWith("id=")) { // id指定があるか確認する
                    try { // idを数値に変換して対象を探す
                        int id = Integer.parseInt(query.substring(3)); // id=の後ろを数値にする
                        for (Todo todo : findAllTodos()) { // SQLiteから取得したTodoを調べる
                            if (todo.getId() == id) { // 番号が一致するTodoか確認する
                                editingTodo = todo; // 一致したTodoを編集対象にする
                                break; // 対象が見つかったので繰り返しを終える
                            } // Todo番号の確認を閉じる
                        } // Todoを探す繰り返しを閉じる
                    } catch (NumberFormatException e) { // idが数字でないときは対象なしにする
                    } // idの変換処理を閉じる
                } // id指定の確認を閉じる
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8"); // 編集フォームをUTF-8のHTMLで返す
                if (editingTodo == null) { // 編集対象が見つかったか確認する
                    message = "<!DOCTYPE html><html lang='ja'><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><body><p>Todoが見つかりませんでした。</p><a href='/'>一覧へ戻る</a></body></html>"; // 対象がないことと戻りリンクを表示する
                } else { // 編集対象が見つかった場合
                    message = "<!DOCTYPE html><html lang='ja'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>Todoを編集</title><style>body{margin:0;min-height:100vh;display:grid;place-items:center;padding:20px;background:linear-gradient(135deg,#e9f8f4,#eef4ff 55%,#f7f0ff);font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;color:#253a43}.edit-card{width:min(100%,520px);padding:34px;border:1px solid #dcece8;border-radius:24px;background:rgba(255,255,255,.94);box-shadow:0 22px 60px rgba(67,115,111,.14)}.eyebrow{margin:0 0 8px;color:#59a89a;font-size:12px;font-weight:800;letter-spacing:.14em}.edit-card h1{margin:0 0 24px;font-size:28px;letter-spacing:-.04em}.edit-card label{display:block;margin:15px 0 8px;color:#687f83;font-size:13px;font-weight:700}.edit-card input,.edit-card select{width:100%;padding:14px 15px;border:1px solid #cfe3df;border-radius:12px;outline:none;background:#fbfefd;color:#253a43;font:inherit}.edit-card input:focus,.edit-card select:focus{border-color:#62b9a8;box-shadow:0 0 0 4px rgba(98,185,168,.15)}.actions{display:flex;align-items:center;gap:10px;margin-top:22px}.actions button{padding:11px 20px;border:0;border-radius:11px;background:linear-gradient(135deg,#44a995,#568ed4);box-shadow:0 7px 16px rgba(68,169,149,.2);color:#fff;font:inherit;font-weight:750;cursor:pointer}.actions a{padding:10px 14px;border-radius:10px;color:#66808a;text-decoration:none;font-size:14px;font-weight:700}.actions a:hover{background:#eff7f5}@media(max-width:560px){.edit-card{padding:26px 21px}}</style></head><body><main class='edit-card'><p class='eyebrow'>TODO / RENAME</p><h1>タイトルを編集</h1><form method='post' action='/edit'><input type='hidden' name='id' value='" + editingTodo.getId() + "'><label for='title'>Todoの名前</label><input id='title' name='title' value='" + escapeHtml(editingTodo.getTitle()) + "' maxlength='200' required autofocus><label for='deadline'>締め切り日</label><input id='deadline' type='date' name='deadline' value='" + (editingTodo.getDeadline() == null ? "" : escapeHtml(editingTodo.getDeadline())) + "'><label for='category'>カテゴリ</label><select id='category' name='category'>" + categoryOptions(editingTodo.getCategory()) + "</select><div class='actions'><button type='submit'>変更を保存</button><a href='/'>キャンセル</a></div></form></main></body></html>"; // 爽やかな編集フォームにタイトル、締め切り日、カテゴリを表示する
                } // 編集対象の有無による画面表示を閉じる
            } else if ((path.equals("/") || path.equals("/search")) && method.equals("GET")) { // 一覧または検索結果を表示する
                todos = findAllTodos(); // 表示するTodoをSQLiteから取得する
                String searchTerm = ""; // 検索語を入れる場所を用意する
                if (path.equals("/search")) { // 検索ページか確認する
                    String rawQuery = exchange.getRequestURI().getRawQuery(); // URLエンコードされた検索条件を取得する
                    if (rawQuery != null) { // クエリ文字列があるか確認する
                        for (String parameter : rawQuery.split("&")) { // クエリの項目を1つずつ調べる
                            String[] parts = parameter.split("=", 2); // 項目名と値に分ける
                            if (parts.length == 2 && URLDecoder.decode(parts[0], StandardCharsets.UTF_8).equals("q")) { // q項目を見つけたか確認する
                                searchTerm = URLDecoder.decode(parts[1], StandardCharsets.UTF_8); // URLデコードした検索語を保存する
                                break; // 検索語が見つかったので繰り返しを終える
                            } // q項目の確認を閉じる
                        } // クエリ項目を調べる繰り返しを閉じる
                    } // クエリ文字列の確認を閉じる
                } // 検索ページかどうかの確認を閉じる
                int completedCount = 0; // 完了済みTodoの数を数える変数を用意する
                for (Todo todo : todos) { // Todo一覧を1件ずつ確認する
                    if (todo.isDone()) { // Todoが完了済みか確認する
                        completedCount++; // 完了済みの数を1つ増やす
                    } // 完了状態の確認を閉じる
                } // 完了済みTodoを数える繰り返しを閉じる
                String filter = "all"; // 初期状態では全Todoを表示する
                String sort = "newest"; // 初期状態では新しいTodoを先に表示する
                String categoryFilter = "all"; // 初期状態ではカテゴリを絞り込まない
                String rawQuery = exchange.getRequestURI().getRawQuery(); // URLエンコードを保ったクエリ文字列を取得する
                if (rawQuery != null) { // URLに表示条件が指定されているか調べる
                    for (String parameter : rawQuery.split("&")) { // クエリの各項目を分けて調べる
                        String[] parts = parameter.split("=", 2); // 項目名と値に分ける
                        if (parts.length != 2) { // 値が無い不正な項目か確認する
                            continue; // 不正な項目は読み飛ばす
                        } // クエリ項目の形式確認を閉じる
                        String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8); // 項目名をURLデコードする
                        String value = URLDecoder.decode(parts[1], StandardCharsets.UTF_8); // 項目値をURLデコードする
                        if (key.equals("filter")) { // 絞り込み条件の項目か調べる
                            filter = value; // filterの値を保存する
                        } else if (key.equals("sort")) { // 並び順の項目か調べる
                            sort = value; // sortの値を保存する
                        } else if (key.equals("category")) { // カテゴリの項目か調べる
                            categoryFilter = value; // categoryの値を保存する
                        } // クエリ項目の種類を閉じる
                    } // クエリ項目を調べる繰り返しを閉じる
                } // filter指定の確認を閉じる
                if (!filter.equals("all") && !filter.equals("active") && !filter.equals("done")) { // 対応していない値か確認する
                    filter = "all"; // 不明な値は全件表示に戻す
                } // filter値の確認を閉じる
                if (!sort.equals("newest") && !sort.equals("name")) { // 対応していない並び順か確認する
                    sort = "newest"; // 不明な値は新しい順に戻す
                } // sort値の確認を閉じる
                if (!isValidCategoryFilter(categoryFilter)) { // 対応していないカテゴリか確認する
                    categoryFilter = "all"; // 不明なカテゴリは全カテゴリ表示に戻す
                } // カテゴリ値の確認を閉じる
                List<Todo> visibleTodos = new ArrayList<>(); // 選択した条件に合うTodoを入れる
                for (Todo todo : todos) { // 全Todoを1件ずつ確認する
                    boolean matchesStatus = filter.equals("all") || (filter.equals("active") && !todo.isDone()) || (filter.equals("done") && todo.isDone()); // 完了状態の絞り込みに合うか調べる
                    boolean matchesSearch = searchTerm.isEmpty() || todo.getTitle().contains(searchTerm); // タイトルに検索語が含まれるか調べる
                    boolean matchesCategory = categoryFilter.equals("all") || todo.getCategory().equals(categoryFilter); // 選択カテゴリにTodoが合うか調べる
                    if (matchesStatus && matchesSearch && matchesCategory) { // 状態、検索語、カテゴリのすべてに合うTodoか確認する
                        visibleTodos.add(todo); // 表示対象へ追加する
                    } // 表示条件の確認を閉じる
                } // 表示対象を選ぶ繰り返しを閉じる
                if (sort.equals("name")) { // 名前順が選ばれているか確認する
                    java.text.Collator japaneseOrder = java.text.Collator.getInstance(java.util.Locale.JAPANESE); // 日本語用の文字比較を用意する
                    visibleTodos.sort((first, second) -> japaneseOrder.compare(first.getTitle(), second.getTitle())); // タイトルを日本語の読み順で並べる
                } else { // 新しい順が選ばれている場合
                    visibleTodos.sort((first, second) -> Integer.compare(second.getId(), first.getId())); // idの大きい新しいTodoを先に並べる
                } // 並び替え方法の分岐を閉じる
                String css = """
                    :root { color-scheme: light; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; color: #20243a; background: #f3f5fb; }
                    * { box-sizing: border-box; }
                    html { min-height: 100%; background: radial-gradient(ellipse at 12% 4%, #e5eaff 0, transparent 34%), radial-gradient(ellipse at 92% 92%, #fce7f3 0, transparent 32%), #f3f5fb; }
                    body { position: relative; max-width: 720px; margin: 56px auto; padding: 38px 42px 34px; border: 1px solid rgba(92, 103, 146, .12); border-radius: 26px; background: rgba(255, 255, 255, .94); box-shadow: 0 24px 70px rgba(43, 52, 92, .14); font-size: 16px; line-height: 1.55; }
                    body::before { position: absolute; top: 0; left: 0; width: 100%; height: 6px; background: linear-gradient(90deg, #6d5dfc, #a855f7 52%, #fb7185); content: ""; }
                    h1 { margin: 0 0 24px; color: #20243a; font-size: clamp(26px, 5vw, 34px); font-weight: 800; letter-spacing: -.04em; }
                    h1::before { display: inline-block; width: 9px; height: 31px; margin-right: 13px; border-radius: 9px; background: linear-gradient(180deg, #7665ff, #ed63a6); content: ""; vertical-align: -4px; }
                    .progress { display: flex; min-height: 84px; align-items: center; justify-content: center; gap: 7px; margin: 0 0 24px; padding: 15px 20px; border: 1px solid rgba(255, 255, 255, .28); border-radius: 20px; background: linear-gradient(112deg, #6156e8, #9254ed 54%, #ed5f9a); box-shadow: 0 12px 28px rgba(112, 82, 219, .28); color: #fff; font-size: 20px; font-weight: 750; letter-spacing: .02em; }
                    .progress strong { display: inline-grid; min-width: 56px; min-height: 56px; place-items: center; border: 1px solid rgba(255, 255, 255, .34); border-radius: 17px; background: rgba(255, 255, 255, .18); color: #fff; font-size: 30px; line-height: 1; text-shadow: 0 2px 8px rgba(39, 31, 110, .25); }
                    form { display: flex; align-items: end; gap: 10px; margin: 0 0 26px; }
                    .add-form { margin-bottom: 16px; }
                    .search-form { margin-bottom: 24px; }
                    input[name='todo'], input[name='q'] { min-width: 0; flex: 1; padding: 13px 15px; border: 1px solid #dfe3f0; border-radius: 12px; outline: none; background: #fbfcff; color: #20243a; font: inherit; transition: border-color .18s ease, box-shadow .18s ease, background .18s ease; }
                    input[name='todo']:focus, input[name='q']:focus { border-color: #8070f5; outline: 3px solid rgba(128, 112, 245, .16); background: #fff; }
                    .date-field { display: grid; gap: 4px; color: #8389a0; font-size: 11px; font-weight: 750; white-space: nowrap; }
                    input[type='date'] { min-width: 142px; padding: 11px 10px; border: 1px solid #dfe3f0; border-radius: 11px; background: #fbfcff; color: #343950; font: inherit; font-size: 13px; }
                    .category-field { display: grid; gap: 4px; color: #8389a0; font-size: 11px; font-weight: 750; white-space: nowrap; }
                    select[name='category'] { min-width: 116px; padding: 11px 10px; border: 1px solid #dfe3f0; border-radius: 11px; background: #fbfcff; color: #343950; font: inherit; font-size: 13px; }
                    button { padding: 12px 21px; border: 0; border-radius: 12px; background: linear-gradient(135deg, #6659e8, #8c55e8); box-shadow: 0 7px 16px rgba(102, 89, 232, .22); color: #fff; cursor: pointer; font: inherit; font-weight: 750; transition: transform .18s ease, box-shadow .18s ease; }
                    button:hover { transform: translateY(-2px); box-shadow: 0 10px 22px rgba(102, 89, 232, .3); }
                    .search-form button { background: linear-gradient(135deg, #3d9f91, #4e8ec7); box-shadow: 0 7px 16px rgba(61, 159, 145, .2); }
                    .search-form button:hover { box-shadow: 0 10px 22px rgba(61, 159, 145, .3); }
                    .clear-search { padding: 10px 4px; color: #7f879f; text-decoration: none; font-size: 13px; font-weight: 700; white-space: nowrap; }
                    .clear-search:hover { color: #4e8ec7; }
                    button:focus-visible, a:focus-visible { outline: 3px solid #f6a6cf; outline-offset: 3px; }
                    .filters { display: flex; width: fit-content; max-width: 100%; gap: 5px; margin: -8px 0 17px; padding: 5px; border: 1px solid #eaebf4; border-radius: 14px; background: #f5f6fb; }
                    .filters a { display: inline-flex; align-items: center; gap: 7px; padding: 8px 12px; border-radius: 10px; color: #727891; text-decoration: none; font-size: 13px; font-weight: 700; white-space: nowrap; transition: color .18s ease, background .18s ease, box-shadow .18s ease; }
                    .filters a:hover { background: rgba(255, 255, 255, .7); color: #4d4b82; }
                    .filters a.selected { background: #fff; box-shadow: 0 2px 8px rgba(45, 52, 86, .1); color: #6455dc; }
                    .filters span { min-width: 20px; padding: 1px 5px; border-radius: 7px; background: #eceef7; color: #777d96; font-size: 11px; text-align: center; }
                    .filters a.selected span { background: #eeebff; color: #6455dc; }
                    .category-filters { display: flex; flex-wrap: wrap; gap: 7px; margin: -5px 0 20px; }
                    .category-filters a { display: inline-flex; align-items: center; gap: 6px; padding: 7px 11px; border: 1px solid #e8ebf1; border-radius: 999px; background: #fff; color: #6e758b; text-decoration: none; font-size: 12px; font-weight: 700; transition: border-color .18s ease, background .18s ease, color .18s ease, transform .18s ease; }
                    .category-filters a:hover { transform: translateY(-1px); border-color: #b9ded6; color: #397e71; }
                    .category-filters a.selected { border-color: #b6ded5; background: #eaf8f4; color: #347d70; box-shadow: 0 3px 9px rgba(67, 156, 137, .1); }
                    .category-chip { display: inline-flex; width: fit-content; align-items: center; padding: 2px 8px; border: 1px solid #e2ecea; border-radius: 999px; background: #f1f8f6; color: #54877e; font-size: 11px; font-weight: 700; }
                    .sortbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 0 2px 13px; }
                    .sort-caption { color: #969bb0; font-size: 10px; font-weight: 800; letter-spacing: .14em; white-space: nowrap; }
                    .sort-options { display: flex; gap: 5px; padding: 4px; border: 1px solid #ececf4; border-radius: 12px; background: #fafaff; }
                    .sort-options a { padding: 6px 10px; border-radius: 8px; color: #858aa0; text-decoration: none; font-size: 12px; font-weight: 750; white-space: nowrap; transition: background .18s ease, color .18s ease, box-shadow .18s ease; }
                    .sort-options a:hover { color: #554bb8; }
                    .sort-options a.selected { background: #282b47; box-shadow: 0 3px 8px rgba(40, 43, 71, .18); color: #fff; }
                    .bulk-delete-form { justify-content: flex-end; margin: 21px 0 0; padding-top: 16px; border-top: 1px solid #eceef4; }
                    .bulk-delete-button { border: 1px solid #f0cfd4; background: #fff7f8; box-shadow: none; color: #b44b5b; font-size: 13px; }
                    .bulk-delete-button:hover { transform: translateY(-1px); background: #ffedef; box-shadow: 0 5px 13px rgba(180, 75, 91, .12); }
                    .bulk-delete-button:disabled, .bulk-delete-button:disabled:hover { transform: none; background: #f4f4f7; box-shadow: none; color: #a4a7b4; cursor: not-allowed; }
                    .todo-info { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 5px; overflow-wrap: anywhere; }
                    .todo-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; }
                    .todo-title { color: #30354b; font-weight: 700; }
                    .deadline { color: #548b83; font-size: 12px; font-weight: 650; }
                    .deadline.none { color: #a0a5b6; font-weight: 500; }
                    ul { display: grid; gap: 11px; margin: 0; padding: 0; list-style: none; }
                    li { display: flex; min-height: 62px; align-items: center; gap: 9px; padding: 12px 13px 12px 17px; border: 1px solid #e9ebf4; border-radius: 15px; background: linear-gradient(110deg, #fff, #fafaff); box-shadow: 0 3px 10px rgba(36, 46, 83, .035); color: #30354b; transition: transform .18s ease, border-color .18s ease, box-shadow .18s ease; }
                    li:hover { transform: translateY(-2px); border-color: #d9d5ff; box-shadow: 0 8px 20px rgba(36, 46, 83, .08); }
                    li a { flex: 0 0 auto; padding: 7px 11px; border-radius: 9px; text-decoration: none; font-size: 13px; font-weight: 750; transition: background .18s ease, transform .18s ease; }
                    li a:hover { transform: translateY(-1px); }
                    li a[href^='/edit'] { margin-left: auto; background: #edf4ff; color: #4269b2; }
                    li a[href^='/edit']:hover { background: #dfeaff; }
                    li a[href^='/done'] { background: #e8f8f1; color: #147a55; }
                    li a[href^='/done']:hover { background: #d4f3e6; }
                    li a[href^='/delete'] { background: #fff0f1; color: #c44558; }
                    li a[href^='/delete']:hover { background: #ffe0e4; }
                    body > p { margin: 0; padding: 25px 18px; border: 1px dashed #cfd3e5; border-radius: 15px; background: #fafaff; color: #747b96; text-align: center; }
                    @media (max-width: 600px) { body { margin: 18px 12px; padding: 29px 20px 24px; border-radius: 21px; } h1 { margin-bottom: 20px; } .progress { min-height: 72px; gap: 5px; padding: 12px; font-size: 17px; } .progress strong { min-width: 48px; min-height: 48px; border-radius: 14px; font-size: 26px; } form { align-items: stretch; flex-wrap: wrap; gap: 8px; } form input[name='todo'], form input[name='q'] { flex-basis: 100%; } .date-field, .category-field { flex: 1; } .filters { width: 100%; justify-content: space-between; gap: 2px; } .filters a { gap: 4px; padding: 8px 9px; font-size: 12px; } .category-filters { gap: 6px; } .category-filters a { padding: 7px 9px; font-size: 11px; } .sortbar { align-items: flex-start; flex-direction: column; gap: 7px; } .sort-options { width: 100%; } .sort-options a { flex: 1; text-align: center; } li { flex-wrap: wrap; } }
                    @media (prefers-reduced-motion: reduce) { *, *::before, *::after { scroll-behavior: auto !important; transition-duration: .01ms !important; } }
                    """; // CSS定義を閉じる
                String linkPrefix = path.equals("/search") ? "/search?q=" + URLEncoder.encode(searchTerm, StandardCharsets.UTF_8) + "&" : "/?"; // 検索中は検索語を保つリンク先を用意する
                String html = "<!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>エンジニア小林のTodo</title><style>" + css + "</style></head><body><h1>エンジニア小林のTodo</h1><div class='progress'>✨ " + todos.size() + "件中 <strong>" + completedCount + "件</strong> 完了 ✨</div><form class='add-form' method='post' action='/add'><input name='todo' placeholder='次にやることを入力' aria-label='Todo' required><label class='date-field'>締め切り日<input type='date' name='deadline' aria-label='締め切り日'></label><label class='category-field'>カテゴリ<select name='category'>" + categoryOptions("other") + "</select></label><button>追加</button></form><form class='search-form' method='get' action='/search'><input type='search' name='q' value='" + escapeHtml(searchTerm) + "' placeholder='キーワードで検索' aria-label='キーワードで検索'><button type='submit'>検索</button><a class='clear-search' href='/'>クリア</a></form>"; // 完了数、Todo追加フォーム、検索欄を表示する
                html += "<nav class='filters' aria-label='Todoの表示切り替え'><a class='" + (filter.equals("all") ? "selected" : "") + "' href='" + linkPrefix + "filter=all&category=" + categoryFilter + "&sort=" + sort + "' aria-current='" + (filter.equals("all") ? "page" : "false") + "'>全部<span>" + todos.size() + "</span></a><a class='" + (filter.equals("active") ? "selected" : "") + "' href='" + linkPrefix + "filter=active&category=" + categoryFilter + "&sort=" + sort + "' aria-current='" + (filter.equals("active") ? "page" : "false") + "'>未完了<span>" + (todos.size() - completedCount) + "</span></a><a class='" + (filter.equals("done") ? "selected" : "") + "' href='" + linkPrefix + "filter=done&category=" + categoryFilter + "&sort=" + sort + "' aria-current='" + (filter.equals("done") ? "page" : "false") + "'>完了<span>" + completedCount + "</span></a></nav>"; // 件数付きのフィルターボタンを表示する
                html += "<nav class='category-filters' aria-label='カテゴリで絞り込む'><a class='" + (categoryFilter.equals("all") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=all&sort=" + sort + "'>すべて</a><a class='" + (categoryFilter.equals("shopping") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=shopping&sort=" + sort + "'>🛒 買い物</a><a class='" + (categoryFilter.equals("work") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=work&sort=" + sort + "'>💼 仕事</a><a class='" + (categoryFilter.equals("life") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=life&sort=" + sort + "'>🏠 暮らし</a><a class='" + (categoryFilter.equals("other") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=other&sort=" + sort + "'>✦ その他</a></nav>"; // カテゴリごとの絞り込みボタンを表示する
                html += "<div class='sortbar'><span class='sort-caption'>SORT BY</span><nav class='sort-options' aria-label='Todoの並び替え'><a class='" + (sort.equals("newest") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=" + categoryFilter + "&sort=newest' aria-current='" + (sort.equals("newest") ? "page" : "false") + "'>✦ 新しい順</a><a class='" + (sort.equals("name") ? "selected" : "") + "' href='" + linkPrefix + "filter=" + filter + "&category=" + categoryFilter + "&sort=name' aria-current='" + (sort.equals("name") ? "page" : "false") + "'>あ→ん 名前順</a></nav></div>"; // 絞り込み条件を保った並び替えボタンを表示する
                if (todos.isEmpty()) { // 一覧が空かどうかを調べる
                    html += "<p>やること待ってまーす！！</p>"; // Todoが0件のときの案内を表示する
                } else if (visibleTodos.isEmpty()) { // 選択条件に合うTodoがないか調べる
                    html += searchTerm.isEmpty() ? "<p>この条件に合うTodoはありません</p>" : "<p>「" + escapeHtml(searchTerm) + "」を含むTodoはありません</p>"; // 絞り込みまたは検索結果がないことを案内する
                } else { // Todoが1件以上ある場合
                    html += "<ul>"; // Todo一覧を開始する
                    for (Todo todo : visibleTodos) { // 選択条件に合うTodoだけを順に表示する
                        String mark = ""; // ★変更 完了済みの印を入れる文字列を用意する
                        if (todo.isDone()) { // ★変更 Todoが完了済みか調べる
                            mark = " ✔"; // ★変更 完了済みならチェック印を入れる
                        } // ★変更 完了状態の確認を閉じる
                        String deadlineLabel = todo.getDeadline() == null || todo.getDeadline().isEmpty() ? "<span class='deadline none'>期限未設定</span>" : "<span class='deadline'>📅 " + escapeHtml(todo.getDeadline()) + "</span>"; // 締め切り日または未設定表示を作る
                        String categoryChip = "<span class='category-chip'>" + categoryLabel(todo.getCategory()) + "</span>"; // Todoのカテゴリを表示用ラベルにする
                        html += "<li><div class='todo-info'><span class='todo-title'>" + escapeHtml(todo.getTitle()) + mark + "</span><div class='todo-meta'>" + categoryChip + deadlineLabel + "</div></div> <a href='/edit?id=" + todo.getId() + "'>編集</a> <a href='/done?id=" + todo.getId() + "'>完了</a> <a href='/delete?id=" + todo.getId() + "'>削除</a></li>"; // タイトル、カテゴリ、締め切り、操作リンクを一覧に加える
                    } // for文（同じ処理を繰り返す書き方）を閉じる
                    html += "</ul>"; // HTMLの一覧を閉じる
                } // Todoの有無による表示を閉じる
                html += "<form class='bulk-delete-form' method='post' action='/delete-completed' onsubmit=\"return confirm('完了済みのTodoをすべて削除しますか？')\"><button class='bulk-delete-button' type='submit'" + (completedCount == 0 ? " disabled" : "") + ">完了済みを一括削除 <span>" + completedCount + "</span></button></form>"; // 件数を示した確認付き一括削除ボタンを表示する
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
        server.createContext("/api/todos", exchange -> { // Todo一覧をJSONで返すAPIの入口を登録する
            if (!exchange.getRequestURI().getPath().equals("/api/todos")) { // URLのパスが完全一致するか確認する
                exchange.sendResponseHeaders(404, -1); // 異なるパスには404を返す
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この処理を終える
            } // パス確認の処理を閉じる
            if (!exchange.getRequestMethod().equals("GET")) { // GETリクエストか確認する
                exchange.sendResponseHeaders(405, -1); // GET以外には405を返す
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この処理を終える
            } // メソッド確認の処理を閉じる
            List<Todo> apiTodos = findAllTodos(); // SQLiteからTodo全件を取得する
            StringBuilder json = new StringBuilder("["); // JSON配列を組み立てる文字列を用意する
            for (int i = 0; i < apiTodos.size(); i++) { // Todoを先頭から順に処理する
                Todo todo = apiTodos.get(i); // 現在のTodoを取り出す
                if (i > 0) { // 先頭以外のTodoか確認する
                    json.append(","); // JSON要素の区切りカンマを追加する
                } // 区切り確認の処理を閉じる
                json.append("{\"title\":\"").append(escapeJson(todo.getTitle())).append("\",\"done\":").append(todo.isDone()).append("}"); // titleとdoneをJSONオブジェクトとして追加する
            } // TodoをJSON要素にする繰り返しを閉じる
            json.append("]"); // JSON配列を閉じる
            byte[] body = json.toString().getBytes(StandardCharsets.UTF_8); // JSON本文をUTF-8のバイト列にする
            exchange.getResponseHeaders().set("Content-Type", "application/json"); // charsetなしのJSON形式を指定する
            exchange.sendResponseHeaders(200, body.length); // 成功応答と本文の長さを送る
            exchange.getResponseBody().write(body); // JSON本文を返す
            exchange.getResponseBody().close(); // 送信を終えて応答を閉じる
        }); // JSON APIの入口を登録する
        server.start(); // Webサーバーの待ち受けを始める
        System.out.println("サーバー起動: http://localhost:8080 （止めるときは Ctrl+C）"); // 指定された起動メッセージをターミナルに表示する
    } // mainメソッド（実行する処理）を閉じる
    static String normalizeCategory(String category) { // カテゴリ値を利用可能な選択肢に揃える
        if (category.equals("shopping") || category.equals("work") || category.equals("life") || category.equals("other")) { // 定義済みカテゴリか確認する
            return category; // 有効なカテゴリをそのまま返す
        } // カテゴリ値の確認を閉じる
        return "other"; // 不明な値はその他カテゴリにする
    } // normalizeCategoryメソッドを閉じる
    static boolean isValidCategoryFilter(String category) { // カテゴリ絞り込み値が有効か調べる
        return category.equals("all") || category.equals("shopping") || category.equals("work") || category.equals("life") || category.equals("other"); // 全カテゴリまたは定義済みかを返す
    } // isValidCategoryFilterメソッドを閉じる
    static String categoryLabel(String category) { // カテゴリ値を画面表示用の名前に変換する
        if (category.equals("shopping")) return "🛒 買い物"; // 買い物カテゴリの名前を返す
        if (category.equals("work")) return "💼 仕事"; // 仕事カテゴリの名前を返す
        if (category.equals("life")) return "🏠 暮らし"; // 暮らしカテゴリの名前を返す
        return "✦ その他"; // その他カテゴリの名前を返す
    } // categoryLabelメソッドを閉じる
    static String categoryOptions(String selectedCategory) { // カテゴリ選択肢のHTMLを作る
        String selected = normalizeCategory(selectedCategory); // 選択中のカテゴリを有効な値に揃える
        return categoryOption("shopping", "🛒 買い物", selected) + categoryOption("work", "💼 仕事", selected) + categoryOption("life", "🏠 暮らし", selected) + categoryOption("other", "✦ その他", selected); // 4つのカテゴリ選択肢を返す
    } // categoryOptionsメソッドを閉じる
    static String categoryOption(String value, String label, String selectedCategory) { // HTMLのカテゴリ選択肢を1つ作る
        String selected = value.equals(selectedCategory) ? " selected" : ""; // 選択中のカテゴリならselected属性を付ける
        return "<option value='" + value + "'" + selected + ">" + label + "</option>"; // カテゴリのoption要素を返す
    } // categoryOptionメソッドを閉じる
    static String formValue(String body, String key) { // URLエンコードされたフォームから指定名の値を取り出す
        for (String pair : body.split("&")) { // フォームの項目を1つずつ調べる
            String[] parts = pair.split("=", 2); // 項目名と値に分ける
            if (parts.length == 2 && URLDecoder.decode(parts[0], StandardCharsets.UTF_8).equals(key)) { // 項目名が目的の名前か確認する
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8); // デコードした値を返す
            } // 項目名の確認を閉じる
        } // フォーム項目を調べる繰り返しを閉じる
        return ""; // 指定された項目が無い場合は空文字を返す
    } // formValueメソッドを閉じる
    static String escapeHtml(String value) { // HTMLへ安全に埋め込めるよう特殊文字を変換する
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;"); // HTMLで意味を持つ文字を置き換える
    } // escapeHtmlメソッドを閉じる
    static String escapeJson(String value) { // JSON文字列内で特別な意味を持つ文字をエスケープする
        StringBuilder escaped = new StringBuilder(); // エスケープ後の文字列を作る
        for (int i = 0; i < value.length(); i++) { // 文字列を1文字ずつ調べる
            char c = value.charAt(i); // 現在の文字を取り出す
            switch (c) { // 文字の種類に応じて変換する
                case '"': escaped.append("\\\""); break; // 二重引用符をエスケープする
                case '\\': escaped.append("\\\\"); break; // バックスラッシュをエスケープする
                case '\b': escaped.append("\\b"); break; // バックスペースをエスケープする
                case '\f': escaped.append("\\f"); break; // フォームフィードをエスケープする
                case '\n': escaped.append("\\n"); break; // 改行をエスケープする
                case '\r': escaped.append("\\r"); break; // 復帰文字をエスケープする
                case '\t': escaped.append("\\t"); break; // タブをエスケープする
                default: // それ以外の文字を調べる
                    if (c < 0x20) { // JSON文字列に直接書けない制御文字か確認する
                        escaped.append(String.format("\\u%04x", (int) c)); // 制御文字をUnicodeエスケープにする
                    } else { // そのまま書ける文字の場合
                        escaped.append(c); // 元の文字を追加する
                    } // 制御文字かどうかの分岐を閉じる
            } // 文字種類ごとの変換を閉じる
        } // 文字列を調べる繰り返しを閉じる
        return escaped.toString(); // エスケープした文字列を返す
    } // escapeJsonメソッドを閉じる
    static void initializeDatabase() throws Exception { // SQLiteファイルとTodoテーブルを準備する
        try (Connection connection = DriverManager.getConnection(DB_URL)) { // todos.dbへ接続する
            boolean tableExisted; // 初回移行が必要か記録する
            try (Statement statement = connection.createStatement(); // SQL実行用の道具を作る
                 ResultSet result = statement.executeQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='todos'")) { // todosテーブルの有無を調べる
                tableExisted = result.next(); // 既にテーブルがあれば初回ではないと記録する
            } // テーブル確認用の道具を閉じる
            try (Statement statement = connection.createStatement()) { // テーブル作成用の道具を作る
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS todos (id INTEGER PRIMARY KEY, done INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL, deadline TEXT, category TEXT NOT NULL DEFAULT 'other')"); // 締め切り日とカテゴリ列を含むTodoテーブルを作る
            } // テーブル作成用の道具を閉じる
            boolean hasDeadline = false; // 締め切り日列があるか記録する
            boolean hasCategory = false; // カテゴリ列があるか記録する
            try (Statement statement = connection.createStatement(); // テーブル構造を調べる道具を作る
                 ResultSet columns = statement.executeQuery("PRAGMA table_info(todos)")) { // todosテーブルの列一覧を取得する
                while (columns.next()) { // 列を1つずつ確認する
                    if (columns.getString("name").equals("deadline")) { // deadline列か確認する
                        hasDeadline = true; // 列があることを記録する
                    } else if (columns.getString("name").equals("category")) { // category列か確認する
                        hasCategory = true; // カテゴリ列があることを記録する
                    } // 列名の確認を閉じる
                } // 列一覧を確認する繰り返しを閉じる
            } // テーブル構造の確認を閉じる
            if (!hasDeadline) { // 既存テーブルに締め切り日列がないか確認する
                try (Statement statement = connection.createStatement()) { // 列追加用のSQLを実行する道具を作る
                    statement.executeUpdate("ALTER TABLE todos ADD COLUMN deadline TEXT"); // 既存テーブルへ締め切り日列を追加する
                } // 列追加用の道具を閉じる
            } // 既存テーブルの更新処理を閉じる
            if (!hasCategory) { // 既存テーブルにカテゴリ列がないか確認する
                try (Statement statement = connection.createStatement()) { // カテゴリ列追加用の道具を作る
                    statement.executeUpdate("ALTER TABLE todos ADD COLUMN category TEXT NOT NULL DEFAULT 'other'"); // 既存Todoをその他カテゴリとして保ったまま列を追加する
                } // カテゴリ列追加用の道具を閉じる
            } // 既存テーブルへのカテゴリ列追加を閉じる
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
             ResultSet rows = statement.executeQuery("SELECT id, done, title, deadline, category FROM todos ORDER BY id")) { // 全件をid順に取得する
            while (rows.next()) { // 結果を1件ずつ読む
                Todo todo = new Todo(rows.getInt("id"), rows.getString("title"), rows.getString("deadline"), rows.getString("category")); // id、title、締め切り日、カテゴリでTodoを作る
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
             PreparedStatement insert = connection.prepareStatement("INSERT INTO todos (id, done, title, deadline, category) VALUES (?, ?, ?, ?, ?)")) { // 登録SQLを準備する
            insert.setInt(1, todo.getId()); // Todoのidを設定する
            insert.setInt(2, todo.isDone() ? 1 : 0); // 完了状態を0または1で設定する
            insert.setString(3, todo.getTitle()); // Todoのタイトルを設定する
            insert.setString(4, todo.getDeadline()); // Todoの締め切り日を設定する
            insert.setString(5, todo.getCategory()); // Todoのカテゴリを設定する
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
    static boolean updateTodo(int id, String title, String deadline, String category) { // Todoのタイトル、締め切り日、カテゴリをSQLiteで更新する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             PreparedStatement update = connection.prepareStatement("UPDATE todos SET title = ?, deadline = ?, category = ? WHERE id = ?")) { // Todo項目を更新するSQLを準備する
            update.setString(1, title); // 新しいタイトルを設定する
            update.setString(2, deadline); // 新しい締め切り日を設定する
            update.setString(3, category); // 新しいカテゴリを設定する
            update.setInt(4, id); // 更新するTodoのidを設定する
            return update.executeUpdate() > 0; // 更新した行があればtrueを返す
        } catch (SQLException e) { // 更新に失敗した場合を受け取る
            throw new IllegalStateException("Todoの更新に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteのTodo更新処理を閉じる
    } // updateTodoメソッドを閉じる
    static boolean deleteTodo(int id) { // TodoをSQLiteから削除する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             PreparedStatement delete = connection.prepareStatement("DELETE FROM todos WHERE id = ?")) { // 削除SQLを準備する
            delete.setInt(1, id); // 削除するTodoのidを設定する
            return delete.executeUpdate() > 0; // 削除した行があればtrueを返す
        } catch (SQLException e) { // 削除に失敗した場合を受け取る
            throw new IllegalStateException("Todoの削除に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの削除処理を閉じる
    } // deleteTodoメソッドを閉じる
    static int deleteCompletedTodos() { // 完了済みTodoをすべてSQLiteから削除する
        try (Connection connection = DriverManager.getConnection(DB_URL); // todos.dbへ接続する
             Statement statement = connection.createStatement()) { // SQL実行用の道具を作る
            return statement.executeUpdate("DELETE FROM todos WHERE done = 1"); // 完了済みの行だけ削除し削除件数を返す
        } catch (SQLException e) { // 削除に失敗した場合を受け取る
            throw new IllegalStateException("完了済みTodoの一括削除に失敗しました", e); // 失敗理由を知らせる
        } // SQLiteの一括削除処理を閉じる
    } // deleteCompletedTodosメソッドを閉じる
} // Appクラス（プログラムのまとまり）を閉じる
class Todo { // ★変更 Todo1件の番号・タイトル・完了状態をまとめるクラスを作る
    private final int id; // ★変更 Todoの番号を保存する変更しないフィールド（データの置き場所）
    private String title; // Todoのタイトルを保存するフィールド
    private String deadline; // Todoの締め切り日を保存するフィールド
    private String category; // Todoのカテゴリを保存するフィールド
    private boolean done; // ★変更 完了したかどうかを保存するフィールド
    Todo(int id, String title, String deadline, String category) { // 番号、タイトル、締め切り日、カテゴリでTodoを作る
        this.id = id; // ★変更 受け取った番号を保存する
        this.title = title; // ★変更 受け取ったタイトルを保存する
        this.deadline = deadline; // 締め切り日を保存する
        this.category = category; // カテゴリを保存する
        this.done = false; // ★変更 完了状態を未完了から始める
    } // ★変更 Todoのコンストラクタを閉じる
    int getId() { return id; } // ★変更 Todoの番号を読み出すメソッド（処理）
    String getTitle() { return title; } // ★変更 Todoのタイトルを読み出すメソッド
    void setTitle(String title) { this.title = title; } // Todoのタイトルを書き換えるメソッド
    String getDeadline() { return deadline; } // 締め切り日を読み出すメソッド
    void setDeadline(String deadline) { this.deadline = deadline; } // 締め切り日を書き換えるメソッド
    String getCategory() { return category; } // カテゴリを読み出すメソッド
    void setCategory(String category) { this.category = category; } // カテゴリを書き換えるメソッド
    boolean isDone() { return done; } // ★変更 完了状態を読み出すメソッド
    void setDone(boolean done) { this.done = done; } // ★変更 完了状態を書き換えるメソッド
} // ★変更 Todoクラスを閉じる
