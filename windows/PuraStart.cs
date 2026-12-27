// FIX: a single, fixed activation path for a verified Pura APK on one USB device.
using System;
using System.IO;

using System.Text;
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
            "CLASSPATH=\"$p\" \"$runner\" app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
    }
    readonly Func<string,string> adb;
    readonly Action<int> wait;
    public Activation(Func<string,string> call,Action<int> sleep){adb=call;wait=sleep;}
    const string Live="PuraSingle enabled=true live=true recording=false";
    const string Needed="PuraSingle enabled=true live=false recording=false";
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
        if(status==Live)return Ready;
        if(status.Contains("recording=true"))return "Идёт запись. Повтори после разговора.";
        if(status=="PuraSingle enabled=false live=false recording=false")
            return "В Pura нажми «Разрешить подключение», подтверди и повтори запуск.";
        if(status!=Needed)return "Открой главный экран Pura на телефоне и повтори запуск.";
        adb(Start(hash));
        for(int i=0;i<8;i++){
            wait(600);
            status=adb(Status);
            if(status==Live)return Ready;
            if(status!=Needed && status!="")break;
        }
        return "Связь со службой не подтверждена. Проверь статус в Pura на телефоне.";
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
            if(!p.WaitForExit(12000)){throw new TimeoutException();}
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
    readonly Button retry=new Button();
    bool running;
    public MainWindow(){
        Text="Pura Start";Font=new Font("Segoe UI",10);BackColor=Color.FromArgb(245,249,248);
        FormBorderStyle=FormBorderStyle.FixedDialog;MaximizeBox=false;
        StartPosition=FormStartPosition.CenterScreen;AutoScaleMode=AutoScaleMode.Dpi;
        ClientSize=new Size(448,238);
        title.SetBounds(24,18,402,44);title.Font=new Font(Font,FontStyle.Bold);title.ForeColor=Color.FromArgb(0,92,81);
        status.SetBounds(24,66,402,90);
        retry.SetBounds(24,173,400,44);retry.FlatStyle=FlatStyle.Flat;retry.FlatAppearance.BorderSize=0;
        retry.BackColor=title.ForeColor;retry.ForeColor=Color.White;retry.Click+=(s,e)=>{if(retry.Text=="Готово")Close();else Begin();};
        Controls.AddRange(new Control[]{title,status,retry});
        Shown+=(s,e)=>Begin();
    }
    async void Begin(){
        if(running)return;
        running=true;retry.Enabled=false;retry.Text="Проверяю…";
        title.Text="Подключение Pura по USB";
        status.Text="Оставь подключённым один телефон. Если Android запросит доступ, подтверди отладку на телефоне.";
        try{
            if(!Usb.Installed())throw new InvalidDataException("Проверь комплект platform-tools рядом с PuraStart.exe. Нужна версия, использованная при сборке.");
            string result=await System.Threading.Tasks.Task.Run(()=>new Activation(Usb.Run,Thread.Sleep).Run());
            if(result==Activation.Ready){
                title.Text=result;
                status.Text="Служба Pura на связи. Можно отсоединить кабель. После перезагрузки телефона запусти Pura Start снова.";
                retry.Text="Готово";return;
            }
            title.Text="Нужно действие";status.Text=result;
        }catch(InvalidOperationException ex){status.Text=ex.Message;}
        catch(InvalidDataException ex){status.Text=ex.Message;}
        catch(Exception){status.Text="Не удалось подтвердить запуск. Проверь подключение и повтори.";}
        finally{
            if(retry.Text!="Готово"){retry.Text="Повторить";running=false;}
            retry.Enabled=true;
        }
    }
    [STAThread] public static void Main(){
        Application.EnableVisualStyles();
        Application.Run(new MainWindow());
    }
}
