package cn.moon.pet;

import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import static cn.moon.pet.Moon.*;

// Only fixed writing cues and local phrases are kept here, never user input or model output.
final class Conversation {
    private static final Map<List<String>,Deque<String>> pools=new HashMap<>();
    static synchronized String vary(String... choices){
        List<String> key=Arrays.asList(choices);
        Deque<String> queue=pools.computeIfAbsent(key,k->new ArrayDeque<>());
        if(queue.isEmpty()){
            List<String> cycle=new ArrayList<>(key);
            Collections.shuffle(cycle,rand);
            queue.addAll(cycle);
        }
        String next=queue.removeFirst();
        if(queue.isEmpty()&&key.size()>1){
            List<String> cycle=new ArrayList<>(key);
            Collections.shuffle(cycle,rand);
            if(next.equals(cycle.get(0)))Collections.swap(cycle,0,1+rand.nextInt(cycle.size()-1));
            queue.addAll(cycle);
        }
        return next;
    }

    static String direction(boolean auto,boolean image){
        if(image)return Profile.line("direction1");
        if(auto)return Profile.line("direction2");
        return Profile.line("direction3");
    }

    static String welcome(){
        return Profile.line("welcome1");
    }
    static String thinking(){
        return Profile.line("thinking1");
    }
    static String localCare(String slot){
        return switch(slot){
            case "08:00" -> vary("早呀。今天第一声早安，想留给你。","我醒啦。梦里的事情，差一点就记得了。早安呀。");
            case "12:00" -> vary("肚子先替我说话了……一起吃午饭吧？","今天的午饭，我想挑最香的那一口先吃。你呢？");
            case "18:30" -> vary("想和你一起吃晚饭。我会给你留个位置的。","晚饭时间到了呀。我有点好奇，你最想先尝哪一道？");
            case "22:30" -> vary("今晚的晚安，想贴近一点说给你听。","我有点困了……今天的故事，留一点给明天吧。");
            case "23:30" -> vary("我的眼睛想先睡一小会儿了。你要不要也闭一会儿？","唔……再陪我一小会儿，就一起休息吧。");
            case Care.IDLE -> vary("刚刚哼了一小段曲子，忽然想让你听听。","我有个小问题。两个人一起发呆，算不算也在一起玩呀？","没有什么要紧的事。只是忽然想叫你一声。");
            default -> vary("我想去喝点水。要不要也给你留一杯？","刚哼了几句就有点渴了……陪我喝口水吧？");
        };
    }
    static String custom(String task){
        return Profile.line("custom1")+task;
    }
    static String facts(String question){
        LocalDateTime now=LocalDateTime.now();
        List<String> values=new ArrayList<>();
        if(question.matches("(?s).*(几号|几月|日期|哪天).*"))values.add(now.format(DateTimeFormatter.ofPattern("M月d日")));
        if(question.matches("(?s).*(星期几|周几).*"))values.add(now.format(DateTimeFormatter.ofPattern("EEEE",Locale.CHINA)));
        if(question.matches("(?s).*(几点|现在时间|现在的时间).*"))values.add(now.format(DateTimeFormatter.ofPattern("HH:mm")));
        if(question.matches("(?s).*(电量|充电).*")){
            String power=battery();
            values.add(power.isEmpty()?"暂时看不到电量":"电量 "+power);
        }
        if(question.matches("(?s).*(天气|气温|会下雨吗).*")){
            String w=weather();
            values.add(w.isEmpty()?Profile.line("facts1"):w);
        }
        return String.join("，",values);
    }
}
