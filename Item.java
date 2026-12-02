public class Item { // Itemという名前のクラス（プログラムのまとまり）を作る
    public static void main(String[] args) { // プログラムの実行開始位置を作る
        String title = "牛乳を買う"; // String型（文字列を入れる型）の変数titleに文字を入れる
        boolean done = false; // boolean型（trueかfalseを入れる型）で、Todoが済んだかどうかを記録する
        String html = "<li>" + (done ? "[済] " : "") + title + "</li>"; // doneがtrueなら[済]を付けて、1行分のHTMLを作る
        int count = 3;
        System.out.println(html); 
        System.out.println("いま" + count + "件");// 作った文字列をターミナルに1行表示する
    } // mainメソッド（実行する処理のまとまり）を閉じる
} // Itemクラス（プログラムのまとまり）を閉じる
