# // TEST: opt-in real reboot of a disposable, already paired PuraSingle emulator.
# No install, system permission changes, shell commands to start Pura or pairing material here.
import subprocess as sp
import sys
import time

if not __debug__ or sys.argv[1:] not in (['--reboot-lab'], ['--reboot-lab', '--offline'], ['--reboot-lab','--offline','--call']):
    raise SystemExit('Only for the temporary PuraSingle lab. Pass --reboot-lab [--offline [--call]].')

def adb(*args):
    return sp.check_output(['adb', '-s', 'emulator-5582', *args], timeout=16,
                           stderr=sp.PIPE).decode('utf-8', 'replace').strip()

def shell(command):
    return adb('shell', command)

def guard():
    assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
    assert shell('getprop ro.boot.qemu')=='1' and shell('getprop ro.hardware')=='ranchu'
    assert 'versionCode=2102 ' in shell('dumpsys package com.huawei.phone.recorder')

def live():
    return shell('pidof pura_single || true').isdigit()

def wireless():
    return shell('settings get global adb_wifi_enabled')

guard()
assert 'connected to "PuraLab"' in shell('cmd wifi status') and wireless()=='0' and live()
old=shell('cat /proc/sys/kernel/random/boot_id')
offline='--offline' in sys.argv
test_call='--call' in sys.argv
def in_call():
    return 'Actual mode = MODE_IN_CALL' in shell('dumpsys audio')
def wait_for(predicate,seconds):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        if predicate(): return True
        time.sleep(1)
    return False
if offline:
    shell('svc wifi disable')
    time.sleep(3)
    assert 'Wifi is disabled' in shell('cmd wifi status') and live()
    print('PASS: existing server survives lost Wi-Fi',flush=True)
adb('reboot')
time.sleep(6)
for i in range(90):
    try:
        if shell('getprop sys.boot_completed')=='1' and shell('cat /proc/sys/kernel/random/boot_id')!=old:
            break
    except sp.CalledProcessError:
        pass
    time.sleep(1)
else:
    raise AssertionError('boot timeout')
guard()
shell('wm dismiss-keyguard')
if offline:
    try:
        for i in range(12):
            assert 'Wifi is disabled' in shell('cmd wifi status')
            assert wireless()=='0' and not live()
            time.sleep(2)
        # // TEST: check the real JobInfo on our lab with quota available, before bringing Wi-Fi up.
        import re
        dump=shell('dumpsys jobscheduler')
        job=re.search(r'(?ms)^  JOB #\S+/17001: [^\n]*local\.pura\.WifiRecovery\$Job.*?(?=^  JOB #|^\S|\Z)',dump)
        assert job and 'WIFI' in job[0], 'expected Wi-Fi boot job'
        assert 'Priority: 500 [MAX]' in job[0] and 'expeditedQuotaApproved: true' in job[0], 'expected expedited quota'
        assert 'Minimum latency:' not in job[0], 'boot attempt must have no timing constraint'
        print('PASS: expedited Wi-Fi job waits offline with wireless debugging disabled',flush=True)
    finally:
        if not test_call:shell('svc wifi enable')
    if test_call:
        # // TEST: synthetic inbound GSM call on this AVD only. No outgoing call, no audio.
        guard()
        assert not in_call() and not live() and wireless()=='0'
        incoming=False
        try:
            adb('emu','gsm','call','55501701')
            incoming=True
            time.sleep(3)
            shell('input keyevent KEYCODE_CALL')
            assert wait_for(in_call,15),'virtual call not active'
            shell('svc wifi enable')
            assert wait_for(lambda:'connected to "PuraLab"' in shell('cmd wifi status'),24)
            def deferred():
                return any('STOP:' in line and '/17001 com.huawei.phone.recorder/local.pura.WifiRecovery' in line
                           for line in shell('dumpsys jobscheduler').splitlines())
            assert wait_for(deferred,22), 'recovery not deferred'
            for _ in range(6):
                assert in_call() and not live() and wireless()=='0'
                time.sleep(1)
            print('PASS: scheduler ran during simulated call, no worker and no wireless debugging',flush=True)
        finally:
            if incoming:adb('emu','gsm','cancel','55501701')
            shell('svc wifi enable')
        assert wait_for(lambda:not in_call(),10),'virtual call still active'
for i in range(45):
    if live() and wireless()=='0' and 'connected to "PuraLab"' in shell('cmd wifi status'):
        time.sleep(5)
        if live() and wireless()=='0':
            break
    time.sleep(2)
else:
    raise AssertionError('Worker not restored or wireless debugging still enabled. Stop temporary AVD.')
# Open the UI for status only after independently establishing that the worker is up.
shell('am start -W -n com.huawei.phone.recorder/local.pura.Home')
time.sleep(1)
assert 'PuraSingle enabled=true live=true recording=false' in shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home')
print('PASS: reboot, no external launch, live status and wireless debugging off')
