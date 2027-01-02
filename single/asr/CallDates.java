package local.pura;
import java.time.*;
import java.util.*;
import java.util.regex.*;

// FIX: a time mention is a suggestion only. Ambiguous values stay unset until reviewed.
final class CallDates {
    static final class Slot {
        final LocalDate date;
        final LocalTime time;
        final String phrase;
        Slot(LocalDate d,LocalTime t,String p){date=d;time=t;phrase=p;}
    }
    private static final String months="января февраля марта апреля мая июня июля августа сентября октября ноября декабря";
    private static final String days="понедельник вторник среду четверг пятницу субботу воскресенье";
    private static final String ordinal="первого второго третьего четвертого пятого шестого седьмого восьмого девятого десятого одиннадцатого двенадцатого тринадцатого четырнадцатого пятнадцатого шестнадцатого семнадцатого восемнадцатого девятнадцатого двадцатого";
    private static final String numbers="ноль один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать восемнадцать девятнадцать двадцать";
    private static String or(String s){return s.replace(' ','|');}
    private static int index(String list,String word){return Arrays.asList(list.split(" ")).indexOf(word);}
    private static final Pattern datePattern=Pattern.compile("\\b(сегодня|завтра|послезавтра|"+or(days)+
        "|\\d{1,2}\\.\\d{1,2}(?:\\.\\d{4})?|(?:\\d{1,2}|(?:(?:двадцать|тридцать) )?(?:"+or(ordinal)+"|тридцатого)) (?:"+or(months)+"))\\b");
    private static final String hour="(?:двадцать (?:один|два|три)|"+or(numbers)+"|час|\\d{1,2})";
    private static final Pattern timePattern=Pattern.compile("\\b(?:(\\d{1,2}):([0-5]\\d)|(?:в|к|на) (?!\\d{1,2}:)(полдень|полночь|"+
        hour+")(?: часов| часа)?(?: (пятнадцать|тридцать|сорок пять|[0-5]\\d))?(?: (утра|вечера|ночи|дня))?)\\b");
    private static LocalDate date(String phrase,LocalDate base){
        if(phrase.equals("сегодня"))return base;
        if(phrase.equals("завтра"))return base.plusDays(1);
        if(phrase.equals("послезавтра"))return base.plusDays(2);
        int week=index(days,phrase);
        if(week>=0)return base.plusDays((week+8-base.getDayOfWeek().getValue())%7);
        String[] parts=phrase.split("[ .]");
        try{
            int y=base.getYear(),m,d;
            boolean implicit=true;
            if(phrase.contains(".")){
                d=Integer.parseInt(parts[0]);m=Integer.parseInt(parts[1]);
                if(parts.length==3){y=Integer.parseInt(parts[2]);implicit=false;}
            }else{
                m=index(months,parts[parts.length-1])+1;
                String unit=parts[parts.length-2];
                d=unit.matches("\\d+")?Integer.parseInt(unit):unit.equals("тридцатого")?30:index(ordinal,unit)+1;
                if(parts.length==3){
                    if(d>9)return null;
                    d+=parts[0].equals("двадцать")?20:30;
                }
            }
            if(implicit && (m<base.getMonthValue() || m==base.getMonthValue() && d<base.getDayOfMonth()))y++;
            return LocalDate.of(y,m,d);
        }catch(DateTimeException|NumberFormatException invalid){return null;}
    }
    private static LocalTime time(Matcher m){
        String h=m.group(3);
        if(h==null){
            int n=Integer.parseInt(m.group(1));
            return n<24?LocalTime.of(n,Integer.parseInt(m.group(2))):null;
        }
        if(h.equals("полдень"))return LocalTime.NOON;
        if(h.equals("полночь"))return LocalTime.MIDNIGHT;
        int n=h.matches("\\d+")?Integer.parseInt(h):h.equals("час")?1:
            h.startsWith("двадцать ")?20+index(numbers,h.split(" ")[1]):index(numbers,h);
        String min=m.group(4),period=m.group(5);
        if(n<0||n>23||n>=1&&n<=12&&period==null)return null;
        if(period!=null){
            if(n>12)return null;
            if(period.equals("вечера")||period.equals("дня"))n=n%12+12;
            else if(n==12)n=0;
        }
        int minutes=min==null?0:min.matches("\\d+")?Integer.parseInt(min):min.equals("сорок пять")?45:min.equals("тридцать")?30:15;
        return LocalTime.of(n,minutes);
    }
    static List<Slot> find(String raw,LocalDate base){
        String text=raw.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[,…!?]+"," ").replaceAll("\\s+"," ").trim();
        Matcher dm=datePattern.matcher(text);
        List<Slot> result=new ArrayList<>();
        int start=0;
        LocalDate current=null;
        while(true){
            boolean more=dm.find();
            int end=more?dm.start():text.length();
            String piece=text.substring(start,end).trim();
            Matcher tm=timePattern.matcher(piece);
            boolean any=false;
            while(tm.find()){
                String rest=piece.substring(tm.end()).trim();
                if(tm.group(3)!=null && tm.group(4)==null && tm.group(5)==null &&
                    rest.matches("^(?:тысяч[а-я]*|рубл[а-я]*|минут[а-я]*|раз[а-я]*|город[а-я]*|дней|метр[а-я]*|человек[а-я]*|часов работы)\\b.*"))continue;
                result.add(new Slot(current,time(tm),tm.group()));any=true;
            }
            if(current!=null&&!any)result.add(new Slot(current,null,""));
            if(!more)break;
            current=date(dm.group(),base);start=dm.end();
        }
        return result;
    }
}
