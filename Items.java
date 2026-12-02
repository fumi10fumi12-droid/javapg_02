public class Items { // Itemsという名前のクラス（プログラムのまとまり）を作る
    public static void main(String[] args) { // mainメソッド（実行が始まる場所）を作る
        String[] todos = {"牛乳を買う", "卵を買う", "パンを買う", "掃除をする"}; // String型（文字列）の配列（複数の値を並べて入れる箱）todosを作る
        boolean[] done = {true, false, false, false}; // boolean型（trueかfalseを入れる型）の配列doneに、済んだかどうかを入れる
        for (int i = 0; i < todos.length; i++) { // iを0から始め、配列の長さに達するまで1ずつ増やして繰り返す
            System.out.println("<li>" + (done[i] ? "[済] " : "") + todos[i] + "</li>"); // 済んだTodoには[済]を付けて<li>と</li>で囲み、1行出力する
        } // for文（同じ処理を繰り返す書き方）を閉じる
    } // mainメソッド（実行する処理）を閉じる
} // Itemsクラス（プログラムのまとまり）を閉じる
