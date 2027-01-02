package local.pura;

// FIX: only accept stable version tags. Never follow a link supplied by the release body.
final class ReleasePolicy {
    static boolean tag(String s){
        return s!=null&&s.matches("v(?:0|[1-9][0-9]{0,5})(?:\\.(?:0|[1-9][0-9]{0,5})){2}");
    }
    static boolean newer(String remote,String local){
        if(!tag(remote)||!tag("v"+local))return false;
        String[] x=remote.substring(1).split("\\."),y=local.split("\\.");
        for(int i=0;i<3;i++){
            int diff=Integer.parseInt(x[i])-Integer.parseInt(y[i]);
            if(diff!=0)return diff>0;
        }
        return false;
    }
    // FIX: old daily preference maps to notifications only. Manual remains the default.
    static int mode(int value,boolean daily){
        return value==-1?(daily?1:0):value==1||value==2?value:0;
    }
    static boolean auto(int mode,boolean metered){return mode==2&&!metered;}
    static boolean asset(String tag,String name,long size,String hash){
        return tag(tag)&&("Pura-"+tag.substring(1)+".apk").equals(name)&&size>0&&size<=600L*1024*1024&&
            hash!=null&&hash.matches("sha256:[a-f0-9]{64}");
    }
    static boolean redirect(String value){
        try{
            java.net.URI u=new java.net.URI(value);
            return "https".equals(u.getScheme()) && (u.getPort()==-1||u.getPort()==443) &&
                u.getUserInfo()==null && u.getFragment()==null &&
                ("release-assets.githubusercontent.com".equals(u.getHost()) || "objects.githubusercontent.com".equals(u.getHost()));
        }catch(Exception invalid){return false;}
    }
    static boolean due(boolean enabled,long last,long now){
        return enabled&&(last<=0||last>now||now-last>=86400000L);
    }
}
