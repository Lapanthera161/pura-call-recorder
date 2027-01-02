package local.pura;

import java.util.*;
import static local.pura.SpeechRules.*;

// FIX: extractive notes point back to original turns. Never create or complete a promise.
final class CallNotes {
    final List<Line> main=new ArrayList<>(),agreed=new ArrayList<>();
    private static String normalize(Line l){
        return l.text.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\d]+"," ").trim();
    }
    private static boolean proposal(String s){
        return s.matches(".*\\b(давай|давайте|предлагаю|встретимся|приеду|заеду|привезу|заберу|позвоню|пришлю|отправлю|сделаю|перезвоню|встречаемся|жду)\\b.*")
            && !s.matches(".*\\b(не|нет|может|вряд|передумал|отмена|отменяем|если)\\b.*");
    }
    CallNotes(List<Line> lines){
        Set<String> seen=new HashSet<>();
        Map<Line,Integer> weight=new LinkedHashMap<>();
        for(int i=0;i<lines.size();i++){
            Line l=lines.get(i);
            String s=normalize(l);
            boolean plan=proposal(s);
            if(plan && l.id>=0 && i+1<lines.size()){
                Line answer=lines.get(i+1);
                if(answer.id>=0 && answer.id!=l.id && answer.time>=l.last && answer.time-l.last<=12 &&
                    normalize(answer).matches("(?:да |ну |все )?(договорились|решено|подтверждаю|согласен|согласна|так и сделаем)(?: спасибо| хорошо)?"))
                    agreed.add(l);
            }
            if(s.isEmpty()||!seen.add(s))continue;
            String content=s.replaceAll("\\b(привет|алло|слушай|слышно|угу|ага|хорошо|ладно|да|нет|пока|спасибо|давай|ну|я|вот|это|и|а|э|как|тебя|ты|тут|так|все|здравствуй|здравствуйте|звоню|договорились)\\b"," ").trim();
            if(content.length()<4)continue;
            int value=Math.min(11,content.split("\\s+").length);
            if(plan)value+=6;
            if(s.matches(".*\\b(сегодня|завтра|послезавтра|надо|нужно|важно|встреча|срок|обязательно|пожалуйста|жду)\\b.*"))value+=5;
            if(l.id<0)value-=2;
            weight.put(l,value);
        }
        List<Line> ranked=new ArrayList<>(weight.keySet());
        ranked.sort((a,b)->Integer.compare(weight.get(b),weight.get(a)));
        int limit=Math.min(3,Math.max(1,(lines.size()+1)/2));
        int chars=0;
        for(Line l:ranked){
            if(main.size()==limit || chars>320)break;
            main.add(l);chars+=l.text.length();
        }
        main.sort(Comparator.comparingDouble(a->a.time));
    }
}
