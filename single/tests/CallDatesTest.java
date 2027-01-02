package local.pura;
import java.time.*;
import java.util.*;

public final class CallDatesTest {
    static final LocalDate day=LocalDate.of(2026,12,31);
    static void check(boolean b){if(!b)throw new AssertionError();}
    static CallDates.Slot one(String text){
        List<CallDates.Slot> dates=CallDates.find(text,day);
        check(dates.size()==1);return dates.get(0);
    }
    public static void main(String[] args){
        // TEST: relative dates use the call date, not the time of transcription.
        CallDates.Slot tomorrow=one("давай встретимся завтра в пятнадцать тридцать");
        check(tomorrow.date.equals(day.plusDays(1))&&tomorrow.time.equals(LocalTime.of(15,30)));
        check(one("в понедельник в 14:10").date.equals(LocalDate.of(2027,1,4)));
        check(one("в пятницу в пять вечера").time.equals(LocalTime.of(17,0)));
        check(one("послезавтра в пять").time==null);
        check(one("в пять").time==null && one("в пять").date==null);
        check(one("пятого января в десять утра").date.equals(day.plusDays(5)));
        check(one("двадцать третьего апреля").date.equals(LocalDate.of(2027,4,23)));
        check(one("12.03.2027 в 17:05").time.equals(LocalTime.of(17,5)));
        check(one("в 19:45").date==null);
        check(one("сегодня в полдень").time.equals(LocalTime.NOON));
        check(CallDates.find("завтра в 16:00 и послезавтра в 18:00",day).size()==2);
        check(CallDates.find("31 февраля",day).isEmpty());
        check(CallDates.find("договор стоит пять тысяч",day).isEmpty());
        check(CallDates.find("отправлю в пять городов",day).isEmpty());
        System.out.println("PASS: Russian dates, spoken time, ambiguous times, leap and year boundaries");
    }
}
