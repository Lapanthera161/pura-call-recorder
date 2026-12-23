package local.pura;

import java.io.*;
import java.util.*;
import java.security.*;

// FIX: the key is the original completed call filename. Never infer a caller from a renamed file.
final class Catalog {
    static boolean safe(String name){
        return name!=null && !name.startsWith(".") && name.length()<=255
            && name.toLowerCase(Locale.ROOT).endsWith(".m4a")
            && name.chars().noneMatch(c->c=='/'||c=='\\'||Character.isISOControl(c));
    }
    static String digest(InputStream in,long size)throws IOException{
        if(in==null || size<=0)throw new IOException();
        MessageDigest hash;
        try{hash=MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
        byte[] buf=new byte[65536];
        long read=0;
        for(int n;(n=in.read(buf))!=-1;){
            if(n<=0 || Thread.currentThread().isInterrupted() || (read+=n)>size)throw new IOException();
            hash.update(buf,0,n);
        }
        if(read!=size)throw new IOException();
        return size+":"+Base64.getEncoder().encodeToString(hash.digest());
    }
    static final class Match {
        final Map<String,String> byFile=new LinkedHashMap<>();
        int missing,restored,conflicts;
    }
    static Match match(Map<String,String> known,Map<String,String> files){
        Match result=new Match();
        Map<String,Integer> owners=new HashMap<>(),copies=new HashMap<>();
        Map<String,String> source=new HashMap<>();
        for(Map.Entry<String,String> e:known.entrySet()){
            if(Tracks.parse(e.getKey())==null)continue;
            owners.merge(e.getValue(),1,Integer::sum);
            source.put(e.getValue(),e.getKey());
        }
        for(Map.Entry<String,String> e:files.entrySet())
            if(safe(e.getKey()))copies.merge(e.getValue(),1,Integer::sum);
        Set<String> present=new HashSet<>();
        for(Map.Entry<String,String> e:files.entrySet()){
            String name=e.getKey(),hash=e.getValue();
            if(!safe(name))continue;
            if(known.containsKey(name)){
                if(!hash.equals(known.get(name))){result.conflicts++;continue;}
                result.byFile.put(name,name);
                present.add(name);
            }else if(Tracks.parse(name)!=null){
                // A second plausible caller with identical content is not a new identity.
                if(owners.containsKey(hash)||copies.get(hash)>1){result.conflicts++;continue;}
                result.byFile.put(name,name);
            }else if(owners.containsKey(hash)){
                if(owners.get(hash)!=1||copies.get(hash)!=1){result.conflicts++;continue;}
                String original=source.get(hash);
                result.byFile.put(name,original);
                present.add(original);
                result.restored++;
            }
        }
        result.missing=known.size()-present.size();
        return result;
    }
}
