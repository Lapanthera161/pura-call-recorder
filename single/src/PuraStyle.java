package local.pura;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

// FIX: shared visual treatment for the two entry screens. No permission or call logic.
final class PuraStyle {
    final PuraColors c;
    private final Activity a;
    PuraStyle(Activity activity){a=activity;c=new PuraColors(a);}
    int dp(int d){return Math.round(d*a.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    Drawable icon(String name){
        Drawable image=a.getDrawable(a.getResources().getIdentifier("pura_"+name,"drawable",a.getPackageName())).mutate();
        image.setTint("next".equals(name)?c.outline:c.ink);return image;
    }
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    TextView text(LinearLayout p,String label,int size,int color){
        TextView t=new TextView(a);t.setText(label);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);p.addView(t,-1,-2);return t;
    }
    TextView note(LinearLayout p,String label){
        TextView t=text(p,label,14,c.sub);t.setPadding(dp(15),dp(8),dp(12),dp(5));return t;
    }
    LinearLayout card(LinearLayout p){
        LinearLayout l=box(false);l.setBackground(shape(c.card,20));
        l.setPadding(dp(16),dp(2),dp(16),dp(2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);p.addView(l,lp);
        return l;
    }
    void divider(LinearLayout p,int start){
        View line=new View(a);line.setBackgroundColor(c.divider);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(1)/2));
        lp.setMarginStart(dp(start));p.addView(line,lp);
    }
    void press(View row){
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(c.press),null,shape(Color.WHITE,12)));
    }
    ImageView image(LinearLayout p,String icon,int size){
        ImageView i=new ImageView(a);i.setImageDrawable(icon(icon));p.addView(i,dp(size),dp(size));return i;
    }
    TextView action(LinearLayout p,String name,String icon,View.OnClickListener click){
        TextView row=text(p,name,17,c.ink);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(56));row.setPadding(0,dp(10),0,dp(10));row.setCompoundDrawablePadding(dp(12));
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon==null?null:icon(icon),null,icon("next"),null);
        press(row);row.setOnClickListener(click);return row;
    }
    Button pill(LinearLayout p,String label,View.OnClickListener click){
        Button b=new Button(a);b.setText(label);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(c.onAction);
        b.setMinHeight(dp(48));b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),shape(c.action,28),null));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(6),dp(10),dp(6),dp(6));p.addView(b,lp);return b;
    }
    LinearLayout header(LinearLayout p,String label,boolean back){
        LinearLayout h=box(true);h.setMinimumHeight(dp(58));p.addView(h,-1,-2);
        if(back){
            ImageButton b=new ImageButton(a);b.setImageDrawable(icon("previous"));b.setContentDescription(UiText.t("Назад"));
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(c.divider),shape(c.card,24),null));
            b.setOnClickListener(v->a.finish());h.addView(b,dp(44),dp(44));
        }
        TextView t=text(h,label,back?22:27,c.ink);t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(back?12:2),dp(7),dp(5),dp(7));t.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        return h;
    }
}
