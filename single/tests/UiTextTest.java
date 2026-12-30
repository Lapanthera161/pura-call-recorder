package local.pura;
// TEST: mode and event objects may outlive the Activity recreated by LocaleManager.
public final class UiTextTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) {
        RecordingRules.Mode mode=RecordingRules.Mode.MANUAL;
        Diagnostics.Entry entry=new Diagnostics.Entry(1,Diagnostics.Event.RECORDED_MS,32000);
        for(String tag:new String[]{"ru","en","ru","fr"}){
            UiText.language(tag);
            boolean ru=tag.equals("ru");
            // TEST: About follows the active language, including after switching back.
            check(UiText.guideTitle(Session.GUIDE).equals(ru?"Инструкция 2.1.0 · PDF":"2.1.0 guide · PDF"));
            check(UiText.guidePath(Session.GUIDE).equals("/releases/download/v2.1.0/Pura-2.1.0-Setup-"+(ru?"RU":"EN")+".pdf"));
            check(UiText.guidePath("3.4.5").contains("/v3.4.5/Pura-3.4.5-Setup-"));
            check(mode.label().equals(ru?"Вручную":"Manual"));
            check(entry.message().equals(ru?"Сохранено звука · 32000 мс (00:32)":"Audio saved · 32000 ms (00:32)"));
            for(Diagnostics.Event e:Diagnostics.Event.values())
                check(e.text().matches(".*[А-Яа-яЁё].*")==ru);
            check(UiText.t("Sounds/CallRecord").equals("Sounds/CallRecord"));
        }
        System.out.println("PASS: live language, diagnostic history and fallback");
    }
}
