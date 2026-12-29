package local.pura;
public final class TracksTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) {
        // TEST: list only complete Pura calls in the selected directory.
        check(Tracks.validFolder("com.android.externalstorage.documents","primary:Sounds/CallRecord"));
        check(!Tracks.validFolder("other","primary:Sounds/CallRecord"));
        check(!Tracks.validFolder("com.android.externalstorage.documents","primary:Sounds"));
        String s="+12345678901_20240229120259.m4a";
        Tracks t=Tracks.parse(s);
        check(t!=null && t.caption.contains("29.02.2024") && t.caption.contains("12:02:59"));
        // TEST: full number in the local list, unknown numbers have a neutral label.
        check(t.number.equals("+12345678901"));
        check(Tracks.parse("unknown_20000101000000.m4a").number.equals("Без номера"));
        check(Tracks.parse("123_20260101001002.m4a").number.equals("123"));
        check(Tracks.parse("unknown_20000101000000.m4a")!=null);
        for(String bad:new String[]{"../"+s,".pura-1.part","test.m4a",s+".part","123_20230229120000.m4a","123_20250101999900.m4a","123_20250101120000.m4a\n",null})
            check(Tracks.parse(bad)==null);
        check(Tracks.parse("123_20260101900000.m4a")==null);
        check(Tracks.parse("123_20260101001002.m4a").compareTo(t)<0);
        // TEST: Huawei separates these two histories. Both prefixes must find both files while typing.
        Tracks local=Tracks.parse("89990001234_20261221100000.m4a");
        Tracks intl=Tracks.parse("+79990001234_20261221110000.m4a");
        for(Tracks row:new Tracks[]{local,intl}){
            check(row.matches("8 (999) 000","")&&row.matches("+7 999 000",""));
            check(row.matches("8-999-000-12-34","")&&row.matches("+7 (999) 000-12-34",""));
            check(row.isCaller("+79990001234")&&row.isCaller("89990001234"));
            check(!row.isCaller("89990001235")&&!row.isCaller("9990001234"));
        }
        check(!Tracks.parse("+89990001234_20261221110000.m4a").isCaller("+79990001234"));
        check(!Tracks.parse("8999000123_20261221110000.m4a").matches("+7 999 000",""));
        check(java.util.Arrays.equals(Tracks.spellings(Tracks.caller("89990001234")),new String[]{"+79990001234","89990001234"}));
        check(Tracks.spellings("+89990001234").length==1&&Tracks.spellings("+12345678901").length==1);
        check(Tracks.contactLabel("Аня","Анна").isEmpty());
        // TEST: flexible phone search, timestamps and local aliases.
        check(t.matches("+1 (234) 56", ""));
        check(t.matches("29.02", ""));
        check(t.matches("тЕСт", "Тест связи"));
        check(!t.matches("не найдено", "Тест связи"));
        check(t.matches("", ""));
        // TEST: +/-10s clamp at both ends, including hour-long calls.
        check(Tracks.seek(5000,-10000,30000)==0);
        check(Tracks.seek(24000,10000,30000)==30000);
        check(Tracks.seek(18000,-10000,30000)==8000);
        check(Tracks.seek(Integer.MAX_VALUE-12,10000,Integer.MAX_VALUE)==Integer.MAX_VALUE);
        check("01:00:01".equals(Logic.clock(3601)));
        // TEST: changing position before the first start must not queue a stale seek.
        int pos=Tracks.seek(Tracks.seek(0,10000,24000),-10000,24000);
        check(pos==0);
        check(Tracks.sendSeek(false,false,10000)==false);
        check(Tracks.sendSeek(false,true,pos)==false);
        check(Tracks.sendSeek(false,true,10000));
        check(Tracks.sendSeek(true,false,0));
        check(!Tracks.sendSeek(true,true,10000));
        System.out.println("PASS: folder scope, call list, ordering, full numbers, timestamps, seeking");
    }
}
