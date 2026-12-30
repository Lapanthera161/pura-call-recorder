package local.pura;
import android.os.Build;
import android.security.keystore.*;
import io.github.muntashirakon.adb.*;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.concurrent.*;
import java.util.Set;
import java.util.HashSet;
import java.util.function.BooleanSupplier;
import java.nio.charset.StandardCharsets;

// FIX: no remote host, command input or general shell interface. Only the installed Pura package.
final class LocalClient {
    private static final String KEY="pura.recovery.v2", LOCAL="127.0.0.1";
    private final PrivateKey key;
    private final Certificate cert;
    // FIX: a diagnostic probe must never generate or export a key.
    static int keyState(){
        try{
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
            return store.containsAlias(KEY)?1:0;
        }catch(Exception e){return -1;}
    }
    private final java.util.function.Consumer<String> stage;
    LocalClient(boolean create,java.util.function.Consumer<String> stage) throws Exception {
        this.stage=stage;
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(KEY)){
            if(!create)throw new KeyStoreException();
            KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            gen.initialize(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512,KeyProperties.DIGEST_NONE)
                // FIX: authorize Conscrypt's TLS 1.3 signing adapter for this non-exportable signing-only key.
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS,KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .build());
            gen.generateKeyPair();
        }
        key=(PrivateKey)ks.getKey(KEY,null);cert=ks.getCertificate(KEY);
        if(key==null||cert==null)throw new KeyStoreException();
    }
    void pair(App a,String code,BooleanSupplier allowed) throws Exception {
        if(!WifiPolicy.code(code))throw new IllegalArgumentException();
        // FIX: ignore cached announcements for a previous, closed local socket.
        Set<Integer> stale=new HashSet<>();
        for(int i=0;i<3;i++){
            stage.accept("pair-discovery");
            int port=discover(a,AdbMdns.SERVICE_TYPE_TLS_PAIRING,stale);
            if(!allowed.getAsBoolean())throw new InterruptedException();
            stage.accept("pair-auth");
            try(PairingConnectionCtx ctx=new PairingConnectionCtx(LOCAL,port,code.getBytes(StandardCharsets.US_ASCII),key,cert,"Pura-Local")){
                ctx.start();return;
            }catch(ConnectException closed){stale.add(port);}
        }
        throw new SocketTimeoutException();
    }
    private int discover(App a,String type,Set<Integer> stale) throws Exception {
        ArrayBlockingQueue<Integer> found=new ArrayBlockingQueue<>(1);
        AdbMdns mdns=new AdbMdns(a,type,(host,port)->{
            try{
                if(host!=null&&!stale.contains(port)&&WifiPolicy.port(port)&&NetworkInterface.getByInetAddress(host)!=null)
                    found.offer(port);
            }catch(SocketException ignored){}
        });
        try{mdns.start();Integer port=found.poll(7,TimeUnit.SECONDS);
            if(port==null)throw new SocketTimeoutException();
            return port;
        }finally{mdns.stop();}
    }
    private static String launch(App a)throws Exception {
        File apk=new File(a.getApplicationInfo().sourceDir);
        if(!Session.PKG.equals(a.getPackageName())||!apk.isFile()
            ||a.getPackageManager().getPackageInfo(Session.PKG,0).getLongVersionCode()!=Session.VERSION)
            throw new SecurityException();
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(FileInputStream in=new FileInputStream(apk)){
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))>0)hash.update(buf,0,n);
        }
        String digest=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,hash.digest()));
        return "p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); "+
            "test $(am get-current-user) = 0 && test -f \"$p\" && test \"$(sha256sum \"$p\" | cut -c1-64)\" = "+digest+" || exit 1; "+
            "via=wifi; "+Session.LAUNCH+" sleep 1";
    }
    void verifyOrStart(App a,BooleanSupplier allowed) throws Exception {
        Set<Integer> stale=new HashSet<>();
        for(int i=0;i<3;i++){
            stage.accept("local-discovery");
            int port=discover(a,AdbMdns.SERVICE_TYPE_TLS_CONNECT,stale);
            if(!allowed.getAsBoolean())throw new InterruptedException();
            stage.accept("local-connect");
            AdbConnection conn;
            try{
                conn=new AdbConnection.Builder(LOCAL,port).setApi(Build.VERSION.SDK_INT)
                    .setDeviceName("Pura-Local").setPrivateKey(key).setCertificate(cert).build();
            }catch(IOException e){
                if(!(e instanceof ConnectException)&&!(e.getCause() instanceof ConnectException))throw e;
                stale.add(port);continue;
            }
            try(AdbConnection session=conn){verify(a,session,allowed);}
            return;
        }
        throw new SocketTimeoutException();
    }
    private void verify(App a,AdbConnection conn,BooleanSupplier allowed)throws Exception {
        if(!allowed.getAsBoolean())throw new InterruptedException();
        {
            stage.accept("local-auth");
            if(!conn.connect(5,TimeUnit.SECONDS,true))throw new IOException();
            stage.accept("local-verify");
            try(AdbStream s=conn.open("shell:id -u")){
                byte[] data=new byte[32];int n=s.read(data,0,data.length);
                if(n<=0||!"2000".equals(new String(data,0,n,StandardCharsets.US_ASCII).trim()))throw new SecurityException();
            }
            if(a.permission())return;
            stage.accept("service-start");
            String fixed=launch(a);
            if(!allowed.getAsBoolean()||a.attached||a.busy||a.call())throw new InterruptedException();
            if(a.permission())return;
            // FIX: match the non-interactive USB launch without allocating a terminal.
            try(AdbStream s=conn.open("shell,raw:"+fixed)){
                for(int i=0;i<32&&!a.permission();i++){
                    if(!allowed.getAsBoolean())throw new InterruptedException();
                    Thread.sleep(200);
                }
            }
            if(!a.permission())throw new IllegalStateException();
        }
    }
}
