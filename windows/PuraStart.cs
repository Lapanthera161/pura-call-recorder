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
[assembly: System.Reflection.AssemblyVersion("2.1.0.0")]
[assembly: System.Reflection.AssemblyFileVersion("2.1.0.0")]
[assembly: System.Reflection.AssemblyProduct("Pura Start")]
[assembly: System.Reflection.AssemblyInformationalVersion("2.1.0")]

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
    // FIX: same fixed command as Session.LAUNCH. Probe once, then start exactly one worker.
    const string LAUNCH="if /system/bin/setsid /system/bin/true </dev/null >/dev/null 2>&1; then runner=setsid; elif test -x /system/bin/nohup; then runner=nohup; else exit 1; fi; CLASSPATH=\"$p\" PURA_START=$via-$runner /system/bin/$runner app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
    public const string Preview="PREVIEW_DIGEST";
    public const string Ready="Готово к записи";
    public const string Hash="test $(am get-current-user) = 0 && pm path --user 0 com.huawei.phone.recorder | cut -c9- | xargs sha256sum | cut -c1-64";
    public const string Status="dumpsys activity com.huawei.phone.recorder/local.pura.Home | grep -Eo 'PuraSingle enabled=[^ ]+ live=[^ ]+ recording=[^ ]+' | sort -u";
    const string Home="am start -W --user 0 -n com.huawei.phone.recorder/local.pura.Home";
    public static string Start(string hash) {
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Build1621 && hash!=Build1701 && hash!=Build1803 && hash!=Build1905 && hash!=Build2000 && hash!=Preview)throw new InvalidOperationException();
        return "p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); " +
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+hash+" || exit 1; "+
            (hash==Preview?"via=usb; "+LAUNCH:"CLASSPATH=\"$p\" nohup app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &");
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
        if(hash!=Release && hash!=Previous && hash!=Diagnostics && hash!=Stable && hash!=First162 && hash!=Build1621 && hash!=Build1701 && hash!=Build1803 && hash!=Build1905 && hash!=Build2000 && hash!=Preview)return "Нужна проверенная Pura 1.4.0, 1.5.0, 1.5.1, 1.6.0, 1.6.2, 1.7.0, 1.8.0, 1.9.0, 2.0.0 или 2.1.0 в основном профиле. Установка и права не изменены.";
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
            if(!p.WaitForExit(22000)){throw new TimeoutException();}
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
            throw new InvalidOperationException("Подключи один телефон по USB. Для настройки нужна именно эта сборка Pura 2.1.0.");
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
        throw new InvalidOperationException(p=="SECURITY"?"Для настройки нужна личная сеть WPA2 или WPA3 с паролем.":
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
        g.SmoothingMode=System.Drawing.Drawing2D.SmoothingMode.AntiAlias;g.Clear(p.card);
        Color fg=!Enabled?p.sub:glyph=="primary"?p.onAction:glyph=="secondary"?p.accent:glyph=="reset"?p.danger:p.ink;
        var area=new Rectangle(0,0,Width,Height);
        if(pill)PhonePalette.Fill(g,Enabled&&glyph=="primary"?p.action:p.soft,area,Height/2);
        if(Enabled&&(hover||held))PhonePalette.Fill(g,Color.FromArgb(held?36:20,p.night?Color.White:Color.Black),area,pill?Height/2:S(10));
        if(!pill){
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
    readonly PuraButton retry,proceed,wifi,reset,complete;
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
        retry=new PuraButton("Повторить","primary",p,k);
        proceed=new PuraButton("Всё равно запустить","secondary",p,k);
        wifi=new PuraButton("Настроить Wi-Fi","wifi",p,k);
        reset=new PuraButton("Отозвать доступ","reset",p,k);
        complete=new PuraButton("Завершить","primary",p,k);
        Controls.AddRange(new Control[]{app,version,title,status,caption,ticket,clock,steps,help,section,retry,proceed,wifi,reset,complete});
        retry.Click+=(s,e)=>{if(ready)Close();else Begin();};
        proceed.Click+=(s,e)=>Begin(true);
        wifi.Click+=(s,e)=>Configure(false);reset.Click+=(s,e)=>Configure(true);
        complete.Click+=(s,e)=>{finishRequested=true;complete.Enabled=false;ticket.Text="";clock.Text="";};
        FormClosing+=(s,e)=>{if(settingUp&&e.CloseReason==CloseReason.UserClosing){e.Cancel=true;finishRequested=true;ticket.Text="";}};
        if(!preview)Shown+=(s,e)=>Begin();
        ApplyColors();
        ShowMessage("Подключение по USB","Оставь телефон подключённым.",false,false);
    }
    Font Strong(int n){return new Font("Segoe UI Semibold",n*k,FontStyle.Regular,GraphicsUnit.Pixel);}
    Font Plain(int n){return new Font("Segoe UI",n*k,FontStyle.Regular,GraphicsUnit.Pixel);}
    void ApplyColors(){
        BackColor=p.paper;
        foreach(Control item in Controls){item.BackColor=p.card;item.ForeColor=p.ink;
            PuraButton button=item as PuraButton;if(button!=null)button.palette=p;}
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
        app.SetBounds(left,S(12),S(317),S(42));version.SetBounds(S(366),S(19),S(115),S(29));
        wave=new Rectangle(inner,S(87),S(40),S(40));
        title.SetBounds(S(92),S(83),S(370),S(48));
        int y=Paragraph(status,inner,S(138),row);
        foreach(Control n in new Control[]{caption,ticket,clock,steps,help,complete})n.Visible=pairedPage;
        foreach(Control n in new Control[]{section,wifi,reset})n.Visible=!pairedPage&&!working;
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
        ticket.Text=clock.Text="";title.Text=heading;status.Text=text;
        retry.Text=working?"Подожди…":done?"Готово":"Повторить";
        section.Text="Автозапуск после перезагрузки";
        retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=!working;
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
        title.Text="Сопряжение по Wi-Fi";
        status.Text="На телефоне открой Pura → четыре точки → Настройки → Автозапуск по Wi-Fi. Выбери «Ввести код» или «Повторить сопряжение».";
        caption.Text="Одноразовый код";ticket.Text=code.Substring(0,5)+" "+code.Substring(5);
        steps.Text="Введи 10 цифр и нажми «Связать». Когда в Pura появится «Включён», нажми «Завершить» на компьютере.";
        help.Text="Не передавай код другим. Оставь USB подключённым до отключения беспроводной отладки.";
        complete.Enabled=true;TickCode(left);Arrange();
    }
    // TEST: check measured controls and card containment without starting the USB tool.
    internal bool LayoutValid(bool pairing){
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
            &&actions.Contains(wifi.Bounds)&&actions.Contains(reset.Bounds)&&actions.Top>card.Bottom;
    }
    async void Configure(bool revoke){
        if(running||settingUp||preview)return;
        settingUp=true;finishRequested=false;
        retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=false;
        bool finish=false,changed=false;
        try{
            if(revoke){
                if(MessageBox.Show(this,"Сначала выключи автозапуск в Pura. Отозвать право менять системные настройки? Подключённые ключи и доверие к точкам Android хранятся отдельно.","Доступ Wi-Fi",MessageBoxButtons.YesNo,MessageBoxIcon.Question,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
                changed=true;
                ShowMessage("Отзыв доступа","Оставь USB подключённым.",false,false);
                await System.Threading.Tasks.Task.Run(()=>WifiWizard.Revoke());
                ShowMessage("Доступ отозван","Право менять системные настройки отозвано. Обычный запуск через USB по-прежнему доступен.",true,false);return;
            }
            string point=await System.Threading.Tasks.Task.Run(()=>WifiWizard.Read());
            if(finishRequested)return;
            string question="Разрешить отладку на текущей точке Wi-Fi "+point+"? Сверь её адрес с роутером.\r\n\r\nAndroid запомнит доверие к этой точке даже после удаления приложения. Pura получит право менять системные настройки и возможность запускать свою службу через локальный ADB с правами shell. При включённой отладке могут подключиться ранее авторизованные устройства.\r\n\r\nТолько для своей защищённой сети и собственного телефона. Оставь USB подключённым. Продолжить?";
            if(MessageBox.Show(this,question,"Автозапуск по Wi-Fi",MessageBoxButtons.YesNo,MessageBoxIcon.Warning,MessageBoxDefaultButton.Button2)!=DialogResult.Yes)return;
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
                    if(title.Text=="Завершаю настройку"){
                        ShowMessage("Отладка по Wi-Fi выключена","Если в Pura стоит «Включён», отсоедини кабель. После перезагрузки разблокируй телефон в той же сети и проверь статус «Готово к записи».\r\n\r\nЕсли сопряжение не удалось, повтори его или отзови доступ.",true,false);
                    }
                }
            }catch(Exception){
                ShowMessage("Проверь отладку по Wi-Fi","Отключение не подтверждено. Выключи Wi-Fi на телефоне, верни кабель и проверь параметры разработчика. Не подключайся к чужой сети.",false,false);
            }finally{
                settingUp=false;
                if(changed)ShowMessage(title.Text,status.Text,ready,rndis);
                else retry.Enabled=proceed.Enabled=wifi.Enabled=reset.Enabled=true;
            }
    }
    async void Begin(bool continueOnRndis=false){
        if(running||settingUp||preview)return;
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
            if(!IsDisposed)ShowMessage(title.Text,status.Text,ready,rndis);
        }
    }
    [System.Runtime.InteropServices.DllImport("user32.dll")]static extern bool SetProcessDPIAware();
    [STAThread] public static void Main(){
        SetProcessDPIAware();
        Application.EnableVisualStyles();
        Application.Run(new MainWindow());
    }
}
