package local.pura;

import android.app.Activity;
import android.content.res.Configuration;

// FIX: resolve per activity. Keeping this static across configuration changes breaks night mode.
final class PuraColors {
    private final Activity host;
    final int paper,card,ink,sub,accent,soft,action,onAction,danger,outline,track,press,divider;
    PuraColors(Activity a){
        host=a;
        paper=color("paper");card=color("card");ink=color("ink");sub=color("sub");
        accent=color("accent");soft=color("soft");action=color("action");
        onAction=color("on_action");danger=color("danger");outline=color("outline");track=color("track");
        boolean dark=(a.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        press=dark?0x24ffffff:0x13000000;divider=dark?0x2bffffff:0x19000000;
        // FIX: status and navigation icons come from PuraTheme before content inflation.
    }
    private int color(String name){
        return host.getColor(host.getResources().getIdentifier(name,"color",host.getPackageName()));
    }
}
