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
        Check(cmd.IndexOf("app_process")==cmd.LastIndexOf("app_process"));
        Check(cmd.EndsWith("local.pura.SingleServer </dev/null >/dev/null 2>&1 &"));
        Check(!cmd.Contains("tcpip") && !cmd.Contains("kill ") && !cmd.Contains("settings put"));
    }
    public static void Main(){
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
