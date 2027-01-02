// FIX: a version check is never permission to install or run a download.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;

internal static class StartInstaller {
    const int Limit=8*1024*1024;
    internal static string Hash(byte[] bytes){
        using(var sha=SHA256.Create())
            return BitConverter.ToString(sha.ComputeHash(bytes)).Replace("-","").ToLowerInvariant();
    }

    // Only the canonical release URL can initiate the request. Never pass cookies or tokens.
    internal static bool AllowedRedirect(Uri target){
        return target!=null&&target.IsAbsoluteUri&&target.Scheme=="https"&&target.Port==443&&
            target.UserInfo==""&&(target.Host=="release-assets.githubusercontent.com"||
                                  target.Host=="objects.githubusercontent.com");
    }
    internal static async Task<byte[]> Download(Uri source){
        using(var client=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false,UseCookies=false})){
            client.Timeout=TimeSpan.FromSeconds(30);
            client.MaxResponseContentBufferSize=Limit;
            client.DefaultRequestHeaders.UserAgent.ParseAdd("Pura-Start-Update");
            using(var response=await client.GetAsync(source).ConfigureAwait(false)){
                if((int)response.StatusCode==200)return await response.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
                Uri next=response.Headers.Location;
                if((int)response.StatusCode!=302||!AllowedRedirect(next))throw new InvalidDataException();
                using(var file=await client.GetAsync(next).ConfigureAwait(false)){
                    if((int)file.StatusCode!=200)throw new InvalidDataException();
                    return await file.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
                }
            }
        }
    }

    // FIX: ignore extra documentation, never extract arbitrary paths or replace ADB.
    static byte[] Binary(byte[] bytes){
        using(var zip=new ZipArchive(new MemoryStream(bytes,false),ZipArchiveMode.Read)){
            ZipArchiveEntry exe=null;
            foreach(var entry in zip.Entries){
                if(entry.FullName.IndexOfAny(new[]{'/','\\',':'})>=0)throw new InvalidDataException();
                if(!entry.FullName.Equals("PuraStart.exe",StringComparison.OrdinalIgnoreCase))continue;
                if(exe!=null||entry.FullName!="PuraStart.exe")throw new InvalidDataException();
                exe=entry;
            }
            if(exe==null||exe.Length<=0||exe.Length>Limit)throw new InvalidDataException();
            byte[] binary=new byte[(int)exe.Length];
            using(var input=exe.Open()){
                int pos=0;
                while(pos<binary.Length){
                    int n=input.Read(binary,pos,binary.Length-pos);
                    if(n==0)throw new InvalidDataException();
                    pos+=n;
                }
                if(input.ReadByte()!=-1)throw new InvalidDataException();
            }
            return binary;
        }
    }

    internal static async Task<bool> Install(string path,string current,string tag,bool confirmed,
        Func<Task<string>> fetch,Func<Uri,Task<byte[]>> download,Func<string,bool> restart){
        if(!confirmed)return false;
        if(StartUpdates.Link(tag,current)==null||!Path.IsPathRooted(path)||
           !String.Equals(Path.GetFileName(path),"PuraStart.exe",StringComparison.OrdinalIgnoreCase))
            throw new InvalidDataException();
        // Re-read the stable release after confirmation. A newer tag needs fresh consent.
        string json=await fetch().ConfigureAwait(false);
        byte[] zip=await Prepare(tag,json,download).ConfigureAwait(false);
        Replace(path,current,tag.Substring(1),Binary(zip),restart);
        return true;
    }
    // FIX: prefetch is data only. Revalidate the exact release and its digest on install.
    internal static async Task<byte[]> Prepare(string tag,string json,Func<Uri,Task<byte[]>> download){
        object[] assets;
        if(String.IsNullOrEmpty(tag)||StartUpdates.Parse(json,out assets)!=tag)throw new InvalidDataException();
        string version=tag.Substring(1);
        string name="PuraStart-"+version+"-Windows-x64.zip";
        string url="https://github.com/"+StartUpdates.Repo+"/releases/download/"+tag+"/"+name;
        string digest=null;
        int size=0;
        foreach(var item in assets){
            var asset=item as Dictionary<string,object>;
            object n,state,link,length,hash;
            if(asset==null||!asset.TryGetValue("name",out n)||!name.Equals(n))continue;
            if(digest!=null||!asset.TryGetValue("state",out state)||!"uploaded".Equals(state)
                ||!asset.TryGetValue("browser_download_url",out link)||!url.Equals(link)
                ||!asset.TryGetValue("size",out length)||!(length is int)
                ||!asset.TryGetValue("digest",out hash)||!(hash is string)
                ||!Regex.IsMatch((string)hash,@"\Asha256:[0-9a-f]{64}\z"))throw new InvalidDataException();
            digest=(string)hash;
            size=(int)length;
        }
        if(size<=0||size>Limit)throw new InvalidDataException();
        byte[] zip=await download(new Uri(url)).ConfigureAwait(false);
        if(zip==null||zip.Length!=size||"sha256:"+Hash(zip)!=digest)throw new InvalidDataException();
        return zip;
    }

    static void Cleanup(string owned){
        try{File.Delete(owned);}catch(IOException){}catch(UnauthorizedAccessException){}
    }
    internal static bool Matches(string file,string version){
        var info=FileVersionInfo.GetVersionInfo(file);
        return info.ProductName=="Pura Start"&&info.ProductVersion==version&&info.FileVersion==version+".0";
    }
    static void Replace(string path,string current,string version,byte[] binary,Func<string,bool> restart){
        string staged=path+"."+Guid.NewGuid().ToString("N")+".exe";
        string backup=staged+".bak";
        // Serialize updates from copies of this window. Never overwrite another release.
        using(var guard=new FileStream(path+".updating",FileMode.CreateNew,FileAccess.Write,FileShare.None,
                                      4096,FileOptions.DeleteOnClose)){
            if(!Matches(path,current)||(File.GetAttributes(path)&FileAttributes.ReparsePoint)!=0)
                throw new InvalidDataException();
            bool written=false;
            try{
                using(var output=new FileStream(staged,FileMode.CreateNew,FileAccess.Write,FileShare.None)){
                    written=true;
                    output.Write(binary,0,binary.Length);
                    output.Flush(true);
                }
                if(!Matches(staged,version))throw new InvalidDataException();
                File.Replace(staged,path,backup);
                try{
                    using(var protect=new FileStream(path,FileMode.Open,FileAccess.Read,FileShare.Read)){
                        if(Hash(File.ReadAllBytes(path))!=Hash(binary)||!restart(path))
                            throw new IOException("Startup verification failed");
                    }
                }catch{
                    // If restoring fails, keep the backup for manual recovery.
                    try{File.Replace(backup,path,null);}
                    catch(Exception ex){throw new RestoreFailed(backup,ex);}
                    throw;
                }
                Cleanup(backup);
            }finally{if(written)Cleanup(staged);}
        }
    }
    internal sealed class RestoreFailed:IOException {
        internal RestoreFailed(string backup,Exception ex):base(backup,ex){}
    }

    // Hand off only after the new window is shown. No USB work during this launch.
    const string Prefix=@"Local\PuraStartReady-";
    internal static bool Restart(string path){
        string nonce=Guid.NewGuid().ToString("N");
        using(var ready=new EventWaitHandle(false,EventResetMode.AutoReset,Prefix+nonce))
        using(var child=Process.Start(new ProcessStartInfo(path,"--pura-updated "+nonce){
            WorkingDirectory=Path.GetDirectoryName(path),UseShellExecute=false})){
            if(child==null)return false;
            for(int i=0;i<150&&!child.HasExited;i++){
                if(ready.WaitOne(100))return !child.HasExited;
            }
            if(!child.HasExited)child.CloseMainWindow();
            return false;
        }
    }
    internal static bool SignalReady(string[] args){
        Guid nonce;
        if(args.Length!=2||args[0]!="--pura-updated"||!Guid.TryParseExact(args[1],"N",out nonce))return false;
        try{using(var ready=EventWaitHandle.OpenExisting(Prefix+nonce.ToString("N")))return ready.Set();}
        catch(WaitHandleCannotBeOpenedException){return false;}
        catch(UnauthorizedAccessException){return false;}
    }
}
