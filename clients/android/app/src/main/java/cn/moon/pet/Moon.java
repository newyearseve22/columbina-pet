package cn.moon.pet;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.*;
import android.util.Base64;
import android.security.keystore.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import org.json.*;
import java.util.concurrent.*;

public class Moon extends Application {
    static Moon ctx;
    static SharedPreferences prefs;
    static SQLiteDatabase db;
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final ExecutorService pool=Executors.newFixedThreadPool(3);
    static Main main;
    static PetService pet;
    static volatile boolean busy;
    static volatile String persona;
    static String identityProfile="";
    static JSONArray faces;
    static final Random rand=new Random();
    static final String[] touch={"点击回应","害羞低头","开心跳跃","歪头","抖一抖","被吓一跳","点头","前倾好奇","轻轻点头","原地蹲下","旋转展示"};
    static final String[] idle={"待机呼吸","待机摇摆","晃脚待机","左右张望","伸个懒腰","打瞌睡"};
    static final String[] talk={"碎碎念-前倾聆听","碎碎念-伸懒腰","碎碎念-转个圈"};
    static String pick(String... items){return items[rand.nextInt(items.length)];}
    static String get(String k,String def){return prefs.getString(k,def);}
    static void put(String k,String v){prefs.edit().putString(k,v).apply();}
    static boolean flag(String k){return "1".equals(get(k,"0"));}
    static long num(String k,long d){try{return Long.parseLong(get(k,""));}catch(Exception e){return d;}}
    static String clip(String s,int n){return s.length()>n?s.substring(0,n):s;}
    // String.strip / isBlank require API 33. Preserve full-width spaces inside messages.
    static String stripWhitespace(String s){
        int first=0,last=s.length();
        while(first<last&&Character.isWhitespace(s.charAt(first)))first++;
        while(last>first&&Character.isWhitespace(s.charAt(last-1)))last--;
        return s.substring(first,last);
    }
    static String read(InputStream in)throws IOException {
        try(InputStream s=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192]; int n;
            while((n=s.read(b))!=-1){out.write(b,0,n);if(out.size()>4000000)throw new IOException("响应过大");}
            return out.toString("UTF-8");
        }
    }
    public void onCreate(){
        super.onCreate();ctx=this;
        prefs=getSharedPreferences("moon",MODE_PRIVATE);
        if(!prefs.contains("identity_ref"))put("identity_ref","1");
        if(!prefs.contains("screen_minutes"))put("screen_minutes","30");
        try{
            Profile.load();
            persona=Persona.load(this);
            faces=new JSONArray(read(getAssets().open("faces.json")));
            identityProfile=Profile.data.optString("identity");
        }catch(Exception e){throw new RuntimeException(e);}
        db=openOrCreateDatabase("moon.db",MODE_PRIVATE,null);
        db.execSQL("create table if not exists entries(id integer primary key autoincrement,kind text,body text,stamp integer,pin integer,face integer)");
        try(Cursor result=db.rawQuery("PRAGMA secure_delete=ON",null)){result.moveToFirst();}
        db.execSQL(FactStore.CREATE);
        if(!prefs.contains(FactStore.PRIVATE.learnKey))
            put(FactStore.PRIVATE.learnKey,get("learn","1"));
        ChatTone.init();
        Diagnostics.init();
        if(!flag("welcome")){
            put("welcome","1");put("last",""+System.currentTimeMillis());
            add("her",Conversation.welcome(),-1);
        }
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("pet","桌宠运行状态",NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel("say","问候与提醒",NotificationManager.IMPORTANCE_DEFAULT));
    }
    static long add(String kind,String body,int face){
        ContentValues values=new ContentValues();
        values.put("kind",kind);values.put("body",body);values.put("stamp",System.currentTimeMillis());
        values.put("pin",0);values.put("face",face);
        long added=db.insertOrThrow("entries",null,values);
        if(kind.endsWith("screenReply")||kind.endsWith("photoReply"))put("lastReply",""+System.currentTimeMillis());
        if(!kind.equals("fact"))ui.post(Review::prune);
        return added;
    }
    static void remember(FactStore store,String s){
        if(!store.mayWrite()||!FactStore.safe(s))return;
        s=MemoryRules.clean(clip(s.trim(),400));
        if(s.isEmpty())return;
        try(android.database.sqlite.SQLiteStatement st=db.compileStatement(store.autoInsert)){
            st.bindString(1,s);st.bindLong(2,System.currentTimeMillis());st.bindString(3,s);
            if(st.executeInsert()!=-1)toast(store==FactStore.PRIVATE?"已保存到亲密长期记忆":"已保存到普通长期记忆");
        }catch(android.database.SQLException failed){toast("记忆未写入，可长按消息重试");}
    }
    static String recall(String q,FactStore store){
        if(!store.visible())return "";
        boolean blank=stripWhitespace(q).isEmpty();
        ArrayList<String> list=new ArrayList<>();Map<String,Integer> scores=new HashMap<>();
        try(Cursor c=db.rawQuery(store.recall,null)){
            while(c.moveToNext()){
                String fact=c.getString(0);int score=c.getInt(1)*10000;
                for(int i=1;i<q.length();i++){
                    String pair=q.substring(i-1,i+1);
                    if(!"我的|你的|这个|什么|好像|就是|一个|今天|可以|知道|时候|怎么|还是|记得|记住".contains(pair)&&fact.contains(pair))score+=2;
                }
                if(score>0||blank||q.contains("记得什么")||q.contains("记得我吗")){
                    scores.put(fact,score);list.add(fact);
                }
            }
        }
        list.sort((a,b)->scores.get(b)-scores.get(a));StringBuilder text=new StringBuilder();
        int count=0;for(String fact:list){if(count++>=(blank?2:6)||text.length()+fact.length()>1800)break;text.append("• ").append(fact).append('\n');}
        return text.toString();
    }
    static String battery(){
        Intent i=ctx.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i==null?"":i.getIntExtra("level",0)*100/Math.max(1,i.getIntExtra("scale",100))+"%"+(i.getIntExtra("plugged",0)>0?" · 充电中":"");
    }
    static String state(){
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("M月d日 E HH:mm",Locale.CHINA))+"   "+battery();
    }
    static String weather(){return System.currentTimeMillis()-num("meteo",0)<7200000?get("weather",""):"";}
    static SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias("moon"))return (SecretKey)ks.getKey("moon",null);
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("moon",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
             .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static String crypt(String value,boolean encrypt)throws Exception{
        if(value.isEmpty())return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        if(encrypt){c.init(1,key());return Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),2);}
        String[] a=value.split("\\.");c.init(2,key(),new GCMParameterSpec(128,Base64.decode(a[0],2)));
        return new String(c.doFinal(Base64.decode(a[1],2)),StandardCharsets.UTF_8);
    }
    static void refresh(){
        if(main!=null)main.refresh();
        if(pet!=null&&pet.extra instanceof QuickChat chat)chat.updateSending();
    }
    static PendingIntent open(){
        return PendingIntent.getActivity(ctx,3,new Intent(ctx,Main.class).setAction("chat"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void toast(String s){android.widget.Toast.makeText(ctx,s,android.widget.Toast.LENGTH_LONG).show();}
    // Persist a whole reply immediately. The short delay affects presentation only.
    static long revealing=-1;
    static Runnable reveal;
    static void finishReply(){
        if(reveal!=null)ui.removeCallbacks(reveal);
        revealing=-1;reveal=null;
    }
    static void say(String s,int face,boolean proactive){
        say(s,face,proactive,new Diagnostics(proactive?"本地提醒":"本地回复"));
    }
    static void say(String s,int face,boolean proactive,Diagnostics trace){
        finishReply();
        if(!proactive)put("lastReply",""+System.currentTimeMillis());
        long entry=add(Intimacy.kind("her",Intimacy.active(false,proactive)),s,face);
        trace.finish(entry);
        String[] lines=Voice.parts(s);
        if(lines.length==2){
            revealing=entry;
            reveal=()->{
                long id=revealing;finishReply();
                try(Cursor c=db.rawQuery("select 1 from entries where id=?",new String[]{""+id})){if(!c.moveToFirst())return;}
                refresh();
                if(main!=null)main.speak(lines[1]);
                if(pet!=null&&pet.doll!=null&&!pet.writing)pet.bubble(s);
            };
            ui.postDelayed(reveal,Math.min(1750,720+lines[0].length()*44+rand.nextInt(190)));
        }
        refresh();
        if(main!=null)main.act(lines[0]);
        if(pet!=null)pet.say(s,proactive);
    }
}
