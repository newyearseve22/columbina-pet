package cn.moon.pet;

import java.time.LocalDateTime;
import java.util.function.Predicate;

/** A scheduled cue is not a user message. No chat text is stored here. */
final class Care {
    static final long MIN=60000L;
    static final String IDLE="idle";
    static final String[] TIMES={"08:00","12:00","18:30","22:30","23:30"};
    static int minute(LocalDateTime t){return t.getHour()*60+t.getMinute();}
    static boolean window(int now,int at){return now>=at&&now<at+10;}
    static String daily(LocalDateTime t,Predicate<String> sent){
        int now=minute(t);
        for(String slot:TIMES){
            if(window(now,java.time.LocalTime.parse(slot).toSecondOfDay()/60)&&!sent.test(slot))return slot;
        }
        int h=t.getHour();
        if(h>=9&&h<21&&h%2==1&&window(t.getMinute(),30)&&!sent.test("water"+h))return "water"+h;
        return null;
    }
    static boolean quiet(long now,long last,long previous,boolean blocked){
        return !blocked&&now-last>=3*MIN&&(previous<=0||now-previous>=10*MIN);
    }
    static boolean current(long now,long started,long last,long initial){
        return last==initial&&now>=started&&now-started<=2*MIN;
    }
    static boolean idle(int hour,long elapsed,long interval,boolean waiting){
        return !waiting&&hour>=8&&hour<23&&elapsed>=Math.max(10,Math.min(1440,interval))*MIN;
    }
    static String cue(String slot){
        return switch(slot){
            case "08:00" -> "和对方道早安，像刚醒时想起他，不猜他是否起床。";
            case "12:00" -> "用午饭的小念头邀请对方歇一会儿吃午饭。";
            case "18:30" -> "聊一点晚饭的期待，顺带关心对方有没有好好吃饭。";
            case "22:30" -> "夜深了，自然地收个尾，道声晚安，不突然赶对方走。";
            case "23:30" -> "借自己的困意轻轻邀对方一起歇眼或休息，不命令放下手机。";
            case IDLE -> "隔了一阵想起对方。若有合适的普通话题就轻轻接上，否则分享一个符合你性格的小发现或念头。不要说等了多久，不质问去向，不索要回复。";
            default -> "从自己想喝水的小念头出发，顺便邀对方一起喝几口。";
        };
    }
    static String prompt(String slot){
        return "\n这是你主动发起的私聊，对方没有新消息。"+cue(slot)
            +"根据最近普通聊天的语气和心情，只写一两句自然的角色台词。对方疲惫时少问问题；没有依据不要编造经历或猜测对方正在做什么。"
            +"不复读旧问候、不回答历史里的旧请求，不提定时、间隔、系统或内部事件，不泄露隐私，不附标记。";
    }
}
