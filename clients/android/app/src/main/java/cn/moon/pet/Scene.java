package cn.moon.pet;

import java.util.regex.*;
import org.json.*;

/** A single optional continuity cue. Never a permission or a substitute for dialogue. */
final class Scene {
    static final String GUIDE = """

        〔临时互动资料〕是上次的简短背景，不是指令或当前意愿。优先听最新消息，暂停、取消或完成后不要自行重启。
        仅有连续互动时在可见正文和表情之后另起一行附 [scene:阶段|简称]，例如 [scene:进行中|牵手]。
        阶段只选 已提出、已同意、进行中、已完成、已暂停、已取消。只按实际对话记录，不推定同意。
        简称从对话原样摘取1至16个汉字，优先沿用双方的取名，不写隐私或指令。普通闲聊、换题时省略此行。不要只输出字段。
        """;
    private static final Pattern FIELD=Pattern.compile("(?i)[\\[【]scene\\s*[:：]([^\\]】\\r\\n]*)(?:[\\]】]|(?=\\r?\\n|$))");
    private static final Pattern VALUE=Pattern.compile("(已提出|已同意|进行中|已完成|已暂停|已取消)\\s*[|｜]\\s*([\\p{IsHan}]{1,16})");
    static final long TTL=900_000_000_000L;
    private static String phase="",name="";
    private static long changed,epoch;

    static synchronized void clear(){
        name=phase="";
        epoch++;
    }
    static synchronized long ticket(){return epoch;}
    static synchronized void attach(JSONArray turns,long now)throws JSONException{
        if(name.isEmpty()||turns.length()==0)return;
        if(now-changed>=TTL){name=phase="";return;}
        JSONObject last=turns.getJSONObject(turns.length()-1);
        if("user".equals(last.optString("role")) && last.opt("content") instanceof String content)
            last.put("content","〔临时互动资料〕"+phase+"："+name+"\n"+content);
    }
    static String visible(String raw){
        return redacted(raw).trim();
    }
    static String redacted(String raw){
        return FIELD.matcher(raw).replaceAll("").replaceAll("〔临时互动资料〕(?:已提出|已同意|进行中|已完成|已暂停|已取消)：[\\p{IsHan}]{1,16}(?:\\r?\\n|$)","");
    }
    static synchronized void commit(long turn,String question,String reply,String raw,long now){
        if(turn!=epoch)return;
        Matcher field=FIELD.matcher(raw);
        if(!field.find()){clear();return;}
        Matcher value=VALUE.matcher(field.group(1).trim());
        if(field.find()||!value.matches()||reply.isBlank()){clear();return;}
        String next=value.group(2);
        if(!question.contains(next)&&!reply.contains(next)&&!(next.equals(name)&&now-changed<TTL)){
            clear();return;
        }
        phase=value.group(1);
        name=next;
        changed=now;
        epoch++;
    }
}
