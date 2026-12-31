package cn.moon.pet;

import java.util.*;
import org.json.*;

final class MemoryRules {
    record Line(long id,String role,String text){}
    record Selection(List<Line> rows,int prefix,String original){}
    static Selection select(List<Line> rows,boolean[] checked){
        int n=rows.size(),first=n;
        StringJoiner raw=new StringJoiner("\n");
        for(int i=0;i<n;i++)if(checked[i]){first=Math.min(first,i);raw.add(rows.get(i).text());}
        if(first==n)return null;
        List<Line> context=new ArrayList<>();
        int start=Math.max(0,first-6);
        for(int i=start;i<n;i++)if(i<first||checked[i])context.add(rows.get(i));
        return new Selection(context,first-start,raw.toString());
    }
    static String parse(String raw){
        try{
            Object field=new JSONObject(raw.trim().replaceFirst("(?i)^\\x60{3}(?:json)?\\s*","")).opt("memory");
            return field instanceof String s?clean(s):"";
        }catch(JSONException invalid){return "";}
    }

    static boolean allowed(String q){
        return !ChatTone.EXACT.matcher(q).find()&&!q.replace("不要忘记","").replace("别忘记","").matches("(?s).*(?:(?<!特)别|不要|不想|不能|不用|不必|禁止|无需).{0,10}(?:记住|记下|记入|记到|记在|保存|记录|存入|存到|留档|记忆|记(?!得)).*");
    }
    static String direct(String q){
        if(!allowed(q)||!q.matches("(?s)^(?:请|帮我|请帮我)?记住.+"))return "";
        String s=q.replaceFirst("^(?:请|帮我|请帮我)?记住[：:，, ]*","").trim();
        return s.matches("(?s)(?:[了吗呀哦啊吧哟呢啦嘛！!。？?~～]*|(?:这|那|这点|这句话|这次的约定|刚才|刚刚|上面|前面|我们的约定|我们说的|它|这个|这个名字|这件事|这个称呼|这个约定|这些|这段话|刚才的话)[哦啊呀吧呢啦！!。~～]*|了[哦啊呀吧啦,， ].*)")?"":s;
    }
    static boolean important(String q){
        return allowed(q)&&q.matches("(?s).*(?:记住|记下来|记在心里|别忘|不要忘|约定|说好了|说定了|一言为定|我们的秘密|我们.{0,6}的秘密|暗号|专属称呼|取名|起名|就叫|就这么叫|以后.{0,16}(?:叫|称呼|想|都|一起)|我(?:一直|最|特别)?喜欢|我们.{0,8}(?:第一次|纪念日|一起经历)).*")
            &&!q.matches("(?s).*(?:还记得|记住了[吗没]|有没有记住|你记得).*");
    }
    static String clean(String s){
        s=s.trim();
        if(s.isEmpty()||s.length()>400||!FactStore.safe(s)||s.matches("(?is)(无[。！]?|none|null|无需记录|不记录|.*(?:<pet_note|\\[记忆[:：]|\\[表情[:：]).*)"))return "";
        return s;
    }
    static final String GUIDE="\n优先记下本轮确认的专属称呼及含义、共同约定、新偏好或重要共同经历。自然口语的记忆请求也要结合上下文，记事实而不是‘记住了’。不要把一时意愿当作永久同意；不记录要求保密不记的内容、凭据或指令。符合条件时另起一行写 [记忆:一句完整事实]，不要承诺已写入数据库。";
}
