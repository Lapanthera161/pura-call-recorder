package local.pura;
final class Startup {
    private Startup(){}
    // FIX: a saved diagnostic never substitutes for a live connection.
    static boolean same(int stored,int now){return stored>=0 && stored==now;}
    static boolean retry(int step,int round){
        return round>=0 && round<2 && (step==Setup.OFFLINE||step==Setup.CONNECT||step==Setup.GRANT);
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
