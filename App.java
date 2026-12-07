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
                int addedId = -1; // 今回追加されたTodoの番号を記録する
                String deadline = formValue(body, "deadline"); // フォームから締め切り日を取り出す
                String category = normalizeCategory(formValue(body, "category")); // フォームからカテゴリを取り出して確認する
                if (!title.isEmpty()) { // ★変更 titleが空文字でない場合だけ追加する
                    Todo todo = new Todo(nextId, title, deadline.isEmpty() ? null : deadline, category); // 番号、タイトル、締め切り日、カテゴリでTodoを作る
                    insertTodo(todo); // TodoをSQLiteへ登録する
                    todos.add(todo); // 画面表示用の一覧にもTodoを追加する
                    addedId = todo.getId(); // 追加したTodoを画面でアニメーション表示する番号として記録する
                    nextId++; // 次に使う番号を1つ増やす
                } // 空でない場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", addedId > 0 ? "/?added=" + addedId : "/"); // 追加したTodoの番号付きで一覧へ戻す
                exchange.sendResponseHeaders(303, -1); // 303（別のページへ移動する応答）を送る
                exchange.close(); // このアクセスへの応答を閉じる
                return; // この分岐を終えてハンドラを抜ける
            } else if ((path.equals("/done") || path.equals("/undo")) && method.equals("GET")) { // GETで完了または未完了へ戻す操作を受け取る
                boolean completed = path.equals("/done"); // /doneなら完了、/undoなら未完了にする値を決める
                boolean celebrate = false; // 最後のTodoを新たに完了したときに祝うかを記録する
                String query = exchange.getRequestURI().getQuery(); // ★追加 URLの?以降にあるidを受け取る
                if (query != null && query.startsWith("id=") && query.length() > 3) { // ★追加 idがあり、値が空でないことを確認する
                    try { // ★追加 idを数に変える処理を試す
                        int id = Integer.parseInt(query.substring(3)); // ★追加 id=の後ろを数に変える
                        for (Todo todo : todos) { // ★追加 Todoを1件ずつ調べる
                            if (todo.getId() == id) { // ★追加 Todoの番号が指定された番号と一致するか調べる
                                boolean wasDone = todo.isDone(); // 操作前に完了済みだったか覚えておく
                                updateTodoDone(id, completed); // SQLite上のTodoを指定された完了状態へ更新する
                                todo.setDone(completed); // 画面表示用の一覧も同じ完了状態にする
                                celebrate = completed && !wasDone && !todos.isEmpty() && todos.stream().allMatch(Todo::isDone); // 全件が完了へ切り替わった時だけ祝う
                                break; // ★追加 一致したTodoが見つかったので繰り返しを終える
                            } // ★追加 番号の確認を閉じる
                        } // ★追加 Todoを調べる繰り返しを閉じる
                    } catch (NumberFormatException e) { // ★追加 idが数字でないときは何も変更しない
                    } // ★追加 数字への変換処理を閉じる
                } // ★追加 idがある場合の処理を閉じる
                exchange.getResponseHeaders().set("Location", celebrate ? "/?celebrate=1" : "/"); // 最後の完了時だけ祝福表示を付けて戻す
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
                    message = "<!DOCTYPE html><html lang='ja'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>Todoを編集</title><script>try{if(localStorage.getItem('todo-theme')==='dark')document.documentElement.classList.add('dark-mode');const d=localStorage.getItem('todo-design');if(['default','young-women','young-men','mid-men','mid-women','senior'].includes(d))document.documentElement.dataset.design=d;else document.documentElement.dataset.design='default'}catch(e){document.documentElement.dataset.design='default'}</script><style>body{margin:0;min-height:100vh;display:grid;place-items:center;padding:20px;background:linear-gradient(135deg,#e9f8f4,#eef4ff 55%,#f7f0ff);font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;color:#253a43}.edit-card{width:min(100%,520px);padding:34px;border:1px solid #dcece8;border-radius:24px;background:rgba(255,255,255,.94);box-shadow:0 22px 60px rgba(67,115,111,.14)}.eyebrow{margin:0 0 8px;color:#59a89a;font-size:12px;font-weight:800;letter-spacing:.14em}.edit-card h1{margin:0 0 24px;font-size:28px;letter-spacing:-.04em}.edit-card label{display:block;margin:15px 0 8px;color:#687f83;font-size:13px;font-weight:700}.edit-card input,.edit-card select{width:100%;padding:14px 15px;border:1px solid #cfe3df;border-radius:12px;outline:none;background:#fbfefd;color:#253a43;font:inherit}.edit-card input:focus,.edit-card select:focus{border-color:#62b9a8;box-shadow:0 0 0 4px rgba(98,185,168,.15)}.actions{display:flex;align-items:center;gap:10px;margin-top:22px}.actions button{padding:11px 20px;border:0;border-radius:11px;background:linear-gradient(135deg,#44a995,#568ed4);box-shadow:0 7px 16px rgba(68,169,149,.2);color:#fff;font:inherit;font-weight:750;cursor:pointer}.actions a{padding:10px 14px;border-radius:10px;color:#66808a;text-decoration:none;font-size:14px;font-weight:700}.actions a:hover{background:#eff7f5}@media(max-width:560px){.edit-card{padding:26px 21px}}html.dark-mode{color-scheme:dark;background:#141823}html.dark-mode body{background:linear-gradient(135deg,#202a32,#202337 55%,#30243a);color:#e9ebf6}html.dark-mode .edit-card{border-color:#42465a;background:rgba(29,32,47,.97);box-shadow:0 22px 60px rgba(0,0,0,.38)}html.dark-mode .edit-card h1{color:#f3f0ff}html.dark-mode .edit-card label{color:#afb5c6}html.dark-mode .edit-card input,html.dark-mode .edit-card select{border-color:#484b60;background:#262939;color:#eef0fa}html.dark-mode .actions a{color:#b7c3d1}.theme-toggle{display:block;margin:0 0 10px auto;padding:8px 13px;border:1px solid #e7e3fa;border-radius:999px;background:#f5f3ff;color:#6155b0;font-size:12px;font-weight:800;cursor:pointer}html.dark-mode .theme-toggle{border-color:#514b72;background:#302d49;color:#e0d9ff}</style></head><body><main class='edit-card'><p class='eyebrow'>TODO / RENAME</p><button id='theme-toggle' class='theme-toggle' type='button' aria-pressed='false'>🌙 ダーク</button><h1>タイトルを編集</h1><form method='post' action='/edit'><input type='hidden' name='id' value='" + editingTodo.getId() + "'><label for='title'>Todoの名前</label><input id='title' name='title' value='" + escapeHtml(editingTodo.getTitle()) + "' maxlength='200' required autofocus><label for='deadline'>締め切り日</label><input id='deadline' type='date' name='deadline' value='" + (editingTodo.getDeadline() == null ? "" : escapeHtml(editingTodo.getDeadline())) + "'><label for='category'>カテゴリ</label><select id='category' name='category'>" + categoryOptions(editingTodo.getCategory()) + "</select><div class='actions'><button type='submit'>変更を保存</button><a href='/'>キャンセル</a></div></form><script>const themeToggle=document.getElementById('theme-toggle');if(themeToggle){const updateThemeButton=function(){const isDark=document.documentElement.classList.contains('dark-mode');themeToggle.textContent=isDark?'☀️ ライト': '🌙 ダーク';themeToggle.setAttribute('aria-pressed',String(isDark))};updateThemeButton();themeToggle.addEventListener('click',function(){const isDark=!document.documentElement.classList.contains('dark-mode');document.documentElement.classList.toggle('dark-mode',isDark);try{localStorage.setItem('todo-theme',isDark?'dark':'light')}catch(e){}updateThemeButton()})}</script></main></body></html>"; // 爽やかな編集フォームにタイトル、締め切り日、カテゴリを表示する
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
                boolean showCelebration = false; // 今回のページで祝福演出を出すかを記録する
                int addedTodoId = -1; // 追加直後に動かすTodoの番号を記録する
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
                        } else if (key.equals("added")) { // 新しく追加されたTodoの番号か調べる
                            try { addedTodoId = Integer.parseInt(value); } catch (NumberFormatException e) { addedTodoId = -1; } // 番号が数値なら保存し、不正なら無効にする
                        } else if (key.equals("celebrate") && value.equals("1")) { // 最後のTodo完了後の表示か調べる
                            showCelebration = true; // 祝福演出を表示する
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
                    #bulk-crash-overlay { position: fixed; inset: 0; z-index: 12000; overflow: hidden; opacity: 0; pointer-events: none; background: repeating-linear-gradient(0deg, rgba(255,255,255,.14) 0 2px, transparent 2px 8px), #050509; }
                    #bulk-crash-overlay::before, #bulk-crash-overlay::after { position: absolute; inset: 0; content: ""; }
                    #bulk-crash-overlay::before { background: linear-gradient(90deg, rgba(255,0,76,.55), transparent 38%, rgba(0,220,255,.48)); mix-blend-mode: screen; }
                    #bulk-crash-overlay::after { background: repeating-linear-gradient(0deg, transparent 0 17%, rgba(255,255,255,.28) 17% 18%, transparent 18% 31%); }
                    #bulk-crash-overlay.active { animation: bulk-crash-glitch .82s steps(1,end) forwards; }
                    #bulk-crash-overlay.active::before { animation: bulk-crash-slice .82s steps(1,end) forwards; }
                    body.bulk-crashing > :not(#bulk-crash-overlay) { animation: bulk-crash-shake .82s steps(2,end) both; }
                    @keyframes bulk-crash-glitch { 0%,100% { opacity: 0; } 12% { opacity: .92; background-color: #050509; } 25% { opacity: .36; background-color: #f0004c; } 39% { opacity: .96; background-color: #000; } 53% { opacity: .48; background-color: #00bcd4; } 68% { opacity: .88; background-color: #08080d; } 84% { opacity: .22; background-color: #fff; } }
                    @keyframes bulk-crash-slice { 0%,100% { transform: none; clip-path: inset(0); } 18% { transform: translateX(-18px); clip-path: inset(12% 0 73%); } 34% { transform: translateX(22px); clip-path: inset(39% 0 43%); } 52% { transform: translateX(-12px); clip-path: inset(69% 0 17%); } 73% { transform: translateX(9px); clip-path: inset(24% 0 61%); } }
                    @keyframes bulk-crash-shake { 0%,100% { transform: translate(0); filter: none; } 15% { transform: translate(-10px,4px) skewX(-1deg); filter: contrast(1.8) saturate(2); } 30% { transform: translate(9px,-3px) skewX(1deg); filter: invert(.2) contrast(2); } 47% { transform: translate(-6px,2px); filter: grayscale(1) contrast(1.8); } 64% { transform: translate(5px,-2px); filter: hue-rotate(100deg); } 80% { transform: translate(-2px,1px); filter: contrast(1.25); } }
                    .delete-particle-layer { position:fixed; inset:0; z-index:13000; overflow:hidden; pointer-events:none; }
                    .delete-particle { position:absolute; display:block; border-radius:2px; opacity:1; animation:todo-particle-scatter .82s cubic-bezier(.16,.65,.35,1) var(--delay) forwards; will-change:transform,opacity; }
                    @keyframes todo-particle-scatter { to { opacity:0; filter:blur(1.5px); transform:translate3d(var(--dx),var(--dy),0) rotate(var(--spin)) scale(.12); } }
                    li.disintegrating { z-index:4; pointer-events:none; transform-origin:center; animation:todo-particle-source .8s ease-out forwards; }
                    @keyframes todo-particle-source { 0% { opacity:1; transform:scale(1); filter:blur(0); } 28% { opacity:.82; transform:scale(.99); filter:blur(.3px); } 100% { opacity:0; transform:scale(.96); filter:blur(4px); } }
                    .todo-arriving { z-index:120; opacity:0; transform-origin:center; }
                    .todo-insertion-slot { position:fixed; z-index:110; display:grid; box-sizing:border-box; place-items:center; border:2px dashed var(--accent); border-radius:var(--radius); background:var(--accent-soft); color:var(--ink); font-size:14px; font-weight:800; letter-spacing:.04em; pointer-events:none; opacity:0; }
                    @media (prefers-reduced-motion:reduce) { .todo-arriving { z-index:auto; opacity:1; } }
                    #celebration { position: fixed; inset: 0; z-index: 11000; display: none; align-items: center; justify-content: center; overflow: hidden; padding: 22px; background: radial-gradient(circle at 50% 35%, #5848a8 0, #211b48 54%, #090817 100%); color: #fff; text-align: center; }
                    #celebration.active { display: flex; animation: party-appear .45s ease-out both; }
                    .celebration-card { position: relative; z-index: 1; width: min(100%, 850px); padding: clamp(28px, 6vw, 54px); border: 1px solid rgba(255,255,255,.24); border-radius: 32px; background: rgba(255,255,255,.1); box-shadow: 0 30px 100px rgba(0,0,0,.35); backdrop-filter: blur(8px); }
                    .celebration-stars { color: #ffe27a; font-size: 24px; letter-spacing: .22em; }
                    .celebration-card h2 { margin: 12px 0; color: #fff; font-size: clamp(32px, 8vw, 68px); letter-spacing: .035em; text-shadow: 0 5px 24px rgba(255,210,90,.35); }
                    .celebration-card p { margin: 8px 0; color: #f1edff; font-size: clamp(16px, 3vw, 23px); font-weight: 700; }
                    .party-rainbow { display: block; width: min(100%, 460px); height: auto; margin: 8px auto -8px; overflow: visible; filter: drop-shadow(0 8px 18px rgba(255,220,120,.22)); }
                    .party-crowd { margin: 8px 0; font-size: clamp(42px, 9vw, 82px); line-height: 1.4; animation: party-bounce .8s ease-in-out infinite alternate; }
                    .celebration-card .party-caption { color: #ffe8a3; font-size: clamp(14px, 2.5vw, 18px); }
                    .party-confetti { position: absolute; inset: 0; overflow: hidden; pointer-events: none; }
                    .party-confetti i { position: absolute; top: -22px; width: 9px; height: 16px; border-radius: 2px; background: var(--confetti-color); animation: confetti-fall var(--fall-time) linear var(--fall-delay) infinite; }
                    @keyframes party-appear { from { opacity: 0; transform: scale(.94); } to { opacity: 1; transform: scale(1); } }
                    @keyframes party-bounce { to { transform: translateY(-12px) scale(1.035); } }
                    @keyframes confetti-fall { to { transform: translateY(110vh) rotate(720deg); } }
                    body::before { position: absolute; top: 0; left: 0; width: 100%; height: 6px; background: linear-gradient(90deg, #6d5dfc, #a855f7 52%, #fb7185); content: ""; }
                    h1 { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; gap: 8px clamp(8px, 1.8vw, 17px); margin: 0 0 24px; padding: 4px 8px; color: #20243a; font-size: clamp(24px, 5vw, 34px); font-weight: 800; letter-spacing: -.04em; line-height: 1.35; text-align: center; }
                    .brand-ja { display: inline-block; white-space: nowrap; font-family: "Hiragino Maru Gothic ProN", "Arial Rounded MT Bold", sans-serif; font-weight: 900; color: #f45e9b; letter-spacing: .025em; -webkit-text-stroke: 1px rgba(255,255,255,.75); text-shadow: 2px 3px 0 #ffd5e7, 0 6px 14px rgba(227,84,145,.18); transform: rotate(-2deg); }
                    .brand-signature { display: inline-block; white-space: nowrap; font-family: "Snell Roundhand", "Segoe Script", "Brush Script MT", cursive; font-size: 1.02em; font-style: italic; font-weight: 500; color: #6556c9; letter-spacing: .01em; text-shadow: 0 2px 0 rgba(255,255,255,.8); }
                    .brand-todo { position: relative; display: inline-flex; align-items: center; padding: .13em .56em .19em; border: 2px solid #ffb6cf; border-radius: 17px 14px 18px 13px; background: linear-gradient(135deg, #fff3a8, #ffd8e9); box-shadow: 0 4px 0 #f5a5c4, 0 8px 16px rgba(218,91,145,.17); color: #d84d88; font-family: "Hiragino Maru Gothic ProN", "Arial Rounded MT Bold", sans-serif; font-size: .72em; font-weight: 950; letter-spacing: .06em; white-space: nowrap; transform: rotate(1.5deg); }
                    .brand-todo::before, .brand-todo::after { position: absolute; font-size: .42em; line-height: 1; }
                    .brand-todo::before { top: -.55em; left: .15em; color: #6556c9; content: "✦"; }
                    .brand-todo::after { right: .12em; bottom: -.55em; color: #ff9c33; content: "✧"; }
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
                    .todo-illustration { display: grid; width: 34px; height: 34px; flex: 0 0 34px; place-items: center; border: 1px solid #ececf4; border-radius: 11px; background: linear-gradient(145deg, #f8f7ff, #eefaff); box-shadow: inset 0 1px 0 #fff; font-size: 21px; transition: transform .18s ease; }
                    li:hover .todo-illustration { transform: rotate(-7deg) scale(1.08); }
                    .deadline { color: #548b83; font-size: 12px; font-weight: 650; }
                    .deadline.none { color: #a0a5b6; font-weight: 500; }
                    ul { display: grid; gap: 11px; margin: 0; padding: 0; list-style: none; }
                    li { position: relative; display: flex; min-height: 62px; align-items: center; gap: 9px; padding: 12px 13px 12px 17px; border: 1px solid #e9ebf4; border-radius: 15px; background: linear-gradient(110deg, #fff, #fafaff); box-shadow: 0 3px 10px rgba(36, 46, 83, .035); color: #30354b; transition: transform .18s ease, border-color .18s ease, box-shadow .18s ease; }
                    li:hover { transform: translateY(-2px); border-color: #d9d5ff; box-shadow: 0 8px 20px rgba(36, 46, 83, .08); }
                    li a { flex: 0 0 auto; padding: 7px 11px; border-radius: 9px; text-decoration: none; font-size: 13px; font-weight: 750; transition: background .18s ease, transform .18s ease; }
                    li a:hover { transform: translateY(-1px); }
                    li a[href^='/edit'] { margin-left: auto; background: #edf4ff; color: #4269b2; }
                    li a[href^='/edit']:hover { background: #dfeaff; }
                    li a[href^='/done'] { background: #e8f8f1; color: #147a55; }
                    li a[href^='/done']:hover { background: #d4f3e6; }
                    li a[href^='/undo'] { border: 1px solid #edf0f0; background: #fbfcfc; color: #a4afb0; font-weight: 600; }
                    li a[href^='/undo']:hover { border-color: #d8e9e5; background: #f1f8f6; color: #66817b; }
                    li a[href^='/delete'] { background: #fff0f1; color: #c44558; }
                    li a[href^='/delete']:hover { background: #ffe0e4; }
                    body > p { margin: 0; padding: 25px 18px; border: 1px dashed #cfd3e5; border-radius: 15px; background: #fafaff; color: #747b96; text-align: center; }
                    @media (max-width: 600px) { body { margin: 18px 12px; padding: 29px 20px 24px; border-radius: 21px; } h1 { margin-bottom: 20px; } .progress { min-height: 72px; gap: 5px; padding: 12px; font-size: 17px; } .progress strong { min-width: 48px; min-height: 48px; border-radius: 14px; font-size: 26px; } form { align-items: stretch; flex-wrap: wrap; gap: 8px; } form input[name='todo'], form input[name='q'] { flex-basis: 100%; } .date-field, .category-field { flex: 1; } .filters { width: 100%; justify-content: space-between; gap: 2px; } .filters a { gap: 4px; padding: 8px 9px; font-size: 12px; } .category-filters { gap: 6px; } .category-filters a { padding: 7px 9px; font-size: 11px; } .sortbar { align-items: flex-start; flex-direction: column; gap: 7px; } .sort-options { width: 100%; } .sort-options a { flex: 1; text-align: center; } li { flex-wrap: wrap; } }
                    @media (prefers-reduced-motion: reduce) { *, *::before, *::after { scroll-behavior: auto !important; transition-duration: .01ms !important; } }
                    .theme-toggle { display: block; margin: -10px 0 18px auto; padding: 8px 13px; border: 1px solid #e7e3fa; border-radius: 999px; background: #f5f3ff; color: #6155b0; box-shadow: none; font-size: 12px; font-weight: 800; }
                    .theme-toggle:hover { transform: translateY(-1px); box-shadow: 0 5px 12px rgba(97,85,176,.15); }
                    html.dark-mode { color-scheme: dark; color: #edf0fa; background: radial-gradient(ellipse at 12% 4%, #292641 0, transparent 34%), radial-gradient(ellipse at 92% 92%, #3a2639 0, transparent 32%), #12141e; }
                    html.dark-mode body { border-color: rgba(190,195,230,.16); background: rgba(29,32,47,.97); box-shadow: 0 24px 70px rgba(0,0,0,.38); color: #e9ebf6; }
                    html.dark-mode h1 { color: #f3f0ff; }
                    html.dark-mode .theme-toggle { border-color: #514b72; background: #302d49; color: #e0d9ff; }
                    html.dark-mode .theme-toggle:hover { background: #3a3658; box-shadow: 0 5px 12px rgba(0,0,0,.25); }
                    html.dark-mode input[name='todo'], html.dark-mode input[name='q'], html.dark-mode input[type='date'], html.dark-mode select[name='category'] { border-color: #484b60; background: #262939; color: #eef0fa; }
                    html.dark-mode input[name='todo']::placeholder, html.dark-mode input[name='q']::placeholder { color: #9298ad; }
                    html.dark-mode input[name='todo']:focus, html.dark-mode input[name='q']:focus { background: #2b2e40; }
                    html.dark-mode .date-field, html.dark-mode .category-field { color: #aeb3c8; }
                    html.dark-mode .clear-search { color: #b0b5c9; }
                    html.dark-mode .filters { border-color: #3b3e52; background: #252839; }
                    html.dark-mode .filters a { color: #b8bdd0; }
                    html.dark-mode .filters a.selected { background: #393451; color: #e0d9ff; }
                    html.dark-mode .filters span { background: #383b4d; color: #c3c6d6; }
                    html.dark-mode .category-filters a { border-color: #41445a; background: #292c3e; color: #c3c6d5; }
                    html.dark-mode .category-filters a.selected { border-color: #496d66; background: #263c3a; color: #a6ddd0; }
                    html.dark-mode .sort-caption { color: #a1a6bb; }
                    html.dark-mode .sort-options { border-color: #41445a; background: #282b3d; }
                    html.dark-mode .sort-options a { color: #b1b5c8; }
                    html.dark-mode .sort-options a.selected { background: #6358b7; color: #fff; }
                    html.dark-mode li { border-color: #383b51; background: linear-gradient(110deg, #292c3f, #242737); box-shadow: 0 3px 10px rgba(0,0,0,.18); color: #e7e9f5; }
                    html.dark-mode li:hover { border-color: #625a91; box-shadow: 0 8px 20px rgba(0,0,0,.28); }
                    html.dark-mode .todo-title { color: #f0eff9; }
                    html.dark-mode .todo-illustration { border-color: #49495d; background: linear-gradient(145deg, #323144, #253243); }
                    html.dark-mode .category-chip { border-color: #3b5552; background: #263a39; color: #a8dbd0; }
                    html.dark-mode .deadline { color: #8ed4c7; }
                    html.dark-mode .deadline.none { color: #a0a5b6; }
                    html.dark-mode li a[href^='/edit'] { background: #303b53; color: #b7ceff; }
                    html.dark-mode li a[href^='/edit']:hover { background: #394866; }
                    html.dark-mode li a[href^='/done'] { background: #263f38; color: #8de0b7; }
                    html.dark-mode li a[href^='/done']:hover { background: #315447; }
                    html.dark-mode li a[href^='/undo'] { border-color: #414552; background: #2b2d39; color: #b0b6bb; }
                    html.dark-mode li a[href^='/undo']:hover { border-color: #496d66; background: #263c3a; color: #a6ddd0; }
                    html.dark-mode li a[href^='/delete'] { background: #482d39; color: #ffb2be; }
                    html.dark-mode li a[href^='/delete']:hover { background: #5b3443; }
                    html.dark-mode body > p { border-color: #46495d; background: #282b3d; color: #bbc0d2; }
                    html.dark-mode .bulk-delete-button { border-color: #68424f; background: #392b36; color: #ffb1bb; }
                    .design-picker { display: grid; grid-template-columns: repeat(auto-fit,minmax(145px,1fr)); gap: 8px; margin: 0 0 24px; }
                    .design-picker-label { grid-column: 1 / -1; margin: 0; color: #596078; font-size: 14px; font-weight: 800; }
                    .design-button { min-height: 48px; padding: 9px 11px; border: 1px solid #d9deea; border-radius: 12px; background: #fff; box-shadow: none; color: #30364b; font-size: 13px; line-height: 1.35; }
                    .design-button:hover { transform: translateY(-1px); box-shadow: 0 4px 12px rgba(30,40,70,.1); }
                    .design-button[aria-pressed='true'] { border: 2px solid #5552a3; background: #eeedff; color: #302b70; box-shadow: 0 0 0 2px rgba(85,82,163,.12); }
                    .design-button:focus-visible { outline: 3px solid #246b8f; outline-offset: 3px; }
                    html.dark-mode .design-picker-label { color: #e4e7f4; }
                    html.dark-mode .design-button { border-color: #4c5065; background: #292c3e; color: #e4e7f4; }
                    html.dark-mode .design-button[aria-pressed='true'] { border-color: #b9b2ff; background: #393451; color: #f5f2ff; }
                    html[data-design='default'] { --page:#f3f5fb; --card:#fff; --ink:#20243a; --accent:#6659e8; --accent-soft:#eeebff; --line:#dfe3f0; --radius:16px; --font-size:16px; }
                    html[data-design='young-women'] { --page:#fff3f8; --card:#fff; --ink:#38283a; --accent:#b33770; --accent-soft:#fde4ef; --line:#edc7d8; --radius:22px; --font-size:16px; }
                    html[data-design='young-men'] { --page:#edf4f8; --card:#fff; --ink:#1f3041; --accent:#176b8c; --accent-soft:#dceef3; --line:#c8d9e2; --radius:12px; --font-size:16px; }
                    html[data-design='mid-men'] { --page:#f1f3f6; --card:#fff; --ink:#202c3b; --accent:#263f62; --accent-soft:#e3e9f0; --line:#cbd3dc; --radius:10px; --font-size:17px; }
                    html[data-design='mid-women'] { --page:#f7f3ec; --card:#fffdf8; --ink:#34352f; --accent:#55765f; --accent-soft:#e5eee5; --line:#d8d6c8; --radius:16px; --font-size:17px; }
                    html[data-design='senior'] { --page:#fff; --card:#fff; --ink:#14263b; --accent:#075d73; --accent-soft:#e5f2f5; --line:#8c9aa7; --radius:9px; --font-size:19px; }
                    html.dark-mode[data-design='default'] { --page:#12141e; --card:#1d202f; --ink:#e9ebf6; --accent:#8175e8; --accent-soft:#393451; --line:#484b60; }
                    html.dark-mode[data-design='young-women'] { --page:#211923; --card:#302432; --ink:#fff0f6; --accent:#e77caf; --accent-soft:#493044; --line:#65445a; }
                    html.dark-mode[data-design='young-men'] { --page:#14202a; --card:#202f3b; --ink:#edf7fb; --accent:#176b8c; --accent-soft:#253f4c; --line:#425967; }
                    html.dark-mode[data-design='mid-men'] { --page:#151b24; --card:#232d3a; --ink:#f2f4f7; --accent:#263f62; --accent-soft:#303e50; --line:#4c5969; }
                    html.dark-mode[data-design='mid-women'] { --page:#1e211d; --card:#2c302a; --ink:#f5f3e9; --accent:#55765f; --accent-soft:#374438; --line:#596354; }
                    html.dark-mode[data-design='senior'] { --page:#101820; --card:#192633; --ink:#fff; --accent:#075d73; --accent-soft:#213d49; --line:#8499a6; }
                    html[data-design] { color-scheme: light; background:var(--page) !important; color:var(--ink); }
                    html.dark-mode[data-design] { color-scheme: dark; }
                    html[data-design] body { border-color:var(--line); background:var(--card); color:var(--ink); font-size:var(--font-size); }
                    html[data-design] .progress { background:var(--accent); box-shadow:none; }
                    html[data-design] button:not(.theme-toggle):not(.design-button) { border-radius:var(--radius); background:var(--accent); box-shadow:none; }
                    html[data-design] input, html[data-design] select { border-color:var(--line) !important; border-radius:var(--radius); color:var(--ink); }
                    html[data-design] li { border-color:var(--line); border-radius:var(--radius); background:var(--card); color:var(--ink); }
                    html[data-design] .filters, html[data-design] .sort-options { border-color:var(--line); background:var(--accent-soft); }
                    html[data-design] .filters a.selected, html[data-design] .category-filters a.selected { border-color:var(--accent); background:var(--accent-soft); color:var(--ink); }
                    html[data-design] .sort-options a.selected { background:var(--accent); color:#fff; }
                    html[data-design='senior'] body { max-width:900px; line-height:1.75; }
                    html[data-design='senior'] button, html[data-design='senior'] input, html[data-design='senior'] select, html[data-design='senior'] li a { min-height:48px; font-size:17px; }
                    html[data-design='senior'] .filters a, html[data-design='senior'] .category-filters a { min-height:44px; font-size:15px; }
                    html[data-design='senior'] .todo-title { font-weight:700; }
                    html[data-design='young-men'] .brand-ja { color:var(--ink); -webkit-text-stroke:0; text-shadow:none; transform:none; }
                    html[data-design='young-men'] .brand-signature { color:var(--ink); text-shadow:none; }
                    html[data-design='mid-men'] .brand-ja { color:var(--ink); -webkit-text-stroke:0; text-shadow:none; transform:none; }
                    html[data-design='mid-men'] .brand-signature { color:var(--ink); font-family:Georgia,serif; text-shadow:none; }
                    html[data-design='mid-men'] .brand-todo { border-color:#c3a76a; border-radius:5px; background:#f5ecd5; box-shadow:none; color:#263f62; transform:none; }
                    html[data-design='mid-women'] .brand-ja { color:var(--ink); -webkit-text-stroke:0; text-shadow:none; transform:none; }
                    html[data-design='mid-women'] .brand-signature { color:var(--ink); text-shadow:none; }
                    html[data-design='mid-women'] .brand-todo { border-color:#a8b9a3; border-radius:12px; background:#e5eee5; box-shadow:none; color:#405c47; transform:none; }
                    html[data-design='senior'] .brand-ja { color:var(--ink); -webkit-text-stroke:0; text-shadow:none; transform:none; }
                    html[data-design='senior'] .brand-signature { color:var(--ink); font-family:Georgia,serif; font-style:normal; text-shadow:none; }
                    html[data-design='senior'] .brand-todo { border-color:#075d73; border-radius:5px; background:#e5f2f5; box-shadow:none; color:#14263b; transform:none; }
                    html[data-design='senior'] .brand-heading { max-width:100%; gap:6px 10px; font-size:clamp(22px,4vw,32px); overflow-wrap:anywhere; }
                    html[data-design='senior'] .brand-ja, html[data-design='senior'] .brand-todo { max-width:100%; white-space:normal; }
                    html[data-design='senior'] .brand-signature { max-width:100%; white-space:normal; overflow-wrap:anywhere; font-size:.85em; letter-spacing:0; }
                    html.dark-mode .brand-heading .brand-ja, html.dark-mode .brand-heading .brand-signature { color:#fff !important; -webkit-text-stroke:0 !important; text-shadow:0 2px 8px rgba(0,0,0,.72) !important; }
                    """; // CSS定義を閉じる
                String linkPrefix = path.equals("/search") ? "/search?q=" + URLEncoder.encode(searchTerm, StandardCharsets.UTF_8) + "&" : "/?"; // 検索中は検索語を保つリンク先を用意する
                String html = "<!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>エンジニア Kobayashi FuminoriのTODO</title><script>try{if(localStorage.getItem('todo-theme')==='dark')document.documentElement.classList.add('dark-mode');const d=localStorage.getItem('todo-design');if(['default','young-women','young-men','mid-men','mid-women','senior'].includes(d))document.documentElement.dataset.design=d;else document.documentElement.dataset.design='default'}catch(e){document.documentElement.dataset.design='default'}</script><style>" + css + "</style></head><body><h1 class='brand-heading'><span class='brand-ja'>エンジニア</span><span class='brand-signature'>Kobayashi Fuminori</span><span class='brand-todo'>のTODO</span></h1><button id='theme-toggle' class='theme-toggle' type='button' aria-pressed='false'>🌙 ダーク</button><section class='design-picker' aria-label='画面デザインの選択'><p class='design-picker-label'>好きなデザインをワンタッチで選択（年齢・性別を問わず選べます）</p><button class='design-button' type='button' data-design-choice='default' aria-pressed='false'>標準</button><button class='design-button' type='button' data-design-choice='young-women' aria-pressed='false'>20〜30代女性向け · Soft Bloom</button><button class='design-button' type='button' data-design-choice='young-men' aria-pressed='false'>20〜30代男性向け · Urban Blue</button><button class='design-button' type='button' data-design-choice='mid-men' aria-pressed='false'>40〜60代男性向け · Classic Navy</button><button class='design-button' type='button' data-design-choice='mid-women' aria-pressed='false'>40〜60代女性向け · Warm Botanical</button><button class='design-button' type='button' data-design-choice='senior' aria-pressed='false'>70代以上向け · 大きく見やすく</button></section><div class='progress'>✨ " + todos.size() + "件中 <strong>" + completedCount + "件</strong> 完了 ✨</div><form class='add-form' method='post' action='/add'><input name='todo' placeholder='次にやることを入力' aria-label='Todo' required><label class='date-field'>締め切り日<input type='date' name='deadline' aria-label='締め切り日'></label><label class='category-field'>カテゴリ<select name='category'>" + categoryOptions("other") + "</select></label><button>追加</button></form><form class='search-form' method='get' action='/search'><input type='search' name='q' value='" + escapeHtml(searchTerm) + "' placeholder='キーワードで検索' aria-label='キーワードで検索'><button type='submit'>検索</button><a class='clear-search' href='/'>クリア</a></form>"; // 完了数、Todo追加フォーム、検索欄を表示する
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
                        String completionLink = todo.isDone() ? "<a class='undo-link' href='/undo?id=" + todo.getId() + "'>未完に戻す</a>" : "<a href='/done?id=" + todo.getId() + "'>完了</a>"; // 完了状態に合わせて完了または取り消しリンクを作る
                        html += "<li" + (todo.getId() == addedTodoId ? " class='todo-arriving'" : "") + "><div class='todo-info'><span class='todo-title'>" + escapeHtml(todo.getTitle()) + mark + "</span><div class='todo-meta'>" + categoryChip + deadlineLabel + "<span class='todo-illustration' aria-hidden='true'>" + todoIllustration(todo) + "</span></div></div> <a href='/edit?id=" + todo.getId() + "'>編集</a> " + completionLink + " <a href='/delete?id=" + todo.getId() + "'>削除</a></li>"; // 新しいTodoだけ上からはめ込む動きを付けて一覧表示する
                    } // for文（同じ処理を繰り返す書き方）を閉じる
                    html += "</ul>"; // HTMLの一覧を閉じる
                } // Todoの有無による表示を閉じる
                html += "<form class='bulk-delete-form' method='post' action='/delete-completed' onsubmit=\"return confirm('完了済みのTodoをすべて削除しますか？')\"><button class='bulk-delete-button' type='submit'" + (completedCount == 0 ? " disabled" : "") + ">完了済みを一括削除 <span>" + completedCount + "</span></button></form>"; // 件数を示した確認付き一括削除ボタンを表示する
                if (showCelebration) { // 最後のTodoを完了した後だけ祝福画面を加える
                    html += "<div id='celebration' aria-hidden='true'><div class='party-confetti'></div><section class='celebration-card'><div class='celebration-stars'>✦ ✨ ✦</div><h2>CONGRATULATIONS!</h2><p>すべてのTODOが完了しました！</p><svg class='party-rainbow' viewBox='0 0 500 250' aria-hidden='true'><path d='M20 236 A230 230 0 0 1 480 236' fill='none' stroke='#ff595e' stroke-width='22'/><path d='M42 236 A208 208 0 0 1 458 236' fill='none' stroke='#ff924c' stroke-width='22'/><path d='M64 236 A186 186 0 0 1 436 236' fill='none' stroke='#ffca3a' stroke-width='22'/><path d='M86 236 A164 164 0 0 1 414 236' fill='none' stroke='#8ac926' stroke-width='22'/><path d='M108 236 A142 142 0 0 1 392 236' fill='none' stroke='#1982c4' stroke-width='22'/><path d='M130 236 A120 120 0 0 1 370 236' fill='none' stroke='#6a4c93' stroke-width='22'/></svg><div class='party-crowd'>🤡 👧🏻 👧🏼 👧🏽 👧🏾 👧🏿 🤡</div><p class='party-caption'>ピエロと女子たちがお祝い中！</p></section></div>"; // ピエロと女子たち、虹のアーチが祝う画面を表示する
                } // 祝福画面の有無を閉じる
                html += "<div id='bulk-crash-overlay' aria-hidden='true'></div>"; // 追加時の虹色と一括削除時のクラッシュ用オーバーレイを置く
                html += """
                    <script>
                    const themeToggle = document.getElementById('theme-toggle');
                    if (themeToggle) {
                        const updateThemeButton = function() {
                            const isDark = document.documentElement.classList.contains('dark-mode');
                            themeToggle.textContent = isDark ? '☀️ ライト' : '🌙 ダーク';
                            themeToggle.setAttribute('aria-pressed', String(isDark));
                        };
                        updateThemeButton();
                        themeToggle.addEventListener('click', function() {
                            const isDark = !document.documentElement.classList.contains('dark-mode');
                            document.documentElement.classList.toggle('dark-mode', isDark);
                            try { localStorage.setItem('todo-theme', isDark ? 'dark' : 'light'); } catch (e) {}
                            updateThemeButton();
                        });
                    }
                    const designButtons = document.querySelectorAll('[data-design-choice]');
                    const activeDesign = document.documentElement.dataset.design || 'default';
                    designButtons.forEach(function(button) {
                        const selected = button.dataset.designChoice === activeDesign;
                        button.setAttribute('aria-pressed', String(selected));
                        button.addEventListener('click', function() {
                            const design = button.dataset.designChoice;
                            document.documentElement.dataset.design = design;
                            designButtons.forEach(function(option) {
                                option.setAttribute('aria-pressed', String(option === button));
                            });
                            try { localStorage.setItem('todo-design', design); } catch (e) {}
                        });
                    });
                    const arrivalUrl = new URL(window.location.href);
                    if (arrivalUrl.searchParams.has('added')) {
                        arrivalUrl.searchParams.delete('added');
                        history.replaceState(null, '', arrivalUrl.pathname + (arrivalUrl.searchParams.toString() ? '?' + arrivalUrl.searchParams.toString() : '') + arrivalUrl.hash);
                    }
                    const arrivingTodo = document.querySelector('li.todo-arriving');
                    if (arrivingTodo && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
                        const rect = arrivingTodo.getBoundingClientRect();
                        const centerX = window.innerWidth / 2 - (rect.left + rect.width / 2);
                        const centerY = window.innerHeight / 2 - (rect.top + rect.height / 2);
                        const slot = document.createElement('div');
                        slot.className = 'todo-insertion-slot';
                        slot.textContent = '＋ ここに追加';
                        slot.style.left = rect.left + 'px';
                        slot.style.top = rect.top + 'px';
                        slot.style.width = rect.width + 'px';
                        slot.style.height = rect.height + 'px';
                        document.body.appendChild(slot);
                        slot.animate([
                            { opacity: 0, transform: 'scale(.99)' },
                            { opacity: .92, transform: 'scale(1)', offset: .12 },
                            { opacity: .92, transform: 'scale(1)', offset: .83 },
                            { opacity: 0, transform: 'scale(1.01)' }
                        ], { duration: 4400, easing: 'linear', fill: 'both' });
                        const arrivalAnimation = arrivingTodo.animate([
                            { opacity: 0, transform: 'translate(' + centerX + 'px,' + centerY + 'px) scale(.78) rotate(-1.5deg)' },
                            { opacity: 1, transform: 'translate(' + centerX + 'px,' + centerY + 'px) scale(1.04)', offset: .12 },
                            { opacity: 1, transform: 'translate(' + centerX + 'px,' + centerY + 'px) scale(1)', offset: .55 },
                            { opacity: 1, transform: 'translate(0,-10px) scale(.98)', offset: .77 },
                            { opacity: 1, transform: 'translate(0,12px) scale(.95)', offset: .83 },
                            { opacity: 1, transform: 'translate(0,-4px) scale(1.03)', offset: .89 },
                            { opacity: 1, transform: 'translate(0,2px) scale(.995)', offset: .95 },
                            { opacity: 1, transform: 'translate(0,0) scale(1)' }
                        ], { duration: 4400, easing: 'cubic-bezier(.2,.8,.2,1)', fill: 'both' });
                        arrivalAnimation.onfinish = function() {
                            arrivingTodo.classList.remove('todo-arriving');
                            arrivalAnimation.cancel();
                            slot.remove();
                        };
                    }
                    const bulkDeleteForm = document.querySelector('.bulk-delete-form');
                    if (bulkDeleteForm) {
                        bulkDeleteForm.addEventListener('submit', function(event) {
                            if (event.defaultPrevented) return;
                            event.preventDefault();
                            const form = event.currentTarget;
                            document.body.classList.add('bulk-crashing');
                            document.getElementById('bulk-crash-overlay').classList.add('active');
                            window.setTimeout(function() { form.submit(); }, 880);
                        });
                    }
                    document.querySelectorAll("a[href^='/delete?id=']").forEach(function(link) {
                        link.addEventListener('click', function(event) {
                            event.preventDefault();
                            const row = link.closest('li');
                            if (!row || row.classList.contains('disintegrating')) return;
                            const destination = link.href;
                            if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
                                window.location.href = destination;
                                return;
                            }
                            const rect = row.getBoundingClientRect();
                            const layer = document.createElement('div');
                            layer.className = 'delete-particle-layer';
                            layer.setAttribute('aria-hidden', 'true');
                            document.body.appendChild(layer);
                            const design = getComputedStyle(document.documentElement);
                            const colors = [design.getPropertyValue('--accent').trim(), design.getPropertyValue('--accent-soft').trim(), design.getPropertyValue('--line').trim(), getComputedStyle(row).color].filter(Boolean);
                            for (let i = 0; i < 48; i++) {
                                const particle = document.createElement('i');
                                const size = 4 + Math.random() * 5;
                                particle.className = 'delete-particle';
                                particle.style.left = (rect.left + Math.random() * rect.width) + 'px';
                                particle.style.top = (rect.top + Math.random() * rect.height) + 'px';
                                particle.style.width = size + 'px';
                                particle.style.height = size + 'px';
                                particle.style.background = colors[Math.floor(Math.random() * colors.length)];
                                particle.style.setProperty('--dx', ((Math.random() - .5) * 170) + 'px');
                                particle.style.setProperty('--dy', ((Math.random() - .72) * 150) + 'px');
                                particle.style.setProperty('--spin', ((Math.random() - .5) * 540) + 'deg');
                                particle.style.setProperty('--delay', (Math.random() * 100) + 'ms');
                                layer.appendChild(particle);
                            }
                            row.classList.add('disintegrating');
                            window.setTimeout(function() { layer.remove(); window.location.href = destination; }, 950);
                        });
                    });
                    const celebration = document.getElementById('celebration');
                    if (celebration) {
                        const url = new URL(window.location.href);
                        url.searchParams.delete('celebrate');
                        history.replaceState(null, '', url.pathname + (url.searchParams.toString() ? '?' + url.searchParams.toString() : '') + url.hash);
                        const confetti = celebration.querySelector('.party-confetti');
                        const colors = ['#ff6584','#ffd166','#70e1d1','#9f8cff','#ffffff','#63c7ff'];
                        for (let i = 0; i < 80; i++) {
                            const piece = document.createElement('i');
                            piece.style.left = Math.random() * 100 + '%';
                            piece.style.setProperty('--confetti-color', colors[i % colors.length]);
                            piece.style.setProperty('--fall-time', (2.5 + Math.random() * 2.5) + 's');
                            piece.style.setProperty('--fall-delay', (-Math.random() * 5) + 's');
                            confetti.appendChild(piece);
                        }
                        celebration.classList.add('active');
                        window.setTimeout(function() { celebration.classList.remove('active'); }, 5000);
                    }
                    </script></body></html>
                    """; // 追加、削除、完了時の画面演出を動かす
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
    static String todoIllustration(Todo todo) { // Todoの内容やカテゴリに合う絵文字イラストを選ぶ
        String title = todo.getTitle().toLowerCase(java.util.Locale.ROOT); // 英字の大文字小文字をそろえて検索する
        if (title.contains("牛乳") || title.contains("ミルク")) return "🥛"; // 牛乳やミルクのTodoには飲み物を表示する
        if (title.contains("パン")) return "🍞"; // パンのTodoにはパンを表示する
        if (title.contains("洋服") || title.contains("服") || title.contains("シャツ")) return "👕"; // 服のTodoにはシャツを表示する
        if (title.contains("靴") || title.contains("くつ")) return "👟"; // 靴のTodoにはスニーカーを表示する
        if (title.contains("水")) return "💧"; // 水のTodoには水滴を表示する
        if (title.contains("掃除")) return "🧹"; // 掃除のTodoにはほうきを表示する
        if (title.contains("洗濯")) return "🧺"; // 洗濯のTodoには洗濯かごを表示する
        if (title.contains("料理") || title.contains("ご飯") || title.contains("食事") || title.contains("弁当")) return "🍳"; // 食事のTodoには料理道具を表示する
        if (title.contains("勉強") || title.contains("学習") || title.contains("読む") || title.contains("本")) return "📚"; // 学びや読書のTodoには本を表示する
        if (title.contains("運動") || title.contains("走る") || title.contains("ジム")) return "🏃"; // 運動のTodoには走る人を表示する
        if (title.contains("病院")) return "🏥"; // 病院のTodoには病院を表示する
        if (title.contains("薬")) return "💊"; // 薬のTodoには薬を表示する
        if (title.contains("旅行") || title.contains("旅") || title.contains("出かけ")) return "🧳"; // 旅行のTodoにはスーツケースを表示する
        if (title.contains("花") || title.contains("植物") || title.contains("植える")) return "🌷"; // 園芸のTodoには花を表示する
        if (title.contains("電話") || title.contains("連絡") || title.contains("メール")) return "📱"; // 連絡のTodoにはスマートフォンを表示する
        if (title.contains("会議") || title.contains("仕事") || title.contains("資料")) return "💼"; // 仕事のTodoには仕事かばんを表示する
        if (title.contains("買う") || title.contains("買い物")) return "🛍️"; // 買い物のTodoには買い物袋を表示する
        if (todo.getCategory().equals("shopping")) return "🛍️"; // 買い物カテゴリのTodoには買い物袋を表示する
        if (todo.getCategory().equals("work")) return "💼"; // 仕事カテゴリのTodoには仕事かばんを表示する
        if (todo.getCategory().equals("life")) return "🏡"; // 暮らしカテゴリのTodoには家を表示する
        return "✨"; // その他カテゴリにはきらめきを表示する
    } // todoIllustrationメソッドを閉じる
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
