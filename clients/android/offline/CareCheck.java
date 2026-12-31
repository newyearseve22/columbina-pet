package cn.moon.pet;
import java.time.LocalDateTime;
import static cn.moon.pet.Care.*;
public class CareCheck {
    static int count;
    static void ok(boolean value){if(!value)throw new AssertionError(count+1);count++;}
    public static void main(String[] args){
        for(String s:TIMES){
            LocalDateTime t=LocalDateTime.parse("2026-12-29T"+s);
            ok(s.equals(daily(t,k->false)));
            ok(s.equals(daily(t.plusMinutes(9),k->false)));
            ok(daily(t,k->k.equals(s))==null);
            ok(daily(t.plusMinutes(10),k->false)==null);
            ok(daily(t.minusMinutes(1),k->false)==null);
            ok(!prompt(s).equals(prompt(IDLE)));
        }
        for(int h=0;h<24;h++){
            String s=daily(LocalDateTime.of(2026,12,29,h,30),k->false);
            ok(("water"+h).equals(s)==(h>=9&&h<=19&&h%2==1));
        }
        ok(!quiet(20*MIN,17*MIN+1,0,false));
        ok(quiet(20*MIN,17*MIN,10*MIN,false));
        ok(!quiet(20*MIN,17*MIN,10*MIN+1,false));
        ok(!quiet(20*MIN,0,0,true));
        ok(current(22*MIN,20*MIN,1,1));
        ok(!current(22*MIN+1,20*MIN,1,1));
        ok(!current(21*MIN,20*MIN,2,1));
        ok(!current(19*MIN,20*MIN,1,1));
        ok(!idle(7,120*MIN,120,false));
        ok(!idle(23,120*MIN,120,false));
        ok(idle(8,120*MIN,120,false));
        ok(!idle(8,120*MIN-1,120,false));
        ok(!idle(8,120*MIN,120,true));
        ok(idle(22,1440*MIN,9999,false));
        ok(!idle(22,9*MIN,1,false));
        ok(prompt(IDLE).contains("不索要回复"));
        System.out.println("CareCheck PASS: "+count);
    }
}
