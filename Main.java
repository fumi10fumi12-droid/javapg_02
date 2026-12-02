import java.util.ArrayList; // ArrayList（項目を追加できるリスト）を使うために読み込む
import java.util.List; // List（項目を並べて扱う入れ物）を使うために読み込む
public class Main { // Mainという名前のクラス（プログラムのまとまり）を作る
    public static void main(String[] args) { // mainメソッド（プログラムの実行が始まる場所）を作る
        List<Todo> todos = new ArrayList<>(); // Todoを並べて入れるListを作る
        todos.add(new Todo("牛乳を買う", false)); // 未完了（まだ済んでいない）のTodoを1件追加する
        todos.add(new Todo("ゴミを出す", true)); // 完了（済んでいる）のTodoを1件追加する
        for (Todo todo : todos) { // ListからTodoを1件ずつ取り出して繰り返す
            System.out.println(todo.toItem()); // TodoをHTMLの1行に変えてターミナルに出力する
        } // for文（同じ処理を繰り返す書き方）を閉じる
    } // mainメソッド（実行する処理）を閉じる
} // Mainクラス（プログラムのまとまり）を閉じる
class Todo { // Todoという名前のクラス（Todoの情報と処理のまとまり）を作る
    private final String title; // title（タイトル）を保存する変更しない文字列の場所を作る
    private final boolean done; // done（済んだかどうか）を保存する変更しないtrue/falseの場所を作る
    Todo(String title, boolean done) { // Todoを作るときにタイトルと済んだかどうかを受け取る
        this.title = title; // 受け取ったタイトルをこのTodoに保存する
        this.done = done; // 受け取った済んだかどうかをこのTodoに保存する
    } // Todoを作る処理を閉じる
    String toItem() { // TodoをHTMLの1行に変えるメソッド（処理のまとまり）を作る
        return "<li>" + (done ? "[済] " : "") + title + "</li>"; // 済んでいれば[済]を付けて1行分の文字列を返す
    } // toItemメソッドを閉じる
} // Todoクラス（Todoの情報と処理のまとまり）を閉じる
