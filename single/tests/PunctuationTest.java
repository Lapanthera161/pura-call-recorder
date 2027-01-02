package local.pura;

// TEST: apply to existing lower-case lines, keep numbers, pauses and explicit punctuation.
public final class PunctuationTest {
    static void expect(String raw,String expected) {
        String actual=Punctuation.format(raw);
        if(!expected.equals(actual)||!actual.equals(Punctuation.format(actual)))
            throw new AssertionError(raw+" -> "+actual);
    }
    public static void main(String[] args) {
        expect("","");
        expect("привет как дела","Привет, как дела?");
        expect("алло ты где","Алло, ты где?");
        expect("во сколько встретимся","Во сколько встретимся?");
        expect("да я приеду но позже","Да, я приеду, но позже.");
        expect("я думаю что уже поздно","Я думаю, что уже поздно.");
        expect("я знаю когда он вернётся","Я знаю, когда он вернётся.");
        expect("как только смогу так и позвоню","Как только смогу, так и позвоню.");
        expect("давай встретимся 23.12 в 10:30","Давай встретимся 23.12 в 10:30.");
        expect("давай тогда в 15:30… ты сможешь приехать","Давай тогда в 15:30… Ты сможешь приехать?");
        expect("хорошо… тогда пока…","Хорошо… Тогда пока…");
        expect("скажи пожалуйста когда ты будешь","Скажи, пожалуйста, когда ты будешь?");
        expect("я перезвоню потому что сейчас занят","Я перезвоню, потому что сейчас занят.");
        expect("спасибо за помощь","Спасибо за помощь.");
        expect("нет времени","Нет времени.");
        expect("да нет всё хорошо","Да нет, всё хорошо.");
        expect("привет! ты дома?","Привет! Ты дома?");
        expect("Хорошо, я позвоню. А ты где?","Хорошо, я позвоню. А ты где?");
        expect("цена 2,5 рубля","Цена 2,5 рубля.");
        expect("слово ".repeat(12000).trim(),"Слово"+" слово".repeat(11999)+".");
        System.out.println("PASS: Russian punctuation, questions, pauses, embedded numbers, idempotence, long text");
    }
}
