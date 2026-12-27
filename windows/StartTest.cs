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
            if(command==UsbCheck.Probe && count==0)return Clean();
            if(command==(success?UsbCheck.BeginProbe:UsbCheck.Probe))return Probe("400 400 400 955", "77 10 10 12");
            if(command.EndsWith(Activation.Start(hash))) { count++; return ""; }
            throw new Exception("Unexpected action");
        },delegate(int ms){});
        string status=launch.Run();
        Check(count==starts && success==(status==Activation.Ready));
        if(transport!="device")Check(seen.Count==1);
        if(hash!=Activation.Release && hash!=Activation.Previous && hash!=Activation.Diagnostics && hash!=Activation.Preview) Check(seen.Count<=2);
    }
    // TEST: issue #5. The old command always inherited the USB shell session.
    static void CheckSession(string hash) {
        string cmd=Activation.Start(hash);
        int guard=cmd.IndexOf(hash+" || exit 1;");
        int probe=cmd.IndexOf("if /system/bin/setsid /system/bin/sh -c 'exit 0' </dev/null >/dev/null 2>&1; then ");
        int use=cmd.IndexOf("runner=/system/bin/setsid;");
        int fallback=cmd.IndexOf("else runner=/system/bin/nohup; fi;");
        int launch=cmd.IndexOf("CLASSPATH=\"$p\" \"$runner\" app_process ");
        Check(guard>=0 && guard<probe && probe<use && use<fallback && fallback<launch);
        // TEST: test.1 could not distinguish a real setsid launch from its fallback.
        Check(cmd.Contains("echo PURA_RUNNER=${runner##*/}") && cmd.IndexOf("echo PURA_RUNNER=")<launch);
        Check(cmd.IndexOf("app_process")==cmd.LastIndexOf("app_process"));
        Check(cmd.EndsWith("local.pura.SingleServer </dev/null >/dev/null 2>&1 &"));
        Check(!cmd.Contains("tcpip") && !cmd.Contains("kill ") && !cmd.Contains("settings put"));
    }
    // TEST: synthetic device replies only. A second check must never activate the service.
    const string Boot="865ccb13-e796-4775-ac6d-71d26cdf48ec";
    static string Probe(string worker,string daemon) {
        return "boot="+Boot+"\ntime=1786000000.159\nworker="+worker+
            "\nadbd="+daemon+"\napp=128 10 10 863\nusb=adb\ncharge=1\ncgroup=same\nadbgroup=1"+
            "\nconfig=adb\nadb=1\ninit=running\nprojection=inactive\ntether=not_seen";
    }
    static void CheckUsb(string runner,string before,string after,string expected,bool live) {
        bool comparing=false; int starts=0, events=0;
        var activation=new Activation(delegate(string command) {
            if(command=="get-state")return "device";
            if(command==Activation.Hash)return Activation.Previous;
            if(command==Activation.Status)return State(true,comparing?live:starts!=0,false);
            if(!comparing && command==UsbCheck.Probe)return Clean();
            if(command==(comparing?UsbCheck.Probe:UsbCheck.BeginProbe))return comparing?after:before;
            if(command.StartsWith("{ logcat ")){
                Check(comparing && command.Contains("1786000000.159") && command.Contains("pid=400"));
                Check(command.Contains("daemon=77"));
                events++;return "crash\nPRIVATE_9000000000\nscan-ok\nstop-adbd\nstop-group";
            }
            Check(!comparing && command.EndsWith(Activation.Start(Activation.Previous)));
            starts++;return "PURA_RUNNER="+runner;
        },delegate(int ms){});
        Check(activation.Run()==Activation.Ready && starts==1);
        string report=activation.Report;
        Check(report.Contains("1.5.0") && !report.Contains(Boot));
        Check(report.Contains("Cgroup с adbd: общая"));
        if(runner=="setsid" || runner=="nohup") Check(report.Contains("Запуск: "+runner));
        Check(report.Contains(runner=="nohup"?"Отдельный сеанс: нет":"Отдельный сеанс: да"));
        comparing=true;
        activation.Compare();
        report=activation.Report;
        if(!report.Contains(expected))throw new Exception(expected+" missing in "+report);
        Check(starts==1 && !report.Contains("PRIVATE") && !report.Contains(Boot));
        if(after.Contains("boot="+Boot) && after.Contains("worker=none")) {
            Check(events==1 && report.Contains("сбой") && report.Contains("adbd: перезапущен") && report.Contains("группы adbd"));
        }else Check(events==(expected=="процесс сменился"?1:0));
    }
    static void Diagnostics(){
        // TEST: refuse text that might change the fixed event query.
        foreach(string value in new[]{"","-2","400;id","400\n","1 2","123456789012"}){
            try{UsbCheck.Filter(value,"1786000000.159","77");throw new Exception("unvalidated pid");}
            catch(System.IO.InvalidDataException){}
            try{UsbCheck.Filter("400","1786000000.159",value);throw new Exception("unvalidated daemon");}
            catch(System.IO.InvalidDataException){}
        }
        try{UsbCheck.Filter("400","x;id","77");throw new Exception("unvalidated time");}
        catch(System.IO.InvalidDataException){}
        string before=Probe("400 400 400 955","77 10 10 12");
        string lost=Probe("none","91 11 11 78");
        CheckUsb("setsid",before,lost,"процесс службы пропал",false);
        CheckUsb("nohup",Probe("400 899 899 955","77 10 10 12"),lost,"процесс службы пропал",false);
        CheckUsb("setsid",before,before,"процесс прежний, связи нет",false);
        CheckUsb("setsid",before,before,"процесс прежний, связь есть",true);
        CheckUsb("setsid",before,before.Replace("955","956"),"процесс сменился",true);
        CheckUsb("setsid",before,lost.Replace(Boot,"175ccb13-e796-4775-ac6d-71d26cdf48ec"),"другая загрузка",false);
        CheckUsb("setsid",before,lost.Replace("none","unknown"),"процесс не удалось проверить",false);
        CheckUsb("PRIVATE",before,before,"не подтверждён",true);
        CheckUsb("setsid",before.Replace("1786000000.159","x;PRIVATE"),before,"процесс прежний",true);
        // TEST: no automatic retry after unplug, wrong APK or failed read. Never show raw replies.
        string hash=Activation.Preview,probe=before.Replace("same","PRIVATE"),device="device";
        bool firstProbe=true;
        var existing=new Activation(command=>{
            if(command=="get-state")return device;
            if(command==Activation.Hash)return hash;
            if(command==Activation.Status)return State(true,true,false);
            if(command==UsbCheck.Probe && firstProbe){firstProbe=false;return Clean();}
            if(command==UsbCheck.Probe || command==UsbCheck.BeginProbe)return probe;
            throw new Exception("No launch allowed");
        },ms=>{});
        Check(existing.Run()==Activation.Ready && existing.Report.Contains("пропущен") && !existing.Report.Contains("PRIVATE"));
        string first=existing.Report;
        for(int i=0;i<3;i++){
            device=i==0?"offline":"device";
            hash=i==1?Activation.Previous:Activation.Preview;
            probe="";
            try{existing.Compare();throw new Exception("invalid comparison");}catch(InvalidOperationException){}
            Check(existing.Report==first && existing.CanCompare);
        }
        probe=before.Replace("same","different");
        existing.Compare();
        Check(existing.Report.Contains("Cgroup с adbd: разная"));
        Check(!UsbCheck.Probe.Contains("settings put") && !UsbCheck.Probe.Contains("kill ") && !UsbCheck.Probe.Contains("tcpip"));
        Console.WriteLine("PASS: runner, detached session, process loss, reconnection, reboot, PID reuse and redaction");
    }
    // TEST: a common cgroup alone proves nothing. Distinguish shared loss, PID
    // reuse, timeouts, denied reads and a surviving independent control.
    static void ControlTests(){
        const string extra="\nfirmware=SCA-L49 16.0.0.153(C10E6R2P3)\nsdk=36\nconfigfs=1\ndefaultusb=hisuite,mtp,mass_storage,adb,hdb\n";
        string before=Probe("400 400 400 955","77 10 10 12")+extra+
            "up=1000\ncontrol=333 333 333 999\ncontrolgroup=same";
        string dead=Probe("none","91 11 11 78").Replace("usb=adb","usb=mtp,adb")+extra+"up=1031\ncontrol=none";
        string alive=dead.Replace("control=none","control=333 333 333 999");
        int starts=0,comparisons=0;
        string response=dead;
        var activation=new Activation(c=>{
            if(c=="get-state")return "device";
            if(c==Activation.Hash)return Activation.Preview;
            if(c==Activation.Status)return State(true,true,false);
            if(c==UsbCheck.Probe)return Clean();
            if(c==UsbCheck.BeginProbe){starts++;return before;}
            if(c==UsbCheck.CompareProbe("333")){comparisons++;return response;}
            if(c.StartsWith("{ logcat "))return "scan-ok";
            throw new Exception("Unexpected action during diagnostic");
        },ms=>{});
        Check(activation.Run()==Activation.Ready && activation.CanCompare);
        Check(activation.Report.Contains("test.4") && activation.Report.Contains("16.0.0.153(C10E6R2P3)") &&
            activation.Report.Contains("API 36") && activation.Report.Contains("ADB=1") && activation.Report.Contains("MTP") &&
            activation.Report.Contains("контроль в группе adbd") && !activation.Report.Contains("999"));
        activation.Compare();
        Check(activation.Report.Contains("Через 31 с") && activation.Report.Contains("контроль исчез") && activation.Report.Contains("adbd: перезапущен"));
        response=alive;
        activation.Compare();
        Check(activation.Report.Contains("контроль сохранился"));
        response=alive.Replace("333 333 333 999","333 333 333 1111");
        activation.Compare();
        Check(activation.Report.Contains("PID занят другим процессом"));
        response=dead.Replace("up=1031","up=1181");
        activation.Compare();
        Check(activation.Report.Contains("срок проверки истёк") && !activation.Report.Contains("контроль исчез"));
        response=dead.Replace("up=1031","up=999");
        activation.Compare();
        Check(activation.Report.Contains("контроль не проверен") && !activation.Report.Contains("Через -"));
        response=dead.Replace("control=none","control=unknown").Replace("mtp,adb","private,adb")
            .Replace("adb=1","adb=PRIVATE").Replace("init=running","init=PRIVATE");
        activation.Compare();
        Check(!activation.Report.Contains("PRIVATE") && !activation.Report.Contains("private") &&
            activation.Report.Contains("контроль не проверен") && comparisons==6 && starts==1);
        foreach(string value in new[]{"","-1","1; id","22\n","0","9999999999"}){
            try{UsbCheck.CompareProbe(value);throw new Exception("unsafe control PID");}
            catch(System.IO.InvalidDataException){}
        }
        Check(UsbCheck.BeginProbe.Contains("/system/bin/sleep 180") && !UsbCheck.CompareProbe("333").Contains("sleep 180"));
        foreach(string cmd in new[]{UsbCheck.BeginProbe,UsbCheck.CompareProbe("333")})
            foreach(string disallowed in new[]{"kill ","settings put","tcpip","logcat -c","setprop ","app_process","/sdcard","getprop ro.serialno"})
                Check(!cmd.Contains(disallowed));
        var bad=new UsbCheck();
        bad.Begin(c=>before.Replace("333 333 333 999","333;id").Replace("SCA-L49 16.0.0.153(C10E6R2P3)","PRIVATE_89001234567"),Activation.Preview,"есть",null);
        bad.Compare(c=>{Check(c==UsbCheck.Probe);return before;},"есть");
        Check(!bad.Report.Contains("PRIVATE") && bad.Report.Contains("контроль не запущен"));
        var partial=new UsbCheck();
        partial.Begin(c=>before,Activation.Preview,"есть",null);
        partial.Compare(c=>dead.Replace("up=1031","up=invalid"),"нет");
        Check(partial.Report.Contains("контроль не проверен") && !partial.Report.Contains("контроль исчез"));
        // TEST: a failed handshake must never launch a diagnostic process.
        partial.Begin(c=>{Check(c==UsbCheck.Probe);return "";},Activation.Preview,"нет",null);
        Check(!partial.CanCompare);
        Console.WriteLine("PASS: firmware and USB allowlists, independent control, expiry, partial reads and safe repeat comparison");
    }
    // TEST: a charging-mode request is explicit, guarded, and issued at most once.
    static string Clean(){
        return Probe("none","77 10 10 12");
    }
    static string Network(){
        return Clean().Replace("usb=adb","usb=rndis,adb").Replace("config=adb","config=rndis,adb")
            .Replace("tether=not_seen","tether=active");
    }
    static void ChargeTests(){
        string clean=Clean(),net=Network(),need=State(true,false,false);
        string current=net,after=clean,hash=Activation.Preview,status=need;
        bool networkReturned=false, disconnected=false;
        int switches=0,starts=0,samples=0;bool drop=false,changeHash=false,changeStatus=false;
        Func<string,string> fake=delegate(string cmd){
            if(cmd=="get-state")return "device";
            if(cmd==Activation.Hash)return changeHash && switches!=0?Activation.Release:hash;
            if(cmd==Activation.Status)return changeStatus && switches!=0?State(true,true,true):starts>0?State(true,true,false):status;
            if(cmd==UsbCheck.Probe){
                samples++;
                if(switches==1 && disconnected)throw new TimeoutException("PRIVATE");
                if(switches==1 && drop){drop=false;throw new InvalidOperationException("PRIVATE");}
                return switches==0?current:after;
            }
            if(cmd==UsbCheck.BeginProbe)return (networkReturned?net:after).Replace("worker=none","worker=400 400 400 955");
            if(cmd.StartsWith("{ logcat ")){Check(starts==1);return "scan-ok";}
            if(cmd.EndsWith(Activation.Start(Activation.Preview))){
                Check(cmd.Contains(Boot) && cmd.Contains("getprop sys.usb.state") && cmd.Contains("getprop sys.usb.config"));
                if(current==net && (switches==0 || samples<3))throw new Exception("Started while RNDIS was active or USB was unstable");
                starts++;return "PURA_RUNNER=setsid";
            }
            if(cmd.Contains("svc usb setFunctions")){
                Check(cmd.Contains(Boot) && cmd.Contains(Activation.Preview) && cmd.Contains("allow_charging_adb") &&
                    cmd.Contains("recording=false") && cmd.EndsWith("svc usb setFunctions"));
                foreach(string forbidden in new[]{"setScreenUnlockedFunctions","setprop ","settings put","tcpip","kill ","force-stop"})
                    Check(!cmd.Contains(forbidden));
                switches++;throw new InvalidOperationException("PRIVATE transport reset");
            }
            throw new Exception("Unexpected action");
        };
        Func<Activation> fresh=delegate(){switches=starts=samples=0;return new Activation(fake,ms=>{});};
        drop=true;
        var ok=fresh();
        Check(ok.Run()==Activation.Ready && starts==1 && switches==1 && samples>=4);
        Check(ok.Report.Contains("RNDIS,ADB") && ok.Report.Contains("раздача по USB: обнаружена") &&
            !ok.Report.Contains("PRIVATE") && !ok.Report.Contains(Boot));
        after=net;
        ok.Compare();
        Check(switches==1 && starts==1 && ok.Report.Contains("USB изменился"));
        foreach(string value in new[]{net,clean.Replace(Boot,"175ccb13-e796-4775-ac6d-71d26cdf48ec"),
            clean.Replace("inactive","active"), clean.Replace("not_seen","active"),clean.Replace("config=adb","config=ncm,adb"),""}){
            after=value;
            var fail=fresh();
            Check(fail.Run()!=Activation.Ready && switches==1 && starts==0 && !fail.CanCompare);
            Check(fail.Report.Contains("RNDIS") && !fail.Report.Contains("PRIVATE"));
        }
        after=clean;
        changeHash=true;Check(fresh().Run()!=Activation.Ready && switches==1 && starts==0);changeHash=false;
        changeStatus=true;Check(fresh().Run()!=Activation.Ready && switches==1 && starts==0);changeStatus=false;
        foreach(string invalid in new[]{net.Replace("charge=1","charge=0"),net.Replace("charge=1","charge=null"),
            net.Replace("inactive","active"),net.Replace("rndis","accessory"),net.Replace("rndis","private"),
            net.Replace("rndis","midi"),net.Replace(Boot,"INVALID"),net.Replace("adb=1","adb=0"),
            net.Replace("config=rndis,adb","config=adb"),net+"\nusb=adb",""}){
            current=invalid;
            var stop=fresh();
            Check(stop.Run()!=Activation.Ready && starts==0 && switches==0 && !stop.CanCompare);
        }
        current=net;
        foreach(string state in new[]{State(false,false,false),State(true,true,true),State(true,true,false)}){
            status=state;Check(fresh().Run()!=Activation.Ready && switches==0 && starts==0);
        }
        status=need;
        foreach(string mode in new[]{"ncm","mtp","ptp","hisuite,mtp,mass_storage,adb,hdb"}){
            current=net.Replace("rndis,adb",mode.Contains(",")?mode:mode+",adb");
            Check(fresh().Run()==Activation.Ready && switches==1 && starts==1);
        }
        current=clean;Check(fresh().Run()==Activation.Ready && switches==0 && starts==1);
        // TEST: a stale handshake cannot spawn a duplicate or change the USB mode.
        foreach(string value in new[]{"400 400 400 123","unknown"}){
            current=clean.Replace("worker=none","worker="+value);
            if(fresh().Run()==Activation.Ready || switches!=0 || starts!=0)throw new Exception("Unconfirmed worker state");
        }
        current=net;after=clean.Replace("worker=none","worker=400 400 400 123");
        Check(fresh().Run()!=Activation.Ready && switches==1 && starts==0);
        after=clean; disconnected=true;
        var lost=fresh();
        Check(lost.Run()!=Activation.Ready && switches==1 && starts==0 && samples==15 && !lost.Report.Contains("PRIVATE"));
        disconnected=false; networkReturned=true;
        var reverted=fresh();
        Check(reverted.Run()!=Activation.Ready && switches==1 && starts==1 && !reverted.CanCompare &&
            reverted.Report.Contains("USB изменился до отключения кабеля"));
        // TEST: recheck the known process and screen session before either sensitive operation.
        networkReturned=false;
        var guarded=new Activation(cmd=>{
            if(cmd.Contains("app_process") || cmd.Contains("svc usb setFunctions")){
                Check(cmd.Contains("pidof pura_single") && cmd.Contains("media_projection"));
                if(cmd.Contains("app_process"))Check(cmd.Contains("dumpsys -t 1 tethering"));
            }
            return fake(cmd);
        },ms=>{});
        switches=starts=samples=0;
        Check(guarded.Run()==Activation.Ready && switches==1 && starts==1);
        Console.WriteLine("PASS: test.4 charge-only request, reconnect, RNDIS, projection, safe refusal and comparison");
    }
    public static void Main(){
        ChargeTests();
        ControlTests();
        Diagnostics();
        string yes=State(true,true,false),off=State(false,false,false),need=State(true,false,false);
        // TEST: the 1.6.0 helper must also accept the exact published 1.5.0 APK.
        Check(Activation.Previous=="da50cc49334cbd28a42da2926765fe8e72bd5a7109e51cbf8f3f8c71e2c4b702");
        foreach (string v in new[]{Activation.Release,Activation.Previous,Activation.Diagnostics,Activation.Preview}) {
            CheckSession(v);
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
        Console.WriteLine("PASS: setsid probe, nohup fallback, single launch, APK, consent, idempotency, status and timeout");
    }
}
