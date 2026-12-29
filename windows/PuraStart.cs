// FIX: a single, fixed activation path for a verified Pura APK on one USB device.
using System;
using System.IO;

using System.Text;
using System.Diagnostics;
using System.Threading;
using System.Security.Cryptography;

using System.Windows.Forms;
using System.Drawing;

// FIX: the Windows helper has its own version. Keep trusted historical digests alongside the new build.
[assembly: System.Reflection.AssemblyVersion("1.6.2.0")]
[assembly: System.Reflection.AssemblyFileVersion("1.6.2.0")]
[assembly: System.Reflection.AssemblyProduct("Pura Start")]
[assembly: System.Reflection.AssemblyInformationalVersion("1.6.2")]

internal sealed class Activation {
    public const string Release="950aa6c9621da8540454cc994e18ca446f4f1f8005169789b917b4accf2dfa75";
    // FIX: keep the previous official APK pinned when adding the diagnostic build.
    public const string Previous="da50cc49334cbd28a42da2926765fe8e72bd5a7109e51cbf8f3f8c71e2c4b702";
    public const string Diagnostics="68e8e362f445c0015d7e8fcd0a7ddefcb0e3ec7613d8c255a2b8fa314c93db00";
    public const string Stable="be63d935ffad4bbdf3ec2bee22fd5b5a1fc9ecc456accb425fe1cf1f6076d787";
    public const string First162="f181743803f97f1a0c38e650c51bb4712c78c8786372ea9406342b8a11995e3a";
    public const string Preview="PREVIEW_DIGEST";
    public const string Ready="Готово к записи";
    public const string Hash="test $(am get-current-user) = 0 && pm path --user 0 com.huawei.phone.recorder | cut -c9- | xargs sha256sum | cut -c1-64";
    public const string Status="dumpsys activity com.huawei.phone.recorder/local.pura.Home | grep -Eo 'PuraSingle enabled=[^ ]+ live=[^ ]+ recording=[^ ]+' | sort -u";
    const string Home="am start -W --user 0 -n com.huawei.phone.recorder/local.pura.Home";
    public static string Start(string hash) {
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Preview)throw new InvalidOperationException();
        return "p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); " +
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+hash+" || exit 1; "+
            "CLASSPATH=\"$p\" nohup app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
    }
    readonly Func<string,string> adb;
    readonly Action<int> wait;
    public Activation(Func<string,string> call,Action<int> sleep){adb=call;wait=sleep;}
    const string Live="PuraSingle enabled=true live=true recording=false";
    const string Needed="PuraSingle enabled=true live=false recording=false";
    // FIX: RNDIS is a USB network function. Neither the Huawei service nor
    // tethering can be identified by that token. Read only the current modes.
    const string UsbMode="getprop sys.usb.state; getprop sys.usb.config";
    public const string NetworkHint="Обнаружен сетевой режим USB (RNDIS). После отключения кабеля служба может остановиться.\r\n\r\nВ окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». В запросе Android разреши отладку по USB только для своего ПК.\r\n\r\nЕсли подключение уже установлено, заверши его в PC Manager. Подключи кабель заново и нажми «Повторить».";
    public const string NetworkLive="Служба на связи, но по USB активен RNDIS. В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». Отладку по USB разреши только для своего ПК.\r\n\r\nОтсоедини кабель. Через 30 секунд проверь «Служба на связи» в Pura → Диагностика. При обрыве подключи телефон без PC Manager и нажми «Повторить».";
    bool HasRndis(){
        string fields=adb(UsbMode);
        foreach(string value in fields.Split(',', '\n', '\r'))
            if(string.Equals(value.Trim(),"rndis",StringComparison.OrdinalIgnoreCase))return true;
        return false;
    }
    public string Run(bool continueOnRndis=false){
        if(adb("get-state")!="device")return "Подключи один телефон по USB и подтверди отладку на телефоне.";
        string hash=adb(Hash);
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Preview)return "Нужна проверенная Pura 1.4.0, 1.5.0, 1.5.1, 1.6.0 или 1.6.2 в основном профиле. Установка и права не изменены.";
        string status=adb(Status);
        if(status==""){
            adb(Home);
            wait(900);
            status=adb(Status);
        }
        if(status==Live)return HasRndis()?NetworkLive:Ready;
        if(status.Contains("recording=true"))return "Идёт запись. Повтори после разговора.";
        if(status=="PuraSingle enabled=false live=false recording=false")
            return "В Pura нажми «Разрешить подключение», подтверди и повтори запуск.";
        if(status!=Needed)return "Открой главный экран Pura на телефоне и повтори запуск.";
        if(HasRndis() && !continueOnRndis)return NetworkHint;
        adb(Start(hash));
        for(int i=0;i<8;i++){
            wait(600);
            status=adb(Status);
            if(status==Live)return HasRndis()?NetworkLive:Ready;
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
    readonly Button retry=new Button(),proceed=new Button();
    bool running;
    public MainWindow(){
        Text="Pura Start "+Application.ProductVersion;Font=new Font("Segoe UI",10);BackColor=Color.FromArgb(245,249,248);
        FormBorderStyle=FormBorderStyle.FixedDialog;MaximizeBox=false;
        StartPosition=FormStartPosition.CenterScreen;AutoScaleMode=AutoScaleMode.Dpi;
        ClientSize=new Size(490,320);AutoScroll=true;
        title.SetBounds(24,18,442,32);title.Font=new Font(Font,FontStyle.Bold);title.ForeColor=Color.FromArgb(0,92,81);
        status.SetBounds(24,56,442,190);
        retry.SetBounds(24,254,442,44);retry.FlatStyle=FlatStyle.Flat;retry.FlatAppearance.BorderSize=0;
        retry.BackColor=title.ForeColor;retry.ForeColor=Color.White;retry.Click+=(s,e)=>{if(retry.Text=="Готово")Close();else Begin();};
        proceed.SetBounds(250,254,216,44);proceed.Text="Всё равно запустить";proceed.Visible=false;
        proceed.Click+=(s,e)=>Begin(true);
        Controls.AddRange(new Control[]{title,status,retry,proceed});
        Shown+=(s,e)=>Begin();
    }
    async void Begin(bool continueOnRndis=false){
        if(running)return;
        proceed.Visible=false;retry.Width=status.Width;
        running=true;retry.Enabled=false;retry.Text="Проверяю…";
        title.Text="Подключение Pura по USB";
        status.Text="В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». В отдельном запросе Android разреши отладку по USB только для своего ПК.";
        try{
            if(!Usb.Installed())throw new InvalidDataException("Проверь комплект platform-tools рядом с PuraStart.exe. Нужна версия, использованная при сборке.");
            string result=await System.Threading.Tasks.Task.Run(()=>new Activation(Usb.Run,Thread.Sleep).Run(continueOnRndis));
            if(result==Activation.NetworkHint || result==Activation.NetworkLive){
                title.Text=result==Activation.NetworkLive?"Проверь связь без кабеля":"Проверь подключение Huawei";
                status.Text=result;
                if(result==Activation.NetworkHint){
                    retry.Width=proceed.Width;proceed.Visible=true;
                }
                return;
            }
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
