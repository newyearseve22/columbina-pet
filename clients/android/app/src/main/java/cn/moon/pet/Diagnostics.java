package cn.moon.pet;

import static cn.moon.pet.Moon.*;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

final class Diagnostics {
    final JSONObject data=new JSONObject();
    final JSONArray attempts=new JSONArray();
    final long started=SystemClock.elapsedRealtime();
    final boolean enabled=flag("diagnostics");
    // Per-turn control only. Never retain the selected story cards or their identifiers.
    boolean storyUsed,privateImage;
    static boolean exporting;
    static void init(){
        ApiErrors.init();
        if(!prefs.contains("diagnostics"))put("diagnostics","1");
        db.execSQL("CREATE TABLE IF NOT EXISTS diagnostics(reply INTEGER PRIMARY KEY, detail TEXT NOT NULL)");
        db.execSQL("CREATE TRIGGER IF NOT EXISTS remove_trace AFTER DELETE ON entries WHEN old.kind!='fact' BEGIN DELETE FROM diagnostics WHERE reply=old.id; END");
    }
    Diagnostics(String source){
        if(!enabled)return;
        field("来源",source);field("开始时间",OffsetDateTime.now().toString());
    }
    void field(String key,Object value){
        if(enabled)try{data.put(key,value);}catch(JSONException ignored){}
    }
    static String redact(String s,String key){
        if(s.contains("〔临时互动资料〕")||s.toLowerCase(Locale.ROOT).contains("scene"))
            s=Scene.redacted(s);
        if(persona!=null&&!persona.trim().isEmpty()){
            s=s.replace(persona.trim(),"[配置已隐藏]");
            String quoted=JSONObject.quote(persona.trim());
            s=s.replace(quoted.substring(1,quoted.length()-1),"[配置已隐藏]");
        }
        if(!key.isEmpty())s=s.replace(key,"[密钥已隐藏]");
        return s.replace("[角色卡已隐藏]","[配置已隐藏]").replaceAll("(?i)bearer\\s+[\\w.~/+=-]+","Bearer [已隐藏]")
            .replaceAll("(?i)(?:sk-|AIza)[A-Za-z0-9_-]{12,}","[密钥已隐藏]")
            .replaceAll("(?i)data:image/[^;,]+;base64,[a-z0-9+/=]+","[图片已省略]")
            .replaceAll("(?i)(?:iVBORw0KGgo|/9j/)[A-Za-z0-9+/=]{80,}","[图片已省略]");
    }
    // Sanitize structured content before serializing. Never expand the wire image placeholders.
    static Object clean(Object value,String key)throws JSONException{
        return clean(value,key,"");
    }
    static Object clean(Object value,String key,String oldCard)throws JSONException{
        if(value instanceof JSONObject obj){
            if("system".equals(obj.optString("role"))||"developer".equals(obj.optString("role")))
                return new JSONObject().put("role",obj.optString("role")).put("content","[系统提示已隐藏]");
            JSONObject safe=new JSONObject();
            for(Iterator<String> it=obj.keys();it.hasNext();){
                String k=it.next();
                if(k.equals("角色设定")||k.equals("角色卡"))continue;
                if(k.matches("(?i)system|instructions|systemInstruction|system_instruction")){
                    safe.put(k,"[系统提示已隐藏]");continue;
                }
                if(k.matches("(?i)authorization|api[_-]?key|x-api-key|x-goog-api-key|access_token|cookie|signature|thinking|reasoning_content|encrypted_content"))continue;
                if((k.equals("data")&&("base64".equals(obj.optString("type"))||obj.has("mimeType")))||k.equals("b64_json")){
                    safe.put(k,"[图片已省略]");continue;
                }
                safe.put(k,clean(obj.get(k),key,oldCard));
            }
            return safe;
        }
        if(value instanceof JSONArray items){
            JSONArray safe=new JSONArray();
            for(int i=0;i<items.length();i++)safe.put(clean(items.get(i),key,oldCard));
            return safe;
        }
        if(value instanceof String s){
            if(s.startsWith("data:image/"))return "[图片已省略]";
            return redact(oldCard.isEmpty()?s:s.replace(oldCard,"[配置已隐藏]"),key);
        }
        return value;
    }
    void request(URL url,Brain.Body body,Bitmap[] images,String key){
        if(!enabled)return;
        try{
            field("平台",get("provider","自定义"));field("协议",body.format.label);field("模型",body.model);
            field("接口",redact(url.toExternalForm(),key));

            for(String name:new String[]{"关系称呼","相关记忆"})
                if(data.has(name))field(name,redact(data.getString(name),key));
            field("自动记忆",Intimacy.enabled()?FactStore.PRIVATE.learning():flag("learn"));field("附带参考图",body.reference);
            JSONArray sizes=new JSONArray();
            for(Bitmap image:images)sizes.put(body.compact?Vision.edge(image.getWidth(),image.getHeight())+" × "+Vision.edge(image.getHeight(),image.getWidth())+" JPEG":image.getWidth()+" × "+image.getHeight());
            field("发送尺寸（按顺序）",sizes);field("首次请求字节数",body.size());
            field("请求体（已隐藏系统提示）",clean(body.json,key));
            field("接口调用",attempts);
        }catch(Exception ignored){field("请求记录","无法解析");}
    }
    void response(HttpURLConnection c,int status,String raw,String key,long start){
        if(!enabled)return;
        try{
            JSONObject attempt=new JSONObject().put("HTTP",status).put("耗时毫秒",SystemClock.elapsedRealtime()-start);
            attempt.put("请求 ID",c.getHeaderField("x-request-id"));
            attempt.put("发送 OpenCode 会话头",c.getURL().getHost().equalsIgnoreCase("opencode.ai")||flag("opencode"));
            Object body;
            try{body=clean(new JSONObject(raw),key);}
            catch(JSONException e){body=redact(clip(raw,16000),key);}
            String serialized=body.toString();
            attempt.put("接口返回（脱敏）",serialized.length()>120000?clip(serialized,120000)+"…[过长已截断]":body);
            attempts.put(attempt);
        }catch(Exception ignored){field("响应记录","无法解析");}
    }
    void finish(long id){
        if(!enabled||!flag("diagnostics"))return;
        field("总耗时毫秒",SystemClock.elapsedRealtime()-started);
        try{
            String detail=data.toString();
            if(detail.length()>500000)detail=clip(detail,500000)+"…[过长已截断]";
            db.execSQL("INSERT OR REPLACE INTO diagnostics(reply,detail) VALUES(?,?)",new Object[]{id,detail});
        }catch(Exception ignored){toast("本次诊断记录未保存，请检查可用空间");}
    }

    static String role(String kind){
        return switch(kind){
            case "intimate_photo","intimate_screen" -> "我 · 18+ 图片";
            case "intimate_photoReply","intimate_screenReply" -> "哥伦比娅 · 18+ 图片";
            case "intimate_me" -> "我 · 18+";
            case "intimate_her" -> "哥伦比娅 · 18+";
            case "me" -> "我";
            case "screen" -> "我 · 看屏";
            case "photo" -> "我 · 相册";
            case "error" -> "发送失败";
            case "screenReply" -> "哥伦比娅 · 看屏";
            case "photoReply" -> "哥伦比娅 · 相册";
            default -> "哥伦比娅";
        };
    }
    // Re-filter older records on export. Pre-update and truncated records can contain the whole card.
    static String exportDetail(String raw,String key){
        try{
            JSONObject detail=new JSONObject(raw);
            String oldCard=detail.optString("角色设定","");
            Object previous=detail.remove("请求体（含实际系统提示、相关记忆和上下文）");
            if(previous instanceof JSONObject)detail.put("请求体（已隐藏系统提示）",previous);
            return ((JSONObject)clean(detail,key,oldCard)).toString(2);
        }catch(JSONException ignored){
            return "[诊断格式不完整，已隐藏该条详情]";
        }
    }
    static int write(Writer out,boolean includeIntimate)throws Exception{
        String key="";
        try{key=crypt(get("token",""),false);}catch(Exception ignored){}
        out.write("哥伦比娅 · 聊天与诊断日志 "+BuildConfig.VERSION_NAME+"    "+OffsetDateTime.now()+"\n");
        out.write("按消息编号排序。诊断信息可用于对比关系、相关记忆、模型原始返回和最终显示内容。内部配置已隐藏。\n");
        out.write("早期消息、欢迎语、记录关闭或已清理的消息可能没有诊断信息。未单独导出记忆库。图片内容已省略。\n");
        out.write("包含私密聊天、关系称呼和发送给模型的相关记忆，分享前请检查。\n");
        int count=0;
        long last;
        try(Cursor c=db.rawQuery("select coalesce(max(id),0) from entries",null)){c.moveToFirst();last=c.getLong(0);}
        try(Cursor c=db.rawQuery("SELECT e.id,e.stamp,e.kind,e.body,e.face,d.detail FROM entries e LEFT JOIN diagnostics d ON e.id=d.reply WHERE e.kind!='fact' AND e.id<=? "+(includeIntimate?"":FactStore.LOG_FILTER)+" ORDER BY e.id",new String[]{""+last})){
            while(c.moveToNext()){
                String kind=c.getString(2);
                out.write("\n────────────────────────────\n#"+c.getLong(0)+"  "+Instant.ofEpochMilli(c.getLong(1)).atZone(ZoneId.systemDefault()).toOffsetDateTime()+"  "+role(kind)+" ["+kind+"]\n");
                out.write(redact(c.getString(3),key)+"\n");
                if(c.getInt(4)>=0)out.write("表情："+faces.optString(c.getInt(4))+"\n");
                if(!c.isNull(5)){
                    out.write("\n诊断详情\n"+exportDetail(c.getString(5),key)+"\n");
                }
                count++;
            }
        }
        return count;
    }
    static void export(Uri uri){
        if(exporting){toast("正在导出，请稍候");return;}
        final boolean includeIntimate=Intimacy.enabled();
        exporting=true;
        pool.execute(()->{
            try{
                int count;
                try(Writer out=new BufferedWriter(new OutputStreamWriter(ctx.getContentResolver().openOutputStream(uri,"wt"),StandardCharsets.UTF_8))){
                    count=write(out,includeIntimate&&Intimacy.enabled());
                }
                ui.post(()->toast("已导出 "+count+" 条聊天记录和现有诊断信息"));
            }catch(Exception e){ui.post(()->toast("导出失败，请检查保存位置和剩余空间"));}
            finally{ui.post(()->exporting=false);}
        });
    }
}
