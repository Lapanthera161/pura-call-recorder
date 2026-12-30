# // TEST: synthetic GSM on a dedicated, disposable emulated phone. Never touch a physical device.
import subprocess as sp
import sys, tempfile, time
from pathlib import Path

if not __debug__:
    raise SystemExit("Assertions required")
sdk = Path(sys.argv[1])
port = sys.argv[2] if len(sys.argv)>2 else "5582"
assert port in ("5582","5584","5586","5588")
target = ["adb","-s","emulator-"+port]
def adb(*args):
    return sp.check_output(target+list(map(str,args)),timeout=15).decode("utf8","replace").strip()
assert adb("emu","avd","name").splitlines()[0]=="PuraSingle"
assert adb("shell","getprop ro.boot.qemu")=="1" and adb("shell","getprop ro.hardware")=="ranchu"
assert adb("shell","id -u")=="2000"
assert "Actual mode = MODE_NORMAL" in adb("shell","dumpsys audio")
root = Path(__file__).resolve().parents[2]
jar = sdk/"platforms/android-35/android.jar"
with tempfile.TemporaryDirectory() as folder:
    w=Path(folder)
    sources=[root/"src"/(n+".java") for n in ("PhoneBridge","PhonePolicy","HuaweiStatus","Logic","CallGuard")]
    sp.run(["javac","--release","11","-encoding","UTF-8","-cp",jar,"-d",w,*sources,
        Path(__file__).with_name("GuardProbeTest.java")],check=True)
    dex=w/"guard.jar"
    sp.run([sdk/"build-tools/35.0.0/d8.bat","--min-api","33","--lib",jar,
        "--output",dex,*w.rglob("*.class")],check=True)
    path="/data/local/tmp/pura-guard-lab.jar"
    adb("push",dex,path)
    number="55502101"
    try:
        adb("emu","gsm","call",number)
        time.sleep(3)
        adb("shell","input keyevent KEYCODE_CALL")
        for i in range(25):
            if "Actual mode = MODE_IN_CALL" in adb("shell","dumpsys audio"):break
            time.sleep(.4)
        else:raise AssertionError("No virtual SIM call")
        cmd="CLASSPATH="+path+" app_process /system/bin local.pura.GuardProbeTest"
        with sp.Popen(target+["shell",cmd],stdout=sp.PIPE,stderr=sp.STDOUT,text=True,encoding="utf8",errors="replace") as proc:
            time.sleep(9)
            adb("emu","gsm","cancel",number)
            number=None
            out=proc.communicate(timeout=16)[0]
            print(out)
            assert proc.returncode==0 and "PASS independent" in out and "PASS hangup" in out
    finally:
        if number:adb("emu","gsm","cancel",number)
        adb("shell","rm -f "+path)
