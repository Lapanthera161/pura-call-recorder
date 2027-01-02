// FIX: a single, fixed activation path for a verified Pura APK on one USB device.
using System;
using System.IO;

using System.Text;
using System.Diagnostics;
using System.Threading;
using System.Security.Cryptography;

using System.Windows.Forms;
using System.Drawing;
using System.Collections.Generic;
using System.Net.Http;
using System.Text.RegularExpressions;

// FIX: the Windows helper has its own version. Keep trusted historical digests alongside the new build.
[assembly: System.Reflection.AssemblyVersion("2.2.1.0")]
[assembly: System.Reflection.AssemblyFileVersion("2.2.1.0")]
[assembly: System.Reflection.AssemblyProduct("Pura Start")]
[assembly: System.Reflection.AssemblyInformationalVersion("2.2.1")]
[assembly: System.Runtime.Versioning.TargetFramework(".NETFramework,Version=v4.8")]

internal sealed class Activation {
    public const string Release="950aa6c9621da8540454cc994e18ca446f4f1f8005169789b917b4accf2dfa75";
    // FIX: keep the previous official APK pinned when adding the diagnostic build.
    public const string Previous="da50cc49334cbd28a42da2926765fe8e72bd5a7109e51cbf8f3f8c71e2c4b702";
    public const string Diagnostics="68e8e362f445c0015d7e8fcd0a7ddefcb0e3ec7613d8c255a2b8fa314c93db00";
    public const string Stable="be63d935ffad4bbdf3ec2bee22fd5b5a1fc9ecc456accb425fe1cf1f6076d787";
    public const string First162="f181743803f97f1a0c38e650c51bb4712c78c8786372ea9406342b8a11995e3a";
    public const string Build1621="8822b0bc0695119f3746fe6409b6b642603cdb856d87a3e7d4111cfe22e844fd";
    public const string Build1701="d49d1fd5d3b535808e3f1e6bf831345dd2ad6604432a82cf680ef3fa019b744a";
    public const string Build1803="5f4d7fecd01d4637132c4ac15612cea1c11b78ff94039357ed4e77c5eb63b7c2";
    // FIX: retain USB startup for the signed 1.9.0 build. Pair only the current APK.
    public const string Build1905="9e207cbb0a3aa581f80b2f2f1b11b173fd62993a15c72381250e123806f30c3f";
    public const string Build2000="a8c3d381ee927c104c319f909a2570a69e2f8b065d98e4c71d7009684fdcede4";
    // FIX: preserve USB startup of 2103 and 2111. Only the matching test build can pair.
    public const string Build2212="0355f8617deff8fca7e928617d916169586a917307d1a29cd4175f59d0ec15bb";
    public const string Build2211="67a5da19417221c26b6bc11fa744883bdcf8cd3a6fc14b99188c9bdb4b8dbf35";
    public const string Build2210="0a63c0e30d13eade2ef6f030fbf562b704bca3a483af652266f02968f074f78c";
    public const string Build2202="f9f7b60bf910c403b8718d4d6e2ceb19607dd88f0aea35a34662503047b3f09f";
    public const string Build2112="349ed2af8b8f89d66c5bc8948e246ae1ff3e32626b1bea1ed037579c221e2110";
    public const string Build2111="edf5e05e0254aee2f3672cc34d011f19ee5d0b13aaac1558c95cf0b4f3c186a4";
    public const string Build2103="22286475a6ccb746af955b62c465f995b86e2bf6f5435bfa6cfe050791d65d21";
    // FIX: same fixed command as Session.LAUNCH. Probe once, then start exactly one worker.
    const string LAUNCH="if /system/bin/setsid /system/bin/true </dev/null >/dev/null 2>&1; then runner=setsid; elif test -x /system/bin/nohup; then runner=nohup; else exit 1; fi; CLASSPATH=\"$p\" PURA_START=$via-$runner /system/bin/$runner app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
    public const string Preview="PREVIEW_DIGEST";
    public const string Ready="Готово к записи";
    public const string Hash="test $(am get-current-user) = 0 && pm path --user 0 com.huawei.phone.recorder | cut -c9- | xargs sha256sum | cut -c1-64";
    public const string Status="dumpsys activity com.huawei.phone.recorder/local.pura.Home | grep -Eo 'PuraSingle enabled=[^ ]+ live=[^ ]+ recording=[^ ]+' | sort -u";
    const string Home="am start -W --user 0 -n com.huawei.phone.recorder/local.pura.Home";
    public static string Start(string hash) {
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Build1621 && hash!=Build1701 && hash!=Build1803 && hash!=Build1905 && hash!=Build2000 && hash!=Build2103 && hash!=Build2112 && hash!=Build2111 && hash!=Build2212 && hash!=Build2211 && hash!=Build2210 && hash!=Build2202 && hash!=Preview)throw new InvalidOperationException();
        return "p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); " +
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+hash+" || exit 1; "+
            (hash==Preview||hash==Build2212||hash==Build2211||hash==Build2210||hash==Build2202||hash==Build2112||hash==Build2111||hash==Build2103?"via=usb; "+LAUNCH:"CLASSPATH=\"$p\" nohup app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &");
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
    public const string NetworkLive="Служба на связи, но по USB активен RNDIS. В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». Отладку по USB разреши только для своего ПК.\r\n\r\nОтсоедини кабель. Через 30 секунд проверь «Служба на связи» в Pura → четыре точки → Диагностика. При обрыве подключи телефон без PC Manager и нажми «Повторить».";
    bool HasRndis(){
        string fields=adb(UsbMode);
        foreach(string value in fields.Split(',', '\n', '\r'))
            if(string.Equals(value.Trim(),"rndis",StringComparison.OrdinalIgnoreCase))return true;
        return false;
    }
    public string Run(bool continueOnRndis=false){
        if(adb("get-state")!="device")return "Подключи один телефон по USB и подтверди отладку на телефоне.";
        string hash=adb(Hash);
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Build1621 && hash!=Build1701 && hash!=Build1803 && hash!=Build1905 && hash!=Build2000 && hash!=Build2103 && hash!=Build2112 && hash!=Build2111 && hash!=Build2212 && hash!=Build2211 && hash!=Build2210 && hash!=Build2202 && hash!=Preview)return "Нужна проверенная Pura 1.4.0, 1.5.0, 1.5.1, 1.6.0, 1.6.2, 1.7.0, 1.8.0, 1.9.0, 2.0.0, 2.1.0, 2.1.1, 2.2.0 или 2.2.1 в основном профиле. Установка и права не изменены.";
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

// FIX: never copy raw ADB output, exception messages, pairing codes or device identifiers.
internal static class Support {
    static readonly string[] Fields=("allow live recording paused contacts names log directions folder delete player list "+
        "accessibility bound saver exempt restricted developer usb charging wifi auto paired grant wireless cleanup job loss_sample emui_launch key").Split(' ');
    internal static string Parse(string output){
        var items=new System.Collections.Generic.Dictionary<string,string>();
        foreach(string row in output.Split('\n')){
            if(!row.StartsWith("PuraCheck ",StringComparison.Ordinal))continue;
            foreach(string item in row.TrimEnd('\r').Substring(10).Split(' ')){
                string[] b=item.Split('=');
                if(b.Length!=2||Array.IndexOf(Fields,b[0])<0||(b[1]!="1"&&b[1]!="0"&&b[1]!="?"))continue;
                if(items.ContainsKey(b[0])&&items[b[0]]!=b[1])return "?";
                items[b[0]]=b[1];
            }
        }
        var result=new System.Collections.Generic.List<string>();
        foreach(string key in Fields)if(items.ContainsKey(key))result.Add(key+"="+items[key]);
        return result.Count==0?"?":string.Join(" ",result.ToArray());
    }
    internal static string UsbMode(string data){
        string[] fields=data.ToLowerInvariant().Split(',', '\r','\n',' ');
        foreach(string known in new[]{"rndis","mtp","ptp","adb"})
            if(Array.IndexOf(fields,known)>=0)return known.ToUpperInvariant();
        return "?";
    }
    // FIX: accept only built-in, translated UI messages. Never include a free-form exception.
    internal static string Stage(string title,string state,bool english){
        string safe="?";
        string a=StartLanguage.Translate(title),b=StartLanguage.Translate(state);
        if(!string.IsNullOrEmpty(a)&&a!=title)safe=english?a:title;
        if(!string.IsNullOrEmpty(b)&&b!=state)safe+="\r\n"+(english?b:state);
        return safe;
    }
    internal static string Collect(string stage,bool installed,Func<string,string> probe){
        StringBuilder text=new StringBuilder("Pura Start 2.2.1 (2213) · "+DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss")+
            "\r\n"+stage+"\r\n1=yes 0=no ?=unknown\r\n");
        try{
            if(!installed)return text.Append("platform-tools=missing-or-modified").ToString();
            text.AppendLine("platform-tools=verified");
            if(probe("get-state")!="device")return text.Append("usb=unavailable").ToString();
            text.AppendLine("usb=authorized");
            text.AppendLine("USB mode="+UsbMode(probe("getprop sys.usb.state; getprop sys.usb.config")));
            string hash=probe(Activation.Hash);
            if(hash!=Activation.Preview)return text.Append(hash.Length==0?"APK=missing-or-profile":"APK=other-build").ToString();
            text.AppendLine("APK=2213 verified");
            string flags=Parse(probe("dumpsys activity com.huawei.phone.recorder/local.pura.Home pura-support | grep '^ *PuraCheck ' | sed 's/^ *//' ; true"));
            text.AppendLine("Pura="+flags);
            // The shell can read switches that firmware hides from applications.
            string raw=probe("settings get global development_settings_enabled; settings get global adb_enabled; settings get global allow_charging_adb; settings get global adb_wifi_enabled");
            string[] switches=raw.Replace("\r","").Split('\n');
            string[] names={"developer","usb_debug","charge_debug","wifi_debug"};
            for(int i=0;i<names.Length;i++){
                string value=switches.Length==4?switches[i]:"?";
                text.AppendLine(names[i]+"="+(value=="0"||value=="1"?value:"?"));
            }
            text.Append("EMUI app launch=manual check");
        }catch(TimeoutException){text.Append("probe=timeout");}
        catch(Exception){text.Append("probe=unavailable");}
        return text.ToString();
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
            if(!p.WaitForExit(22020)){throw new TimeoutException();}
            if(!output.Wait(2000)||!err.Wait(2000))throw new TimeoutException();
            if(p.ExitCode==0)return output.Result.Trim();
            if(err.Result.Contains("unauthorized"))throw new InvalidOperationException("Разблокируй телефон и подтверди отладку только для своего ПК.");
            if(err.Result.Contains("more than one"))throw new InvalidOperationException("Оставь подключённым только один телефон по USB.");
            throw new InvalidOperationException("Проверь USB, отладку и доступ к телефону. Если нужно, выбери «Передача файлов».");
        }
    }
}

// FIX: opt-in setup, explicit consent on both devices, one phone, no clear-text ADB listener.
internal static class WifiWizard {
    internal const string Flag="settings get global adb_wifi_enabled";
    const string Permission=" com.huawei.phone.recorder android.permission.WRITE_SECURE_SETTINGS";
    internal static bool Valid(string state,string hash){return state=="device"&&hash==Activation.Preview;}
    internal static bool Accept(string id){
        return System.Text.RegularExpressions.Regex.IsMatch(id,@"\A(?:[0-9a-f]{2}:){5}[0-9a-f]{2}\z")
            &&id!="02:00:00:00:00:00"&&id!="00:00:00:00:00:00"&&(Convert.ToInt32(id.Substring(0,2),16)&1)==0;
    }
    internal static bool Pairing(string s){
        return System.Text.RegularExpressions.Regex.IsMatch(s??"", @"\A[0-9]{10}\z");
    }
    internal static void Verify(){
        if(!Usb.Installed()||!Valid(Usb.Run("get-state"),Usb.Run(Activation.Hash)))
            throw new InvalidOperationException("Подключи один телефон по USB. Для настройки нужна именно эта сборка Pura 2.2.1.");
    }
    static string Helper(string action){
        if(action!="point" && action!="finish" && !(action.StartsWith("pair ")&&Accept(action.Substring(5))))
            throw new InvalidOperationException("Неверный запрос.");
        string result=Usb.Run("p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); " +
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+Activation.Preview+
            " || exit 1; CLASSPATH=\"$p\" app_process /system/bin local.pura.WifiAssistant "+action);
        foreach(string line in result.Split('\n'))if(line.StartsWith("PURA_SETUP "))return line.Substring(11).Trim();
        return "";
    }
    internal static string Read(){
        Verify();
        if(Usb.Run(Flag)!="0")throw new InvalidOperationException("Нужна выключенная беспроводная отладка. Проверь её в настройках телефона. Pura Start ничего не изменил.");
        string p=Helper("point");
        if(Accept(p))return p;
        throw new InvalidOperationException(p=="UNSUPPORTED"?"Телефон не поддерживает беспроводную отладку. Используй запуск по USB.":
            p=="SECURITY"?"Для настройки нужна личная сеть WPA2 или WPA3 с паролем.":
            p=="HIDDEN"?"Android скрывает адрес точки. Настройка остановлена. Можно использовать USB.":
            p=="NO_WIFI"?"Подключи телефон к защищённой домашней сети Wi-Fi без VPN.":
            p=="LOCKED"?"Разблокируй телефон и заверши разговор.":"На этой прошивке не удалось проверить точку Wi-Fi. Обычный запуск по USB доступен.");
    }
    internal static void Revoke(){
        Verify();
        Usb.Run("pm revoke --user 0"+Permission);
    }
    internal static string Begin(string id,Action acquired){
        if(!Accept(id)||id!=Read())throw new InvalidOperationException("Точка Wi-Fi изменилась. Повтори проверку.");
        string state=Usb.Run(Activation.Status);
        if(!state.StartsWith("PuraSingle enabled=true live=")||!state.EndsWith(" recording=false")||state.Contains("\n"))
            throw new InvalidOperationException("Вернись на главный экран Pura, разреши подключение и заверши звонок.");
        acquired();
        string response=Helper("pair "+id);
        if(response=="CHANGED")throw new InvalidOperationException("Точка Wi-Fi изменилась. Повтори проверку.");
        if(response=="NO_TLS")throw new InvalidOperationException("Телефон не открыл защищённое подключение. Проверь доверие к домашней сети.");
        if(response=="BUSY")throw new InvalidOperationException("Беспроводная отладка уже занята. Заверши другое сопряжение.");
        if(!Pairing(response))throw new InvalidOperationException("Android не подтвердил сопряжение. Прошивка может ограничивать эту функцию.");
        Verify();
        Usb.Run("pm grant --user 0"+Permission);
        return response;
    }
    internal static void Close(){
        Verify();
        try{Helper("finish");}
        finally{
            Usb.Run("settings put global adb_wifi_enabled 0");
            if(Usb.Run(Flag)!="0")throw new InvalidOperationException("Проверь отладку по Wi-Fi на телефоне.");
        }
    }
}

// FIX: palette and waveform mirror Pura's Android resources.
internal sealed class PhonePalette {
    internal readonly Color paper,card,ink,sub,action,onAction,accent,soft,danger,divider;
    internal readonly bool night;
    static Color C(int rgb){return Color.FromArgb(255,Color.FromArgb(rgb));}
    public PhonePalette(bool dark){
        night=dark;
        paper=C(dark?0x000000:0xf1f3f5);card=C(dark?0x1c1c1e:0xffffff);
        ink=C(dark?0xf3f3f4:0x191919);sub=C(dark?0xb0b2b7:0x626669);
        action=C(dark?0x91beff:0x0a59f7);onAction=C(dark?0x061636:0xffffff);
        accent=C(dark?0x91beff:0x0755df);soft=C(dark?0x1a2f4d:0xe7edfa);
        danger=C(dark?0xff8885:0xc52627);divider=C(dark?0x39393d:0xe8e9eb);
    }
    public static bool Dark(){
        try{
            return Convert.ToInt32(Microsoft.Win32.Registry.GetValue(
                @"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize",
                "AppsUseLightTheme",1))==0;
        }catch(Exception){return false;}
    }
    public static void Fill(Graphics g,Color c,Rectangle r,int rad){
        if(r.Width<1||r.Height<1)return;
        int d=Math.Min(Math.Min(r.Width,r.Height),2*rad);
        using(var path=new System.Drawing.Drawing2D.GraphicsPath())
        using(var brush=new SolidBrush(c)){
            path.AddArc(r.Left,r.Top,d,d,180,90);path.AddArc(r.Right-d,r.Top,d,d,270,90);
            path.AddArc(r.Right-d,r.Bottom-d,d,d,0,90);path.AddArc(r.Left,r.Bottom-d,d,d,90,90);
            path.CloseFigure();g.FillPath(brush,path);
        }
    }
}

// FIX: UI language is local to this Windows account. Never change the system locale or ADB data.
// FIX: a stable tag alone does not mean that a Windows build has been published.
internal sealed class StartUpdates {
    internal const string Repo="Lapanthera161/pura-call-recorder";
    const string Key=@"Software\PuraStart\Updates";
    internal int Mode;
    internal bool Daily {get{return Mode!=0;}}
    internal long Last;
    internal string Tag;
    internal static bool Due(bool enabled,long last,long now){
        return enabled&&(last<=0||last>now||now-last>=TimeSpan.TicksPerDay);
    }
    static bool Valid(string tag){
        return tag!=null&&tag.Length<=21&&Regex.IsMatch(tag,@"\Av(?:0|[1-9][0-9]{0,5})(?:\.(?:0|[1-9][0-9]{0,5})){2}\z");
    }
    internal static string Link(string tag,string current){
        if(!Valid(tag)||!Valid("v"+current)||new Version(tag.Substring(1))<=new Version(current))return null;
        return "https://github.com/"+Repo+"/releases/tag/"+tag;
    }
    internal static string Parse(string json){
        object[] assets;
        return Parse(json,out assets);
    }
    internal static string Parse(string json,out object[] found){
        found=null;
        try{
            var parser=new System.Web.Script.Serialization.JavaScriptSerializer{MaxJsonLength=524288,RecursionLimit=32};
            var data=parser.DeserializeObject(json) as Dictionary<string,object>;
            object tag,draft,pre,assets;
            if(data==null||!data.TryGetValue("tag_name",out tag)||!Valid(tag as string)
                ||!data.TryGetValue("draft",out draft)||!false.Equals(draft)
                ||!data.TryGetValue("prerelease",out pre)||!false.Equals(pre)
                ||!data.TryGetValue("assets",out assets)||!(assets is object[]))return null;
            found=(object[])assets;
            string zip="PuraStart-"+((string)tag).Substring(1)+"-Windows-x64.zip";
            foreach(var item in (object[])assets){
                var asset=item as Dictionary<string,object>;
                object name,state;
                if(asset!=null&&asset.TryGetValue("name",out name)&&zip.Equals(name)
                    &&asset.TryGetValue("state",out state)&&"uploaded".Equals(state))return (string)tag;
            }
        }catch(ArgumentException){}catch(InvalidOperationException){}
        return null;
    }
    internal static async System.Threading.Tasks.Task<string> FetchJson(){
        using(var client=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false,UseCookies=false})){
            client.Timeout=TimeSpan.FromSeconds(10);
            client.MaxResponseContentBufferSize=524288;
            client.DefaultRequestHeaders.UserAgent.ParseAdd("Pura-Start-Update-Check");
            client.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
            using(var response=await client.GetAsync("https://api.github.com/repos/"+Repo+"/releases/latest").ConfigureAwait(false)){
                if(response.StatusCode!=System.Net.HttpStatusCode.OK)return null;
                return await response.Content.ReadAsStringAsync().ConfigureAwait(false);
            }
        }
    }
    internal void Load(){
        try{
            using(var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(Key)){
                if(key==null)return;
                Last=key.GetValue("Last") as long? ?? 0;
                Tag=key.GetValue("Tag") as string;
                object value=key.GetValue("Mode");
                Mode=value==null?(1.Equals(key.GetValue("Daily"))?1:0):1.Equals(value)?1:2.Equals(value)?2:0;
            }
        }catch(Exception){Mode=0;}
    }
    internal static bool Save(string name,object value){
        try{
            using(var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(Key)){
                key.SetValue(name,value,value is long?Microsoft.Win32.RegistryValueKind.QWord:
                    value is int?Microsoft.Win32.RegistryValueKind.DWord:Microsoft.Win32.RegistryValueKind.String);
            }
            return true;
        }catch(Exception){return false;}
    }
}

internal static class StartLanguage {
    const string Key=@"Software\PuraStart";
    internal static string Read(){
        try{
            using(var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(Key)){
                string code=key==null?null:key.GetValue("Language") as string;
                if(code=="ru"||code=="en")return code;
            }
        }catch(System.Exception){ /* No access to preferences. Follow the system. */ }
        return "system";
    }
    internal static bool Save(string code){
        try{
            using(var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(Key)){
                if(code=="system")key.DeleteValue("Language",false);
                else key.SetValue("Language",code);
            }
            return true;
        }catch(System.Exception){return false;}
    }
    internal static bool English(string choice,string system){
        return choice=="en"||(choice=="system"&&system!="ru");
    }
    internal static string Translate(string value){
        switch(value){
            case "Обновление установлено": return "Update installed";
            case "Для запуска службы подключи телефон и нажми «Повторить».": return "Connect the phone and select Retry to start the service.";
            case "Проверь резервную копию программы.": return "Check the backup copy of the program.";
            case "Обновление не установлено. Повтори проверку или открой GitHub.": return "Update not installed. Check again or open GitHub.";
            case "Установить обновление и перезапустить Pura Start?": return "Install the update and restart Pura Start?";
            case "Уведомлять": return "Notify me";
            case "Вручную": return "Manual";
            case "Скачивать автоматически": return "Download automatically";
            case "Установить": return "Install";
            case "Скачать и установить": return "Download and install";
            case "Стабильные версии · раз в сутки при запуске": return "Stable versions · daily at startup";
            case "Обновления": return "Updates";
            case "Проверить сейчас": return "Check now";
            case "Проверяю…": return "Checking…";
            case "Есть обновление": return "Update available";
            case "Версия актуальна": return "Up to date";
            case "Проверка не удалась": return "Check failed";
            case "При запуске раз в сутки": return "Once a day at startup";
            case "Открыть на GitHub": return "Open on GitHub";
            case "Только стабильные версии": return "Stable releases only";
            case "GitHub видит твой IP-адрес.": return "GitHub sees your IP address.";
            case "Не удалось сохранить настройку.": return "Could not save your preference.";
            case "Не удалось открыть браузер.": return "Could not open your browser.";
            case "Скопировать отчёт": return "Copy report";
            case "Отчёт скопирован": return "Report copied";
            case "Повторить копирование": return "Retry copy";
            case "Телефон не поддерживает беспроводную отладку. Используй запуск по USB.": return "This phone does not support wireless debugging. Start over USB instead.";
            case "Телефон не открыл защищённое подключение. Проверь доверие к домашней сети.": return "The secure connection did not open. Check that Android trusts your home network.";
            case "Беспроводная отладка уже занята. Заверши другое сопряжение.": return "Wireless debugging is busy. Finish the other pairing session first.";
            case "На главном экране Pura нажми «Связать». Дождись результата на телефоне.": return "Tap Pair on the Pura home screen and wait for the result on your phone.";
            case "Если запроса нет, открой в Pura четыре точки → Настройки → Автозапуск по Wi-Fi и введи код вручную. После проверки нажми «Завершить» на ПК.": return "If no prompt appears, open the four dots → Settings → Wi-Fi auto-start in Pura and enter the code manually. After the check, select Finish on your PC.";
            case "Готово к записи": return "Ready to record";
            case "Обнаружен сетевой режим USB (RNDIS). После отключения кабеля служба может остановиться.\r\n\r\nВ окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». В запросе Android разреши отладку по USB только для своего ПК.\r\n\r\nЕсли подключение уже установлено, заверши его в PC Manager. Подключи кабель заново и нажми «Повторить».": return "USB networking (RNDIS) detected. The service may stop when you unplug the cable.\r\n\r\nSelect CANCEL in the Huawei PC Manager prompt showing a laptop. In the separate Android prompt, authorize USB debugging only for your own PC.\r\n\r\nIf already connected, disconnect in PC Manager. Reconnect the cable and select Retry.";
            case "Служба на связи, но по USB активен RNDIS. В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». Отладку по USB разреши только для своего ПК.\r\n\r\nОтсоедини кабель. Через 30 секунд проверь «Служба на связи» в Pura → четыре точки → Диагностика. При обрыве подключи телефон без PC Manager и нажми «Повторить».": return "Service connected, but RNDIS is active over USB. Select CANCEL in the Huawei PC Manager laptop prompt. Authorize USB debugging only for your own PC.\r\n\r\nUnplug the cable. After 30 seconds, look for Service connected under Pura → four dots → Diagnostics. If disconnected, reconnect without PC Manager and select Retry.";
            case "Подключи один телефон по USB и подтверди отладку на телефоне.": return "Connect one phone via USB and authorize debugging on the phone.";
            case "Нужна проверенная Pura 1.4.0, 1.5.0, 1.5.1, 1.6.0, 1.6.2, 1.7.0, 1.8.0, 1.9.0, 2.0.0, 2.1.0, 2.1.1, 2.2.0 или 2.2.1 в основном профиле. Установка и права не изменены.": return "Install a verified build of Pura 1.4.0, 1.5.0, 1.5.1, 1.6.0, 1.6.2, 1.7.0, 1.8.0, 1.9.0, 2.0.0, 2.1.0, 2.1.1, 2.2.0 or 2.2.1 in the primary profile. No changes were made to the app or permissions.";
            case "Идёт запись. Повтори после разговора.": return "Recording in progress. Try again after the call.";
            case "В Pura нажми «Разрешить подключение», подтверди и повтори запуск.": return "In Pura, tap Allow connection, confirm and try again.";
            case "Открой главный экран Pura на телефоне и повтори запуск.": return "Open the Pura home screen on your phone and try again.";
            case "Связь со службой не подтверждена. Проверь статус в Pura на телефоне.": return "Service connection not confirmed. Check the status in Pura on your phone.";
            case "Разблокируй телефон и подтверди отладку только для своего ПК.": return "Unlock the phone and authorize debugging only for your own PC.";
            case "Оставь подключённым только один телефон по USB.": return "Leave only one phone connected via USB.";
            case "Проверь USB, отладку и доступ к телефону. Если нужно, выбери «Передача файлов».": return "Check the USB cable, debugging and phone access. If needed, select Transfer files.";
            case "Подключи один телефон по USB. Для настройки нужна именно эта сборка Pura 2.2.1.": return "Connect one phone via USB. Setup requires the matching build of Pura 2.2.1.";
            case "Неверный запрос.": return "Invalid request.";
            case "Нужна выключенная беспроводная отладка. Проверь её в настройках телефона. Pura Start ничего не изменил.": return "Turn off wireless debugging in phone settings first. Pura Start hasn’t changed anything.";
            case "Для настройки нужна личная сеть WPA2 или WPA3 с паролем.": return "Use a private WPA2 or WPA3 network with a password.";
            case "Android скрывает адрес точки. Настройка остановлена. Можно использовать USB.": return "Android hides the access point address. Setup stopped. USB is still available.";
            case "Подключи телефон к защищённой домашней сети Wi-Fi без VPN.": return "Connect your phone to your secure home Wi-Fi without a VPN.";
            case "Разблокируй телефон и заверши разговор.": return "Unlock the phone and end the call.";
            case "На этой прошивке не удалось проверить точку Wi-Fi. Обычный запуск по USB доступен.": return "Couldn’t verify the Wi-Fi access point on this firmware. You can still start via USB.";
            case "Точка Wi-Fi изменилась. Повтори проверку.": return "The Wi-Fi access point changed. Check again.";
            case "Вернись на главный экран Pura, разреши подключение и заверши звонок.": return "Return to the Pura home screen, allow connection and end the call.";
            case "Android не подтвердил сопряжение. Прошивка может ограничивать эту функцию.": return "Android didn’t confirm pairing. Your firmware may restrict this feature.";
            case "Проверь отладку по Wi-Fi на телефоне.": return "Check wireless debugging on your phone.";
            case "Повторить": return "Retry";
            case "Всё равно запустить": return "Start anyway";
            case "Настроить Wi-Fi": return "Set up Wi-Fi";
            case "Отозвать доступ": return "Revoke access";
            case "Завершить": return "Finish";
            case "Подключение по USB": return "USB connection";
            case "Оставь телефон подключённым.": return "Keep your phone connected.";
            case "Служба на связи. Можно отсоединить кабель.\r\n\r\nДля запуска после перезагрузки настрой домашний Wi-Fi или снова подключи телефон к ПК.": return "Service connected. You can unplug the cable.\r\n\r\nTo start the service after a restart, set up home Wi-Fi or reconnect the phone to your PC.";
            case "Подожди…": return "Please wait…";
            case "Готово": return "Done";
            case "Автозапуск после перезагрузки": return "Auto-start after restart";
            case "Сопряжение по Wi-Fi": return "Pair with this phone";
            case "На телефоне открой Pura → четыре точки → Настройки → Автозапуск по Wi-Fi. Выбери «Ввести код» или «Повторить сопряжение».": return "On your phone, open Pura → four dots → Settings → Wi-Fi auto-start. Select Enter code or Pair again.";
            case "Одноразовый код": return "One-time code";
            case "Введи 10 цифр и нажми «Связать». Когда в Pura появится «Включён», нажми «Завершить» на компьютере.": return "Enter the 10 digits and tap Pair. When Pura shows On, select Finish on your PC.";
            case "Не передавай код другим. Оставь USB подключённым до отключения беспроводной отладки.": return "Don’t share this code. Keep USB connected until wireless debugging is off.";
            case "Сначала выключи автозапуск в Pura. Отозвать право менять системные настройки? Подключённые ключи и доверие к точкам Android хранятся отдельно.": return "Turn off auto-start in Pura first. Revoke permission to change system settings? Android stores paired keys and trusted access points separately.";
            case "Доступ Wi-Fi": return "Wi-Fi access";
            case "Отзыв доступа": return "Revoking access";
            case "Оставь USB подключённым.": return "Keep USB connected.";
            case "Доступ отозван": return "Access revoked";
            case "Право менять системные настройки отозвано. Обычный запуск через USB по-прежнему доступен.": return "Permission to change system settings revoked. USB startup is still available.";
            case "Разрешить отладку на текущей точке Wi-Fi ": return "Allow debugging on the current Wi-Fi access point ";
            case "? Сверь её адрес с роутером.\r\n\r\nAndroid запомнит доверие к этой точке даже после удаления приложения. Pura получит право менять системные настройки и возможность запускать свою службу через локальный ADB с правами shell. При включённой отладке могут подключиться ранее авторизованные устройства.\r\n\r\nТолько для своей защищённой сети и собственного телефона. Оставь USB подключённым. Продолжить?": return "? Check this address against your router.\r\n\r\nAndroid will remember your trust in this access point even after the app is uninstalled. Pura will be able to change system settings and start its service via local ADB with shell privileges. Previously authorized devices can connect while debugging is on.\r\n\r\nOnly proceed on your own secure network and phone. Keep USB connected. Continue?";
            case "Автозапуск по Wi-Fi": return "Wi-Fi auto-start";
            case "Подготовка к сопряжению": return "Preparing to pair";
            case "Оставь USB подключённым и не закрывай главный экран Pura.": return "Keep USB connected and leave the Pura home screen open.";
            case "Завершаю настройку": return "Finishing setup";
            case "Проверяю отключение беспроводной отладки.": return "Checking that wireless debugging is off.";
            case "Проверь настройки": return "Check settings";
            case "Нет подтверждения": return "No confirmation";
            case "Проверь кабель и доступность отладки на телефоне. Повтори попытку.": return "Check the cable and debugging on your phone, then try again.";
            case "Отладка по Wi-Fi выключена": return "Wireless debugging is off";
            case "Если в Pura стоит «Включён», отсоедини кабель. После перезагрузки разблокируй телефон в той же сети и проверь статус «Готово к записи».\r\n\r\nЕсли сопряжение не удалось, повтори его или отзови доступ.": return "If Pura shows On, unplug the cable. After restarting, unlock the phone on the same network and look for Ready to record.\r\n\r\nIf pairing failed, try again or revoke access.";
            case "Проверь отладку по Wi-Fi": return "Check wireless debugging";
            case "Отключение не подтверждено. Выключи Wi-Fi на телефоне, верни кабель и проверь параметры разработчика. Не подключайся к чужой сети.": return "Couldn’t confirm that debugging is off. Turn off Wi-Fi on your phone, reconnect USB and check Developer options. Don’t join an untrusted network.";
            case "В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». В отдельном запросе Android разреши отладку по USB только для своего ПК.": return "Select CANCEL in the Huawei PC Manager prompt showing a laptop. In the separate Android prompt, authorize USB debugging only for your own PC.";
            case "Проверь комплект platform-tools рядом с PuraStart.exe. Нужна версия, использованная при сборке.": return "Check the platform-tools folder next to PuraStart.exe. Use the version specified for this build.";
            case "Проверь связь без кабеля": return "Check without the cable";
            case "Проверь подключение Huawei": return "Check Huawei connection";
            case "Нужно действие": return "Action required";
            case "Проверь подключение": return "Check connection";
            case "Проверь файлы": return "Check files";
            case "Нет связи": return "No connection";
            case "Проверь подключение и повтори запуск.": return "Check the connection and try again.";
            case "Как в системе": return "System default";
            case "Язык": return "Language";
            case "Выбор языка действует до закрытия окна. Windows не разрешила сохранить настройку.":
                return "Language changed for this session. Windows couldn’t save the setting.";
            default: return value;
        }
    }
}

// Real buttons retain keyboard focus, accessible labels and native click handling.
internal sealed class PuraButton:Button {
    internal PhonePalette palette;
    readonly string glyph;
    readonly float k;
    bool hover,held;
    int S(int x){return (int)Math.Round(x*k);}
    internal PuraButton(string label,string symbol,PhonePalette p,float scale){
        palette=p;glyph=symbol;k=scale;Text=label;
        FlatStyle=FlatStyle.Flat;FlatAppearance.BorderSize=0;UseVisualStyleBackColor=false;
        SetStyle(ControlStyles.UserPaint|ControlStyles.OptimizedDoubleBuffer|ControlStyles.ResizeRedraw,true);
        Cursor=Cursors.Hand;TextAlign=ContentAlignment.MiddleCenter;
        Font=new Font(glyph=="primary"?"Segoe UI Semibold":"Segoe UI",15*k,FontStyle.Regular,GraphicsUnit.Pixel);
        MouseEnter+=(s,e)=>{hover=true;Invalidate();};MouseLeave+=(s,e)=>{hover=held=false;Invalidate();};
        MouseDown+=(s,e)=>{held=true;Invalidate();};MouseUp+=(s,e)=>{held=false;Invalidate();};
        GotFocus+=(s,e)=>Invalidate();LostFocus+=(s,e)=>Invalidate();
    }
    protected override void OnPaint(PaintEventArgs e){
        Graphics g=e.Graphics;var p=palette;bool pill=(glyph=="primary"||glyph=="secondary");
        g.SmoothingMode=System.Drawing.Drawing2D.SmoothingMode.AntiAlias;g.Clear(glyph=="globe"||BackColor==p.paper?p.paper:p.card);
        Color fg=!Enabled?p.sub:glyph=="primary"?p.onAction:glyph=="secondary"?p.accent:glyph=="reset"?p.danger:p.ink;
        var area=new Rectangle(0,0,Width,Height);
        if(pill)PhonePalette.Fill(g,Enabled&&glyph=="primary"?p.action:p.soft,area,Height/2);
        if(Enabled&&(hover||held))PhonePalette.Fill(g,Color.FromArgb(held?36:20,p.night?Color.White:Color.Black),area,pill?Height/2:S(10));
        if(glyph=="globe"){
            // FIX: vector globe at every DPI. Use a standard focusable button for keyboard access.
            using(var line=new Pen(fg,k*1.6f)){
                float cy=Height/2f;
                g.DrawEllipse(line,S(7),cy-S(10),S(20),S(20));
                g.DrawEllipse(line,S(13),cy-S(10),S(8),S(20));
                g.DrawLine(line,S(7),cy,S(27),cy);
            }
            area.X=S(33);area.Width-=S(34);
        }else if(!pill){
            using(Pen pen=new Pen(fg,k*1.65f)){
                pen.StartCap=pen.EndCap=System.Drawing.Drawing2D.LineCap.Round;
                float x=S(1),y=Height/2f;
                if(glyph=="wifi"){
                    for(int i=1;i<=3;i++){
                        float r=k*i*4.4f;
                        g.DrawArc(pen,x+S(12)-r,y+S(6)-r,2*r,2*r,228,84);
                    }
                    using(var dot=new SolidBrush(fg))g.FillEllipse(dot,x+S(12)-1.5f*k,y+S(5),3*k,3*k);
                }else{
                    g.DrawArc(pen,x+S(6),y-S(10),S(12),S(12),180,180);
                    g.DrawLine(pen,x+S(6),y-S(4),x+S(6),y-S(1));
                    g.DrawLine(pen,x+S(18),y-S(4),x+S(18),y-S(1));
                    g.DrawRectangle(pen,x+S(4),y-S(1),S(16),S(11));
                    g.DrawLine(pen,x+S(12),y+S(3),x+S(12),y+S(6));
                }
                pen.Color=p.sub;
                g.DrawLines(pen,new[]{new PointF(Width-S(10),y-S(5)),new PointF(Width-S(5),y),new PointF(Width-S(10),y+S(5))});
            }
            area.X=S(37);area.Width-=S(60);
        }
        TextRenderer.DrawText(g,Text,Font,area,fg,TextFormatFlags.NoPadding|TextFormatFlags.NoPrefix|
            TextFormatFlags.VerticalCenter|TextFormatFlags.SingleLine|(pill?TextFormatFlags.HorizontalCenter:TextFormatFlags.Left));
        if(Focused&&ShowFocusCues)ControlPaint.DrawFocusRectangle(g,Rectangle.Inflate(ClientRectangle,-S(9),-S(5)),fg,p.card);
    }
}


// FIX: one screen per task. Keep pairing material out of status text and clear it before cleanup.
internal sealed class MainWindow:Form {
    readonly float k;
    readonly bool preview;
    readonly Label app=Note(),version=Note(),title=Note(),status=Note(),ticket=Note(),clock=Note(),
                   caption=Note(),steps=Note(),help=Note(),section=Note();
    readonly PuraButton retry,proceed,wifi,reset,complete,language,report;
    string choice,rawTitle,rawStatus;
    bool english;
    internal string TitleText{get{return title.Text;}}
    internal string StatusText{get{return status.Text;}}
    string T(string value){return english?StartLanguage.Translate(value):value;}
    void SetChoice(string value){
        choice=value;
        english=StartLanguage.English(choice,System.Globalization.CultureInfo.CurrentUICulture.TwoLetterISOLanguageName);
    }
    internal void SelectLanguage(string value){
        if(value!="system"&&value!="ru"&&value!="en")throw new ArgumentException();
        SetChoice(value);
        RenderText();Arrange();
        if(!preview&&!StartLanguage.Save(value))
            MessageBox.Show(this,T("Выбор языка действует до закрытия окна. Windows не разрешила сохранить настройку."),T("Язык"));
    }
    internal readonly ContextMenuStrip LanguageMenu=new ContextMenuStrip();
    // FIX: checking GitHub must never restart USB activation or alter a pairing in progress.
    readonly StartUpdates updates=new StartUpdates();
    readonly PuraButton updateButton;
    readonly ContextMenuStrip updateMenu=new ContextMenuStrip();
    readonly ToolStripMenuItem checkNow=new ToolStripMenuItem();
    internal readonly ToolStripMenuItem DailyCheck=new ToolStripMenuItem();
    internal readonly ToolStripMenuItem UpdateOffer=new ToolStripMenuItem();
    readonly ToolStripLabel stable=new ToolStripLabel(),privacy=new ToolStripLabel();
    internal readonly ToolStripMenuItem ManualCheck=new ToolStripMenuItem(),AutoCheck=new ToolStripMenuItem();
    readonly ToolStripMenuItem installRelease=new ToolStripMenuItem{Name="InstallRelease"};
    bool checking,installing;
    byte[] downloaded;
    string downloadedTag;
    void ChooseUpdate(int value){
        if(!preview&&!StartUpdates.Save("Mode",value)){
            MessageBox.Show(this,T("Не удалось сохранить настройку."),T("Обновления"));return;
        }
        updates.Mode=value;
        if(value!=2){downloaded=null;downloadedTag=null;}
        RefreshUpdates();
    }
    bool CanInstall(){return !working&&!pairedPage&&!running&&!settingUp&&!copying&&!installing&&!checking;}
    async void InstallRelease(){
        string tag=updates.Tag;
        if(preview || !CanInstall() || StartUpdates.Link(tag,Application.ProductVersion)==null)return;
        if(MessageBox.Show(this,T("Установить обновление и перезапустить Pura Start?")+" "+tag,T("Обновления"),
            MessageBoxButtons.YesNo,MessageBoxIcon.Question,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
        if(!CanInstall() || tag!=updates.Tag)return;
        installing=true;Enabled=false;UseWaitCursor=true;
        byte[] zip=downloadedTag==tag?downloaded:null;
        string path=Application.ExecutablePath,current=Application.ProductVersion;
        bool success=false;
        try{
            success=await System.Threading.Tasks.Task.Run(()=>StartInstaller.Install(path,current,tag,true,
                StartUpdates.FetchJson,uri=>zip!=null?System.Threading.Tasks.Task.FromResult(zip):StartInstaller.Download(uri),
                StartInstaller.Restart));
        }catch(StartInstaller.RestoreFailed ex){
            MessageBox.Show(this,T("Проверь резервную копию программы.")+" "+ex.Message,T("Обновления"));
        }catch(Exception){
            downloaded=null;downloadedTag=null;
            MessageBox.Show(this,T("Обновление не установлено. Повтори проверку или открой GitHub."),T("Обновления"));
        }finally{installing=false;Enabled=true;UseWaitCursor=false;RefreshUpdates();}
        if(success)Close();
    }
    bool manualFailed,manualSuccess;
    void BuildUpdates(){
        if(!preview)updates.Load();
        updateMenu.Font=Plain(14);
        updateMenu.ShowImageMargin=false;updateMenu.ShowCheckMargin=true;
        updateMenu.Items.AddRange(new ToolStripItem[]{installRelease,UpdateOffer,checkNow,new ToolStripSeparator(),ManualCheck,DailyCheck,AutoCheck,new ToolStripSeparator(),stable,privacy});
        updateButton.Click+=(s,e)=>updateMenu.Show(updateButton,new Point(updateButton.Width,updateButton.Height),ToolStripDropDownDirection.BelowLeft);
        ManualCheck.Click+=(s,e)=>ChooseUpdate(0);
        DailyCheck.Click+=(s,e)=>ChooseUpdate(1);
        AutoCheck.Click+=(s,e)=>ChooseUpdate(2);
        updateMenu.Opening+=(s,e)=>RefreshUpdates();
        installRelease.Click+=(s,e)=>InstallRelease();
        checkNow.Click+=(s,e)=>CheckUpdates(true);
        UpdateOffer.Click+=(s,e)=>{
            string url=StartUpdates.Link(updates.Tag,Application.ProductVersion);
            if(preview||url==null)return;
            try{Process.Start(new ProcessStartInfo(url){UseShellExecute=true});}
            catch(Exception){MessageBox.Show(this,T("Не удалось открыть браузер."),T("Обновления"));}
        };
    }
    void RefreshUpdates(){
        bool newer=StartUpdates.Link(updates.Tag,Application.ProductVersion)!=null;
        // FIX: retain the last working link in the menu even after a failed manual check.
        string label=checking?"Проверяю…":manualFailed?"Проверка не удалась":
            newer?"Есть обновление":manualSuccess?"Версия актуальна":"Обновления";
        updateButton.Text=T(label);
        updateButton.AccessibleName=T("Обновления")+" · "+updateButton.Text;
        checkNow.Text=T(checking?"Проверяю…":"Проверить сейчас");
        checkNow.Enabled=!checking;
        ManualCheck.Text=T("Вручную");ManualCheck.Checked=updates.Mode==0;
        DailyCheck.Text=T("Уведомлять");DailyCheck.Checked=updates.Mode==1;
        AutoCheck.Text=T("Скачивать автоматически");AutoCheck.Checked=updates.Mode==2;
        installRelease.Available=newer;
        installRelease.Enabled=newer&&CanInstall();
        installRelease.Text=newer?T(downloaded!=null&&downloadedTag==updates.Tag?"Установить":"Скачать и установить")+" "+updates.Tag:"";
        stable.Text=T("Стабильные версии · раз в сутки при запуске");
        privacy.Text=T("GitHub видит твой IP-адрес.");
        UpdateOffer.Text=newer?T("Открыть на GitHub")+" · "+updates.Tag:"";
        UpdateOffer.Available=newer;
    }
    internal void UpdateResult(string tag,bool manual){
        if(tag!=null){
            updates.Tag=tag;
            if(!preview)StartUpdates.Save("Tag",tag);
        }
        manualFailed=manual&&tag==null;
        manualSuccess=manual&&tag!=null;
        RefreshUpdates();
    }
    async void CheckUpdates(bool manual){
        long now=DateTime.UtcNow.Ticks;
        if(preview||checking||(!manual&&!StartUpdates.Due(updates.Daily,updates.Last,now)))return;
        if(!StartUpdates.Save("Last",now)&&!manual)return;
        checking=true;
        updates.Last=now;
        RefreshUpdates();
        string tag=null;
        try{
            string json=await StartUpdates.FetchJson();
            tag=StartUpdates.Parse(json);
            if(updates.Mode==2&&StartUpdates.Link(tag,Application.ProductVersion)!=null){
                byte[] zip=await StartInstaller.Prepare(tag,json,StartInstaller.Download);
                if(updates.Mode==2){downloadedTag=tag;downloaded=zip;}
            }
        }
        catch(Exception){/* Offline or timeout. Keep the last successful release. */}
        checking=false;
        if(IsDisposed||Disposing)return;
        UpdateResult(tag,manual);
        if(!manual&&updates.Daily&&StartUpdates.Link(tag,Application.ProductVersion)!=null&&CanInstall()&&Visible)
            updateMenu.Show(updateButton,new Point(updateButton.Width,updateButton.Height),ToolStripDropDownDirection.BelowLeft);
    }
    void BuildLanguageMenu(){
        LanguageMenu.Font=Plain(15);
        LanguageMenu.ShowImageMargin=false;LanguageMenu.ShowCheckMargin=true;
        foreach(string value in new[]{"system","ru","en"}){
            string code=value;
            var item=new ToolStripMenuItem{Tag=code};
            item.Click+=(sender,e)=>SelectLanguage(code);
            LanguageMenu.Items.Add(item);
        }
        language.Click+=(s,e)=>LanguageMenu.Show(language,new Point(language.Width,language.Height),ToolStripDropDownDirection.BelowLeft);
    }
    protected override void Dispose(bool disposing){
        if(disposing){LanguageMenu.Dispose();updateMenu.Dispose();}
        base.Dispose(disposing);
    }
    // FIX: repaint in place. Never restart USB work or reissue the pairing ticket.
    void RenderText(){
        RefreshUpdates();
        foreach(ToolStripMenuItem item in LanguageMenu.Items){
            string code=(string)item.Tag;
            item.Text=code=="system"?T("Как в системе"):code=="ru"?"Русский":"English";
            item.Checked=choice==code;
        }
        language.Text=english?"EN":"RU";
        language.AccessibleName=T("Язык")+" · "+language.Text;
        proceed.Text=T("Всё равно запустить");
        wifi.Text=T("Настроить Wi-Fi");
        reset.Text=T("Отозвать доступ");
        complete.Text=T("Завершить");
        report.Text=T("Скопировать отчёт");
        retry.Text=T(working?"Подожди…":ready?"Готово":"Повторить");
        section.Text=T("Автозапуск после перезагрузки");
        title.Text=T(rawTitle);
        status.Text=T(rawStatus);
        caption.Text=T("Одноразовый код");
        steps.Text=T("Если запроса нет, открой в Pura четыре точки → Настройки → Автозапуск по Wi-Fi и введи код вручную. После проверки нажми «Завершить» на ПК.");
        help.Text=T("Не передавай код другим. Оставь USB подключённым до отключения беспроводной отладки.");
    }
    PhonePalette p;
    bool running,settingUp,pairedPage,ready,rndis,finishRequested,working;
    int seconds;
    Rectangle card,codeBox,actions,wave;
    int S(int x){return (int)Math.Round(x*k);}
    static Label Note(){return new Label{UseMnemonic=false,AutoSize=false,TextAlign=ContentAlignment.MiddleLeft,TabStop=false};}
    static int ScreenDpi(){using(var g=Graphics.FromHwnd(IntPtr.Zero))return (int)g.DpiX;}
    internal static int Remaining(long millis){return (int)Math.Max(0,90-Math.Max(0,millis)/1000);}
    internal string CodeText{get{return ticket.Text;}}
    internal string CountText{get{return clock.Text;}}
    internal MainWindow(bool dark,int dpi):this(dark,dpi,true){}
    public MainWindow():this(PhonePalette.Dark(),ScreenDpi(),false){}
    private MainWindow(bool dark,int dpi,bool simulated){
        k=dpi/96f;preview=simulated;p=new PhonePalette(dark);
        AutoScaleMode=AutoScaleMode.None;AutoScroll=true;DoubleBuffered=true;
        Font=new Font("Segoe UI",15*k,FontStyle.Regular,GraphicsUnit.Pixel);
        Text="Pura Start "+Application.ProductVersion;
        FormBorderStyle=FormBorderStyle.FixedSingle;MaximizeBox=false;
        StartPosition=FormStartPosition.CenterScreen;
        ShowIcon=false;
        ClientSize=new Size(S(502),S(500));
        app.Text="Pura Start";version.Text=Application.ProductVersion;
        app.Font=Strong(25);version.Font=Plain(14);version.TextAlign=ContentAlignment.MiddleRight;
        title.Font=Strong(19);title.TextAlign=ContentAlignment.MiddleLeft;
        status.Font=Plain(15);caption.Font=Strong(14);clock.Font=Strong(16);clock.TextAlign=ContentAlignment.MiddleRight;
        ticket.TextAlign=ContentAlignment.MiddleCenter;ticket.Font=new Font("Consolas",35*k,FontStyle.Bold,GraphicsUnit.Pixel);
        section.Font=Strong(14);help.Font=Plain(14);steps.Font=Plain(15);
        SetChoice(preview?"system":StartLanguage.Read());
        language=new PuraButton("","globe",p,k);
        BuildLanguageMenu();
        updateButton=new PuraButton("","secondary",p,k){Name="StartUpdates"};
        BuildUpdates();
        report=new PuraButton("Скопировать отчёт","secondary",p,k);
        report.Click+=(s,e)=>CopyReport();
        retry=new PuraButton("Повторить","primary",p,k);
        proceed=new PuraButton("Всё равно запустить","secondary",p,k);
        wifi=new PuraButton("Настроить Wi-Fi","wifi",p,k);
        reset=new PuraButton("Отозвать доступ","reset",p,k);
        complete=new PuraButton("Завершить","primary",p,k);
        Controls.AddRange(new Control[]{app,version,updateButton,language,title,status,caption,ticket,clock,steps,help,section,retry,proceed,wifi,reset,complete,report});
        retry.Click+=(s,e)=>{if(ready)Close();else Begin();};
        proceed.Click+=(s,e)=>Begin(true);
        wifi.Click+=(s,e)=>Configure(false);reset.Click+=(s,e)=>Configure(true);
        complete.Click+=(s,e)=>{finishRequested=true;complete.Enabled=false;ticket.Text="";clock.Text="";};
        FormClosing+=(s,e)=>{if(installing){e.Cancel=true;return;}if(settingUp&&e.CloseReason==CloseReason.UserClosing){e.Cancel=true;finishRequested=true;ticket.Text="";}};
        if(!preview)Shown+=(s,e)=>{
            string[] args=Environment.GetCommandLineArgs();
            if(args.Length==3&&args[1]=="--pura-updated"){
                ShowMessage("Обновление установлено","Для запуска службы подключи телефон и нажми «Повторить».",false,false);
                if(!StartInstaller.SignalReady(new[]{args[1],args[2]}))Close();
                return;
            }
            Begin();CheckUpdates(false);
        };
        ApplyColors();
        ShowMessage("Подключение по USB","Оставь телефон подключённым.",false,false);
    }
    Font Strong(int n){return new Font("Segoe UI Semibold",n*k,FontStyle.Regular,GraphicsUnit.Pixel);}
    Font Plain(int n){return new Font("Segoe UI",n*k,FontStyle.Regular,GraphicsUnit.Pixel);}
    void ApplyColors(){
        BackColor=p.paper;
        foreach(Control item in Controls){item.BackColor=p.card;item.ForeColor=p.ink;
            PuraButton button=item as PuraButton;if(button!=null)button.palette=p;}
        language.BackColor=report.BackColor=updateButton.BackColor=p.paper;
        foreach(Label n in new[]{app,version,section,help})n.BackColor=p.paper;
        foreach(Label n in new[]{version,section,help,status})n.ForeColor=p.sub;
        foreach(Label n in new[]{ticket,caption,clock}){n.BackColor=p.soft;n.ForeColor=p.accent;}
        Invalidate(true);
    }
    protected override void WndProc(ref Message m){
        base.WndProc(ref m);
        if(m.Msg==0x001a&&!preview&&p!=null&&complete!=null&&!IsDisposed){
            bool night=PhonePalette.Dark();
            if(night!=p.night){p=new PhonePalette(night);ApplyColors();}
            if(choice=="system"&&language!=null&&rawTitle!=null){
                bool wasEnglish=english;
                SetChoice(choice);
                if(wasEnglish!=english){RenderText();Arrange();}
            }
        }
    }
    int Paragraph(Label label,int x,int y,int width){
        int h=TextRenderer.MeasureText(label.Text,label.Font,new Size(width-S(6),int.MaxValue),
            TextFormatFlags.WordBreak|TextFormatFlags.NoPrefix|TextFormatFlags.TextBoxControl).Height+S(5);
        label.SetBounds(x,y,width,h);
        return y+h;
    }
    int testHeight=int.MaxValue;
    // TEST: exercise the same scrolling path used by a short working area.
    internal void LimitHeight(int logical){
        if(!preview)throw new InvalidOperationException();
        testHeight=S(logical);Arrange();
    }
    void Arrange(){
        SuspendLayout();AutoScrollPosition=Point.Empty;AutoScrollMinSize=Size.Empty;
        int left=S(20),inner=S(40),row=S(422),w=S(462);
        app.SetBounds(left,S(12),S(145),S(42));version.SetBounds(S(167),S(19),S(49),S(29));
        updateButton.SetBounds(S(229),S(14),S(176),S(38));
        language.SetBounds(S(415),S(12),S(67),S(42));
        wave=new Rectangle(inner,S(87),S(40),S(40));
        title.SetBounds(S(92),S(83),S(370),S(48));
        int y=Paragraph(status,inner,S(138),row);
        foreach(Control n in new Control[]{caption,ticket,clock,steps,help,complete})n.Visible=pairedPage;
        foreach(Control n in new Control[]{section,wifi,reset})n.Visible=!pairedPage&&!working;
        report.Visible=!pairedPage&&!working;
        retry.Visible=!pairedPage;proceed.Visible=!pairedPage&&rndis;
        codeBox=actions=Rectangle.Empty;
        if(pairedPage){
            y+=S(12);codeBox=new Rectangle(inner,y,row,S(111));
            caption.SetBounds(inner+S(16),y+S(9),S(260),S(26));
            clock.SetBounds(inner+S(319),y+S(9),S(86),S(26));
            ticket.SetBounds(inner+S(12),y+S(38),row-S(24),S(54));
            y=Paragraph(steps,inner,codeBox.Bottom+S(16),row);
            complete.SetBounds(inner,y+S(13),row,S(46));y=complete.Bottom;
        }else{
            int half=(row-S(12))/2;
            retry.SetBounds(inner,y+S(12),rndis?half:row,S(46));
            if(rndis)proceed.SetBounds(inner+half+S(12),retry.Top,half,retry.Height);
            y=retry.Bottom;
        }
        card=new Rectangle(left,S(68),w,y+S(20)-S(68));
        y=card.Bottom;
        if(pairedPage)y=Paragraph(help,left+S(10),y+S(12),w-S(20));
        else if(!working){
            section.SetBounds(left+S(14),y+S(13),row,S(26));
            actions=new Rectangle(left,section.Bottom+S(5),w,S(119));
            wifi.SetBounds(inner,actions.Top+S(4),row,S(54));reset.SetBounds(inner,actions.Top+S(61),row,S(54));y=actions.Bottom;
            report.SetBounds(inner,y+S(12),row,S(44));y=report.Bottom;
        }
        int full=y+S(20);
        int height=Math.Min(full,preview?testHeight:Screen.FromControl(this).WorkingArea.Height-S(74));
        ClientSize=new Size(S(502)+(height<full?SystemInformation.VerticalScrollBarWidth:0),height);
        AutoScrollMinSize=new Size(0,full);
        if(!preview&&Visible){
            var bounds=Screen.FromControl(this).WorkingArea;
            Location=new Point(Math.Max(bounds.Left,Math.Min(Left,bounds.Right-Width)),Math.Max(bounds.Top,Math.Min(Top,bounds.Bottom-Height)));
        }
        ResumeLayout(true);Invalidate(true);
    }

    protected override void OnPaint(PaintEventArgs e){
        base.OnPaint(e);if(p==null||card.IsEmpty)return;
        Graphics g=e.Graphics;var old=g.Save();g.TranslateTransform(AutoScrollPosition.X,AutoScrollPosition.Y);
        g.SmoothingMode=System.Drawing.Drawing2D.SmoothingMode.AntiAlias;
        PhonePalette.Fill(g,p.card,card,S(20));
        if(!actions.IsEmpty){
            PhonePalette.Fill(g,p.card,actions,S(20));
            using(var line=new Pen(p.divider,Math.Max(1,k*.75f)))g.DrawLine(line,S(77),actions.Top+S(59),S(462),actions.Top+S(59));
        }
        if(!codeBox.IsEmpty){
            PhonePalette.Fill(g,p.soft,codeBox,S(15));
            int x=codeBox.Left+S(18),y=codeBox.Bottom-S(13),w=codeBox.Width-S(36);
            PhonePalette.Fill(g,Color.FromArgb(32,p.accent),new Rectangle(x,y,w,S(3)),S(2));
            PhonePalette.Fill(g,p.action,new Rectangle(x,y,(int)(w*(seconds/90.0)),S(3)),S(2));
        }
        using(var b=new SolidBrush(p.action))g.FillEllipse(b,wave);
        using(var line=new Pen(p.onAction,2.1f*k)){
            line.StartCap=line.EndCap=System.Drawing.Drawing2D.LineCap.Round;
            int[] half={2,6,9,5,2};
            for(int i=0;i<5;i++){
                float xx=wave.Left+wave.Width/2f+(i-2)*4.5f*k,yy=wave.Top+wave.Height/2f;
                g.DrawLine(line,xx,yy-half[i]*k,xx,yy+half[i]*k);
            }
        }
        g.Restore(old);
    }
    protected override void OnScroll(ScrollEventArgs e){base.OnScroll(e);Invalidate(true);}
    internal void ShowReady(){
        ShowMessage(Activation.Ready,"Служба на связи. Можно отсоединить кабель.\r\n\r\nДля запуска после перезагрузки настрой домашний Wi-Fi или снова подключи телефон к ПК.",true,false);
    }
    internal void ShowMessage(string heading,string text,bool done,bool warning){
        pairedPage=false;ready=done;rndis=warning;working=running||settingUp;
        ticket.Text=clock.Text="";rawTitle=heading;rawStatus=text;
        RenderText();
        report.Enabled=retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=!working;
        Arrange();
    }
    void TickCode(int left){
        seconds=Math.Max(0,Math.Min(90,left));
        clock.Text=(seconds/60).ToString()+":"+(seconds%60).ToString("00");
        Rectangle area=codeBox;area.Offset(AutoScrollPosition);Invalidate(area);
    }
    internal void ShowPair(string code,int left){
        if(!WifiWizard.Pairing(code)||left<1)throw new ArgumentException();
        pairedPage=true;working=false;rndis=false;finishRequested=false;
        rawTitle="Сопряжение по Wi-Fi";
        rawStatus="На главном экране Pura нажми «Связать». Дождись результата на телефоне.";
        ticket.Text=code.Substring(0,5)+" "+code.Substring(5);
        RenderText();
        complete.Enabled=true;TickCode(left);Arrange();
    }
    // TEST: check measured controls and card containment without starting the USB tool.
    internal bool LayoutValid(bool pairing){
        if(app.Right>version.Left||version.Right>updateButton.Left||updateButton.Right>language.Left||
            language.Bottom>card.Top||language.Right>ClientSize.Width)return false;
        foreach(Control item in new Control[]{app,version,updateButton}){
            if(TextRenderer.MeasureText(item.Text,item.Font).Width>item.Width)return false;
        }
        if(pairedPage!=pairing||card.Bottom>AutoScrollMinSize.Height||!card.Contains(status.Bounds)||!card.Contains(title.Bounds))return false;
        if(TextRenderer.MeasureText(title.Text,title.Font).Width>title.Width||status.Top<title.Bottom)return false;
        if(pairing){
            return actions.IsEmpty&&card.Contains(codeBox)&&codeBox.Contains(ticket.Bounds)
                &&ticket.Top>=clock.Bottom&&steps.Top>ticket.Bottom&&complete.Top>=steps.Bottom
                &&card.Contains(complete.Bounds)&&help.Top>card.Bottom&&help.Bottom<=AutoScrollMinSize.Height
                &&TextRenderer.MeasureText(ticket.Text,ticket.Font).Width<ticket.Width;
        }
        return ticket.Text.Length==0&&card.Contains(retry.Bounds)&&retry.Top>status.Bottom
            &&(!rndis||(proceed.Left>retry.Right&&card.Contains(proceed.Bounds)))
            &&report.Top>actions.Bottom&&report.Bottom<=AutoScrollMinSize.Height
            &&actions.Contains(wifi.Bounds)&&actions.Contains(reset.Bounds)&&actions.Top>card.Bottom;
    }
    bool copying;
    async void CopyReport(){
        if(copying||settingUp||running||pairedPage||preview)return;
        copying=true;
        report.Enabled=retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=false;
        report.Text=T("Подожди…");
        // Only predefined status text. Never include a setup question, ticket or raw exception.
        string stage=Support.Stage(rawTitle,rawStatus,english);
        try{
            string result=await System.Threading.Tasks.Task.Run(()=>Support.Collect(stage,Usb.Installed(),Usb.Run));
            if(IsDisposed)return;
            Clipboard.SetText(result);
            report.Text=T("Отчёт скопирован");
        }catch(Exception){if(!IsDisposed)report.Text=T("Повторить копирование");}
        finally{
            copying=false;
            if(!IsDisposed)report.Enabled=retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=true;
        }
    }
    async void Configure(bool revoke){
        if(running||settingUp||copying||preview)return;
        settingUp=true;finishRequested=false;report.Enabled=false;
        retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=false;
        bool finish=false,changed=false;
        try{
            if(revoke){
                if(MessageBox.Show(this,T("Сначала выключи автозапуск в Pura. Отозвать право менять системные настройки? Подключённые ключи и доверие к точкам Android хранятся отдельно."),T("Доступ Wi-Fi"),MessageBoxButtons.YesNo,MessageBoxIcon.Question,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
                changed=true;
                ShowMessage("Отзыв доступа","Оставь USB подключённым.",false,false);
                await System.Threading.Tasks.Task.Run(()=>WifiWizard.Revoke());
                ShowMessage("Доступ отозван","Право менять системные настройки отозвано. Обычный запуск через USB по-прежнему доступен.",true,false);return;
            }
            string point=await System.Threading.Tasks.Task.Run(()=>WifiWizard.Read());
            if(finishRequested)return;
            string question=T("Разрешить отладку на текущей точке Wi-Fi ")+point+T("? Сверь её адрес с роутером.\r\n\r\nAndroid запомнит доверие к этой точке даже после удаления приложения. Pura получит право менять системные настройки и возможность запускать свою службу через локальный ADB с правами shell. При включённой отладке могут подключиться ранее авторизованные устройства.\r\n\r\nТолько для своей защищённой сети и собственного телефона. Оставь USB подключённым. Продолжить?");
            if(MessageBox.Show(this,question,T("Автозапуск по Wi-Fi"),MessageBoxButtons.YesNo,MessageBoxIcon.Warning,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
            changed=true;
            ShowMessage("Подготовка к сопряжению","Оставь USB подключённым и не закрывай главный экран Pura.",false,false);
            string code=await System.Threading.Tasks.Task.Run(()=>WifiWizard.Begin(point,()=>finish=true));
            if(!finishRequested){
                var elapsed=Stopwatch.StartNew();
                ShowPair(code,90);code=null;
                while(!finishRequested){
                    int left=Remaining(elapsed.ElapsedMilliseconds);
                    if(left==0)break;
                    if(seconds!=left)TickCode(left);
                    await System.Threading.Tasks.Task.Delay(200);
                }
            }
            ShowMessage("Завершаю настройку","Проверяю отключение беспроводной отладки.",false,false);
        }catch(InvalidOperationException ex){changed=true;ShowMessage("Проверь настройки",ex.Message,false,false);}
        catch(Exception){changed=true;ShowMessage("Нет подтверждения","Проверь кабель и доступность отладки на телефоне. Повтори попытку.",false,false);}
        finally{EndSetup(finish,changed);}
    }
    private async void EndSetup(bool finish,bool changed){
            try{
                if(finish){
                    await System.Threading.Tasks.Task.Run(()=>WifiWizard.Close());
                    if(rawTitle=="Завершаю настройку"){
                        ShowMessage("Отладка по Wi-Fi выключена","Если в Pura стоит «Включён», отсоедини кабель. После перезагрузки разблокируй телефон в той же сети и проверь статус «Готово к записи».\r\n\r\nЕсли сопряжение не удалось, повтори его или отзови доступ.",true,false);
                    }
                }
            }catch(Exception){
                ShowMessage("Проверь отладку по Wi-Fi","Отключение не подтверждено. Выключи Wi-Fi на телефоне, верни кабель и проверь параметры разработчика. Не подключайся к чужой сети.",false,false);
            }finally{
                settingUp=false;
                if(changed)ShowMessage(rawTitle,rawStatus,ready,rndis);
                else report.Enabled=retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=true;
            }
    }
    async void Begin(bool continueOnRndis=false){
        if(running||settingUp||copying||preview)return;
        running=true;
        ShowMessage("Подключение по USB","В окне Huawei PC Manager с ноутбуком нажми «ОТМЕНА». В отдельном запросе Android разреши отладку по USB только для своего ПК.",false,false);
        try{
            if(!Usb.Installed())throw new InvalidDataException("Проверь комплект platform-tools рядом с PuraStart.exe. Нужна версия, использованная при сборке.");
            string result=await System.Threading.Tasks.Task.Run(()=>new Activation(Usb.Run,Thread.Sleep).Run(continueOnRndis));
            if(IsDisposed)return;
            if(result==Activation.NetworkHint||result==Activation.NetworkLive){
                ShowMessage(result==Activation.NetworkLive?"Проверь связь без кабеля":"Проверь подключение Huawei",result,false,result==Activation.NetworkHint);
            }else if(result==Activation.Ready)ShowReady();
            else ShowMessage("Нужно действие",result,false,false);
        }catch(InvalidOperationException ex){if(!IsDisposed)ShowMessage("Проверь подключение",ex.Message,false,false);}
        catch(InvalidDataException ex){if(!IsDisposed)ShowMessage("Проверь файлы",ex.Message,false,false);}
        catch(Exception){if(!IsDisposed)ShowMessage("Нет связи","Проверь подключение и повтори запуск.",false,false);}
        finally{
            running=false;
            if(!IsDisposed)ShowMessage(rawTitle,rawStatus,ready,rndis);
        }
    }
    [System.Runtime.InteropServices.DllImport("user32.dll")]static extern bool SetProcessDPIAware();
    [STAThread] public static void Main(){
        SetProcessDPIAware();
        Application.EnableVisualStyles();
        Application.Run(new MainWindow());
    }
}
