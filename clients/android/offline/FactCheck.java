package cn.moon.pet;
import java.util.function.Function;

final class FactCheck {
    static int count,privateReads;
    static void check(boolean yes){
        if(!yes)throw new AssertionError("memory case "+(count+1));
        count++;
    }
    public static void main(String[] args){
        FactStore normal=FactStore.NORMAL,extra=FactStore.PRIVATE;
        Moon.learn=true;Moon.privateLearn=true;
        String basic="• 喜欢雨声\n",personal="• 约定叫星星握手\n";
        Function<FactStore,String> read=store->{
            if(store==normal)return basic;
            privateReads++;
            return basic+personal;
        };
        check(FactStore.text()==normal && normal.mayWrite() && !extra.visible());
        check(FactStore.read(true,read).equals(basic)&&privateReads==0);
        Moon.adult=true;
        check(FactStore.text()==extra && extra.mayWrite() && !normal.mayWrite());
        check(FactStore.read(Intimacy.active(false,false),read).equals(basic+personal));
        check(FactStore.read(Intimacy.active(true,false),read).equals(basic));
        check(FactStore.read(Intimacy.active(false,true),read).equals(basic));
        check(privateReads==1);
        check(FactStore.message("intimate_me")==extra&&FactStore.message("intimate_her")==extra);
        check(FactStore.message("me")==normal&&FactStore.message("photoReply")==normal);
        check(extra.extract("以后就叫星星握手",false,false));
        check(!extra.extract("逐字转写",false,false));
        check(!extra.extract("这件事别记住",false,false));
        check(!extra.extract("记住下雨天",false,true));
        check(!extra.extract("剧情",true,false));
        check(!FactStore.safe("密码1234")&&FactStore.safe("喜欢雨声"));
        Moon.privateLearn=false;
        check(!extra.mayWrite() && normal.learning());
        check(FactStore.read(true,read).equals(basic+personal));
        Moon.privateLearn=true;Moon.learn=false;
        check(extra.mayWrite()&&!normal.learning());
        Moon.adult=false;
        check(!extra.mayWrite() && !extra.visible());
        check(FactStore.read(true,read).equals(basic)&&privateReads==2);
        Moon.adult=true;
        check(FactStore.read(true,read).equals(basic+personal));
        check(FactStore.read(true,s->s==normal?basic.repeat(6):personal).equals(basic.repeat(6)+personal));
        check(FactStore.GUIDE.contains("[记忆:")&&!Intimacy.PROMPT.contains("不附记忆标记"));
        if(args.length>0){
            System.out.println(FactStore.CREATE);
            System.out.println(FactStore.LOG_FILTER);
            System.out.println(FactStore.BY_ID);
            for(FactStore s:FactStore.values()){
                for(String sql:new String[]{s.insert,s.autoInsert,s.recall,s.list,s.update})System.out.println(sql);
            }
        }
        System.out.println("Layered facts PASS: "+count+" routing, recall, gating and independent learning checks");
    }
}
