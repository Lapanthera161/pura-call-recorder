package local.pura;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

// FIX: an explicit user tap only opens the private library, never starts audio.
public final class JournalTile extends TileService {
    @Override public void onClick(){
        super.onClick();
        if(isLocked())unlockAndRun(this::open);else open();
    }
    private void open(){
        Intent library=new Intent(this,Player.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(Build.VERSION.SDK_INT>=34)
            startActivityAndCollapse(PendingIntent.getActivity(this,41,library,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        else startActivityAndCollapse(library);
    }
}
