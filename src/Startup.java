package local.pura;
final class Startup {
    private Startup(){}
    // FIX: thedjchi 13.7 automation tokens are exactly 24 ASCII letters or digits.
    static boolean valid(String token){
        return token!=null && token.matches("[A-Za-z0-9]{24}");
    }
    static boolean request(int step,int round,int sentRound,boolean enabled,boolean current){
        return enabled && current && step==Setup.OFFLINE && (round==1||round==3)
            && sentRound>=0 && sentRound<round;
    }
    static boolean more(int step,int round,boolean enabled){
        return retry(step,round) || (enabled && round>0 && round<4 &&
            (step==Setup.OFFLINE||step==Setup.CONNECT));
    }
    // FIX: a saved diagnostic never substitutes for a live connection.
    static boolean same(int stored,int now){return stored>=0 && stored==now;}
    static boolean retry(int step,int round){
        return round>=0 && round<2 && (step==Setup.OFFLINE||step==Setup.CONNECT||step==Setup.GRANT);
    }
    // FIX: show the result of the completed boot check separately from current readiness.
    static String report(int step,int round,int sent,boolean ok){
        if(step<0)return "";
        if(step==Setup.OFFLINE && sent>0){
            if(!ok)return "Запрос не удалось отправить. Проверь код и версию Shizuku.";
            if(round>=4)return "Shizuku не ответил на запрос запуска. Если в настройках нет отладки по Wi-Fi, запусти службу по USB.";
            return "Запрос отправлен. Ждём ответа Shizuku.";
        }
        return label(step);
    }
    static String label(int step){
        switch(step){
            case Setup.MISSING:return "Компаньон не установлен";
            case Setup.UNKNOWN:return "Проверь подпись компаньона";
            case Setup.OFFLINE:return "Shizuku не запустился";
            case Setup.GRANT:return "Нет доступа к службе";
            case Setup.CONNECT:return "Модуль не ответил";
            case Setup.READY:return "Связь установлена";
            default:return "Ожидается проверка";
        }
    }
}
