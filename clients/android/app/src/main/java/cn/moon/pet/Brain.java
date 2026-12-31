package cn.moon.pet;

import static cn.moon.pet.Moon.*;
import java.util.*;
import java.io.*;
import java.net.*;
import org.json.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.Base64;
import java.nio.charset.StandardCharsets;

class Brain {
    static class HttpFailure extends IOException {
        final int status;
        final String details;
        final boolean refusal,invalidResponse;
        HttpFailure(int status,String detail){this(status,detail,"",ApiErrors.policyError(detail),false);}
        HttpFailure(int status,String detail,String requestId,boolean refusal,boolean invalidResponse){
            super("HTTP "+status+(detail.isEmpty()?"":" · "+clip(detail,2000)));
            this.status=status;this.refusal=refusal;this.invalidResponse=invalidResponse;
            details="HTTP "+status+(requestId.isEmpty()?"":"\nRequest ID: "+requestId)+"\n\n"+detail;
        }
    }
    static boolean ready(){return !get("url","").isEmpty()&&!get("model","").isEmpty();}
    static URL endpoint(String raw)throws Exception{
        return ApiFormat.CHAT.endpoint(raw,"",false);
    }
    // Keep the full-size image out of JSON string copies and HTTP buffering.
    static final class Body {
        final ByteArrayOutputStream[] encoded;
        final JSONObject json;
        final JSONObject[] targets;
        final String marker=UUID.randomUUID().toString();
        final byte[][] fragments;
        final ApiFormat format;
        final String model;
        final boolean reference,compact;
        Body(ApiFormat format,String model,String sys,JSONArray turns,String text,String reference,Bitmap[] images)throws IOException,JSONException{
            this(format,model,sys,turns,text,reference,images,false);
        }
        Body(ApiFormat format,String model,String sys,JSONArray turns,String text,String reference,Bitmap[] images,boolean compact)throws IOException,JSONException{
            this.compact=compact;this.format=format;this.model=model;this.reference=!reference.isEmpty();
            targets=new JSONObject[images.length];
            encoded=new ByteArrayOutputStream[images.length];
            fragments=new byte[images.length+1][];
            json=format.payload(model,sys,turns,text,reference,targets,marker,compact);
            for(int i=0;i<images.length;i++)encoded[i]=encode(images[i],images.length>1,compact);
            prepare();
        }
        static ByteArrayOutputStream encode(Bitmap original,boolean multi,boolean compact)throws IOException{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            Bitmap frame=original;
            try(OutputStream out=new android.util.Base64OutputStream(bytes,Base64.NO_WRAP)){
                if(compact){
                    int w=original.getWidth(),h=original.getHeight();
                    int width=Vision.edge(w,h),height=Vision.edge(h,w);
                    if(width!=w||height!=h||original.hasAlpha()){
                        frame=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                        Canvas canvas=new Canvas(frame);canvas.drawColor(Color.WHITE);
                        canvas.drawBitmap(original,null,new android.graphics.Rect(0,0,width,height),new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
                    }
                }else if(multi&&original.hasAlpha()){
                    frame=Bitmap.createBitmap(original.getWidth(),original.getHeight(),Bitmap.Config.ARGB_8888);
                    Canvas canvas=new Canvas(frame);canvas.drawColor(Color.WHITE);canvas.drawBitmap(original,0,0,null);
                }
                Bitmap.CompressFormat codec=compact||multi?Bitmap.CompressFormat.JPEG:Bitmap.CompressFormat.PNG;
                if(!frame.compress(codec,compact?85:multi?91:100,out))throw new IOException("图片编码失败");
            }finally{if(frame!=original)frame.recycle();}
            return bytes;
        }
        void prepare()throws IOException{
            String body=json.toString();
            int start=0;
            for(int i=0;i<encoded.length;i++){
                int at=body.indexOf(marker,start);
                if(at<0)throw new IOException("Missing image");
                fragments[i]=body.substring(start,at).getBytes(StandardCharsets.UTF_8);
                start=at+marker.length();
            }
            fragments[encoded.length]=body.substring(start).getBytes(StandardCharsets.UTF_8);
        }
        int size(){
            int length=0;
            for(byte[] part:fragments)length+=part.length;
            for(ByteArrayOutputStream b:encoded)length+=b.size();
            return length;
        }
        void write(OutputStream out)throws IOException{
            for(int i=0;i<encoded.length;i++){
                out.write(fragments[i]);encoded[i].writeTo(out);
            }
            out.write(fragments[encoded.length]);
        }
        boolean omitUnsupportedDetail(HttpFailure error)throws IOException{
            if(error.refusal||targets.length==0||!targets[0].has("detail")||(error.status!=400&&error.status!=422))return false;
            String reason=error.getMessage().toLowerCase(Locale.ROOT).replaceAll("\\\"detail\\\"\\s*:", "");
            if(!reason.matches("(?s).*\\bdetail\\b.*")||
               !reason.matches("(?s).*(unknown|unsupported|not support|not permitted|not allowed|extra inputs|unexpected|unrecognized|不支持|未知参数).*"))return false;
            for(JSONObject target:targets)target.remove("detail");
            prepare();return true;
        }
    }
    static JSONObject http(URL url,Body payload,String key)throws Exception{
        return http(url,payload,key,null);
    }
    static JSONObject http(URL url,Body payload,String key,Diagnostics trace)throws Exception{
        return http(url,payload,key,trace,null);
    }
    private static JSONObject http(URL url,Body payload,String key,Diagnostics trace,Boolean probeSession)throws Exception{
        long start=android.os.SystemClock.elapsedRealtime();
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(payload==null?15000:payload.targets.length>1?150000:65000);
        try{
            c.setRequestProperty("Accept","application/json");
            if(payload!=null){
                c.setDoOutput(true);c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                payload.format.headers(c,key,probeSession);
                c.setFixedLengthStreamingMode(payload.size());
                try(OutputStream out=c.getOutputStream()){payload.write(out);}
            }
            int status=c.getResponseCode();
            boolean failed=status<200||status>=300;
            String raw="";
            try(InputStream in=failed?c.getErrorStream():c.getInputStream()){
                if(in!=null)raw=read(in);
            }
            if(trace!=null)trace.response(c,status,raw,key,start);
            String requestId=c.getHeaderField("x-request-id");
            if(requestId==null)requestId=c.getHeaderField("request-id");
            if(payload==null&&!failed)return new JSONObject(raw);
            return checkedResponse(status,raw,key,requestId,payload==null?null:payload.format);
        }finally{c.disconnect();}
    }
    static JSONObject checkedResponse(int status,String raw,String key,String requestId,ApiFormat format)throws HttpFailure{
        boolean failed=status<200||status>=300,refusal=false,invalid=false;
        try{
            JSONObject result=new JSONObject(raw);
            if(requestId==null)requestId=result.optString("request_id","");
            Object error=result.opt("error");
            failed|=(!result.isNull("error")&&!Boolean.FALSE.equals(error)&&!"".equals(error))
                ||"error".equals(result.optString("type"))||"failed".equals(result.optString("status"))
                ||(!result.isNull("error_code")&&result.optInt("error_code",-1)!=0);
            refusal=ApiErrors.refused(result);
            if(!failed&&!refusal){
                if(format!=null)format.reply(result);
                return result;
            }
        }catch(JSONException malformed){invalid=!failed;}
        String safe=ApiErrors.responseText(raw,key);
        if(failed||invalid&&!raw.trim().startsWith("{"))refusal|=ApiErrors.policyError(safe);
        String id=requestId==null?"":clip(Diagnostics.redact(requestId,key),256);
        throw new HttpFailure(status,safe,id,refusal,invalid);
    }
    // Build probes directly so neither Voice.context nor the chat database is involved.
    static Body probeBody(ApiFormat format,String model,boolean visual)throws Exception{
        String sys="This is an API connectivity test. Reply briefly.";
        if(!visual){
            JSONArray turns=new JSONArray().put(msg("user","Reply with OK."));
            return new Body(format,model,sys,turns,"","",new Bitmap[0]);
        }
        Bitmap sample=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
        try{
            sample.eraseColor(Color.BLUE);
            Body body=new Body(format,model,sys,new JSONArray(),"Name the image color in one word.","",frames(sample));
            // The single test request checks image acceptance without requiring the optional detail parameter.
            if(body.targets[0].remove("detail")!=null)body.prepare();
            return body;
        }finally{sample.recycle();}
    }
    static void probe(ApiFormat format,URL endpoint,String model,String key,boolean session,boolean visual)throws Exception{
        Body body=probeBody(format,model,visual);
        http(endpoint,body,key,null,session);
    }
    static void fetch(String city){
        if(city.isEmpty())return;
        pool.execute(()->{
            try{
                JSONObject r=http(new URL("https://geocoding-api.open-meteo.com/v1/search?count=1&language=zh&name="+URLEncoder.encode(city,"UTF-8")),null,"").getJSONArray("results").getJSONObject(0);
                JSONObject v=http(new URL("https://api.open-meteo.com/v1/forecast?latitude="+r.getDouble("latitude")+"&longitude="+r.getDouble("longitude")+"&current=temperature_2m,weather_code"),null,"").getJSONObject("current");
                int code=v.getInt("weather_code");
                String w=code==0?"晴":code<=3?"多云":code<=48?"雾":code>=95?"雷雨":(code>=71&&code<=77||code>=85)?"雪":"雨";
                if(city.equals(get("city",""))){put("weather",r.getString("name")+" "+w+" "+v.getDouble("temperature_2m")+"℃");put("meteo",""+System.currentTimeMillis());}
            }catch(Exception e){if(city.equals(get("city","")))put("weather","");}
            ui.post(()->{if(main!=null)main.status();});
        });
    }
    static JSONObject msg(String role,Object body)throws JSONException{return new JSONObject().put("role",role).put("content",body);}
    static Body request(String text,Bitmap shot,boolean auto)throws Exception{
        return request(text,shot,auto,false);
    }
    static Bitmap[] frames(Bitmap image){return image==null?new Bitmap[0]:new Bitmap[]{image};}
    static Body request(String text,Bitmap shot,boolean auto,boolean photo)throws Exception{
        return buildRequest(text,frames(shot),auto,photo);
    }
    static Body buildRequest(String text,Bitmap[] images,boolean auto,boolean photo)throws Exception{
        return buildRequest(text,images,auto,photo,null);
    }
    static Body buildRequest(String text,Bitmap[] images,boolean auto,boolean photo,Diagnostics trace)throws Exception{
        boolean picture=images.length>0;
        String model=picture&&!get("vision","").isEmpty()?get("vision",""):get("model","");
        model=ApiFormat.modelId(get("url",""),model);
        String reference=!picture||photo?"":identityReference();
        String sys=Voice.context(text,auto,picture,!reference.isEmpty(),photo?images.length:0,trace);
        if(photo&&text.isEmpty())text=images.length==1?"给你看看这个。":"给你看看这 "+images.length+" 张图。";
        JSONArray turns=new JSONArray();
        if(!picture||flag("plus_images"))Voice.history(turns,auto,picture);
        sys=Plus.prepare(turns,text,sys,picture,auto);
        if(!auto&&flag("plus_images")){
            String question=picture&&!photo?Capture.userNote(text):text;
            if(!picture||trace==null||!trace.privateImage||Intimacy.enabled())
                Vision.attach(turns,question,Intimacy.active(picture,auto)||(picture&&trace!=null&&trace.privateImage),picture);
            if(picture&&!ChatTone.EXACT.matcher(question).find())
                sys+="\n本轮有"+images.length+"张目标图。只在正文末尾的一个 <pet_note> 字段中，每张必须另起一行，以图1：、图2：依序编号（单张也写图1：），再以 </pet_note> 结束。勿把参考图编号。";
        }
        if(Intimacy.active(picture,auto)&&!ChatTone.EXACT.matcher(text).find())
            Scene.attach(turns,android.os.SystemClock.elapsedRealtimeNanos());
        return new Body(ApiFormat.current(),model,sys,turns,text,reference,images,picture&&!photo&&!flag("screen_full"));
    }
    static String identityReference(){
        if(!flag("identity_ref"))return "";
        try(InputStream in=ctx.getAssets().open("self_identity/参考图/桌宠立绘参考.png");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            return Base64.encodeToString(out.toByteArray(),2);
        }catch(Exception ignored){return "";}
    }
    static String[] parse(String raw)throws Exception{
        return Voice.unpack(raw);
    }
    static int face(String s){for(int i=0;i<faces.length();i++)if(faces.optString(i).equals(s))return i;return -1;}
    static String local(String q){return Voice.local(q);}
    // Small window for a user who sends the end of a sentence separately.
    static Runnable pending;
    static String pendingText="";
    static void flush(){
        if(pending==null)return;
        ui.removeCallbacks(pending);pending=null;
        String combined=pendingText;pendingText="";
        busy=true;refresh();dispatch(combined,new Bitmap[0],false,false);
    }
    static void send(String text,Bitmap image,boolean auto){
        send(text,frames(image),auto,false);
    }
    static boolean send(String text,Bitmap[] images,boolean auto,boolean photo){
        boolean picture=images.length>0;
        if(pending!=null&&(auto||picture)){toast("请等上一句说完");return false;}
        if(busy){toast("等她说完这一句吧");return false;}
        if(picture&&!ready()){toast("请先配置支持图片的 AI");return false;}
        if(auto){
            if(pet==null||!pet.carePending||picture)return false;
            dispatch(text,images,true,false);
            return true;
        }
        Moon.finishReply();busy=true;
        if(!auto){
            put("last",""+System.currentTimeMillis());put("waiting","0");
            if(!picture)add(Intimacy.kind("me",Intimacy.enabled()),text,-1);
            else if(photo)add(Intimacy.kind("photo",Intimacy.enabled()),stripWhitespace((images.length==1?"[图片] ":"["+images.length+" 张图片] ")+text),-1);
            else add(Intimacy.kind("screen",Intimacy.enabled()),stripWhitespace("[屏幕截图] "+Capture.userNote(text)),-1);
            if(!picture&&Voice.explicit(text))remember(FactStore.text(),MemoryRules.direct(text));
        }
        if(ready()&&!auto&&!picture){
            busy=false;
            if(pending!=null)ui.removeCallbacks(pending);
            pendingText=pendingText.isEmpty()?text:pendingText+"\n"+text;
            pending=Brain::flush;
            if(pendingText.length()>180||pendingText.split("\n").length>=5)flush();
            else {ui.postDelayed(pending,950);refresh();}
            return true;
        }
        refresh();dispatch(text,images,auto,photo);
        return true;
    }
    static void dispatch(String text,Bitmap[] images,boolean auto,boolean photo){
        boolean picture=images.length>0;
        final PetService owner=auto?pet:null;
        if(!ready()){
            if(auto){owner.completeCare(text,null,null);return;}
            Diagnostics trace=new Diagnostics("本地回复 · 未配置 AI");
            ui.postDelayed(()->{busy=false;say(local(text),-1,false,trace);},420+rand.nextInt(280));return;
        }
        Diagnostics trace=new Diagnostics(auto?(Care.IDLE.equals(text)?"AI 主动问候":"AI 作息关怀"):photo?"AI 相册分析":picture?"AI 看屏":"AI 文字聊天");
        final int ticket=picture?Review.begin():-1;
        final long sceneTurn=Scene.ticket();
        final FactStore store=FactStore.text();
        final boolean privateTurn=!auto&&store==FactStore.PRIVATE;
        trace.privateImage=picture&&privateTurn;
        final boolean canLearn=!auto&&!picture&&store.learning();
        final String address=get("url",""),token=get("token","");
        pool.execute(()->{
            String key="";
            try{
                String lastIntimate=Intimacy.active(picture,auto)?Voice.previous(Intimacy.kind("her",true),0):null;
                Body payload=buildRequest(text,images,auto,photo,trace);
                if(picture&&privateTurn!=Intimacy.enabled())throw new IOException("模式已切换，请重新发送");
                URL url=payload.format.endpoint(address,payload.model,flag("exact"));
                key=crypt(token,false);
                trace.request(url,payload,images,key);
                JSONObject response;
                try{response=NativeSearch.exchange(url,payload,key,trace);}
                catch(HttpFailure e){
                    if(!payload.omitUnsupportedDetail(e))throw e;
                    trace.field("重试原因","接口不接受 detail，移除所有图片的 detail 后再发");
                    response=NativeSearch.exchange(url,payload,key,trace);
                }
                String content=payload.format.reply(response);
                trace.field("模型正文（处理前）",Diagnostics.redact(content,key));
                boolean scene=lastIntimate!=null&&!ChatTone.EXACT.matcher(text).find();
                String[] raw=!picture?parse(scene?Scene.visible(content):content):new String[]{content,"",""};
                String question=!picture||photo?text:Capture.userNote(text);
                raw[0]=Voice.natural(raw[0],question);
                if(lastIntimate!=null)raw[0]=Voice.variedReply(raw[0],question,lastIntimate);
                String[] result=ChatTone.render(raw,question,picture);
                String[] parts=picture&&result.length>=4&&flag("plus_images")&&!ChatTone.EXACT.matcher(question).find()
                    ?Vision.parse(content,images.length,result[3]):null;
                Plus.finish(result);
                Bitmap[] retained=Review.copy(ticket,images);
                if(trace.storyUsed)result[1]="";
                if(!privateTurn&&!result[1].isEmpty())trace.field("提取的记忆",Diagnostics.redact(result[1],key));
                if(!result[2].isEmpty())trace.field("提取的表情",result[2]);
                trace.field("应用调整过正文",!result[0].equals(content));
                ui.post(()->{
                    if(auto){owner.completeCare(text,result[0],trace);return;}
                    busy=false;
                    if(canLearn&&store.extract(text,trace.storyUsed,Voice.explicit(text))){
                        String note=MemoryRules.clean(result[1]);
                        if(!note.isEmpty())remember(store,note);
                        else if(MemoryRules.important(text)&&FactStore.safe(text)&&address.equals(get("url",""))&&token.equals(get("token","")))
                            Memo.recover(store,result[0]);
                    }
                    if(!picture){
                        if(scene)Scene.commit(sceneTurn,text,result[0],content,android.os.SystemClock.elapsedRealtimeNanos());
                        say(result[0],face(result[2]),auto,trace);
                    }
                    else{
                        long id=add(Intimacy.kind(photo?"photoReply":"screenReply",privateTurn),result[0],-1);
                        ChatTone.remember(id,result,parts);Review.store(ticket,id,retained);if(!privateTurn)trace.finish(id);refresh();
                        if(privateTurn&&!Intimacy.enabled())return;
                        if(main!=null)main.act(result[0]);
                        if(pet!=null)pet.imageReply(result[0]);
                    }
                });
            }catch(Exception|OutOfMemoryError e){
                if(auto){ui.post(()->owner.completeCare(text,null,trace));return;}
                boolean refusal=e instanceof HttpFailure f&&f.refusal;
                String message=(refusal?"":"发送失败 · ")+ApiErrors.describe(e,images.length);
                String detail=privateTurn?"亲密对话未保存服务商错误原文。":ApiErrors.details(e,key);
                trace.field("异常类型",e.getClass().getName());
                trace.field("异常详情",Diagnostics.redact(clip(String.valueOf(e.getMessage()),2000),key));
                ui.post(()->{
                    busy=false;
                        long errorId=ApiErrors.saveError(message,detail);
                        if(!privateTurn)trace.finish(errorId);
                        refresh();
                        if(pet!=null)pet.errorReply(message,detail);
                });
            }finally{for(Bitmap image:images)image.recycle();}
        });
    }
}
