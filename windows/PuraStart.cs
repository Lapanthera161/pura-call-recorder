// FIX: a single, fixed activation path for a verified Pura APK on one USB device.
using System;
using System.IO;

using System.Text;
using System.Text.RegularExpressions;
using System.Diagnostics;
using System.Threading;
using System.Security.Cryptography;

using System.Windows.Forms;
using System.Drawing;

internal sealed class Activation {
    public const string Release="950aa6c9621da8540454cc994e18ca446f4f1f8005169789b917b4accf2dfa75";
    // FIX: keep the previous official APK pinned when adding the diagnostic build.
    public const string Previous="da50cc49334cbd28a42da2926765fe8e72bd5a7109e51cbf8f3f8c71e2c4b702";
    public const string Diagnostics="68e8e362f445c0015d7e8fcd0a7ddefcb0e3ec7613d8c255a2b8fa314c93db00";
    public const string Preview="PREVIEW_DIGEST";
    public const string Ready="Готово к записи";
    public const string Hash="test $(am get-current-user) = 0 && pm path --user 0 com.huawei.phone.recorder | cut -c9- | xargs sha256sum | cut -c1-64";
    public const string Status="dumpsys activity com.huawei.phone.recorder/local.pura.Home | grep -Eo 'PuraSingle enabled=[^ ]+ live=[^ ]+ recording=[^ ]+' | sort -u";
    const string Home="am start -W --user 0 -n com.huawei.phone.recorder/local.pura.Home";
    public static string Start(string hash) {
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Preview)throw new InvalidOperationException();
        return "p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); " +
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+hash+" || exit 1; "+
            // FIX: #5, isolate the worker from the USB session when supported.
            // Probe without launching Pura. Never retry by spawning a second worker.
            "if /system/bin/setsid /system/bin/sh -c 'exit 0' </dev/null >/dev/null 2>&1; then " +
            "runner=/system/bin/setsid; else runner=/system/bin/nohup; fi; " +
            // FIX: report the decision made by this shell, not a second capability test.
            "echo PURA_RUNNER=${runner##*/}; " +
            "CLASSPATH=\"$p\" \"$runner\" app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
    }
    readonly Func<string,string> adb;
    readonly Action<int> wait;
    public Activation(Func<string,string> call,Action<int> sleep){adb=call;wait=sleep;}
    const string Live="PuraSingle enabled=true live=true recording=false";
    const string Needed="PuraSingle enabled=true live=false recording=false";
    readonly UsbCheck check=new UsbCheck();
    public string Report {get{return preparation+(check.Report==null?"":"\r\n"+check.Report);}}
    public bool CanCompare {get{return check.CanCompare;}}
    static string Link(string status){
        if(status==Live || status=="PuraSingle enabled=true live=true recording=true")return "есть";
        if(status==Needed)return "нет";
        if(status=="PuraSingle enabled=false live=false recording=false")return "доступ выключен";
        return "нет данных";
    }
    // FIX: compare in place. Never call Run, start Home, launch a worker, or change settings here.
    public void Compare(){
        if(!CanCompare || adb("get-state")!="device")throw new InvalidOperationException("Подключи тот же телефон по USB.");
        if(adb(Hash)!=check.Hash)throw new InvalidOperationException("Проверь телефон и версию APK. Сравнение отменено.");
        check.Compare(adb,Link(adb(Status)));
    }
    string Snapshot(string hash,string status,string runner){
        check.Begin(adb,hash,Link(status),runner);
        if(check.UsbChanged)return "Служба ответила, но режим USB не подтвердился. Оставь кабель подключённым и скопируй отчёт.";
        return Ready;
    }
    // FIX: one user-initiated test. Recheck the target inside the same shell
    // that switches USB, since "-d" alone does not pin a device across reconnects.
    string preparation="";
    string Block(string reason){
        preparation+="\r\nПроверка остановлена. "+reason;
        return reason;
    }
    static string Guard(string boot,string hash){
        if(!Regex.IsMatch(boot,@"\A[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\z") ||
            !Regex.IsMatch(hash,@"\A[0-9a-f]{64}\z"))throw new InvalidDataException("Нет данных для проверки телефона.");
        return "test \"$(cat /proc/sys/kernel/random/boot_id)\" = "+boot+
            " && test \"$("+Hash+")\" = "+hash+
            " && test \"$("+Status+")\" = '"+Needed+"' || exit 1; "+
            "test -z \"$(pidof pura_single)\" && test \"$("+UsbCheck.Projection+")\" != active || exit 1; ";
    }
    static string Request(UsbCheck.Sample s,string hash){
        if(!s.Switchable)throw new InvalidOperationException("Режим USB не поддерживается.");
        return Guard(s.Boot,hash)+
            "test \"$(settings get global allow_charging_adb)\" = 1 && "+
            "test \"$(settings get global adb_enabled)\" = 1 && "+
            "test \"$(getprop sys.usb.state)\" = "+s.Usb.ToLowerInvariant()+" && "+
            "test \"$(getprop sys.usb.config)\" = "+s.Config.ToLowerInvariant()+" || exit 1; "+
            "svc usb setFunctions";
    }
    const string ProjectionHint="Останови трансляцию или запись экрана на телефоне и повтори проверку.";
    const string WorkerHint="Не удалось подтвердить остановку службы. Повторный запуск пропущен. Открой Pura и проверь состояние службы.";
    const string NetworkHint="Осталась сетевая функция USB. Проверь «Настройки → Мобильная сеть → Личная точка доступа → Ещё → USB-модем». Выключи USB-модем и выбери «Только зарядка».";
    string Prepare(string hash,ref string status,out string boot){
        boot="";
        var first=UsbCheck.Take(adb,UsbCheck.Probe);
        preparation="Pura Start USB test.4 · Подготовка\r\n";
        if(first==null)return Block("Не удалось прочитать режим USB. Проверь кабель и отладку.");
        preparation+="Исходно. "+first.ModeInfo();
        boot=first.Boot;
        if(boot=="")return Block("Не удалось проверить загрузку телефона.");
        if(first.Projection=="active")return Block(ProjectionHint);
        if(status==Needed && first.Worker!="none")return Block(WorkerHint);
        if(first.Clean)return null;
        if(first.Charge!="1")return Block("Проверь «Для разработчиков → Разрешить отладку по ADB только при зарядке». Режим не менялся.");
        if(status!=Needed)
            return Block("Служба работает или её состояние неясно. USB не менялся. Проверь после штатной остановки службы.");
        if(!first.Switchable)return Block(first.Network?NetworkHint:"Неизвестный или переходный режим USB. Выбери «Только зарядка» на телефоне и повтори.");
        preparation+="\r\nЗапрошен режим «Только зарядка» для текущего подключения.";
        // A mode change can close this shell before it can reply. Only fresh
        // samples count. Never retry the mutation, even when it timed out.
        try{adb(Request(first,hash));}
        catch(InvalidOperationException){}
        catch(TimeoutException){}
        var timer=Stopwatch.StartNew();
        UsbCheck.Sample last=null;
        int stable=0;
        for(int i=0;i<14 && timer.ElapsedMilliseconds<20000;i++){
            wait(i==0?1300:750);
            var now=UsbCheck.Take(adb,UsbCheck.Probe);
            if(now==null || now.Boot==""){stable=0;continue;}
            if(now.Boot!=boot)return Block("Телефон или загрузка Android изменились. Запуск отменён.");
            last=now;
            if(now.Projection=="active")return Block(ProjectionHint);
            if(!now.Clean){stable=0;continue;}
            if(++stable<2)continue;
            preparation+="\r\nПосле переключения. "+now.ModeInfo()+"\r\nДва замера без передачи данных по USB.";
            if(adb(Hash)!=hash)return Block("После переключения APK изменился. Запуск отменён.");
            status=adb(Status);
            if(status!=Needed && status!=Live)return Block("Состояние Pura изменилось. Открой её после завершения разговора.");
            if(status==Needed && now.Worker!="none")return Block(WorkerHint);
            return null;
        }
        if(last==null || stable==0 && last.Clean)
            return Block("ADB не вернулся стабильно. Подключи телефон заново, проверь отладку и скопируй отчёт. Служба не запускалась.");
        preparation+="\r\nПоследний доступный замер. "+last.ModeInfo();
        return Block(last.Network?NetworkHint:"Два замера в режиме зарядки не подтверждены. Проверь режим USB на телефоне и скопируй отчёт.");
    }
    public string Run(){
        if(adb("get-state")!="device")return "Подключи один телефон по USB и подтверди отладку на телефоне.";
        string hash=adb(Hash);
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Preview)return "Нужна проверенная Pura 1.4.0, 1.5.0, 1.5.1 или 1.6.0 в основном профиле. Установка и права не изменены.";
        string status=adb(Status);
        if(status==""){
            adb(Home);
            wait(900);
            status=adb(Status);
        }
        if(status.Contains("recording=true"))return "Идёт запись. Повтори после разговора.";
        if(status=="PuraSingle enabled=false live=false recording=false")
            return "В Pura нажми «Разрешить подключение», подтверди и повтори запуск.";
        if(status!=Needed && status!=Live)return "Открой главный экран Pura на телефоне и повтори запуск.";
        string boot;
        string blocked=Prepare(hash,ref status,out boot);
        if(blocked!=null)return blocked;
        if(status==Live)return Snapshot(hash,status,null);
        // FIX: refuse activation if a USB function returned after the last poll.
        string runner=adb(Guard(boot,hash)+
            "test \"$("+UsbCheck.Tether+")\" != active || exit 1; "+
            "test \"$(getprop sys.usb.state)\" = adb && test \"$(getprop sys.usb.config)\" = adb || exit 1; "+
            Start(hash));
        for(int i=0;i<8;i++){
            wait(600);
            status=adb(Status);
            if(status==Live)return Snapshot(hash,status,runner);
            if(status!=Needed && status!="")break;
        }
        check.Begin(adb,hash,Link(status),runner);
        return "Связь со службой не подтверждена. Проверь статус в Pura на телефоне.";
    }
}

// FIX: only compare fixed process names and typed fields. No raw device data in the report.
internal sealed class UsbCheck {
    // FIX: keep application names, IP addresses, log lines and interface
    // names on Android. Unknown dumpsys formats must not imply "off".
    internal const string Projection="dumpsys -t 1 media_projection 2>/dev/null | awk '"+
        "/^[[:space:]]*Media Projection:[[:space:]]*$/ {p=1;next} "+
        "p && /^[[:space:]]*null[[:space:]]*$/ {print \"inactive\";exit} "+
        "p && /uid=[0-9]+/ {print \"active\";exit} p {exit}'";
    internal const string Tether="dumpsys -t 1 tethering 2>/dev/null | awk '"+
        "/^[[:space:]]*Tether state:[[:space:]]*$/ {p=1;next} "+
        "p && /^[[:space:]]*(rndis|usb|ncm)[0-9]* - TetheredState -/ {a=1} "+
        "p && /^[[:space:]]*Upstream wanted:/ {print (a?\"active\":\"not_seen\");exit}'";
    // FIX: sample the active and configured USB functions separately. Only
    // fixed properties are read. Never request the full property list.
    public const string Probe=
        "echo projection=$("+Projection+"); echo tether=$("+Tether+"); "+
        "echo boot=$(cat /proc/sys/kernel/random/boot_id 2>/dev/null); echo time=$(date +%s.%3N); "+
        "echo up=$(cut -d. -f1 /proc/uptime); echo firmware=\"$(getprop ro.build.display.id)\"; "+
        "echo sdk=$(getprop ro.build.version.sdk); echo init=$(getprop init.svc.adbd); "+
        "echo config=$(getprop sys.usb.config); echo configfs=$(getprop sys.usb.configfs); "+
        "echo defaultusb=$(getprop persist.sys.usb.config); echo adb=$(settings get global adb_enabled 2>/dev/null); "+
        "echo usb=$(getprop sys.usb.state); echo charge=$(settings get global allow_charging_adb 2>/dev/null); "+
        "procs=$(ps -A -o NAME,PID 2>/dev/null | awk '$1==\"pura_single\" || $1==\"adbd\" || $1==\"com.huawei.phone.recorder\"') || procs=''; "+
        "sample() { ids=$(echo \"$procs\" | awk -v n=\"$2\" '$1==n {print $2}'); "+
        "case \"$ids\" in '') if echo \"$procs\" | grep -q '^adbd[[:space:]]'; then echo $1=none; else echo $1=unknown; fi; return;; "+
        "*[!0-9]*) echo $1=unknown; return;; esac; "+
        "echo $1=$(awk '{print $1,$5,$6,$22}' /proc/$ids/stat 2>/dev/null); "+
        "cg=$(grep '^0::/' /proc/$ids/cgroup 2>/dev/null); "+
        "case $1 in worker) worker_cg=$cg;; adbd) adb_cg=$cg;; esac; }; "+
        "sample worker pura_single; sample app com.huawei.phone.recorder; sample adbd adbd; "+
        // FIX: setsid changes SID, not membership in the Android control group.
        "if test -n \"$worker_cg\" && test -n \"$adb_cg\"; then "+
        "if test \"$worker_cg\" = \"$adb_cg\"; then echo cgroup=same; "+
        "case \"$adb_cg\" in */pid_$ids) echo adbgroup=1;; esac; "+
        "else echo cgroup=different; fi; fi";

    // FIX: independent, short-lived, idle control. No phone files, network,
    // signal handlers or recording. Keep the PID and start tick in memory.
    const string ControlSample=
        "if test -r /proc/$ctrl/stat; then "+
        "echo control=$(awk '{if ($2==\"(sleep)\" && $3!=\"Z\") print $1,$5,$6,$22; else print \"other\"}' /proc/$ctrl/stat 2>/dev/null); "+
        "ccg=$(grep '^0::/' /proc/$ctrl/cgroup 2>/dev/null); "+
        "if test -n \"$ccg\" && test -n \"$adb_cg\"; then "+
        "if test \"$ccg\" = \"$adb_cg\"; then echo controlgroup=same; else echo controlgroup=different; fi; fi; "+
        "elif test ! -d /proc/$ctrl && test -r /proc/$$/stat; then echo control=none; else echo control=unknown; fi";
    public const string BeginProbe=Probe+"; "+
        "if test -x /system/bin/setsid && test -x /system/bin/sleep; then "+
        "/system/bin/setsid /system/bin/sleep 180 </dev/null >/dev/null 2>&1 & ctrl=$!; "+
        "sleep 0.1; "+ControlSample+"; fi";
    public static string CompareProbe(string pid){
        if(!Regex.IsMatch(pid,@"\A[1-9][0-9]{0,6}\z"))throw new InvalidDataException("Нет PID контрольного процесса.");
        return Probe+"; ctrl="+pid+"; "+ControlSample;
    }

    // Only the reason codes emitted by awk cross USB. No raw log lines are retained or copied.
    internal static string Filter(string pid,string since,string daemon){
        const string number=@"\A[1-9][0-9]{0,6}\z";
        if(!Regex.IsMatch(pid,number) || !(daemon=="0" || Regex.IsMatch(daemon,number)) ||
            !Regex.IsMatch(since,@"\A[0-9]{10}\.[0-9]{3}\z"))
            throw new InvalidDataException("Нет данных для фильтра событий.");
        return "{ logcat -d -T "+since+" -v brief -b crash -b system -b main -b events "+
            "-s AndroidRuntime:E libc:F am_crash:I am_kill:I ActivityManager:I lowmemorykiller:I lmkd:I init:I libprocessgroup:I 2>/dev/null "+
            "&& echo PURA_SCAN_OK; } | awk -v pid="+pid+" -v daemon="+daemon+" '"+
            "/^PURA_SCAN_OK$/ {print \"scan-ok\";next} "+
            "daemon>0 && /libprocessgroup/ && /[Kk]ill/ && $0 ~ (\"(pid |pid_|PID )\" daemon \"([^0-9]|$)\") {groupstop=1} "+
            "/init *[(]/ && /adbd/ && /[Kk]ill|[Ss]topping|exited|[Ss]ending signal/ {adbstop=1} "+
            "/(^|[^a-zA-Z0-9_])pura_single([^a-zA-Z0-9_]|$)/ && $0 ~ (\"([^0-9]|^)\" pid \"([^0-9]|$)\") {"+
            "if($0 ~ /am_crash|Fatal signal|AndroidRuntime/) crash=1; "+
            "if($0 ~ /am_kill|Killing /) killed=1; "+
            "if($0 ~ /lowmemorykiller|lmkd/) low=1} "+
            "END {if(crash) print \"crash\"; if(killed) print \"kill\"; if(low) print \"memory\"; "+
            "if(adbstop) print \"stop-adbd\"; if(groupstop) print \"stop-group\"}'";
    }
    internal sealed class Sample {
        // FIX: USB functions are evidence about the transport, not proof
        // of internet sharing. Only an observed tethered interface is positive.
        internal readonly string Projection,Tether;
        internal bool Network {get{return Tether=="active" || Regex.IsMatch(Usb+","+Config,@"(^|,)(RNDIS|NCM)(,|$)");}}
        internal bool Clean {get{return Usb=="ADB" && Config=="ADB" && Adb=="1" && Init=="running" &&
            Projection!="active" && Tether!="active";}}
        internal bool Switchable {get{
            if(Charge!="1" || Adb!="1" || Init!="running" || Usb!=Config || Projection=="active")return false;
            bool data=false,debug=false;
            foreach(string mode in Usb.Split(',')){
                switch(mode){
                case "ADB":debug=true;break;
                case "HDB":case "HISUITE":case "MTP":case "PTP":case "MASS_STORAGE":case "RNDIS":case "NCM":data=true;break;
                default:return false;
                }
            }
            return data && debug;
        }}
        internal string Extras(){
            return "Признаки MediaProjection: "+(Projection=="active"?"есть":Projection=="inactive"?"нет":"н/д")+
                ". Активная раздача по USB: "+(Tether=="active"?"обнаружена":Tether=="not_seen"?"не обнаружена":"н/д")+".";
        }
        internal string ModeInfo(){
            return "USB: "+Usb+". Конфигурация: "+Config+". Отладка при зарядке: "+Charge+". "+Extras();
        }
        internal readonly string Boot,Time,Worker,Daemon,App,Usb,Charge,Group;
        internal readonly string DaemonGroup;
        internal readonly string Firmware,Sdk,Config,DefaultUsb,Adb,Init,ConfigFs,Control,ControlGroup,Up;
        internal string ControlPid {
            get {
                if(Control.IndexOf(' ')<=0)return "";
                string[] f=Control.Split(' ');
                return f[0]==f[1] && f[0]==f[2]?f[0]:"";
            }
        }
        static string Value(string s){return s.Length==0?"н/д":s;}
        // FIX: only known USB tokens reach the clipboard. An unfamiliar mode
        // must not be described as "charge only" simply because MTP is absent.
        static string Modes(string data,string key){
            string value=Read(data,key,"[a-z0-9_]+(,[a-z0-9_]+)*");
            if(value.Length==0 || value.Length>100)return "н/д";
            string[] modes=value.Split(',');
            for(int i=0;i<modes.Length;i++){
                switch(modes[i]){
                    case "mtp":case "ptp":case "adb":case "hdb":case "hisuite":case "mass_storage":
                    case "midi":case "rndis":case "ncm":case "none":case "accessory":case "audio_source":
                    case "charging":case "manufacture":modes[i]=modes[i].ToUpperInvariant();break;
                    default:modes[i]="?";break;
                }
            }
            return string.Join(",",modes);
        }
        static string Read(string data,string key,string format){
            var matches=Regex.Matches(data,"^"+key+"=("+format+")\\r?$",RegexOptions.Multiline);
            return matches.Count==1 ? matches[0].Groups[1].Value : "";
        }
        public Sample(string data){
            Projection=Read(data,"projection","active|inactive");
            Tether=Read(data,"tether","active|not_seen");
            Boot=Read(data,"boot","[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
            Time=Read(data,"time",@"[0-9]{10}\.[0-9]{3}");
            const string tuple="none|[1-9][0-9]{0,6} [0-9]{1,7} [0-9]{1,7} [0-9]{1,18}";
            Worker=Read(data,"worker",tuple);
            Daemon=Read(data,"adbd",tuple);
            App=Read(data,"app",tuple);
            Usb=Modes(data,"usb");Config=Modes(data,"config");DefaultUsb=Modes(data,"defaultusb");
            Firmware=Value(Read(data,"firmware",@"(?:[A-Z]{2,5}-[A-Z0-9]{2,6} )?[0-9]{1,2}\.[0-9]{1,2}\.[0-9]{1,2}\.[0-9]{1,4}(?:\(C[0-9]{1,4}(?:[ERP][0-9]{1,3}){0,3}\))?"));
            Sdk=Value(Read(data,"sdk","[0-9]{2}"));
            Init=Value(Read(data,"init","running|stopped|stopping|restarting"));
            Adb=Value(Read(data,"adb","0|1"));ConfigFs=Value(Read(data,"configfs","0|1"));
            Up=Read(data,"up","[0-9]{1,10}");
            Control=Read(data,"control","other|"+tuple);
            ControlGroup=Read(data,"controlgroup","same|different");
            string charge=Read(data,"charge","0|1");
            Charge=charge==""?"н/д":charge;
            string group=Read(data,"cgroup","same|different");
            Group=group=="same"?"общая":group=="different"?"разная":"н/д";
            DaemonGroup=group=="same" && Read(data,"adbgroup","1")=="1" && Daemon.Contains(" ")?Daemon.Split(' ')[0]:"0";
        }
        public string Describe(string link){
            string process=Worker==""?"нет данных":Worker=="none"?"нет":"есть";
            if(Worker.IndexOf(' ')>0){
                string[] f=Worker.Split(' ');
                process="PID "+f[0]+", PGID "+f[1]+", SID "+f[2]+". Отдельный сеанс: "+
                    ((f[0]==f[1] && f[0]==f[2])?"да":"нет");
            }
            return "Связь: "+link+". Служба: "+process+".\r\nCgroup с adbd: "+Group+". USB: "+Usb+
                ".\r\nКонфигурация: "+Config+". По умолчанию: "+DefaultUsb+".\r\nADB="+Adb+", allow_charging_adb: "+Charge+
                ", configfs="+ConfigFs+", adbd="+Init+".\r\n"+Extras();
        }
        internal string ControlStatus(Sample now){
            long start,end;
            bool timed=long.TryParse(Up,out start) & long.TryParse(now.Up,out end);
            string prefix=timed && end>=start?"Через "+(end-start)+" с — ":"";
            if(ControlPid=="")return prefix+"контроль не запущен или не подтверждён";
            if(prefix=="")return "контроль не проверен";
            // Reserve five seconds for clock granularity and command latency.
            if(end-start>=175)return prefix+"срок проверки истёк, результат контроля неизвестен";
            if(now.Control=="none")return prefix+"контроль исчез";
            if(now.Control=="other")return prefix+"PID занят другим процессом или процесс завершён";
            if(now.Control=="" || now.Control.Split(' ')[0]!=ControlPid)return prefix+"контроль не проверен";
            return prefix+(Change(Control,now.Control)=="прежний"?"контроль сохранился":"PID занят другим процессом");
        }
    }
    static string Change(string a,string b){
        if(a=="" || b=="")return "нет данных";
        if(b=="none")return "не виден";
        if(a=="none")return "появился";
        string[] x=a.Split(' '), y=b.Split(' ');
        return x[0]==y[0] && x[3]==y[3]?"прежний":"перезапущен";
    }
    Sample first;
    string initial;
    public string Hash {get;private set;}
    public string Report {get;private set;}
    // FIX: a USB function can return between activation and the baseline.
    public bool UsbChanged {get{return first!=null && first.Boot!="" && !first.Clean;}}
    public bool CanCompare {get{return first!=null && first.Boot!="" && !UsbChanged;}}
    internal static Sample Take(Func<string,string> adb,string command){
        try{return new Sample(adb(command));}
        catch(InvalidOperationException){return null;}
        catch(TimeoutException){return null;}
    }
    public void Begin(Func<string,string> adb,string hash,string link,string reply){
        Hash=hash;
        string version=hash==Activation.Release?"1.4.0":hash==Activation.Previous?"1.5.0":hash==Activation.Diagnostics?"1.5.1":"1.6.0";
        string runner=reply==null?"уже работала, запуск пропущен":
            reply=="PURA_RUNNER=setsid"?"setsid":reply=="PURA_RUNNER=nohup"?"nohup":"не подтверждён";
        initial="Pura Start USB test.4 · APK "+version+"\r\nЗапуск: "+runner+".\r\n";
        first=Take(adb,link=="есть"?BeginProbe:Probe);
        if(first!=null)initial+="Прошивка: "+first.Firmware+" · API "+first.Sdk+".\r\n";
        initial+="До. "+(first==null?"Снимок недоступен.":first.Describe(link));
        if(first!=null)initial+="\r\nПервый замер: "+(first.ControlPid==""?"контроль не запущен или не подтверждён":
            first.ControlGroup=="same"?"контроль в группе adbd":first.ControlGroup=="different"?
            "контроль в другой группе":"контроль запущен, группа неизвестна")+".";
        if(UsbChanged)initial+="\r\nUSB изменился до отключения кабеля или режим больше не подтверждён. Сравнение отменено.";
        else if(!CanCompare)initial+="\r\nСравнение недоступно. Нет отметки загрузки Android.";
        Report=initial;
    }
    string Reason(Func<string,string> adb){
        if(first.Time=="")return "Нет отметки времени.";
        string flags;
        try{flags=adb(Filter(first.Worker.Split(' ')[0],first.Time,first.DaemonGroup));}
        catch(InvalidOperationException){return "События недоступны.";}
        catch(TimeoutException){return "События недоступны.";}
        string[] codes=flags.Split(new[]{'\r','\n'},StringSplitOptions.RemoveEmptyEntries);
        if(Array.IndexOf(codes,"scan-ok")<0)return "События недоступны.";
        string result="";
        if(Array.IndexOf(codes,"crash")>=0)result+=" возможный сбой процесса.";
        if(Array.IndexOf(codes,"kill")>=0)result+=" остановка системой.";
        if(Array.IndexOf(codes,"memory")>=0)result+=" сигнал нехватки памяти.";
        if(Array.IndexOf(codes,"stop-adbd")>=0)result+=" событие остановки adbd.";
        if(first.DaemonGroup!="0" && Array.IndexOf(codes,"stop-group")>=0)result+=" сигнал остановки общей группы adbd.";
        return result==""?"Причина не установлена. Совпадений в доступных событиях нет.":"Возможные признаки:"+result;
    }
    public void Compare(Func<string,string> adb,string link){
        Sample now=Take(adb,first.ControlPid==""?Probe:CompareProbe(first.ControlPid));
        if(now==null || now.Boot=="")throw new InvalidOperationException("Не удалось проверить загрузку. Верни USB и повтори сравнение.");
        if(first.Boot!=now.Boot){
            Report=initial+"\r\nСравнение отменено. Это другая загрузка Android или другой телефон.";
            return;
        }
        string delta=Change(first.Worker,now.Worker);
        string result;
        if(first.Worker=="" || now.Worker=="")result="процесс не удалось проверить";
        else if(first.Worker=="none")result="при первом замере процесс не найден";
        else if(now.Worker=="none")result="процесс службы пропал. "+Reason(adb);
        else if(delta=="прежний")result="процесс прежний, "+(link=="нет"?"связи нет":link=="есть"?"связь есть":"статус Pura: "+link);
        else result="процесс сменился. "+Reason(adb);
        Report=initial+"\r\nПосле. "+now.Describe(link)+"\r\nadbd: "+Change(first.Daemon,now.Daemon)+
            ". Процесс Pura: "+Change(first.App,now.App)+".\r\nСравнение: "+first.ControlStatus(now)+
            (first.Usb!=now.Usb || first.Config!=now.Config?"\r\nUSB изменился между замерами.": "")+"\r\nИтог: "+result;
    }
}

internal static class Usb {
    static readonly string[] Names={"adb.exe","AdbWinApi.dll","AdbWinUsbApi.dll","libwinpthread-1.dll"};
    static readonly string[] Digests={
        "ADB_DIGEST","API_DIGEST","USB_DIGEST","THREAD_DIGEST"};
    public static readonly string Folder=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"platform-tools");
    static string Digest(string f){
        using(var sha=SHA256.Create())using(var stream=File.OpenRead(f))
            return BitConverter.ToString(sha.ComputeHash(stream)).Replace("-","").ToLowerInvariant();
    }
    public static bool Installed(){
        for(int i=0;i<Names.Length;i++){
            string f=Path.Combine(Folder,Names[i]);
            if(!File.Exists(f)||Digest(f)!=Digests[i])return false;
        }
        return true;
    }
    public static string Run(string command){
        var info=new ProcessStartInfo(Path.Combine(Folder,Names[0]),command=="get-state"?"-d get-state":
            "-d shell \""+command.Replace("\"","\\\"")+"\""){
            WorkingDirectory=Folder,UseShellExecute=false,CreateNoWindow=true,
            RedirectStandardError=true,RedirectStandardOutput=true
        };
        foreach(string key in new[]{"ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT","ANDROID_SERIAL"})
            info.EnvironmentVariables.Remove(key);
        using(var p=Process.Start(info)){
            var output=p.StandardOutput.ReadToEndAsync();
            var err=p.StandardError.ReadToEndAsync();
            // FIX: stop only the stalled local ADB client, never the USB server or Android worker.
            if(!p.WaitForExit(12000)){
                try{if(!p.HasExited)p.Kill();}catch(InvalidOperationException){}
                throw new TimeoutException();
            }
            if(!output.Wait(2000)||!err.Wait(2000))throw new TimeoutException();
            if(p.ExitCode==0)return output.Result.Trim();
            if(err.Result.Contains("unauthorized"))throw new InvalidOperationException("Разблокируй телефон и подтверди отладку только для своего ПК.");
            if(err.Result.Contains("more than one"))throw new InvalidOperationException("Оставь подключённым только один телефон по USB.");
            throw new InvalidOperationException("Проверь кабель, отладку при зарядке, режим «Только зарядка» и состояние Pura. Повтори проверку после завершения разговора.");
        }
    }
}

internal sealed class MainWindow:Form {
    readonly Label title=new Label(),status=new Label();
    readonly Button retry=new Button(),copy=new Button();
    readonly TextBox report=new TextBox();
    Activation session;
    bool running;
    public MainWindow(){
        Text="Pura Start · Диагностика USB · test.4";Font=new Font("Segoe UI",10);BackColor=Color.FromArgb(245,249,248);
        FormBorderStyle=FormBorderStyle.FixedDialog;MaximizeBox=false;
        StartPosition=FormStartPosition.CenterScreen;AutoScaleMode=AutoScaleMode.Dpi;
        ClientSize=new Size(620,520); AutoScroll=true;
        title.SetBounds(22,16,552,32);title.Font=new Font(Font,FontStyle.Bold);title.ForeColor=Color.FromArgb(0,92,81);
        status.SetBounds(22,52,576,104);
        report.Multiline=true;report.ReadOnly=true;report.BackColor=Color.White;
        report.ScrollBars=ScrollBars.Vertical;report.BorderStyle=BorderStyle.FixedSingle;
        report.SetBounds(22,164,576,232);
        report.AccessibleName="Отчёт USB";
        var note=new Label{Text="Отчёт остаётся в этом окне. Отправки данных нет."};
        note.SetBounds(22,408,576,28);
        retry.SetBounds(22,448,324,46);retry.FlatStyle=FlatStyle.Flat;retry.FlatAppearance.BorderSize=0;
        retry.BackColor=title.ForeColor;retry.ForeColor=Color.White;retry.Click+=(s,e)=>Begin();
        copy.SetBounds(356,448,242,46);copy.Text="Скопировать отчёт";copy.Enabled=false;
        copy.Click+=(s,e)=>{
            try{Clipboard.SetText(report.Text);copy.Text="Скопировано";}
            catch(System.Runtime.InteropServices.ExternalException){report.Focus();report.SelectAll();copy.Text="Нажми Ctrl+C";}
        };
        Controls.AddRange(new Control[]{title,status,report,note,retry,copy});
        ActiveControl=retry;
        // FIX: opening the EXE alone never switches USB or starts a service.
        title.Text="Проверка в режиме «Только зарядка»";
        status.Text="Помощник запросит зарядку с ADB для текущего подключения. USB-модем и передача файлов могут прерваться. Заверши копирование и отключи трансляцию экрана. Если ПК получает интернет с телефона по USB, связь может пропасть.";
        retry.Text=StartLabel;
        report.Text="1. Подключи один разблокированный телефон и открой главный экран Pura. Звонить не нужно.\r\n\r\n"+
            "2. Проверь «Отладка по USB» и «Разрешить отладку по ADB только при зарядке» в меню «Для разработчиков».\r\n\r\n"+
            "3. Нажми кнопку внизу. Дождись первого замера, даже если USB временно отключится. Помощник не меняет режим по умолчанию. Прежний режим можно выбрать в шторке после проверки.";
    }
    const string StartLabel="Включить зарядку с ADB и проверить";
    async void Begin(){
        if(running)return;
        bool comparing=session!=null && session.CanCompare;
        running=true;retry.Enabled=false;retry.Text="Проверяю…";copy.Enabled=false;copy.Text="Скопировать отчёт";
        title.Text=comparing?"Сравнение без запуска службы":"Проверяю режим USB и связь с Pura";
        status.Text=comparing?"Сверяю два замера. USB и служба останутся без изменений.":
            "Оставь кабель подключённым. При смене режима USB может временно пропасть. Подтверди отладку только для своего ПК.";
        try{
            if(!Usb.Installed())throw new InvalidDataException("Проверь комплект platform-tools рядом с PuraStart.exe. Нужна версия, использованная при сборке.");
            // FIX: reconnecting can never restart the worker in a diagnostic session.
            if(comparing){
                await System.Threading.Tasks.Task.Run(()=>session.Compare());
                title.Text="Результат проверки USB";
                status.Text="Скопируй отчёт и проверь его перед отправкой. Если служба остановилась, для нового запуска закрой окно и снова открой Pura Start.";
                return;
            }
            session=new Activation(Usb.Run,Thread.Sleep);
            string result=await System.Threading.Tasks.Task.Run(()=>session.Run());
            if(result==Activation.Ready){
                title.Text=result;
                status.Text=session.CanCompare?
                    "Оставь оба окна открытыми. Отключи USB на 30 секунд и запомни статус Pura. Верни кабель и нажми «Сравнить» в течение двух минут. Звонить не нужно.":
                    "Служба на связи. Не удалось собрать все данные. Скопируй отчёт и при необходимости повтори проверку.";
                return;
            }
            title.Text="Нужно действие";status.Text=result;
        }catch(InvalidOperationException ex){title.Text="Нужно действие";status.Text=ex.Message;}
        catch(InvalidDataException ex){title.Text="Нужно действие";status.Text=ex.Message;}
        catch(Exception){title.Text="Нет подтверждения";status.Text="Проверь подключение и статус в Pura. Скопируй отчёт, если он доступен.";}
        finally{
            report.Text=session==null?"":session.Report;
            copy.Enabled=report.TextLength>0;
            retry.Text=session!=null && session.CanCompare?"Сравнить после подключения":StartLabel;
            running=false;retry.Enabled=true;
        }
    }
    [STAThread] public static void Main(){
        Application.EnableVisualStyles();
        Application.Run(new MainWindow());
    }
}
