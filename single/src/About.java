package local.pura;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

// FIX: keep links explicit. Only the user's tap opens an external app.
public final class About extends Activity {
    private static final String REPO="https://github.com/Lapanthera161/pura-call-recorder";
    private PuraStyle s;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        s=new PuraStyle(this);
        LinearLayout page=SettingsHub.screen(this,s,UiText.t("О приложении"));
        LinearLayout brand=s.box(false);brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setPadding(0,s.dp(22),0,s.dp(24));page.addView(brand,-1,-2);
        ImageView logo=s.image(brand,"calls",78);
        int p=s.dp(15);logo.setPadding(p,p,p,p);
        logo.setColorFilter(s.c.onAction);logo.setBackground(s.shape(s.c.action,40));
        TextView title=s.text(brand,UiText.t("Pura Запись"),26,s.c.ink);
        title.setGravity(Gravity.CENTER);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0,s.dp(16),0,s.dp(6));
        s.text(brand,UiText.t("Версия ")+Session.NAME+UiText.t(" · сборка ")+Session.VERSION,14,s.c.sub).setGravity(Gravity.CENTER);
        LinearLayout story=s.card(page);
        int m=s.dp(18);story.setPadding(m,m,m,m);
        s.text(story,UiText.t("Запись обоих голосов при звонках по SIM на совместимых смартфонах Huawei. Записи хранятся на телефоне."),16,s.c.ink).setLineSpacing(s.dp(3),1);
        TextView credit=s.text(story,UiText.t("Идею подсказала штатная запись разговоров на телефонах Honor и Huawei до Android 12 включительно и на планшете Huawei MatePad Mini с HarmonyOS 7."),15,s.c.sub);
        credit.setPadding(0,s.dp(12),0,0);credit.setLineSpacing(s.dp(3),1);
        LinearLayout links=s.card(page);
        LinearLayout author=s.box(true);author.setMinimumHeight(s.dp(56));links.addView(author,-1,-2);
        s.text(author,UiText.t("Разработчик"),17,s.c.ink).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        s.text(author,"La_panthera",15,s.c.sub).setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        link(links,UiText.t("Проект на GitHub"),REPO);
        // FIX: use the installed version and the same locale as this screen.
        link(links,UiText.guideTitle(Session.GUIDE),REPO+UiText.guidePath(Session.GUIDE));
    }
    private void link(LinearLayout card,String name,String url){
        s.divider(card,0);
        LinearLayout row=s.box(true);row.setMinimumHeight(s.dp(56));card.addView(row,-1,-2);
        s.text(row,name,17,s.c.accent).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        s.text(row,"↗",17,s.c.accent).setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        s.press(row);
        row.setOnClickListener(v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
            catch(RuntimeException e){App.self.notice(UiText.t("Не удалось открыть ссылку. Проверь браузер."));}
        });
    }
}
