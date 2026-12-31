package cn.moon.pet;

import java.net.*;
import javax.net.ssl.SSLException;
import java.util.Locale;
import org.json.*;
import android.database.Cursor;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.widget.ScrollView;
import android.widget.TextView;
import static cn.moon.pet.Moon.*;
import static cn.moon.pet.Design.*;

final class ApiErrors {
    // Inspect protocol fields only. A normal message discussing filters is still a valid reply.
    static boolean blocked(String reason){
        return switch(reason.toUpperCase(Locale.ROOT)){
            case "CONTENT_FILTER","CONTENT_FILTERED","REFUSAL","REFUSED","BLOCKED","SAFETY","RECITATION",
                 "BLOCKLIST","PROHIBITED_CONTENT","SPII","IMAGE_SAFETY","IMAGE_PROHIBITED_CONTENT",
                 "IMAGE_RECITATION","MODEL_ARMOR","RESPONSIBLE_AI_POLICY_VIOLATION" -> true;
            default -> false;
        };
    }
    static boolean hasRefusal(JSONObject part){
        if(part==null)return false;
        Object reason=part.opt("refusal");
        if((reason instanceof String s&&!s.trim().isEmpty())||Boolean.TRUE.equals(reason))return true;
        if(blocked(part.optString("status"))||Boolean.TRUE.equals(part.opt("blocked")))return true;
        if(blocked(part.optString("type"))||blocked(part.optString("finish_reason"))
            ||blocked(part.optString("finishReason"))||blocked(part.optString("stop_reason")))return true;
        JSONArray blocks=part.optJSONArray("content");
        if(blocks!=null)for(int i=0;i<blocks.length();i++){
            JSONObject block=blocks.optJSONObject(i);
            if(block!=null&&blocked(block.optString("type")))return true;
        }
        return false;
    }
    static boolean refused(JSONObject body){
        if(hasRefusal(body)||hasRefusal(body.optJSONObject("error")))return true;
        JSONObject feedback=body.optJSONObject("promptFeedback");
        if(feedback!=null){
            String reason=feedback.optString("blockReason","");
            if(!reason.isEmpty()&&!reason.endsWith("UNSPECIFIED"))return true;
        }
        JSONObject incomplete=body.optJSONObject("incomplete_details");
        if(incomplete!=null&&blocked(incomplete.optString("reason")))return true;
        for(String key:new String[]{"choices","output","candidates"}){
            JSONArray items=body.optJSONArray(key);
            if(items==null)continue;
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);
                if(hasRefusal(item)||item!=null&&hasRefusal(item.optJSONObject("message")))return true;
            }
        }
        return false;
    }
    static boolean policyError(String text){
        String s=text.toLowerCase(Locale.ROOT);
        return s.contains("content_filter")||s.contains("content filter")||s.contains("content_policy")
            ||s.contains("content policy")||s.contains("content management policy")||s.contains("safety policy")
            ||s.contains("safety violation")||s.contains("safety_filter")||s.contains("blocked by")
            ||s.contains("request rejected")||s.contains("request was rejected")||s.contains("request denied")
            ||s.contains("request refused")||s.contains("拒绝了请求")||s.contains("拒绝回答")||s.contains("内容被拦截")
            ||s.contains("responsibleaipolicyviolation")||s.contains("moderation_blocked")
            ||s.contains("prohibited_content")||s.contains("data_inspection_failed")||s.contains("datainspectionfailed")||s.contains("inappropriate content")||s.contains("sensitive_content")
            ||s.contains("敏感内容")||s.contains("内容安全")||s.contains("违规内容")||s.contains("内容审核");
    }
    static String describe(Throwable error,int images){
        if(error instanceof Brain.HttpFailure f&&f.refusal){
            String reason=f.details.toLowerCase(Locale.ROOT);
            if(reason.contains("safety")||reason.contains("content_filter")||reason.contains("content policy")
                ||reason.contains("content_policy")||reason.contains("内容安全")||reason.contains("敏感内容"))
                return "上游拒绝了这次请求 · 服务商的内容安全检查拦截了输入或回复。";
            return "上游拒绝了这次请求 · 未收到正常回复，点开详情查看原文。";
        }
        return explain(error,images);
    }
    static String details(Throwable error,String key){
        if(error instanceof Brain.HttpFailure f)return f.details;
        String reason=error.getClass().getName();
        if(error.getMessage()!=null)reason+="\n"+error.getMessage();
        return clip(Diagnostics.redact(reason,key),4000);
    }
    // Gateways can echo all or part of the input prompt inside a plain-text error.
    static String displayDetail(String detail){
        int end=detail.length();
        for(String marker:new String[]{"[配置已隐藏]","[角色卡已隐藏]",Profile.data.optString("style").trim(),"以下是哥伦比娅与当前话题相关的剧情回忆"}){
            if(marker.isEmpty())continue;
            int at=detail.indexOf(marker);
            if(at>=0)end=Math.min(end,at);
        }
        String text=(end<detail.length()?detail.substring(0,end)+"[已省略]":detail)
            .replace("[系统提示已隐藏]","[已省略]");
        return text.replaceAll("〔(?:过往经历|人物关系|旁线资料，不能当作自己亲历|未来的约定，尚未发生)〕[^\\r\\n]*","[已省略]");
    }
    static String responseText(String raw,String key){
        if(raw.trim().isEmpty())return "(No response body)";
        String clean;
        try{clean=((JSONObject)Diagnostics.clean(new JSONObject(raw),key)).toString(2);}
        catch(JSONException ignored){clean=Diagnostics.redact(raw,key);}
        clean=displayDetail(clean);
        return clean.length()>32000?clip(clean,32000)+"\n[内容过长，已截断]":clean;
    }
    static void init(){
        db.execSQL("CREATE TABLE IF NOT EXISTS error_details(reply INTEGER PRIMARY KEY, detail TEXT NOT NULL)");
        db.execSQL("CREATE TRIGGER IF NOT EXISTS remove_error_detail AFTER DELETE ON entries WHEN old.kind='error' BEGIN DELETE FROM error_details WHERE reply=old.id; END");
    }
    static long saveError(String message,String detail){
        long id=add("error",message,-1);
        db.execSQL("INSERT INTO error_details(reply,detail) VALUES(?,?)",new Object[]{id,detail});
        return id;
    }
    static String lookup(long id){
        try(Cursor c=db.rawQuery("SELECT detail FROM error_details WHERE reply=?",new String[]{""+id})){
            if(c.moveToFirst())return displayDetail(c.getString(0));
        }
        // Older versions kept errors only in diagnostics. Never show the whole request here.
        try(Cursor c=db.rawQuery("SELECT detail FROM diagnostics WHERE reply=?",new String[]{""+id})){
            if(c.moveToFirst()){
                JSONObject trace=new JSONObject(Diagnostics.exportDetail(c.getString(0),""));
                JSONArray attempts=trace.optJSONArray("接口调用");
                if(attempts!=null&&attempts.length()>0)return displayDetail(attempts.toString(2));
                if(trace.has("异常详情"))return displayDetail(trace.optString("异常详情"));
            }
        }catch(JSONException ignored){}
        return "这条消息没有保留错误详情。";
    }
    static void show(Main a,String detail){
        TextView text=label(a,detail,14,FG);text.setTextIsSelectable(true);
        text.setPadding(d(20),d(14),d(20),d(14));
        ScrollView scroll=new ScrollView(a);scroll.addView(text,-1,-2);
        new AlertDialog.Builder(a).setTitle("错误详情").setView(scroll)
            .setNeutralButton("复制详情",(dialog,i)->a.getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("错误详情",detail)))
            .setPositiveButton("关闭",null).show();
    }
    private static String explain(Throwable error,int images){
        if(error instanceof OutOfMemoryError)return "图片占用内存过大，请减小尺寸或减少张数";
        if(error instanceof SocketTimeoutException)return "等待模型回复超时，请稍后再试，或减少图片张数";
        if(error instanceof UnknownHostException)return "找不到服务地址，请检查网络和接口域名";
        if(error instanceof SSLException)return "无法建立安全连接，请检查系统时间和接口证书";
        if(error instanceof ConnectException||error instanceof NoRouteToHostException)return "连接不到服务，请检查网络、接口地址和端口";
        if(error instanceof SocketException)return "连接中断，请检查网络后重试";
        if(error instanceof JSONException)return "接口没有返回可用的文字，请检查所选协议，或导出日志查看原始返回";
        if(error instanceof java.security.GeneralSecurityException)return "无法读取已保存的密钥，请重新填写 API Key";
        if(!(error instanceof Brain.HttpFailure e))return "请求未完成，请检查接口配置，或导出日志查看原因";
        String s=e.getMessage().toLowerCase(Locale.ROOT);
        if(s.contains("missingsessionid")||s.contains("x-opencode-session"))return "OpenCode 没收到会话 ID，请开启会话选项，并确认中转会转发该请求头";
        if(s.contains("insufficient_quota")||s.contains("insufficient balance")||s.contains("insufficient_balance")||s.contains("余额不足")||s.contains("额度不足")||e.status==402)
            return "账户可用额度不足，请检查余额、用量上限和套餐";
        if(e.status==401||s.contains("invalid_api_key")||s.contains("invalid api key"))return "密钥无效或已过期，请重新填写该平台的 API Key";
        if(s.contains("context_length")||s.contains("context window")||s.contains("maximum context")||s.contains("too many tokens")||s.contains("上下文过长"))
            return "上下文超过模型上限，请缩短问题，或使用支持更长上下文的模型";
        if(s.contains("supported api model names")&&s.contains("deepseek-flash")&&s.contains("deepseek-v4-pro"))
            return "模型名称不正确，请在「AI 接口与模型」填写 deepseek-flash 或 deepseek-v4-pro。发图时也请检查视觉模型。";
        if(s.contains("model_not_found")||s.contains("invalid_model")||s.contains("model not found")||s.contains("模型不存在"))
            return "模型不存在或尚未开通，请核对模型 ID 和账号权限";
        if(e.invalidResponse)return "接口已响应，但没有返回可用文字。请检查协议或查看详情";
        if(e.status==413||s.contains("image too large"))return "请求内容太大，请减小图片尺寸、减少张数或缩短文字";
        if(images>1&&(s.contains("only one")||s.contains("multiple images")||s.contains("at most")||s.contains("最多")))
            return "当前模型限制了一次能接收的图片数量，请减少张数或换用支持多图的模型";
        if(images>0&&(e.status==415||s.contains("image")||s.contains("vision")||s.contains("图片")))
            return "服务商未接受图片，请检查视觉模型、图片格式和张数限制";
        if(e.status>=200&&e.status<300)return "上游返回了错误，未能完成这次请求，请查看详情";
        return switch(e.status){
            case 400,422 -> images>1?"上游未接受多图请求，请检查模型、协议或减少张数":"上游未接受请求，请检查接口协议和模型 ID";
            case 403 -> "上游拒绝访问，请检查模型权限、地区和套餐限制";
            case 404,405 -> "找不到对应的接口或模型，请核对地址、协议和模型 ID";
            case 408,504 -> "服务商处理超时，请稍后重试";
            case 429 -> "请求过于频繁或已到使用上限，请稍后再试并检查额度";
            case 500,502,503,529 -> "服务商暂时不可用，请稍后重试或切换平台";
            default -> e.status>=400&&e.status<500?"上游拒绝了请求，请查看详情":e.status>=300&&e.status<400?"接口要求跳转，请直接填写最终 HTTPS 地址":"服务商未能处理请求，可导出日志查看详细原因";
        };
    }
}
