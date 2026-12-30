package local.pura;
import java.util.Set;

final class RecordingRules {
    enum Mode {
        MANUAL("Вручную"), ALL("Все звонки"), SELECTED("Выбранные контакты и номера"),
        OUTSIDE("Нет в контактах");
        final String label;
        Mode(String label){this.label=label;}
        String label(){return UiText.t(label);}
    }
    enum Lookup { PRESENT, ABSENT, ERROR }
    // FIX: only a missing preference may inherit the original 1.3.0 opt-in.
    static Mode restore(String value,boolean oldAll){
        if(value==null)return oldAll?Mode.ALL:Mode.MANUAL;
        try{return Mode.valueOf(value);}catch(IllegalArgumentException ex){return Mode.MANUAL;}
    }
    static String key(String raw){
        if(raw==null||raw.length()>70)return "";
        String n=raw.replaceAll("[ ()\\-\\s\\u00a0\\u202f\\u2010-\\u2014.]","");
        if(!n.matches("\\+?[0-9]{5,15}"))return "";
        // Exact matches only. Accept the Russian national prefix for 11-digit numbers.
        if(n.matches("[78][0-9]{10}"))return "+7"+n.substring(1);
        return n;
    }
    static boolean matches(Mode mode,String raw,Set<String> selected,Lookup lookup){
        if(mode==Mode.ALL)return true;
        String n=key(raw);
        if(n.isEmpty())return false;
        if(mode==Mode.SELECTED)return selected.contains(n);
        return mode==Mode.OUTSIDE && lookup==Lookup.ABSENT;
    }
}
