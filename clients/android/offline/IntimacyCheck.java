package cn.moon.pet;
import org.json.*;
class IntimacyCheck {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static String prompt(boolean image,boolean auto)throws Exception{
        return Plus.prepare(new JSONArray(),"晚安","人设",image,auto);
    }
    public static void main(String[] args)throws Exception{
        String normal=prompt(false,false);
        check(!Intimacy.enabled()&&!normal.contains(Intimacy.PROMPT));
        Moon.adult=true;
        check(prompt(false,false).endsWith(Intimacy.PROMPT+Scene.GUIDE));
        check(!prompt(true,false).contains(Intimacy.PROMPT));
        check(!prompt(false,true).contains(Intimacy.PROMPT));
        check(Intimacy.kind("me",true).equals("intimate_me"));
        check(Intimacy.kind("her",false).equals("her"));
        check(Intimacy.PROMPT.contains("旅行者")&&Intimacy.PROMPT.contains("成年人")&&Intimacy.PROMPT.contains("拒绝"));
        Plus.prepare(new JSONArray(),"搜索 测试","人设",false,false);
        String[] r={"测试","",""};Plus.finish(r);check(r[0].equals("测试"));
        String intimacy=Plus.prepare(new JSONArray(),"（牵住她的手）","人设",false,false);
        check(intimacy.contains("非露骨")&&intimacy.contains("全角括号")&&intimacy.contains("只答应真正愿意的部分"));
        check(intimacy.contains("发起亲近")&&intimacy.contains("话题变了")&&intimacy.contains("不写旁白"));
        check(intimacy.contains("通常乐意接受")&&intimacy.contains("自然答应"));
        check(intimacy.contains("粗暴、强迫或伤害性的要求，明确拒绝")&&intimacy.contains("撤回时就停下"));
        check(intimacy.contains("保留你自然的停顿和主见")&&intimacy.contains("不确定时再"));
        check(!Intimacy.hint("嗯……好呀").isEmpty());
        check(!Intimacy.hint("唔，真的？").isEmpty());
        check(Intimacy.hint("我想去。").isEmpty());
        check(Intimacy.varyLead("唔……先听这首歌。","嗯……好呀",false).equals("先听这首歌。"));
        check(Intimacy.varyLead("嗯...唔……再等一会儿。","唔，行",false).equals("再等一会儿。"));
        check(Intimacy.varyLead("嗯……再等等。","晚安",false).equals("嗯……再等等。"));
        check(Intimacy.varyLead("嗯……再等等。","唔……好呀",true).equals("嗯……再等等。"));
        for(String v:new String[]{"嗯……","唔……好。","嗯，好的。","“唔……再等等。”","我想……再等等。","唔……？"})
            check(v.equals(Intimacy.varyLead(v,"嗯……好呀",false)));
        Moon.adult=false;
        check(normal.equals(prompt(false,false)));
        if(args.length>0)System.out.println(Intimacy.HISTORY);
        System.out.println("14 intimacy + 13 opening checks passed");
    }
}
