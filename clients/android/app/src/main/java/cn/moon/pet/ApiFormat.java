package cn.moon.pet;

import java.io.IOException;
import java.net.*;
import java.util.UUID;
import org.json.*;
import static cn.moon.pet.Moon.*;

enum ApiFormat {
    CHAT("OpenAI 兼容 · Chat Completions","/chat/completions"),
    RESPONSES("OpenAI · Responses","/responses"),
    CLAUDE("Anthropic · Messages","/messages"),
    GEMINI("Google · Gemini","/models/{model}:generateContent");

    final String label,suffix;
    ApiFormat(String label,String suffix){this.label=label;this.suffix=suffix;}
    // Only the first-party API uses this mapping. Gateways can assign their own model IDs.
    static String modelId(String address,String id){
        if(!"DeepSeek-V4.1-Flash-1214".equalsIgnoreCase(id.trim()))return id;
        try{
            URI uri=new URI(address.trim());
            if("https".equalsIgnoreCase(uri.getScheme())&&"api.deepseek.com".equalsIgnoreCase(uri.getHost()))
                return "deepseek-flash";
        }catch(URISyntaxException ignored){}
        return id;
    }
    static ApiFormat current(){
        try{return valueOf(get("protocol","CHAT"));}catch(IllegalArgumentException ignored){return CHAT;}
    }
    URL endpoint(String raw,String model,boolean exact)throws IOException{
        String u=raw.trim();
        if(!exact)u=u.replaceAll("/+$","");
        if(u.contains("\\")||u.matches("(?s).*\\s.*"))throw new IOException("地址不能包含空格或反斜线");
        if(!exact&&(u.equals("https://opencode.ai/inference/go")||u.equals("https://opencode.ai/inference"))){
            u+=switch(this){
                case CHAT,RESPONSES -> "/openai/v1";
                case CLAUDE -> "/anthropic/v1";
                case GEMINI -> "/google/v1beta";
            };
        }
        if(this==GEMINI){
            if(model.startsWith("models/"))model=model.substring(7);
            if(!model.matches("[a-zA-Z0-9._-]+"))throw new IOException("请填写 Gemini 模型 ID");
            if(!exact&&!u.endsWith(":generateContent"))u+=suffix;
            u=u.replace("{model}",model);
        }else if(!exact&&!u.endsWith(suffix)){
            if(u.equals("https://opencode.ai/zen/go"))u+="/v1";
            u+=suffix;
        }
        try{
            URL x=new URI(u).toURL();
            if(x.getProtocol().equals("https")&&!x.getHost().isEmpty()&&x.getUserInfo()==null&&x.getRef()==null&&x.getQuery()==null)return x;
        }catch(IllegalArgumentException|URISyntaxException|MalformedURLException ignored){}
        throw new IOException("请填写 HTTPS 接口地址，不含参数");
    }

    static String newSession(){return "ses_"+UUID.randomUUID().toString().replace("-","");}
    void headers(HttpURLConnection c,String key){
        headers(c,key,null);
    }
    // A probe uses its own session and never reads or changes the chat session.
    void headers(HttpURLConnection c,String key,Boolean probeSession){
        c.setRequestProperty("User-Agent","Columbina-Android/"+BuildConfig.VERSION_NAME);
        if(this==CLAUDE)c.setRequestProperty("anthropic-version","2023-06-01");
        if(!key.isEmpty()){
            if(this==CLAUDE)c.setRequestProperty("x-api-key",key);
            else if(this==GEMINI)c.setRequestProperty("x-goog-api-key",key);
            else c.setRequestProperty("Authorization","Bearer "+key);
        }
        if(c.getURL().getHost().equalsIgnoreCase("opencode.ai")||(probeSession!=null?probeSession:flag("opencode"))){
            String session;
            if(probeSession!=null||Intimacy.enabled())session=newSession();
            else{
                session=get("session","");
                if(session.isEmpty()){session=newSession();put("session",session);}
            }
            c.setRequestProperty("x-opencode-session",session);
        }
    }

    JSONObject image(JSONObject target,String data,String mime)throws JSONException{
        JSONObject block=new JSONObject();
        switch(this){
            case CLAUDE:
                target.put("type","base64").put("media_type",mime).put("data",data);
                return block.put("type","image").put("source",target);
            case GEMINI:
                return block.put("inlineData",target.put("mimeType",mime).put("data",data));
            case RESPONSES:
                return target.put("type","input_image").put("image_url","data:"+mime+";base64,"+data);
            default:
                target.put("url","data:"+mime+";base64,"+data);
                return block.put("type","image_url").put("image_url",target);
        }
    }
    JSONObject payload(String model,String system,JSONArray turns,String caption,String ref,JSONObject[] targets,String marker)throws JSONException{
        return payload(model,system,turns,caption,ref,targets,marker,false);
    }
    JSONObject payload(String model,String system,JSONArray turns,String caption,String ref,JSONObject[] targets,String marker,boolean compact)throws JSONException{
        if(targets.length>0){
            JSONObject text=new JSONObject().put("text",caption);
            if(this!=GEMINI)text.put("type",this==RESPONSES?"input_text":"text");
            JSONArray parts=new JSONArray().put(text);
            if(!ref.isEmpty())parts.put(image(new JSONObject(),ref,"image/png"));
            for(int i=0;i<targets.length;i++){
                JSONObject target=targets[i]=new JSONObject();
                parts.put(image(target,marker,compact||targets.length>1?"image/jpeg":"image/png"));
                if(this==CHAT)target.put("detail",compact?"auto":"high");
            }
            turns.put(Brain.msg("user",parts));
        }
        JSONObject out=new JSONObject();
        if(this==GEMINI){
            JSONArray contents=new JSONArray();
            for(int i=0;i<turns.length();i++){
                JSONObject turn=turns.getJSONObject(i);
                Object value=turn.get("content");
                if(value instanceof String)value=new JSONArray().put(new JSONObject().put("text",value));
                contents.put(new JSONObject().put("role",turn.getString("role").equals("assistant")?"model":"user").put("parts",value));
            }
            return out.put("contents",contents).put("systemInstruction",new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",system))));
        }
        out.put("model",model).put("stream",false);
        if(this==CLAUDE)return out.put("system",system).put("max_tokens",4096).put("messages",turns);
        if(this==RESPONSES)return out.put("instructions",system).put("input",turns).put("store",false);
        JSONArray messages=new JSONArray().put(Brain.msg("system",system));
        for(int i=0;i<turns.length();i++)messages.put(turns.get(i));
        return out.put("messages",messages);
    }
    static String blocks(JSONArray parts)throws JSONException{
        StringBuilder result=new StringBuilder();
        for(int i=0;i<parts.length();i++){
            JSONObject part=parts.getJSONObject(i);
            if(!part.optBoolean("thought")&&!part.isNull("text"))result.append(part.getString("text"));
        }
        return result.toString();
    }
    String reply(JSONObject out)throws JSONException{
        String result="";
        switch(this){
            case GEMINI:
                result=blocks(out.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts"));break;
            case CLAUDE:
                result=blocks(out.getJSONArray("content"));break;
            case RESPONSES:
                JSONArray items=out.getJSONArray("output");
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.getJSONObject(i);
                    if("message".equals(item.optString("type")))result+=blocks(item.getJSONArray("content"));
                }
                break;
            case CHAT:
                Object value=out.getJSONArray("choices").getJSONObject(0).getJSONObject("message").get("content");
                if(value instanceof String s)result=s;
                if(value instanceof JSONArray a)result=blocks(a);
        }
        if(result.trim().isEmpty())throw new JSONException("Empty response");
        return result;
    }
}
