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
    static boolean due(boolean enabled,long last,long now){
        return enabled&&(last<=0||last>now||now-last>=86400000L);
    }
}
