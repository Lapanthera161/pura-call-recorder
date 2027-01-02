// TEST: no phone, system recorder, stale version, duplicate server, no user opt-in.
using System;
using System.Collections.Generic;
class StartTest {
    static string State(bool enabled, bool live, bool recording) {
        return ("PuraSingle enabled="+enabled+" live="+live+" recording="+recording).ToLowerInvariant().Replace("purasingle","PuraSingle");
    }
    static void Check(bool yes) { if (!yes) throw new Exception("Test failed"); }
    static void Test(string transport,string hash,string first,string after,int starts,bool success) {
        int count=0;
        var seen=new List<string>();
        var launch=new Activation(delegate(string command) {
            seen.Add(command);
            if(command=="get-state") return transport;
            if(command==Activation.Hash) return hash;
            if(command==Activation.Status) return count>0 ? after : first;
            if(command=="getprop sys.usb.state; getprop sys.usb.config")return "adb\nadb";
            if(command==Activation.Start(hash)) { count++; return ""; }
            throw new Exception("Unexpected action");
        },delegate(int ms){});
        string status=launch.Run();
        Check(count==starts && success==(status==Activation.Ready));
        if(transport!="device")Check(seen.Count==1);
        if(hash!=Activation.Release && hash!=Activation.Previous && hash!=Activation.Diagnostics && hash!=Activation.Stable && hash!=Activation.First162 && hash!=Activation.Build1621 && hash!=Activation.Build1701 && hash!=Activation.Build1803 && hash!=Activation.Build1905 && hash!=Activation.Build2000 && hash!=Activation.Build2103 && hash!=Activation.Build2111 && hash!=Activation.Build2112 && hash!=Activation.Build2212 && hash!=Activation.Build2211 && hash!=Activation.Build2210 && hash!=Activation.Build2202 && hash!=Activation.Preview) Check(seen.Count<=2);
    }
    // TEST: observed USB modes before and after cancelling the Huawei prompt.
    static void CheckRndis(){
        const string probe="getprop sys.usb.state; getprop sys.usb.config";
        const string ordinary="hisuite,mtp,mass_storage,adb";
        const string network="rndis,adb";
        int starts=0,reads=0;
        bool live=false,changed=false;
        string modes=network+"\r\n"+network,hash=Activation.Preview;
        string state=State(true,false,false);
        var activation=new Activation(cmd=>{
            if(cmd=="get-state")return "device";
            if(cmd==Activation.Hash)return hash;
            if(cmd==Activation.Status)return live?State(true,true,false):state;
            if(cmd==probe){reads++;return changed && live?network+"\n"+network:modes;}
            if(cmd==Activation.Start(Activation.Preview)){starts++;live=true;return "";}
            throw new Exception("Unexpected action during RNDIS check");
        },ms=>{});
        string warning=activation.Run();
        if(starts!=0 || !warning.Contains("RNDIS"))throw new Exception("Silent activation on RNDIS");
        foreach(string s in new[]{"Huawei PC Manager","ОТМЕНА","отладку","Повторить"})Check(warning.Contains(s));
        foreach(string value in new[]{"ADB, RnDiS\nadb","mtp,adb\nrndis,adb","rndis","adb\nRNDIS","rndis,adb\nPRIVATE"}){
            modes=value;
            Check(activation.Run()==warning && starts==0 && !warning.Contains("PRIVATE"));
        }
        foreach(string value in new[]{ordinary+"\n"+ordinary,"adb\nadb","mtp,adb","notrndis,adb\nrndis2",""}){
            modes=value;live=false;starts=0;
            Check(activation.Run()==Activation.Ready && starts==1);
        }
        live=false;starts=reads=0;changed=true;
        modes=ordinary+"\n"+ordinary;
        string late=activation.Run();
        Check(late.Contains("RNDIS") && late.Contains("на связи") && starts==1 && reads==2);
        Check(activation.Run()==late && starts==1);
        changed=false;
        Check(activation.Run()==Activation.Ready && starts==1);
        live=false;reads=starts=0;modes=network+"\n"+network;
        foreach(string s in new[]{State(true,true,true),State(false,false,false)}){
            state=s;Check(activation.Run()!=warning && starts==0 && reads==0);
        }
        state=State(true,false,false);hash="unknown";
        Check(activation.Run()!=warning && starts==0 && reads==0);
        // TEST: a deliberate start on RNDIS still requires consent and the pinned APK.
        Check(activation.Run(true)!=Activation.Ready && starts==0);
        hash=Activation.Preview;state=State(false,false,false);
        Check(activation.Run(true)!=Activation.Ready && starts==0);
        state=State(true,false,false);
        Check(activation.Run(true)==late && starts==1 && activation.Run()==late && starts==1);
        Check(activation.Run(true)==late && starts==1);
        Console.WriteLine("PASS: RNDIS exact tokens, Huawei hint, normal MTP, retry, late mode change and live worker");
    }
    // TEST: only a complete, stable Windows release from our repository can be offered.
    // TEST: synthetic 2.3 fixture, no network, signing or external executable launched.
    static void TestInstall(){
        Check(!StartInstaller.AllowedRedirect(new Uri("https://release-assets.githubusercontent.com.invalid/pkg")));
        Check(!StartInstaller.AllowedRedirect(new Uri("http://objects.githubusercontent.com/pkg")));
        Check(StartInstaller.AllowedRedirect(new Uri("https://release-assets.githubusercontent.com/pkg")));
        string dir=System.IO.Path.GetDirectoryName(typeof(StartTest).Assembly.Location);
        string file=System.IO.Path.Combine(dir,"PuraStart.exe");
        string test=System.IO.Path.Combine(dir,"test-"+Guid.NewGuid().ToString("N"));
        System.IO.Directory.CreateDirectory(test);
        file=System.IO.Path.Combine(test,"PuraStart.exe");
        System.IO.File.Copy(typeof(StartTest).Assembly.Location,file);
        byte[] binary=System.IO.File.ReadAllBytes(System.IO.Path.Combine(dir,"TestRelease.exe"));
        byte[] zip;
        using(var bytes=new System.IO.MemoryStream()){
            using(var z=new System.IO.Compression.ZipArchive(bytes,System.IO.Compression.ZipArchiveMode.Create,true)){
                using(var output=z.CreateEntry("PuraStart.exe").Open())output.Write(binary,0,binary.Length);
            }
            zip=bytes.ToArray();
        }
        try{
            string name="PuraStart-2.3.0-Windows-x64.zip";
            string url="https://github.com/"+StartUpdates.Repo+"/releases/download/v2.3.0/"+name;
            string json=new System.Web.Script.Serialization.JavaScriptSerializer().Serialize(new {
                tag_name="v2.3.0",draft=false,prerelease=false,assets=new[]{new {name=name,state="uploaded",
                browser_download_url=url,size=zip.Length,digest="sha256:"+StartInstaller.Hash(zip)}}});
            int downloads=0;
            Func<Uri,System.Threading.Tasks.Task<byte[]>> download=u=>{
                Check(u.AbsoluteUri==url);downloads++;return System.Threading.Tasks.Task.FromResult(zip);
            };
            Func<System.Threading.Tasks.Task<string>> fetch=()=>System.Threading.Tasks.Task.FromResult(json);
            Check(!StartInstaller.Install(file,"2.2.1","v2.3.0",false,fetch,download,p=>true).GetAwaiter().GetResult());
            Check(downloads==0);
            byte[] cached=StartInstaller.Prepare("v2.3.0",json,download).GetAwaiter().GetResult();
            Check(downloads==1&&StartInstaller.Matches(file,"2.2.1"));
            zip[0]^=1;
            try{StartInstaller.Prepare("v2.3.0",json,download).GetAwaiter().GetResult();throw new Exception("bad hash");}
            catch(System.IO.InvalidDataException){}
            zip[0]^=1;
            try{StartInstaller.Install(file,"2.2.1","v2.3.0",true,fetch,download,p=>false).GetAwaiter().GetResult();throw new Exception("rollback");}
            catch(System.IO.IOException){}
            Check(StartInstaller.Matches(file,"2.2.1"));
            Check(StartInstaller.Install(file,"2.2.1","v2.3.0",true,fetch,u=>System.Threading.Tasks.Task.FromResult(cached),p=>true).GetAwaiter().GetResult());
            Check(StartInstaller.Matches(file,"2.3.0"));
            Console.WriteLine("PASS: verified Windows prefetch, no install without confirmation, digest rejection, rollback and replacement");
        }finally{System.IO.File.Delete(file);System.IO.Directory.Delete(test);}
    }
    static void CheckUpdates(){
        const string example=@"{""tag_name"":""v2.10.0"",""draft"":false,""prerelease"":false,
             ""html_url"":""https://example.invalid/"",""assets"":[{""name"":""PuraStart-2.10.0-Windows-x64.zip"",""state"":""uploaded""}]}";
        Check(StartUpdates.Parse(example)=="v2.10.0");
        Check(StartUpdates.Link("v2.10.0","2.1.1")=="https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v2.10.0");
        foreach(string value in new[]{"v2.1.0","v2.1.1","v02.2.0","v2.4.0-rc","v3.0","v2.3.0\n","v4.0.0?","https://example.org","v9999999.1.0",null})
            Check(StartUpdates.Link(value,"2.1.1")==null);
        foreach(string bad in new[]{example.Replace("false","true"),example.Replace("draft","other"),
            example.Replace("prerelease","missing"),example.Replace("false","\"false\""),
            example.Replace("uploaded","new"),example.Replace("2.10.0-Windows","2.9.9-Windows"),
            example.Replace("v2.10.0","v2.10.0-rc"),example.Replace("x64","arm64"),"{}","not json"})
            Check(StartUpdates.Parse(bad)==null);
        long day=TimeSpan.TicksPerDay;
        Check(!StartUpdates.Due(false,0,day)&&StartUpdates.Due(true,0,day));
        Check(!StartUpdates.Due(true,day,day*2-1)&&StartUpdates.Due(true,day,day*2));
        Check(StartUpdates.Due(true,day*2,day));
        Console.WriteLine("PASS: optional PC updates, interval, stable tags, ZIP and fixed links");
    }
    // TEST: exercise the real form offscreen. Synthetic numbers only. Never invoke ADB.
    static void CheckUi(){
        Check(MainWindow.Remaining(0)==90 && MainWindow.Remaining(999)==90 &&
              MainWindow.Remaining(1000)==89 && MainWindow.Remaining(90000)==0 &&
              MainWindow.Remaining(120000)==0);
        Check(!StartLanguage.English("system","ru") && StartLanguage.English("system","en")
              && StartLanguage.English("system","fr") && StartLanguage.English("en","ru")
              && !StartLanguage.English("ru","en"));
        foreach (bool dark in new[]{false,true})foreach(int dpi in new[]{96,144,192}){
            using(var win=new MainWindow(dark,dpi)){
                // TEST: language changes only the presentation, including during pairing.
                win.ShowReady();
                // TEST: a PC without a phone must have its own stable update control.
                Check(win.Controls.ContainsKey("StartUpdates"));
                // TEST: daily requests require an explicit choice and can be turned off.
                Check(!win.DailyCheck.Checked);
                win.DailyCheck.PerformClick();
                Check(win.DailyCheck.Checked);
                win.AutoCheck.PerformClick();
                Check(win.AutoCheck.Checked && !win.DailyCheck.Checked);
                win.ManualCheck.PerformClick();
                Check(win.ManualCheck.Checked && !win.DailyCheck.Checked && !win.AutoCheck.Checked);
                win.UpdateResult("v2.10.0",true);
                // TEST: a new version must offer a separate, explicit install action.
                var install=win.UpdateOffer.Owner.Items["InstallRelease"];
                if(install==null || !install.Available || !install.Text.Contains("2.10.0"))
                    throw new Exception("Missing confirmed installation in the Updates menu");
                Check(win.UpdateOffer.Visible==false && win.UpdateOffer.Available);
                Check(win.UpdateOffer.Text.Contains("2.10.0"));
                // TEST: use the same menu commands as a click on the globe.
                var menu=win.LanguageMenu;
                Check(menu.Items.Count==3 && menu.Items[1].Text=="Русский" && menu.Items[2].Text=="English");
                menu.Items[2].PerformClick();
                Check(((System.Windows.Forms.ToolStripMenuItem)menu.Items[2]).Checked && menu.Items[0].Text=="System default");
                Check(win.LayoutValid(false) && win.TitleText=="Ready to record");
                Check(win.Controls["StartUpdates"].Text=="Update available");
                Check(install.Text.Contains("Download and install"));
                win.UpdateResult(null,true);
                Check(win.UpdateOffer.Available && win.UpdateOffer.Text.Contains("2.10.0"));
                // TEST: a cached link must not conceal a failed manual check.
                Check(win.Controls["StartUpdates"].Text=="Check failed");
                win.UpdateResult("v2.1.0",true);
                Check(!install.Available);
                Check(!win.UpdateOffer.Available && win.Controls["StartUpdates"].Text=="Up to date");
                win.UpdateResult("v2.10.0",true);
                win.ShowPair("1234567890",41);
                Check(!install.Enabled);
                win.UpdateResult("v2.1.0",true);
                foreach(string lang in new[]{"ru","en","system","ru"}){
                    menu.Items[lang=="system"?0:lang=="ru"?1:2].PerformClick();
                    Check(win.CodeText=="12345 67890" && win.CountText=="0:41" && win.LayoutValid(true));
                    if(lang=="en")Check(win.TitleText=="Pair with this phone");
                }
                win.ShowPair("1234567890",41);
                // TEST: a short laptop screen must keep every line and the finish action reachable.
                win.LimitHeight(455);
                Check(win.LayoutValid(true) && win.AutoScroll && win.AutoScrollMinSize.Height>win.ClientSize.Height);
                Check(win.LayoutValid(true));
                Check(win.CodeText=="12345 67890" && win.CountText=="0:41");
                win.ShowPair("0123456789",9);
                Check(win.CodeText=="01234 56789" && win.CountText=="0:09");
                win.ShowMessage("Проверь подключение Huawei",Activation.NetworkHint,false,true);
                Check(win.CodeText=="" && win.LayoutValid(false));
                win.SelectLanguage("en");
                Check(win.StatusText.Contains("USB networking") && win.StatusText.Contains("RNDIS") && win.LayoutValid(false));
                win.SelectLanguage("ru");
                Check(win.StatusText==Activation.NetworkHint && win.LayoutValid(false));
                win.ShowMessage("Проверь связь без кабеля",Activation.NetworkLive,false,false);
                Check(win.LayoutValid(false));
                win.ShowReady();
                Check(win.LayoutValid(false));
            }
        }
        Console.WriteLine("PASS: Pura light/dark, 100/150/200% DPI, code, expiry, clearing and USB warnings");
    }
    [STAThread]
    public static void Main(){
        CheckUpdates();
        // TEST: neither an exception nor a PIN may become part of a support report.
        Check(Support.Stage("Нет связи","private 1234567890",false)=="Нет связи");
        Check(Support.Stage("private","1234567890",true)=="?");
        Check(Support.Stage("Нет связи","Проверь подключение и повтори запуск.",true).Contains("try again"));
        string simulated=Support.Collect("ok",true,cmd=>{
            if(cmd=="get-state")return "device";
            if(cmd==Activation.Hash)return Activation.Preview;
            if(cmd.StartsWith("getprop"))return "rndis,adb\nadb";
            if(cmd.StartsWith("dumpsys"))return "PuraCheck contacts=1 log=0 network=PRIVATE";
            if(cmd.StartsWith("settings get"))return "1\n1\n0\nPRIVATE";
            throw new Exception("unexpected command");
        });
        Check(simulated.Contains("contacts=1 log=0")&&simulated.Contains("charge_debug=0")&&simulated.Contains("USB mode=RNDIS"));
        Check(!simulated.Contains("PRIVATE")&&simulated.Contains("wifi_debug=?"));
        // TEST: distinguish the helper build from the exact digest used for pairing.
        Check(simulated.Contains("2.2.1 (2213)")&&simulated.Contains("APK=2213 verified"));
        Check(Support.Collect("ok",false,cmd=>{throw new Exception();}).Contains("missing-or-modified"));
        // TEST: reject injected or unexpected ADB output, even for an authenticated phone.
        Check(Support.UsbMode("adb,rndis\nmtp,adb")=="RNDIS");
        Check(Support.UsbMode("adb\nadb")=="ADB");
        Check(Support.UsbMode("adb,secret\n10.1.1.1")=="ADB");
        Check(Support.UsbMode("private")=="?");
        string report=Support.Parse("PuraCheck contacts=1 log=0 restricted=? key=1 pin=1234567890 network=PRIVATE\r\nPuraCheck log=+1234567890");
        Check(report.Contains("contacts=1")&&report.Contains("log=0")&&report.Contains("restricted=?"));
        Check(!report.Contains("1234567890")&&!report.Contains("PRIVATE")&&!report.Contains("pin"));
        Check(Support.Parse("PuraCheck contacts=1\nPuraCheck contacts=0")=="?");
        Check(Support.Parse("PuraCheck secret=1 log=125 fail=no")=="?");
        System.Windows.Forms.Application.EnableVisualStyles();
        // TEST: check setsid before starting the single worker. Never retry a running server.
        string selected=Activation.Start(Activation.Preview);
        if(!selected.Contains("/system/bin/setsid /system/bin/true") ||
           !selected.Contains("then runner=setsid;") || !selected.Contains("then runner=nohup;") ||
           !selected.Contains("via=usb;") || !selected.Contains("PURA_START=$via-$runner") ||
           selected.IndexOf("app_process")!=selected.LastIndexOf("app_process"))
            {Console.Error.WriteLine("USB needs setsid with nohup fallback and launch origin");Environment.Exit(1);}
        TestInstall();
        CheckUi();
        // TEST: users must be able to identify the Windows helper independently of the APK.
        var binary=typeof(MainWindow).Assembly;
        if(binary.GetName().Version.ToString()!="2.2.1.0" ||
            System.Diagnostics.FileVersionInfo.GetVersionInfo(binary.Location).FileVersion!="2.2.1.0")
            throw new Exception("Missing Pura Start 2.2.1 version");
        CheckRndis();
        // TEST: refuse stale versions, unreadable/changed networks and invalid port or PIN.
        Check(Activation.Build1621=="8822b0bc0695119f3746fe6409b6b642603cdb856d87a3e7d4111cfe22e844fd");
        Check(!WifiWizard.Accept("02:00:00:00:00:00") && !WifiWizard.Accept("22:22:22:22:22:22;exit"));
        Check(!WifiWizard.Accept("ff:ff:ff:ff:ff:ff") && WifiWizard.Accept("10:11:12:ab:cd:ef"));
        // TEST: one ten-digit ticket, no port or command accepted.
        Check(WifiWizard.Pairing("0123456789") && !WifiWizard.Pairing("123456") && !WifiWizard.Pairing("123456 33333"));
        Check(!WifiWizard.Pairing("0123456789\n") && !WifiWizard.Pairing("0123456789;exit"));
        // TEST: allow legacy USB launch only, never pair an outdated APK.
        Check(!WifiWizard.Valid("device",Activation.Build1701));
        Check(!WifiWizard.Valid("device",Activation.Build1905));
        Check(!WifiWizard.Valid("device",Activation.Build2000));
        Check(Activation.Build2103=="22286475a6ccb746af955b62c465f995b86e2bf6f5435bfa6cfe050791d65d21");
        Check(Activation.Start(Activation.Build2103).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2103));
        // TEST: keep the exact stable APK available via USB, never for test pairing.
        Check(Activation.Start(Activation.Build2112).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2112));
        // TEST: preserve the released USB launcher. Wi-Fi setup requires the new pair.
        Check(Activation.Build2202=="f9f7b60bf910c403b8718d4d6e2ceb19607dd88f0aea35a34662503047b3f09f");
        // TEST: previous preview may start over USB only.
        Check(Activation.Build2210=="0a63c0e30d13eade2ef6f030fbf562b704bca3a483af652266f02968f074f78c");
        // TEST: retain signed 2212 compatibility for USB only.
        Check(Activation.Build2212=="0355f8617deff8fca7e928617d916169586a917307d1a29cd4175f59d0ec15bb");
        Check(Activation.Start(Activation.Build2212).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2212));
        // TEST: 2211 remains available only for USB activation.
        Check(Activation.Build2211=="67a5da19417221c26b6bc11fa744883bdcf8cd3a6fc14b99188c9bdb4b8dbf35");
        Check(Activation.Start(Activation.Build2211).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2211));
        Check(Activation.Start(Activation.Build2210).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2210));
        Check(Activation.Start(Activation.Build2202).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2202));
        // TEST: 2111 remains launchable by USB, pairing is restricted to 2213.
        Check(Activation.Start(Activation.Build2111).Contains("then runner=setsid;"));
        Check(!WifiWizard.Valid("device",Activation.Build2111));
        Check(Activation.Build2000=="a8c3d381ee927c104c319f909a2570a69e2f8b065d98e4c71d7009684fdcede4");
        Check(Activation.Start(Activation.Build2000).Contains("nohup app_process"));
        Console.WriteLine("PASS: verified USB route, setsid, nohup fallback, 2000 compatibility");
        Check(!WifiWizard.Valid("device",Activation.Build1803));
        Check(!WifiWizard.Valid("device",Activation.Build1621) && WifiWizard.Valid("device",Activation.Preview));
        Check(!WifiWizard.Valid("unauthorized",Activation.Preview));
        Console.WriteLine("PASS: wireless authorization restricted to 2.2.1 and validated pairing");
        string yes=State(true,true,false),off=State(false,false,false),need=State(true,false,false);
        // TEST: the 1.6.0 helper must also accept the exact published 1.5.0 APK.
        Check(Activation.Previous=="da50cc49334cbd28a42da2926765fe8e72bd5a7109e51cbf8f3f8c71e2c4b702");
        // TEST: keep the exact 1.6.0 APK in the allowlist when building 2.1.1.
        foreach (string v in new[]{Activation.Release,Activation.Previous,Activation.Diagnostics,Activation.First162,Activation.Build1621,Activation.Build1701,Activation.Build1803,Activation.Build1905,Activation.Build2000,Activation.Build2103,Activation.Build2111,Activation.Build2112,Activation.Build2202,Activation.Build2210,Activation.Build2211,Activation.Build2212,Activation.Preview,"be63d935ffad4bbdf3ec2bee22fd5b5a1fc9ecc456accb425fe1cf1f6076d787"}) {
            Test("unauthorized",v,need,yes,0,false);
            Test("offline",v,need,yes,0,false);
            Test("device",v,off,yes,0,false);
            Test("device",v,yes,yes,0,true);
            Test("device",v,need,yes,1,true);
            Test("device",v,need,need,1,false);
            Test("device",v,State(true,false,true),yes,0,false);
            Test("device",v,off+"\n"+need,yes,0,false);
            Check(Activation.Start(v).Contains(v) && Activation.Start(v).Contains("local.pura.SingleServer"));
        }
        Test("device",new string('a',64),need,yes,0,false);
        Test("device","",need,yes,0,false);
        Check(Activation.Start(Activation.Release).IndexOf("tcpip")<0);
        Console.WriteLine("PASS: fixed USB launch, APK, consent, idempotency, status and timeout");
    }
}
