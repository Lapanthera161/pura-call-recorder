package local.pura;

import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.Arrays;

// FIX: expose only the verified update in our private cache, via a temporary read grant.
public final class UpdateFile extends ContentProvider {
    static final String MIME="application/vnd.android.package-archive";
    static Uri uri(String tag){return Uri.parse("content://"+Session.PKG+".update/"+tag+".apk");}
    static File apk(Context c){return new File(c.getCacheDir(),"stable.apk");}
    static boolean trusted(Context c,File file,String tag) throws Exception {
        PackageManager pm=c.getPackageManager();
        PackageInfo own=pm.getPackageInfo(Session.PKG,PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo candidate=pm.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
        return candidate!=null && Session.PKG.equals(candidate.packageName) &&
            ("v"+candidate.versionName).equals(tag) && ReleasePolicy.newer(tag,Session.NAME) &&
            candidate.getLongVersionCode()>own.getLongVersionCode() &&
            candidate.signingInfo!=null && own.signingInfo!=null &&
            own.signingInfo.getApkContentsSigners().length>0 &&
            Arrays.equals(own.signingInfo.getApkContentsSigners(),candidate.signingInfo.getApkContentsSigners());
    }
    @Override public boolean onCreate(){return true;}
    private File checked(Uri u){
        String tag=getContext().getSharedPreferences("updates",0).getString("verified","");
        if(!ReleasePolicy.newer(tag,Session.NAME)||!uri(tag).equals(u))throw new SecurityException();
        return apk(getContext());
    }
    @Override public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        if(!"r".equals(mode))throw new SecurityException();
        return ParcelFileDescriptor.open(checked(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri u){return MIME;}
    @Override public Cursor query(Uri u,String[] columns,String selection,String[] args,String order){
        File f=checked(u);
        MatrixCursor c=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
        c.addRow(new Object[]{u.getLastPathSegment(),f.length()});return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] args){throw new UnsupportedOperationException();}
}
