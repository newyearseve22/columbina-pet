package cn.moon.pet;

import static cn.moon.pet.Moon.*;
import static cn.moon.pet.Design.*;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

public class PetService extends Service {
    WindowManager wm;
    Doll doll;
    View extra;
    WindowManager.LayoutParams pos;
    boolean dragging;
    final Handler timer=new Handler(Looper.getMainLooper());
    Runnable dismiss=this::clear;
    int maxX,maxY;
    long lastMove;
    public IBinder onBind(Intent i){return null;}
    PendingIntent action(String action){
        return PendingIntent.getService(this,action.hashCode(),new Intent(this,PetService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
    }
    void notification(){
        Notification n=new Notification.Builder(this,"pet").setSmallIcon(R.drawable.moon).setContentTitle("哥伦比娅")
            .setContentText(doll!=null?"轻点聊天 · 双击互动 · 长按菜单":"陪伴运行中 · 点击打开聊天").setContentIntent(open())
            .addAction(new Notification.Action.Builder(null,flag("float")?"隐藏":"显示",action("toggle")).build())
            .addAction(new Notification.Action.Builder(null,"停止",action("stop")).build()).setOngoing(true).build();
        startForeground(11,n);
    }
    public void onCreate(){
        super.onCreate();pet=this;wm=getSystemService(WindowManager.class);notification();timer.postDelayed(tick,5000);
    }
    public int onStartCommand(Intent i,int flags,int id){
        String a=i==null?"":i.getAction();
        if("stop".equals(a)){put("enabled","0");stopSelf();return START_NOT_STICKY;}
        if("toggle".equals(a))put("float",flag("float")?"0":"1");
        put("enabled","1");show();return START_STICKY;
    }
    WindowManager.LayoutParams params(int w,int h){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.setTitle("Columbina");return p;
    }
    void bounds(){
        android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        maxX=Math.max(0,dm.widthPixels-pos.width);maxY=Math.max(0,dm.heightPixels-pos.height-d(60));
    }
    void move(int x,int y){
        pos.x=Math.min(maxX,Math.max(0,x));pos.y=Math.min(maxY,Math.max(0,y));
        if(doll!=null&&doll.isAttachedToWindow())wm.updateViewLayout(doll,pos);
    }
    void save(){put("x",""+pos.x);put("y",""+pos.y);}
    public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(doll!=null){bounds();clear();move(pos.x,pos.y);}}
    void clear(){
        timer.removeCallbacks(dismiss);writing=false;
        if(extra!=null){try{wm.removeViewImmediate(extra);}catch(Exception ignored){}extra=null;}
    }
    void remove(){
        dragging=false;
        clear();if(doll!=null){try{wm.removeViewImmediate(doll);}catch(Exception ignored){}doll=null;}
    }
    // The system picker can temporarily suppress overlays. Keep user intent separate
    // from transient visibility, including while a one-shot capture is in progress.
    boolean wantsOverlay(){
        return main==null&&flag("enabled")&&flag("float")&&Settings.canDrawOverlays(this);
    }
    void syncOverlay(){
        if(!wantsOverlay()){
            if(doll!=null)remove();
            return;
        }
        if(Capture.takingShot()){
            clear();
            if(doll!=null)doll.setVisibility(View.INVISIBLE);
            return;
        }
        if(doll==null||!doll.isAttachedToWindow())show();
        else if(doll.getVisibility()!=View.VISIBLE)doll.setVisibility(View.VISIBLE);
    }
    void show(){
        remove();
        if(wantsOverlay()&&!Capture.takingShot()){
            int h=d(num("size",164));pos=params(h*2/3,h);bounds();move((int)num("x",maxX),(int)num("y",maxY*2/3));
            doll=new Doll(this);doll.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try{wm.addView(doll,pos);gestures();}
            catch(Exception e){remove();toast("悬浮窗未显示，请检查系统权限");}
        }
        notification();if(main!=null)main.status();
    }
    void launch(boolean look){
        clear();
        try{startActivity(new Intent(this,look?Look.class:Main.class).setAction(look?"once":"chat").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(Exception e){toast("请打开哥伦比娅，允许后台弹出界面");}
    }
    void gestures(){
        Doll target=doll;
        GestureDetector detector=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapConfirmed(MotionEvent e){if(doll==target&&!dragging){doll.play("点击回应",false);quick();}return true;}
            public boolean onDoubleTap(MotionEvent e){if(doll==target){doll.play(pick(touch),false);bubble(Voice.touchLine());}return true;}
            public void onLongPress(MotionEvent e){if(doll==target&&!dragging)menu();}
        });
        doll.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int left,top;boolean active;
            final int slop=ViewConfiguration.get(PetService.this).getScaledTouchSlop();
            public boolean onTouch(View v,MotionEvent e){
                int action=e.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    x=e.getRawX();y=e.getRawY();left=pos.x;top=pos.y;active=true;dragging=false;
                }
                if(!active)return true;
                boolean cancel=action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL;
                if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP){
                    int dx=Math.round(e.getRawX()-x),dy=Math.round(e.getRawY()-y);
                    if(!dragging&&Math.hypot(dx,dy)>=slop){
                        dragging=true;cancel=true;clear();doll.play("被拎起悬空",true);
                    }
                    if(dragging)move(left+dx,top+dy);
                }
                if(cancel){
                    MotionEvent stop=MotionEvent.obtain(e);
                    stop.setAction(MotionEvent.ACTION_CANCEL);detector.onTouchEvent(stop);stop.recycle();
                }else if(!dragging)detector.onTouchEvent(e);
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                    active=false;
                    if(dragging){save();doll.play("原地蹲下",false);dragging=false;}
                }
                return true;
            }
        });
    }
    void panel(View v,int width,int seconds){
        clear();if(doll==null||Capture.takingShot())return;
        WindowManager.LayoutParams p=params(d(width),-2);
        v.measure(View.MeasureSpec.makeMeasureSpec(p.width,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
        p.x=Math.max(0,Math.min(maxX+pos.width-p.width,pos.x+(pos.width-p.width)/2));
        p.y=pos.y>v.getMeasuredHeight()?pos.y-v.getMeasuredHeight():pos.y+pos.height;
        try{wm.addView(v,p);extra=v;timer.postDelayed(dismiss,seconds*1000L);}catch(Exception ignored){}
    }
    boolean writing;
    void quick(){quick(null,true);}
    void quick(String text,boolean typing){
        if(doll==null||Capture.takingShot())return;
        if(extra instanceof QuickChat current){
            current.field.requestFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(current.field,0);
            return;
        }
        clear();
        try{
            int h=windowBounds(wm).height();
            new QuickChat(this,text,typing,h).open(typing);
        }catch(WindowManager.BadTokenException|SecurityException e){launch(false);}
    }
    void menu(){
        LinearLayout l=line(this,true);l.setBackground(box(CARD,16));l.setPadding(d(6),d(6),d(6),d(6));
        l.addView(button(this,"文字聊天",BLUE,this::quick),-1,-2);
        l.addView(button(this,"完整聊天",0,()->launch(false)),-1,-2);
        l.addView(button(this,Capture.isActive()?"发送当前屏幕":"授权整个屏幕",0,()->{
            if(!Brain.ready()){toast("先在设置中配置 AI");return;}
            if(Capture.isActive())Capture.requestCapture();
            else launch(true);
        }),-1,-2);
        if(Capture.isActive())l.addView(button(this,"停止屏幕观察",0,()->stopService(new Intent(this,Capture.class))),-1,-2);
        l.addView(button(this,"换个动作",0,()->{clear();doll.play(pick(touch),false);}),-1,-2);
        l.addView(button(this,"隐藏到通知栏",0,()->{put("float","0");show();}),-1,-2);
        l.addView(button(this,"停止陪伴",0,()->{put("enabled","0");stopSelf();}),-1,-2);panel(l,166,9);
    }
    void bubble(String text){reply(text,false,text);}
    void errorReply(String message,String detail){
        if(extra instanceof QuickChat chat){chat.displayError(message,detail);return;}
        reply(message,false,message,detail);
    }
    void imageReply(String text){reply(text,true,text);}
    void reply(String text,boolean image,String fullText){
        reply(text,image,fullText,null);
    }
    void reply(String text,boolean image,String fullText,String errorDetail){
        if(doll==null||Capture.takingShot())return;
        if(extra instanceof QuickChat chat){chat.display(fullText);return;}
        if(image)doll.play(Voice.motion(text),false);
        int width=Math.min(d(image?250:222),maxX+pos.width-d(12));
        int padding=d(13);
        int room=Math.max(pos.y,maxY-pos.y)-d(76);
        TextView body=label(this,text,14,0xff14181f);
        int lines=Math.min(image?8:5,Math.max(1,room/Math.max(1,body.getLineHeight())));
        body.measure(View.MeasureSpec.makeMeasureSpec(width-2*padding,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
        boolean longReply=body.getLineCount()>lines;
        LinearLayout card=line(this,true);
        card.setBackground(box(0xfff3f6fb,14));
        card.setPadding(padding,d(10),padding,d(10));
        if(longReply){
            body.setMaxLines(lines);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        card.addView(body,-1,-2);
        if(longReply||errorDetail!=null){
            TextView more=label(this,errorDetail!=null?"查看详情  ›":"查看全文  ›",13,0xff284aae);
            more.setGravity(Gravity.END);more.setPadding(0,d(6),0,0);
            card.addView(more,-1,-2);
        }
        card.setOnClickListener(v->{
            if(errorDetail!=null)quick(fullText+"\n\n"+errorDetail,false);
            else quick(fullText,!longReply);
        });
        clear();
        WindowManager.LayoutParams p=params(width,-2);
        card.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
        p.x=Math.max(0,Math.min(maxX+pos.width-p.width,pos.x+(pos.width-p.width)/2));
        int above=pos.y-card.getMeasuredHeight()-d(8);
        p.y=above>=0?above:pos.y+pos.height+d(8);
        try{
            wm.addView(card,p);extra=card;
            timer.postDelayed(dismiss,longReply?45000L:image?30000L:12000L);
        }catch(WindowManager.BadTokenException|SecurityException ignored){}
    }
    void say(String text,boolean proactive){
        if(doll!=null){
            if(!writing)doll.play(Voice.motion(text),false);
            reply(Voice.parts(text)[0],false,text);
        }
        if(main==null&&(proactive||doll==null)){
            Notification n=new Notification.Builder(this,"say").setSmallIcon(R.drawable.moon).setContentTitle("哥伦比娅")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open()).setAutoCancel(true).build();
            try{getSystemService(NotificationManager.class).notify(12,n);}catch(Exception ignored){}
        }
    }
    void walk(int from,int to,int i){
        if(Capture.takingShot()||doll==null||dragging||extra!=null||!doll.current.equals("原地踏步"))return;
        move(from+(to-from)*i/48,pos.y);
        if(i<48)timer.postDelayed(()->walk(from,to,i+1),60);else save();
    }
    boolean due(String id,String hhmm,LocalDateTime now){
        try{
            long diff=Duration.between(LocalTime.parse(hhmm),now.toLocalTime()).toMinutes();
            String date=now.toLocalDate().toString();
            if(!date.equals(get("due"+id,""))&&diff>=0&&diff<10&&!now.toLocalTime().isBefore(LocalTime.parse(hhmm))){
                put("due"+id,date);return true;
            }
        }catch(Exception ignored){}return false;
    }
    void check(){
        long ms=System.currentTimeMillis();LocalDateTime now=LocalDateTime.now();
        boolean awake=getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();
        if(doll!=null){
            if(!awake&&writing)clear();
            if(!awake)doll.halt();
            else if(doll.getDrawable() instanceof android.graphics.drawable.AnimatedImageDrawable a&&!a.isRunning()&&!dragging)doll.play(pick(idle),true);
            if(awake&&!Capture.takingShot()&&flag("walk")&&!dragging&&extra==null&&ms-lastMove>120000){lastMove=ms;doll.play("原地踏步",false);walk(pos.x,pos.x>maxX/2?0:maxX,0);}
        }
        if(ms-num("attempt",0)>3600000&&!get("city","").isEmpty()){put("attempt",""+ms);Brain.fetch(get("city",""));}
        // Explicit timers remain local, on time, and never become AI instructions.
        boolean custom=false;
        for(String row:get("custom","").split("\n")){
            if(row.length()>6&&due(row,row.substring(0,5),now)){
                Moon.say(Conversation.custom(row.substring(6)),-1,true);
                custom=true;
            }
        }
        if(custom){put("lastCare",""+ms);return;}
        if(carePending||!quiet(ms)||!flag("enabled"))return;
        String slot=flag("daily")?Care.daily(now,id->now.toLocalDate().toString().equals(get("due"+id,""))):null;
        if(slot!=null){
            if(slot.equals("23:30")&&!awake)return;
        }else{
            if(!awake||!idleDue(now,ms)||ms<num("retryCare",0))return;
            slot=Care.IDLE;
        }
        carePending=true;
        started=ms;
        lastAtStart=lastChat();
        if(!Brain.ready()){
            completeCare(slot,Conversation.localCare(slot),new Diagnostics("本地关怀 · 未配置 AI"));
        }else if(!Brain.send(slot,new android.graphics.Bitmap[0],true,false))carePending=false;
    }
    boolean carePending;
    long started,lastAtStart;
    long lastChat(){return Math.max(num("last",0),num("lastReply",0));}
    boolean idleDue(LocalDateTime now,long ms){
        return flag("auto")&&lastChat()>0&&Care.idle(now.getHour(),ms-lastChat(),num("interval",120),flag("waiting"));
    }
    boolean quiet(long ms){
        boolean draft=main!=null&&((main.edit!=null&&main.edit.length()>0)||main.loadingPhotos!=null||!main.photos.isEmpty());
        return Care.quiet(ms,lastChat(),num("lastCare",0),busy||Brain.pending!=null||revealing!=-1||
            draft||writing||dragging||Capture.composing()||Capture.takingShot());
    }
    void completeCare(String slot,String content,Diagnostics trace){
        if(!carePending)return;
        carePending=false;
        long ms=System.currentTimeMillis();
        if(pet!=this||!flag("enabled")||!Care.current(ms,started,lastChat(),lastAtStart)||!quiet(ms))return;
        LocalDateTime now=LocalDateTime.now();
        boolean idle=Care.IDLE.equals(slot);
        if((idle||slot.equals("23:30"))&&(!getSystemService(PowerManager.class).isInteractive()
            ||getSystemService(KeyguardManager.class).isKeyguardLocked()))return;
        if(idle){
            if(!idleDue(now,ms))return;
        }else if(!flag("daily")||!slot.equals(Care.daily(now,id->false)))return;
        // A failed provider call must not turn into a canned message or a 30-second retry loop.
        if(!idle)put("due"+slot,now.toLocalDate().toString());
        if(content==null||content.trim().isEmpty()){
            put("retryCare",""+(ms+10*Care.MIN));
            return;
        }
        if(idle)put("waiting","1");
        put("lastCare",""+ms);
        Moon.say(content,-1,true,trace);
    }
    final Runnable tick=new Runnable(){public void run(){check();timer.postDelayed(this,30000);}};
    public void onDestroy(){timer.removeCallbacksAndMessages(null);remove();pet=null;super.onDestroy();if(main!=null)main.status();}
}
