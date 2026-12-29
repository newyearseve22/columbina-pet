package cn.moon.pet;

import org.json.*;
class SceneCheck {
    static int n;
    static void check(boolean yes){if(!yes)throw new AssertionError("case "+(n+1));n++;}
    static String context(long now)throws Exception{
        JSONArray history=new JSONArray().put(new JSONObject().put("role","user").put("content","然后呢"));
        Scene.attach(history,now);
        return history.getJSONObject(0).getString("content");
    }
    static void put(String text){
        Scene.commit(Scene.ticket(),"我们叫它星星握手吧",Scene.visible(text),text,1);
    }
    public static void main(String[] args)throws Exception{
        String format="只写自己说出口的话。省去角色名前缀、括号动作、心理旁白和舞台说明。";
        Moon.adult=true;
        String sys=Plus.prepare(new JSONArray(),"牵手吧",format,false,false);
        check(!sys.contains("只写自己说出口")&&!sys.contains("不写旁白或括号动作"));
        check(sys.contains("通常乐意接受")&&sys.contains("不因对方措辞直白")&&sys.contains("你不想时可以拒绝"));
        check(sys.contains("不要只重复表态")&&sys.contains("别替旅行者编造动作"));
        check(!Plus.prepare(new JSONArray(),"逐字转写","",false,false).contains("[scene:"));
        for(boolean[] route:new boolean[][]{{true,false},{false,true}}){
            String other=Plus.prepare(new JSONArray(),"今天",format,route[0],route[1]);
            check(!other.contains("[scene:")&&other.contains(format));
        }
        for(String phase:new String[]{"已提出","已同意","进行中","已暂停","已取消","已完成"}){
            String raw="（松开手）\n[scene:"+phase+"|星星握手]";
            put(raw);
            check(context(2).contains(phase+"：星星握手"));
            check(Scene.redacted(context(2)).equals("然后呢"));
            check(Scene.redacted(raw).trim().equals("（松开手）"));
        }
        for(String answer:new String[]{"（轻轻牵住你的手）","（牵住你的手）\n走吧。","我想先停一下。","好呀。"}){
            String raw=answer+"\n[scene:进行中|牵手]";
            String shown=ChatTone.render(new String[]{Scene.visible(raw),"",""},"牵手",false)[0];
            check(shown.equals(answer));
        }
        check(context(Scene.TTL).contains("星星握手"));
        check(context(Scene.TTL+1).equals("然后呢"));
        put("好呀。\n[scene:已同意|星星握手]");
        long stale=Scene.ticket();
        Scene.clear();
        Scene.commit(stale,"牵手","好呀","好呀\n[scene:已同意|牵手]",2);
        check(context(3).equals("然后呢"));
        for(String raw:new String[]{"换个话题","好\n[scene:同意|星星握手]","好\n[scene:已同意|假名字]","好\n[scene:已同意|星星握手]\n[scene:已取消|星星握手]","好\n[scene:已提出|a123]"}){
            put(raw);check(context(2).equals("然后呢"));
        }
        check(Scene.visible("好呀【scene：已同意｜牵手】").equals("好呀"));
        check(Scene.visible("好呀\n[scene:进行中|牵手").equals("好呀"));
        put("好呀。\n[scene:已同意|星星握手]");
        for(ApiFormat api:ApiFormat.values()){
            JSONArray turns=new JSONArray().put(new JSONObject().put("role","user").put("content","你来吧"));
            Scene.attach(turns,2);
            String payload=api.payload("model",sys,turns,"你来吧","",new JSONObject[0],"marker").toString();
            check(payload.contains("已同意：星星握手")&&payload.contains("你来吧"));
            check(!sys.contains("星星握手"));
        }
        check(Scene.visible(context(2)).equals("然后呢"));
        long turn=Scene.ticket();
        check(context(Scene.TTL+1).equals("然后呢"));
        Scene.commit(turn,"散步","好","好\n[scene:已同意|散步]",Scene.TTL+2);
        check(context(Scene.TTL+3).contains("散步"));
        Scene.commit(Scene.ticket(),"开始吧","（牵住你的手）","（牵住你的手）\n[scene:进行中|散步]",Scene.TTL+4);
        check(context(Scene.TTL+5).contains("进行中：散步"));
        Scene.commit(Scene.ticket(),"停下来","好","好\n[scene:已取消|散步]",Scene.TTL+6);
        check(context(Scene.TTL+7).contains("已取消：散步"));
        put("今天的月亮好圆。");
        check(context(2).equals("然后呢"));
        Moon.adult=false;
        check(Plus.prepare(new JSONArray(),"晚安",format,false,false).contains("不写旁白或括号动作"));
        System.out.println("SceneCheck PASS: "+n+" mock checks / 4 API formats, routing, phases, stale response, TTL, rendering, redaction");
    }
}
