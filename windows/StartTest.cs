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
            if(command==UsbCheck.Probe)return Probe("400 400 400 955", "77 10 10 12");
            if(command==Activation.Start(hash)) { count++; return ""; }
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
            "\nadbd="+daemon+"\napp=128 10 10 863\nusb=mtp,adb\ncharge=1\ncgroup=same\nadbgroup=1";
    }
    static void CheckUsb(string runner,string before,string after,string expected,bool live) {
        bool comparing=false; int starts=0, events=0;
        var activation=new Activation(delegate(string command) {
            if(command=="get-state")return "device";
            if(command==Activation.Hash)return Activation.Previous;
            if(command==Activation.Status)return State(true,comparing?live:starts!=0,false);
            if(command==UsbCheck.Probe)return comparing?after:before;
            if(command.StartsWith("{ logcat ")){
                Check(comparing && command.Contains("1786000000.159") && command.Contains("pid=400"));
                Check(command.Contains("daemon=77"));
                events++;return "crash\nPRIVATE_9000000000\nscan-ok\nstop-adbd\nstop-group";
            }
            Check(!comparing && command==Activation.Start(Activation.Previous));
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
        var existing=new Activation(command=>{
            if(command=="get-state")return device;
            if(command==Activation.Hash)return hash;
            if(command==Activation.Status)return State(true,true,false);
            if(command==UsbCheck.Probe)return probe;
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
    public static void Main(){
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
