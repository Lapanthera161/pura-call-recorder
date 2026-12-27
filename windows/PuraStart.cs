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
    public string Report {get{return check.Report;}}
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
        return Ready;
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
        if(status==Live)return Snapshot(hash,status,null);
        if(status.Contains("recording=true"))return "Идёт запись. Повтори после разговора.";
        if(status=="PuraSingle enabled=false live=false recording=false")
            return "В Pura нажми «Разрешить подключение», подтверди и повтори запуск.";
        if(status!=Needed)return "Открой главный экран Pura на телефоне и повтори запуск.";
        string runner=adb(Start(hash));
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
    public const string Probe=
        "echo boot=$(cat /proc/sys/kernel/random/boot_id 2>/dev/null); echo time=$(date +%s.%3N); "+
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
    sealed class Sample {
        internal readonly string Boot,Time,Worker,Daemon,App,Usb,Charge,Group;
        internal readonly string DaemonGroup;
        static string Read(string data,string key,string format){
            var matches=Regex.Matches(data,"^"+key+"=("+format+")\\r?$",RegexOptions.Multiline);
            return matches.Count==1 ? matches[0].Groups[1].Value : "";
        }
        public Sample(string data){
            Boot=Read(data,"boot","[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
            Time=Read(data,"time",@"[0-9]{10}\.[0-9]{3}");
            const string tuple="none|[1-9][0-9]{0,6} [0-9]{1,7} [0-9]{1,7} [0-9]{1,18}";
            Worker=Read(data,"worker",tuple);
            Daemon=Read(data,"adbd",tuple);
            App=Read(data,"app",tuple);
            string usb=Read(data,"usb","[a-z_]+(,[a-z_]+)*");
            string[] modes=usb.Split(',');
            Usb=Array.IndexOf(modes,"mtp")>=0?"MTP":Array.IndexOf(modes,"ptp")>=0?"PTP":usb=="adb"?"ADB":"другой / неизвестно";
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
            return "Связь: "+link+". Служба: "+process+".\r\nUSB: "+Usb+", allow_charging_adb: "+Charge+". Cgroup с adbd: "+Group+".";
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
    public bool CanCompare {get{return first!=null && first.Boot!="";}}
    static Sample Take(Func<string,string> adb){
        try{return new Sample(adb(Probe));}
        catch(InvalidOperationException){return null;}
        catch(TimeoutException){return null;}
    }
    public void Begin(Func<string,string> adb,string hash,string link,string reply){
        Hash=hash;
        string version=hash==Activation.Release?"1.4.0":hash==Activation.Previous?"1.5.0":hash==Activation.Diagnostics?"1.5.1":"1.6.0";
        string runner=reply==null?"уже работала, запуск пропущен":
            reply=="PURA_RUNNER=setsid"?"setsid":reply=="PURA_RUNNER=nohup"?"nohup":"не подтверждён";
        initial="Pura Start USB test.2 · APK "+version+"\r\nЗапуск: "+runner+".\r\n";
        first=Take(adb);
        initial+="До. "+(first==null?"Снимок недоступен.":first.Describe(link));
        if(!CanCompare)initial+="\r\nСравнение недоступно. Нет отметки загрузки Android.";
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
        Sample now=Take(adb);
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
            ". Процесс Pura: "+Change(first.App,now.App)+".\r\nИтог: "+result;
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
            throw new InvalidOperationException("Проверь USB, отладку и доступ к телефону. Если нужно, выбери «Передача файлов».");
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
        Text="Pura Start · Диагностика USB · test.2";Font=new Font("Segoe UI",10);BackColor=Color.FromArgb(245,249,248);
        FormBorderStyle=FormBorderStyle.FixedDialog;MaximizeBox=false;
        StartPosition=FormStartPosition.CenterScreen;AutoScaleMode=AutoScaleMode.Dpi;
        ClientSize=new Size(596,456); AutoScroll=true;
        title.SetBounds(22,16,552,32);title.Font=new Font(Font,FontStyle.Bold);title.ForeColor=Color.FromArgb(0,92,81);
        status.SetBounds(22,52,552,92);
        report.Multiline=true;report.ReadOnly=true;report.BackColor=Color.White;
        report.ScrollBars=ScrollBars.Vertical;report.BorderStyle=BorderStyle.FixedSingle;
        report.SetBounds(22,146,552,190);
        report.AccessibleName="Отчёт USB";
        var note=new Label{Text="Отчёт остаётся в этом окне. Отправки данных нет."};
        note.SetBounds(22,348,552,28);
        retry.SetBounds(22,388,310,46);retry.FlatStyle=FlatStyle.Flat;retry.FlatAppearance.BorderSize=0;
        retry.BackColor=title.ForeColor;retry.ForeColor=Color.White;retry.Click+=(s,e)=>Begin();
        copy.SetBounds(344,388,230,46);copy.Text="Скопировать отчёт";copy.Enabled=false;
        copy.Click+=(s,e)=>{
            try{Clipboard.SetText(report.Text);copy.Text="Скопировано";}
            catch(System.Runtime.InteropServices.ExternalException){report.Focus();report.SelectAll();copy.Text="Нажми Ctrl+C";}
        };
        Controls.AddRange(new Control[]{title,status,report,note,retry,copy});
        Shown+=(s,e)=>Begin();
    }
    async void Begin(){
        if(running)return;
        bool comparing=session!=null && session.CanCompare;
        running=true;retry.Enabled=false;retry.Text="Проверяю…";copy.Enabled=false;copy.Text="Скопировать отчёт";
        title.Text=comparing?"Сравнение без запуска службы":"Подключение Pura по USB";
        status.Text="Оставь подключённым один телефон. Если Android запросит доступ, подтверди отладку на телефоне.";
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
                    "Оставь окно и главный экран Pura открытыми. Отключи кабель на 30 секунд и посмотри статус на телефоне. Верни USB и нажми «Сравнить». Для теста звонить не нужно.":
                    "Служба на связи. Не удалось собрать все данные. Скопируй отчёт и при необходимости повтори проверку.";
                return;
            }
            title.Text="Нужно действие";status.Text=result;
        }catch(InvalidOperationException ex){status.Text=ex.Message;}
        catch(InvalidDataException ex){status.Text=ex.Message;}
        catch(Exception){status.Text="Не удалось подтвердить запуск. Проверь подключение и повтори.";}
        finally{
            report.Text=session==null?"":session.Report;
            copy.Enabled=report.TextLength>0;
            retry.Text=session!=null && session.CanCompare?"Сравнить после подключения":"Повторить";
            running=false;retry.Enabled=true;
        }
    }
    [STAThread] public static void Main(){
        Application.EnableVisualStyles();
        Application.Run(new MainWindow());
    }
}
