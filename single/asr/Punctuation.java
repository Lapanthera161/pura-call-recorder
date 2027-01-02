package local.pura;

import java.util.*;
import java.util.regex.*;

// FIX: presentation only. The recognizer, saved words, time offsets and date parser keep the original text.
final class Punctuation {
    private static final Pattern END=Pattern.compile("[.?!…]+(?=\\s|$)");
    private static final Pattern SPACE=Pattern.compile("\\s+");
    private static final Set<String> ASK=Set.of("где","куда","откуда","зачем","почему","сколько",
        "когда","кто","чей","чья","какой","какая","какие","какое","кому","кого","чем","во сколько");
    private static final Set<String> REPORT=Set.of("думаю","думал","думала","знаю","знаешь","знали","узнаю",
        "помню","помнишь","сказал","сказала","скажи","сказали","говорит","говорю","видишь","вижу","слышал",
        "понимаю","понял","поняла","кажется","получается","решили","спросил","спросила","напиши","уточни");
    private static final Set<String> HELLO=Set.of("привет","здравствуйте","здравствуй","алло","слушай","слушайте");
    private static final Set<String> BEFORE=Set.of("но","а","зато","чтобы","хотя","если");
    private static final Set<String> PRONOUN=Set.of("я","ты","вы","мы","он","она","они","это","все","всё","у","мне","тебе","вам","нам");
    private static final Set<String> QUERY=Set.of("можешь","можете","сможешь","сможете","слышишь","слышите","успеешь","успеете");
    private static boolean question(String[] w,int i){
        if(i>=w.length)return false;
        String a=w[i], b=w[i+1];
        if(a.equals("а") || a.equals("ну")){ a=b;b=w[i+2]; }
        if(a.equals("ты")||a.equals("вы"))return ASK.contains(b)||QUERY.contains(b)||b.equals("как");
        if(a.equals("как"))return !Set.of("только","раз","обычно","всегда","будто","и","же").contains(b);
        if(a.equals("что"))return !Set.of("бы","ж","если").contains(b);
        if(a.equals("когда") && (b.equals("я")||b.equals("мы")) && w.length>8)return false;
        return ASK.contains(a)||ASK.contains(a+" "+b)||QUERY.contains(a)||b.equals("ли")||
            (a.equals("можно")&&!b.isEmpty()) || (a.equals("у")&&w.length>3&&ASK.contains(w[i+2]));
    }
    private static void sentence(StringBuilder out,String raw,String end){
        String text=raw.trim();
        if(text.isEmpty()){out.append(end);return;}
        String[] parts=SPACE.split(text);
        int n=parts.length;
        String[] w=new String[n+3];
        Arrays.fill(w,"");
        for(int i=0;i<n;i++){
            String a=parts[i].toLowerCase(Locale.ROOT);
            w[i]=a.endsWith(",")?a.substring(0,a.length()-1):a;
        }
        int head=0;
        while(head<n && (HELLO.contains(w[head])||w[head].equals("пожалуйста")))head++;
        if(head<n && (w[head].equals("скажи")||w[head].equals("скажите")||w[head].equals("подскажи"))){
            head++;if(w[head].equals("пожалуйста"))head++;
        }
        boolean ask=question(w,head);
        if(out.length()>0)out.append(' ');
        for(int i=0;i<n;i++){
            String cur=w[i],next=w[i+1];
            if(i==0){
                out.append(Character.toUpperCase(parts[0].charAt(0))).append(parts[0],1,parts[0].length());
                continue;
            }
            String prev=w[i-1];
            boolean intro=i==1 && (HELLO.contains(prev)||prev.equals("конечно")||
                (prev.equals("да") && !cur.equals("нет") && !cur.equals("и"))||
                ((prev.equals("нет")||prev.equals("спасибо")||prev.equals("хорошо")) && PRONOUN.contains(cur)));
            boolean comma=intro || (i==2 && w[0].equals("да") && prev.equals("нет")) ||
                (BEFORE.contains(cur)&&!prev.equals("а")&&!prev.equals("и")&&!prev.equals("даже")) ||
                (cur.equals("потому")&&next.equals("что")) ||
                (REPORT.contains(prev)&&(cur.equals("что")||cur.equals("как")||ASK.contains(cur))) ||
                cur.equals("пожалуйста") || prev.equals("пожалуйста") ||
                (cur.equals("так")&&next.equals("и")&&w[0].equals("как")&&w[1].equals("только"));
            if(comma && Character.isLetterOrDigit(out.charAt(out.length()-1)))out.append(',');
            out.append(' ').append(parts[i]);
        }
        if(!end.isEmpty())out.append(end);
        else if(Character.isLetterOrDigit(out.charAt(out.length()-1)))out.append(ask?'?':'.');
    }
    static String format(String input){
        StringBuilder out=new StringBuilder(input.length()+8);
        Matcher m=END.matcher(input);
        int start=0;
        while(m.find()){
            sentence(out,input.substring(start,m.start()),m.group());
            start=m.end();
        }
        if(start<input.length())sentence(out,input.substring(start),"");
        return out.toString();
    }
}
