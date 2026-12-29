package local.pura;
import java.time.LocalDate;
public final class JournalTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args) {
        // TEST: a shared number is an exact filter. Never broaden it to a substring.
        Tracks r=Tracks.parse("+79990001234_20261221132001.m4a");
        ok(r.isCaller("8 (999) 000-12-34"));
        // TEST: a complete +7 number finds an original saved with 8. This does not control Huawei's icon.
        Tracks local=Tracks.parse("89990001234_20261221132001.m4a");
        ok(local.isCaller("+7 (999) 000-12-34")&&!local.isCaller("+79990001235"));
        ok(!r.isCaller("0001234"));
        ok(!r.isCaller("79990001235"));
        ok(!r.isCaller("Без номера"));
        ok(!Tracks.parse("unknown_20261221132001.m4a").isCaller(""));
        ok(Tracks.caller(" +7\u00a0999 000–12–34 ").equals("+79990001234"));
        ok(Tracks.caller("+49 (30) 123456").equals("+4930123456"));
        for(String bad:new String[]{"","1","1234","++12345","test 89111111111","*12345#","911;12345","12345\n12345","1234567890123456",null})ok(Tracks.caller(bad).isEmpty());
        // TEST: phone timestamp determines day even after an external rename.
        LocalDate today=LocalDate.of(2026,12,21);
        ok(r.dayTitle(today).equals("Сегодня"));
        ok(r.dayTitle(today.plusDays(1)).equals("Вчера"));
        ok(r.dayTitle(today.plusDays(2)).equals("21.12.2026"));
        ok(r.sameDay(Tracks.parse("123_20261221000000.m4a")));
        ok(!r.sameDay(Tracks.parse("123_20261220235959.m4a")));
        System.out.println("PASS: exact caller, invalid shares, dates and day boundaries");
    }
}
