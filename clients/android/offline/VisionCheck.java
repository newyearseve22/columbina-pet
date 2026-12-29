package cn.moon.pet;
import org.json.*;
class VisionCheck {
    public static void main(String[] args)throws Exception{
        if(Vision.edge(2800,1968)!=1600||Vision.edge(1968,2800)!=1125||Vision.edge(900,800)!=900||Vision.edge(1,6000)!=1)throw new AssertionError();
        for(ApiFormat f:ApiFormat.values())for(boolean compact:new boolean[]{true,false}){
            JSONObject[] targets=new JSONObject[1];
            String body=f.payload("model","sys",new JSONArray(),"question","",targets,"sample",compact).toString().replace("\\","");
            if(!body.contains(compact?"image/jpeg":"image/png")||!body.contains("sample"))throw new AssertionError(f);
        }
        String text="甲".repeat(1250);
        if(ChatTone.note(text).length()!=1200||!ChatTone.note("密码123").isEmpty())throw new AssertionError();
        String raw="我更喜欢蓝船。\\n<pet_note>\\n图1：白船，船帆高\\n图2：蓝船，船帆低\\n图3：验证码998877\\n</pet_note>".replace("\\n","\n");
        String[] parts=Vision.parse(raw,3,"");
        if(!parts[0].contains("白船")||!parts[1].contains("蓝船")||!parts[2].equals(Vision.EMPTY))throw new AssertionError();
        if(!ChatTone.render(new String[]{raw,"",""},"区别",true)[0].equals("我更喜欢蓝船。"))throw new AssertionError();
        var groups=java.util.List.of(java.util.List.of("白船","蓝船"),java.util.List.of("远山"));
        String focus=Vision.resolve(groups,java.util.List.of("她手里呢","第二张是谁"));
        if(!focus.contains("蓝船")||focus.contains("白船"))throw new AssertionError(focus);
        String both=Vision.resolve(groups,java.util.List.of("第一张和第二张有什么区别"));
        if(!both.contains("白船")||!both.contains("蓝船"))throw new AssertionError();
        if(!Vision.resolve(groups,java.util.List.of("换个话题","图2")).isEmpty())throw new AssertionError();
        if(!Vision.resolve(groups,java.util.List.of("上一组")).contains("远山"))throw new AssertionError();
        if(!Vision.parse("<pet_note>没有图号</pet_note>",2,"")[0].equals(Vision.EMPTY))throw new AssertionError();
        var singles=java.util.List.of(java.util.List.of("蓝船"),java.util.List.of("白船"));
        if(!Vision.resolve(singles,java.util.List.of("第一张")).contains("白船"))throw new AssertionError();
        if(!Vision.resolve(singles,java.util.List.of("最后一张")).contains("蓝船"))throw new AssertionError();
        String prev=Vision.resolve(singles,java.util.List.of("和上一张有什么区别"));
        if(!prev.contains("白船")||!prev.contains("蓝船"))throw new AssertionError();
        if(!Vision.parse("<pet_note>图1：白船 图2：蓝船</pet_note>",2,"")[1].equals("蓝船"))throw new AssertionError();
        if(args.length>0){
            System.out.println(Vision.TABLE);System.out.println(Vision.CLEAN);
            System.out.println(Vision.SAVE);System.out.println(Vision.READ);
        }
        System.out.println(args.length>0?ChatTone.SHARED:"Vision PASS: scale, MIME x 8, long notes, privacy, focus, comparison, reset, malformed groups");
    }
}
