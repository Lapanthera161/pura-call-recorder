import zipfile,subprocess,re,sys,pathlib
root=pathlib.Path(__file__).parent.parent
a=root/'PuraRecorder110.apk'
def check(b,msg):
 if not b:raise SystemExit('FAIL '+msg)
check(a.exists(),'missing APK')
with zipfile.ZipFile(a) as z:
 check(z.testzip() is None,'archive')
 check('classes.dex' in z.namelist(),'dex')
s=subprocess.check_output([sys.argv[1],"dump","xmltree",str(a),"AndroidManifest.xml"]).decode('utf8','replace')
check('sharedUserId' not in s and 'android:debuggable' not in s,'identity')
check('android.permission.MODIFY_PHONE_STATE' in s and 'android.permission.INTERACT_ACROSS_USERS_FULL' in s,'protected entry points')
check('moe.shizuku.manager.permission.API_V23' in s and s.count('E: uses-permission')==2 and 'android.permission.RECEIVE_BOOT_COMPLETED' in s,'boot and Shizuku')
check(all(x not in s for x in ('INTERNET','READ_CALL_LOG','READ_CONTACTS','RECORD_AUDIO','WRITE_EXTERNAL_STORAGE')),'permissions')
check(s.count('E: service')==2 and 'android.permission.BIND_JOB_SERVICE' in s and s.count('E: receiver')==1 and s.count('E: provider')==1 and 'com.android.phone.recorder.RecorderServer' in s,'components')
print("PASS: protected components, Shizuku and boot permissions")
