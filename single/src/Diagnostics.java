package local.pura;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// FIX: only predefined events, timestamps and bounded delays in ms. No free-form error, call or device data.
final class Diagnostics {
    static final int LIMIT=48;
    enum Event {
        SETUP("Подключение ещё не разрешено"),
        WAITING("Подключение разрешено. Ожидание Pura Start"),
        CONNECTED("Служба подключена"),
        RESTORED("Связь со службой восстановлена"),
        REOPENED("Процесс Pura запущен заново. Проверяем связь"),
        UPDATED("Обнаружено обновление Pura. Нужен новый запуск службы"),
        REBOOT("Обнаружена перезагрузка телефона. Нужен новый запуск службы"),
        DISABLED("Служба отключена в Pura"),
        USB_ON("Появилось питание по USB"),
        USB_OFF("Питание по USB больше не определяется"),
        DIED("Связь потеряна. Процесс службы завершился",true),
        NO_RESPONSE("Служба не ответила на проверку связи",true),
        AUTO_OFFLINE("Автозапись не началась. Нет связи со службой",true),
        MANUAL_OFFLINE("Кнопка «Запись» не сработала. Нет связи со службой",true),
        ACCESS_OFF("Запись недоступна. Подключение отключено в Pura",true),
        INACTIVE("Звонилка не подключена или нет активного разговора",true),
        DIALER("Нет связи с интерфейсом звонка",true),
        CALL_NOT_READY("Старт отменён. Телефон не подтвердил разговор по SIM вовремя",true),
        WAIT_CALL("Получена команда. Ожидание готовности разговора"),
        START_READY("Телефон подтвердил разговор после ожидания"),
        AUTO_NO_COMMAND("Автозапись разрешена. Звонилка отключилась без команды записи"),
        INDICATOR_STOP("Запись остановлена. Не удалось включить индикатор",true),
        TIMER_RETRY("Таймер не обновился. Повторная проверка"),
        TIMER_OK("Обновление таймера восстановлено"),
        TIMER_STOP("Запись остановлена. Таймер не отвечает",true),
        TIMER_WAIT("Звонилка ещё не ответила на обновление таймера"),
        TIMER_DELAY("Получен ответ на обновление таймера с задержкой"),
        TIMER_TIMEOUT("Запись остановлена. Истекло время ожидания таймера",true),
        CONTROL_GAP("Пауза между запросами Pura к службе"),
        WORKER_WAIT("Задержка ответа службы на запрос Pura"),
        DEVICE_SLEEP("Из паузы между запросами телефон провёл в глубоком сне"),
        GUARD_KEPT("Служба продолжала запись без ответов Pura. Та же SIM и режим разговора подтверждены"),
        GUARD_AUDIO("Служба завершила запись. Телефон вышел из режима разговора"),
        GUARD_IDLE("Служба завершила запись. На SIM нет разговора"),
        GUARD_SWITCH("Запись остановлена. Активная SIM сменилась",true),
        GUARD_MULTIPLE("Запись остановлена. Служба не смогла выделить одну активную линию",true),
        GUARD_UNBOUND("Запись остановлена. Служба не определила исходную SIM вовремя",true),
        GUARD_INDICATOR("Запись остановлена. Служба не получила подтверждение индикатора",true),
        GUARD_DENIED("Запись остановлена. Телефон запретил службе проверять состояние звонка",true),
        GUARD_ERROR("Запись остановлена. Состояние звонка недоступно службе",true),
        GUARD_STALE("Запись остановлена. Проверка звонка не дала свежего ответа за 1,2 с",true),
        GUARD_CLIENT("Запись остановлена. Процесс Pura отключился",true),
        GUARD_DIALER("Запись остановлена. Пропала связь с интерфейсом звонка",true),
        RECORDED_MS("Сохранено звука"),
        HEARTBEAT_STOP("Запись остановлена. Служба не получала подтверждений от Pura 3 секунды",true),
        STALLED("Поток звука не передавал данные 2,5 секунды",true),
        CALL_ENDED("Телефон перестал подтверждать активный разговор"),
        UNBOUND("Звонилка отключилась во время записи"),
        STOP_COMMAND("Звонилка отправила команду остановки"),
        TRANSFER("Ошибка обмена со службой при записи",true),
        FOLDER("Не удалось создать файл в Sounds/CallRecord",true),
        AUDIO("Не удалось открыть звук разговора",true),
        CAPTURE("Прервалось получение звука",true),
        ENCODER("Ошибка кодирования звука",true),
        SILENCE("Нет звукового сигнала. Файл не сохранён",true),
        FINISH("Не удалось завершить сохранение файла",true),
        OTHER("Ошибка записи. Этап не определён",true),
        USB_SETSID("Запуск по USB · setsid"),
        USB_NOHUP("Запуск по USB · nohup (резерв)"),
        WIFI_SETSID("Запуск по Wi-Fi · setsid"),
        WIFI_NOHUP("Запуск по Wi-Fi · nohup (резерв)"),
        FOLDER_SETUP("Не удалось подготовить Sounds/CallRecord. Проверь папку и повтори запуск службы.",true);
        final String text;
        String text(){return UiText.t(text);}
        final boolean problem;
        Event(String text){this(text,false);}
        Event(String text,boolean problem){this.text=text;this.problem=problem;}
        boolean worker(){return this==RECORDED_MS||name().startsWith("GUARD_");}
    }
    // FIX: only predefined launch pairs can reach the history and clipboard.
    static Event launch(String code){
        if(code==null)return null;
        switch(code){
            case "usb-setsid":return Event.USB_SETSID;
            case "usb-nohup":return Event.USB_NOHUP;
            case "wifi-setsid":return Event.WIFI_SETSID;
            case "wifi-nohup":return Event.WIFI_NOHUP;
            default:return null;
        }
    }
    static Event problem(String result){
        if(result==null)return Event.OTHER;
        // FIX: whitelisted reasons only. Never include a phone number or file path.
        switch(result){
            case "dialer-missing":return Event.DIALER;
            case "call-not-ready":return Event.CALL_NOT_READY;
            case "wait-call":return Event.WAIT_CALL;
            case "start-ready":return Event.START_READY;
            case "auto-no-command":return Event.AUTO_NO_COMMAND;
            case "indicator-stop":return Event.INDICATOR_STOP;
            case "timer-retry":return Event.TIMER_RETRY;
            case "timer-ok":return Event.TIMER_OK;
            case "timer-stop":return Event.TIMER_STOP;
            case "timer-wait":return Event.TIMER_WAIT;
            case "timer-delay":return Event.TIMER_DELAY;
            case "timer-timeout":return Event.TIMER_TIMEOUT;
            case "control-gap":return Event.CONTROL_GAP;
            case "worker-wait":return Event.WORKER_WAIT;
            case "device-sleep":return Event.DEVICE_SLEEP;
            case "recorded-ms":return Event.RECORDED_MS;
            case "guard-kept":return Event.GUARD_KEPT;
            case "guard-audio":return Event.GUARD_AUDIO;
            case "guard-idle":return Event.GUARD_IDLE;
            case "guard-switch":return Event.GUARD_SWITCH;
            case "guard-multiple":return Event.GUARD_MULTIPLE;
            case "guard-unbound":return Event.GUARD_UNBOUND;
            case "guard-indicator":return Event.GUARD_INDICATOR;
            case "guard-denied":return Event.GUARD_DENIED;
            case "guard-error":return Event.GUARD_ERROR;
            case "guard-stale":return Event.GUARD_STALE;
            case "guard-client":return Event.GUARD_CLIENT;
            case "guard-dialer":return Event.GUARD_DIALER;
            case "heartbeat-stop":return Event.HEARTBEAT_STOP;
            case "capture-stalled":return Event.STALLED;
            case "call-ended":return Event.CALL_ENDED;
            case "unbound":return Event.UNBOUND;
            case "stop-command":return Event.STOP_COMMAND;
        }
        if(result.startsWith("binder-")||result.equals("connection-lost"))return Event.TRANSFER;
        if(result.startsWith("folder-"))return Event.FOLDER;
        if(result.startsWith("audio-"))return Event.AUDIO;
        if(result.startsWith("capture-"))return Event.CAPTURE;
        if(result.startsWith("encoder-"))return Event.ENCODER;
        if(result.startsWith("silence-"))return Event.SILENCE;
        if(result.startsWith("finish-"))return Event.FINISH;
        return Event.OTHER;
    }
    static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("dd.MM.yyyy  HH:mm:ss",Locale.ROOT);
    static final class Entry {
        final long time;
        final Event event;
        final long duration;
        Entry(long t,Event e,long ms){time=t;event=e;duration=ms;}
        String message(){
            if(duration==0)return event.text();
            String label=event.worker()&&event!=Event.RECORDED_MS?UiText.t(" · с последнего запроса Pura "):" · ";
            String clock=duration>=10000?String.format(Locale.ROOT," (%02d:%02d)",duration/60000,duration/1000%60):"";
            return event.text()+label+duration+UiText.t(" мс")+clock;
        }
        String stamp(){return CLOCK.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));}
    }
    private final List<Entry> entries=new ArrayList<>();
    private int boot=-1,version=-1;
    private boolean wasLive;
    private enum State { OFF, WAIT, READY, LOST, FAILED }
    private State state;
    private boolean returning;
    private int revision;
    Diagnostics(String saved){
        if(saved==null||saved.length()>8192)return;
        String[] lines=saved.split("\n");
        if(lines.length==0)return;
        String[] header=lines[0].split(",");
        if(header.length!=3)return;
        try{
            boot=Integer.parseInt(header[0]);version=Integer.parseInt(header[1]);wasLive="1".equals(header[2]);
        }catch(NumberFormatException e){boot=version=-1;return;}
        for(int i=1;i<lines.length;i++){
            int sep=lines[i].indexOf('|');
            if(sep<=0)continue;
            try{
                long t=Long.parseLong(lines[i].substring(0,sep));
                if(t<=0||t>=253402300800000L)continue;
                int at=lines[i].indexOf('|',sep+1);
                if(at<0)add(t,Event.valueOf(lines[i].substring(sep+1)));
                else{
                    String ms=lines[i].substring(at+1);
                    if(ms.matches("[1-9][0-9]{0,7}"))add(t,Event.valueOf(lines[i].substring(sep+1,at)),Long.parseLong(ms));
                }
            }catch(IllegalArgumentException ignored){}
        }
    }
    void start(long t,int newBoot,int newVersion,boolean enabled){
        boolean changedBoot=newBoot>=0&&boot>=0&&boot!=newBoot;
        boolean updated=version>0&&version!=newVersion;
        returning=wasLive&&enabled;
        state=enabled?State.WAIT:State.OFF;
        if(changedBoot&&enabled)add(t,Event.REBOOT);
        if(updated&&enabled)add(t,Event.UPDATED);
        if(!changedBoot&&!updated&&returning)add(t,Event.REOPENED);
        if(version<0)add(t,enabled?Event.WAITING:Event.SETUP);
        boot=newBoot;version=newVersion;wasLive=false;
    }
    // FIX: a missing binder at process startup is not evidence that the worker died.
    void observe(long t,boolean enabled,boolean present,boolean alive,boolean ping){
        if(!enabled){
            if(state!=State.OFF)add(t,Event.DISABLED);
            state=State.OFF;wasLive=false;returning=false;
        }else if(present&&alive&&ping){
            if(state!=State.READY)add(t,returning?Event.RESTORED:Event.CONNECTED);
            state=State.READY;wasLive=returning=true;
        }else if(present&&alive){
            if(state!=State.FAILED)add(t,Event.NO_RESPONSE);
            state=State.FAILED;wasLive=false;returning=true;
        }else if(state==State.READY||state==State.FAILED){
            add(t,Event.DIED);state=State.LOST;wasLive=false;returning=true;
        }else if(state==State.OFF){
            add(t,Event.WAITING);state=State.WAIT;
        }
    }
    void add(long t,Event e){add(t,e,0);}
    void add(long t,Event e,long ms){
        boolean timed=e==Event.TIMER_WAIT||e==Event.TIMER_DELAY||e==Event.TIMER_TIMEOUT||e==Event.CONTROL_GAP
            ||e==Event.DEVICE_SLEEP||e==Event.WORKER_WAIT||e.worker();
        if(timed?(ms<1||ms>86400000):ms!=0)return;
        // FIX: insert delayed service events at their observed time, keeping ties in receipt order.
        int i=entries.size();
        while(i>0&&entries.get(i-1).time>t)i--;
        entries.add(i,new Entry(t,e,ms));
        if(entries.size()>LIMIT)entries.remove(0);
        revision++;
    }
    int revision(){return revision;}
    int size(){return entries.size();}
    Event last(){return entries.isEmpty()?null:entries.get(size()-1).event;}
    Entry failure(){
        for(int i=size()-1;i>=0;i--)if(entries.get(i).event.problem)return entries.get(i);
        return null;
    }
    List<Entry> newest(){
        List<Entry> result=new ArrayList<>(entries);
        java.util.Collections.reverse(result);
        return result;
    }
    String encode(){
        StringBuilder b=new StringBuilder().append(boot).append(',').append(version).append(',').append(wasLive?1:0);
        for(Entry x:entries){
            b.append('\n').append(x.time).append('|').append(x.event.name());
            if(x.duration>0)b.append('|').append(x.duration);
        }
        return b.toString();
    }
    String report(){
        StringBuilder b=new StringBuilder();
        for(Entry x:newest())b.append(x.stamp()).append("  ").append(x.message()).append('\n');
        return b.toString();
    }
    void clear(){entries.clear();revision++;}
}
