package cn.moon.pet;
import static cn.moon.pet.Moon.*;
import static cn.moon.pet.Design.*;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.time.*;
import java.time.format.*;
import java.io.*;

public class Main extends Activity {
    LinearLayout root,history,page,bar;
    ScrollView scroll;
    Doll doll;
    TextView info,hint,bubble,sendBtn,floatBtn,title;
    EditText edit;
    static final int PICK_PHOTO=34,EXPORT_LOG=35,IMPORT_MEMORY=36,EXPORT_MEMORY=37;
    LinearLayout attachment;
    static final int MAX_PHOTOS=6;
    record Photo(Uri uri,Bitmap image){}
    final ArrayList<Photo> photos=new ArrayList<>();
    ArrayList<Uri> loadingPhotos;
    int limit=36;
    boolean pending;
    String screen="chat",draft="";
    final Runnable clock=new Runnable(){public void run(){status();ui.postDelayed(this,30000);}};
    final Runnable hide=()->{if(bubble!=null)bubble.setVisibility(View.GONE);if(hint!=null)hint.setVisibility(View.VISIBLE);};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null&&state.containsKey("memoryBoth"))memoryBoth=state.getBoolean("memoryBoth");
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=line(this,true);root.setGravity(Gravity.TOP);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,w)->{
                Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                showChatStage(!w.isVisible(WindowInsets.Type.ime()));
                return w;
            });
        }else{
            // adjustResize fits system bars and the keyboard on Android 9 and 10.
            Rect visible=new Rect();
            root.getViewTreeObserver().addOnGlobalLayoutListener(()->{
                root.getWindowVisibleDisplayFrame(visible);
                int covered=root.getRootView().getHeight()-visible.bottom;
                showChatStage(covered<d(100));
            });
        }
        setContentView(root);
        // Android 12 and 12L dispatch to onBackPressed() below.
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
        if(state!=null)draft=state.getString("draft","");
        chat();
        if(state!=null){
            ArrayList<Uri> saved=Build.VERSION.SDK_INT>=33
                ?state.getParcelableArrayList("photos",Uri.class):state.getParcelableArrayList("photos");
            if(saved!=null&&!saved.isEmpty())loadPhotos(saved);
        }
        if(!prefs.contains("learn"))put("learn","1");
        if(!prefs.contains("walk"))put("walk","1");
        if(!prefs.contains("daily"))put("daily","1");
        if(!get("city","").isEmpty()&&weather().isEmpty())Brain.fetch(get("city",""));
    }
    private void showChatStage(boolean show){
        if(doll!=null&&doll.getParent() instanceof View stage)stage.setVisibility(show?View.VISIBLE:View.GONE);
    }
    public void onNewIntent(Intent intent){super.onNewIntent(intent);if(!screen.equals("chat"))chat();}
    @Override protected void onResume(){
        super.onResume();main=this;
        if(doll!=null)doll.play("待机呼吸",true);
        if(pending){pending=false;if(Settings.canDrawOverlays(this))enable(true);else toast("未授予悬浮窗权限，仍可在应用内聊天");}
        if(pet!=null)pet.syncOverlay();
        ui.removeCallbacks(clock);clock.run();refresh();
    }
    @Override protected void onPause(){
        if(main==this)main=null;
        ui.removeCallbacks(clock);if(doll!=null)doll.halt();
        if(pet!=null)pet.syncOverlay();
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(memoryBoth!=null)state.putBoolean("memoryBoth",memoryBoth);
        state.putString("draft",edit==null?draft:edit.getText().toString());
        ArrayList<Uri> saved=new ArrayList<>();
        for(Photo photo:photos)saved.add(photo.uri);
        if(loadingPhotos!=null)saved.addAll(loadingPhotos);
        state.putParcelableArrayList("photos",saved);
    }
    @Override public void onDestroy(){
        loadingPhotos=null;photos.clear();
        if(Capture.active!=null)Capture.active.hostGone(this);
        super.onDestroy();
    }
    @Override public void onBackPressed(){back();}
    void back(){if(screen.equals("chat"))moveTaskToBack(true);else if(screen.equals("settings"))chat();else settings();}
    void enable(boolean floating){
        put("float",floating?"1":"0");
        boolean ask=Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            !=android.content.pm.PackageManager.PERMISSION_GRANTED&&!flag("asked");
        if(ask){put("asked","1");requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},7);}
        startForegroundService(new Intent(this,PetService.class));
        if(floating){toast("返回桌面可见 · 长按打开菜单");if(!ask)moveTaskToBack(true);}
        else toast("已开启后台陪伴");
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==7&&flag("float"))moveTaskToBack(true);
    }
    void floating(){
        if(!Settings.canDrawOverlays(this)){
            new AlertDialog.Builder(this).setTitle("允许桌宠悬浮").setMessage("请在系统设置找到「哥伦比娅」，允许显示在其他应用上层，再返回。悬浮功能不会读取屏幕。")
             .setNegativeButton("取消",null).setPositiveButton("去设置",(a,b)->{
                 pending=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
                 catch(Exception e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
             }).show();
        }else enable(true);
    }
    void reset(String key){
        if(edit!=null)draft=edit.getText().toString();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
        root.requestFocus();ui.removeCallbacks(hide);screen=key;root.removeAllViews();
        info=hint=bubble=title=floatBtn=sendBtn=null;doll=null;edit=null;history=null;attachment=null;
        bar=line(this,false);bar.setPadding(d(10),d(7),d(6),d(7));root.addView(bar,-1,-2);
    }
    TextView strong(String text,int size){TextView t=label(this,text,size,FG);t.setTypeface(Typeface.DEFAULT_BOLD);return t;}
    void chat(){
        reset("chat");
        LinearLayout names=line(this,true);names.setPadding(d(8),0,0,0);names.addView(strong("哥伦比娅",18));
        info=label(this,"",12,MUTED);names.addView(info);flex(bar,names);
        floatBtn=button(this,"悬浮",0,this::floating);bar.addView(floatBtn);
        bar.addView(button(this,"记忆",0,this::memory));bar.addView(button(this,"设置",0,this::settings));
        FrameLayout stage=new FrameLayout(this);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{BG,0xff1b2330});bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);bg.setGradientCenter(.5f,.95f);bg.setGradientRadius(d(238));stage.setBackground(bg);
        root.addView(stage,-1,Math.min(d(258),getResources().getDisplayMetrics().heightPixels*29/100));
        doll=new Doll(this);stage.addView(doll,new FrameLayout.LayoutParams(d(250),-1,Gravity.CENTER));
        hint=label(this,"",12,MUTED);hint.setPadding(d(14),d(7),d(8),0);stage.addView(hint,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
        bubble=label(this,"",14,0xff14181f);bubble.setMaxLines(3);bubble.setEllipsize(TextUtils.TruncateAt.END);bubble.setMaxWidth(d(300));bubble.setBackground(box(0xfff3f6fb,15));bubble.setElevation(d(4));bubble.setPadding(d(14),d(8),d(14),d(8));bubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);bp.topMargin=d(15);stage.addView(bubble,bp);

        View stagePet=doll;
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            float ratio=Math.max(-1000,Math.min(1000,num("stagePosition",0)))/1000f;
            stagePet.setTranslationX(ratio*stageLimit(stage,stagePet));
        });
        doll.setOnTouchListener(new View.OnTouchListener(){
            float x,y,offset;boolean active,moved;
            final int slop=ViewConfiguration.get(Main.this).getScaledTouchSlop();
            public boolean onTouch(View v,MotionEvent e){
                int action=e.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    x=e.getRawX();y=e.getRawY();offset=v.getTranslationX();active=true;moved=false;
                    return true;
                }
                if(!active)return true;
                float max=stageLimit(stage,v);
                if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP){
                    float dx=e.getRawX()-x;
                    if(!moved&&Math.hypot(dx,e.getRawY()-y)>=slop){moved=true;doll.play("被拎起悬空",true);}
                    if(moved)v.setTranslationX(Math.max(-max,Math.min(max,offset+dx)));
                }
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                    active=false;
                    if(moved){
                        doll.play("原地蹲下",false);
                        if(max>0)put("stagePosition",String.valueOf(Math.round(v.getTranslationX()/max*1000)));
                    }else if(action==MotionEvent.ACTION_UP){doll.play(pick(touch),false);speak(Voice.touchLine());}
                }
                return true;
            }
        });
        scroll=new ScrollView(this);scroll.setFillViewport(true);history=line(this,true);history.setGravity(Gravity.BOTTOM);history.setPadding(d(14),d(8),d(14),d(8));scroll.addView(history);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        attachment=line(this,false);attachment.setPadding(d(12),d(6),d(8),d(6));
        attachment.setBackgroundColor(0xff121822);root.addView(attachment,-1,-2);
        LinearLayout row=line(this,false);row.setPadding(d(8),d(8),d(12),d(12));row.setBackgroundColor(0xff121822);root.addView(row,-1,-2);
        TextView plus=button(this,"＋",0,this::more);plus.setTextSize(23);plus.setContentDescription("看屏与表情");row.addView(plus);
        TextView pick=button(this,"图片",CARD,this::pickPhoto);
        pick.setContentDescription("从相册选择图片");row.addView(pick);gap(row,6);
        edit=input(this,draft,"和她说点什么…",true);edit.setMaxLines(4);edit.setMinLines(1);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        flex(row,edit);gap(row,8);sendBtn=button(this,"发送",BLUE,this::submit);row.addView(sendBtn);
        edit.setOnFocusChangeListener((v,f)->{if(f)scroll.postDelayed(()->{if(history!=null)scroll.fullScroll(View.FOCUS_DOWN);},330);});
        showAttachment();status();refresh();root.requestApplyInsets();
    }
    float stageLimit(View stage,View view){return Math.max(0,(stage.getWidth()-view.getHeight()*.62f)/2);}
    void pickPhoto(){
        if(loadingPhotos!=null)return;
        int remaining=MAX_PHOTOS-photos.size();
        if(remaining==0){toast("一次最多 6 张，请先移除一张");return;}
        if(Build.VERSION.SDK_INT>=33 || (Build.VERSION.SDK_INT>=30
                && android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R)>=2)){
            Intent intent=new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            if(remaining>1)intent.putExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX,remaining);
            try{
                startActivityForResult(intent,PICK_PHOTO);
                return;
            }catch(ActivityNotFoundException ignored){ /* Try the system document picker below. */ }
        }
        Intent documents=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,remaining>1);
        try{startActivityForResult(documents,PICK_PHOTO);}
        catch(ActivityNotFoundException ex){toast("未找到可用的图片选择器");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==IMPORT_MEMORY || code==EXPORT_MEMORY){
            if(result!=RESULT_OK || data==null || data.getData()==null)return;
            if(memoryBoth==null||memoryBoth!=Intimacy.enabled()){toast("页面或模式已变更，请重新操作");return;}
            final boolean both=memoryBoth;
            memoryBoth=null;
            Uri file=data.getData();
            pool.execute(()->{
                try{
                    if(code==EXPORT_MEMORY){
                        MemoryFile.exportFile(getContentResolver(),file,both);
                        ui.post(()->toast("长期记忆已导出"));
                    }else{
                        MemoryArchive entries=MemoryFile.readFile(getContentResolver(),file,both);
                        ui.post(()->{
                            if(isFinishing() || isDestroyed())return;
                            if(both!=Intimacy.enabled())return;
                            confirm("合并普通记忆 "+entries.normal.size()+" 条"+(both?"、亲密记忆 "+entries.extra.size()+" 条":"（仅导入普通记忆）")+"？保留现有内容，各区独立去重并合并置顶状态。",()->pool.execute(()->{
                                try{
                                    MemoryFile.merge(entries,both);
                                    ui.post(()->{if(!isDestroyed() && screen.equals("memory"))memory();toast("长期记忆已合并");});
                                }catch(Exception e){ui.post(()->toast("记忆保存失败"));}
                            }));
                        });
                    }
                }catch(Exception e){ui.post(()->toast("无法读写记忆文件，请检查文件格式、大小和权限"));}
            });
            return;
        }
        if(code==EXPORT_LOG){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)Diagnostics.export(data.getData());
            return;
        }
        if(code!=PICK_PHOTO||result!=RESULT_OK||data==null)return;
        ArrayList<Uri> picked=new ArrayList<>();
        ClipData items=data.getClipData();
        if(items!=null){
            for(int i=0;i<items.getItemCount();i++)picked.add(items.getItemAt(i).getUri());
        }else if(data.getData()!=null)picked.add(data.getData());
        loadPhotos(picked);
    }
    static Bitmap decodePhoto(Uri uri,int limit)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException("图片来源不可用");
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.getContentResolver(),uri),(decoder,info,source)->{
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
            int w=info.getSize().getWidth(),h=info.getSize().getHeight(),edge=Math.max(w,h);
            if(edge>limit)decoder.setTargetSize(Math.max(1,(int)((long)w*limit/edge)),Math.max(1,(int)((long)h*limit/edge)));
        });
    }
    void loadPhotos(ArrayList<Uri> picked){
        if(loadingPhotos!=null||picked.isEmpty())return;
        if(picked.size()+photos.size()>MAX_PHOTOS){toast("一次最多选 6 张图片");return;}
        int edge=photos.size()+picked.size()==1?2048:1536;
        loadingPhotos=picked;showAttachment();
        pool.execute(()->{
            ArrayList<Photo> decoded=new ArrayList<>();
            for(Uri uri:picked){
                try{decoded.add(new Photo(uri,decodePhoto(uri,edge)));}
                catch(Exception|OutOfMemoryError e){break;}
            }
            ui.post(()->{
                if(isDestroyed()||loadingPhotos!=picked)return;
                loadingPhotos=null;
                if(decoded.size()!=picked.size())toast("第 "+(decoded.size()+1)+" 张图片无法读取，请重新选择这一组");
                else photos.addAll(decoded);
                showAttachment();
            });
        });
    }
    void previewPhoto(Photo photo){
        int index=photos.indexOf(photo);
        ScreenNote.ZoomImage viewer=new ScreenNote.ZoomImage(this,photo.image);
        viewer.setContentDescription("待发送图片，双击缩放");
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("第 "+(index+1)+" 张  /  共 "+photos.size()+" 张")
            .setView(viewer).setPositiveButton("返回编辑",null)
            .setNegativeButton("移除这张",(dialog,i)->{photos.remove(photo);showAttachment();});
        if(index>0)b.setNeutralButton("移到最前",(dialog,i)->{photos.remove(photo);photos.add(0,photo);showAttachment();});
        b.show();
    }
    void showAttachment(){
        if(attachment==null)return;
        attachment.removeAllViews();
        boolean loading=loadingPhotos!=null;
        attachment.setVisibility(photos.isEmpty()&&!loading?View.GONE:View.VISIBLE);
        edit.setHint(photos.isEmpty()?(Intimacy.enabled()?"18+ · 亲密对话…":"和她说点什么…"):"配点文字，也可以留空");
        if(loading){
            flex(attachment,label(this,"正在读取 "+loadingPhotos.size()+" 张图片…",13,MUTED));
            attachment.addView(button(this,"取消",0,()->{loadingPhotos=null;showAttachment();}));
        }else if(!photos.isEmpty()){
            HorizontalScrollView strip=new HorizontalScrollView(this);
            LinearLayout row=line(this,false);strip.addView(row);flex(attachment,strip);
            for(int i=0;i<photos.size();i++){
                Photo photo=photos.get(i);
                FrameLayout tile=new FrameLayout(this);tile.setBackground(box(BG,10));
                ImageView thumb=new ImageView(this);thumb.setImageBitmap(photo.image);
                thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
                tile.addView(thumb,-1,-1);
                TextView badge=label(this,String.valueOf(i+1),12,Color.WHITE);
                badge.setGravity(Gravity.CENTER);badge.setBackground(box(BLUE,10));
                tile.addView(badge,d(20),d(20));tile.setContentDescription("第 "+(i+1)+" 张，点按预览、调整顺序或移除");
                tile.setOnClickListener(v->previewPhoto(photo));
                row.addView(tile,d(68),d(62));gap(row,6);
            }
            LinearLayout actions=line(this,true);
            TextView total=label(this,photos.size()+" / "+MAX_PHOTOS+"  ·  点图编辑",12,MUTED);
            total.setGravity(Gravity.CENTER);actions.addView(total,-1,-2);
            actions.addView(button(this,photos.size()==1?"移除":"全部移除",0,()->{photos.clear();showAttachment();}),-1,-2);
            attachment.addView(actions,-2,-2);
        }
        status();
    }
    void submit(){
        if(busy||loadingPhotos!=null)return;
        String q=stripWhitespace(edit.getText().toString());
        if(!photos.isEmpty()){
            if(!Brain.ready()){toast("请先配置支持图片的 AI，草稿会保留");api();return;}
            Bitmap[] frames=new Bitmap[photos.size()];
            for(int i=0;i<frames.length;i++)frames[i]=photos.get(i).image;
            if(!Brain.send(q,frames,false,true))return;
            photos.clear();showAttachment();
        }else{
            if(q.isEmpty())return;
            Brain.send(q,null,false);
        }
        edit.setText("");draft="";
    }
    void more(){
        String screenItem=Capture.isActive()?"发送当前屏幕给哥伦比娅":"授权整个屏幕";
        new AlertDialog.Builder(this).setItems(new String[]{screenItem,"停止屏幕观察","表情相册 · "+faces.length()+" 张","记一件事","配置 AI","重看最近图片"},(a,i)->{
            if(i==0){
                if(!Brain.ready()){toast("需要先配置支持图片的模型");api();}
                else if(Capture.isActive())Capture.requestCapture();
                else startActivity(new Intent(this,Look.class));
            }
            if(i==1){if(Capture.isActive())stopService(new Intent(this,Capture.class));else toast("屏幕观察尚未开启");}
            if(i==2)album();if(i==3)fact(FactStore.text(),-1,"",false);if(i==4)api();if(i==5)Review.show(this);
        }).show();
    }
    void album(){
        GridView grid=new GridView(this);grid.setNumColumns(3);grid.setVerticalSpacing(d(8));grid.setPadding(d(12),d(12),d(12),d(12));
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return faces.length();}
            public Object getItem(int i){return faces.optString(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup p){
                ImageView v=old==null?new ImageView(Main.this):(ImageView)old;
                v.setLayoutParams(new AbsListView.LayoutParams(-1,d(92)));v.setImageBitmap(sticker(i));v.setContentDescription(faces.optString(i));return v;
            }
        });
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("表情相册").setView(grid).setNegativeButton("关闭",null).show();
        grid.setOnItemClickListener((p,v,i,id)->{dialog.dismiss();new AlertDialog.Builder(this).setTitle(faces.optString(i)).setIcon(new BitmapDrawable(getResources(),sticker(i))).setPositiveButton("发给她",(a,b)->{if(!busy){String q="[表情 · "+faces.optString(i)+"]";Brain.send(q,null,false);}}).setNegativeButton("取消",null).show();});
    }
    void speak(String text){
        if(bubble==null)return;
        hint.setVisibility(View.INVISIBLE);bubble.setText(text);bubble.setVisibility(View.VISIBLE);
        bubble.setOnClickListener(v->{
            hide.run();
            new AlertDialog.Builder(this).setTitle("哥伦比娅").setMessage(text).setPositiveButton("关闭",null).show();
        });
        ui.removeCallbacks(hide);ui.postDelayed(hide,text.length()>45||text.contains("\n")?12000:4500);
    }
    void act(String text){
        if(doll==null)return;
        doll.play(Voice.motion(text),false);speak(text);
    }
    void status(){
        if(info!=null)info.setText(busy?"正在想…":Brain.ready()?"AI 已配置":"本地互动 · 未接入 AI");
        if(hint!=null)hint.setText(state()+"\n"+weather());
        if(floatBtn!=null)floatBtn.setText(pet!=null&&flag("float")?"回桌面":"悬浮");
        if(sendBtn!=null){boolean enabled=!busy&&loadingPhotos==null;sendBtn.setEnabled(enabled);sendBtn.setAlpha(enabled?1:.5f);}
    }
    void refresh(){
        status();if(history==null)return;history.removeAllViews();
        try(Cursor c=db.rawQuery("select id,kind,body,stamp,face from (select * from entries where kind!='fact' "+(Intimacy.enabled()?"":"AND kind NOT IN ('intimate_me','intimate_her','intimate_photo','intimate_screen','intimate_photoReply','intimate_screenReply') ")+"order by id desc limit "+(limit+1)+") order by id",null)){
            long prev=0;
            if(c.getCount()>limit){c.moveToFirst();history.addView(button(this,"查看更早消息",0,()->{limit+=40;int h=history.getHeight(),y=scroll.getScrollY();refresh();scroll.post(()->{if(history!=null)scroll.scrollTo(0,history.getHeight()-h+y);});}),-1,-2);}
            while(c.moveToNext()){
                long id=c.getLong(0),ts=c.getLong(3);
                FactStore source=FactStore.message(c.getString(1));
                String k=c.getString(1).replaceFirst("^intimate_",""),s=ChatTone.display(k,c.getString(2));boolean me=k.equals("me")||k.equals("screen")||k.equals("photo");
                if(ts-prev>900000){TextView date=label(this,Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MM月dd日  HH:mm")),12,MUTED);date.setGravity(Gravity.CENTER);history.addView(date,-1,d(34));}
                prev=ts;
                LinearLayout wrap=line(this,true);wrap.setGravity(me?Gravity.RIGHT:Gravity.LEFT);
                String[] chunks=k.equals("her")?Voice.parts(s):new String[]{s};
                for(int part=0;part<chunks.length;part++){
                if(part>0&&id==revealing)break;
                if(part>0)gap(wrap,6);
                TextView t=label(this,chunks[part],15,k.equals("error")?PINK:FG);t.setBackground(box(me?BLUE:0xff202937,16));t.setPadding(d(14),d(10),d(14),d(10));t.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels*.79));
                t.setOnLongClickListener(v->{new AlertDialog.Builder(this).setItems(new String[]{"复制","加入长期记忆","删除这条消息"},(a,i)->{
                    if(i==0)getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("消息",s));
                    if(i==1)Memo.choose(this,source,id,s);if(i==2){Review.clear();Scene.clear();db.delete("entries","id=?",new String[]{""+id});refresh();}
                }).show();return true;});
                NativeSearch.links(t);
                wrap.addView(t,-2,-2);
                }
                if(k.equals("error")){
                    Runnable details=()->ApiErrors.show(this,ApiErrors.lookup(id));
                    wrap.getChildAt(0).setOnClickListener(v->details.run());
                    wrap.addView(button(this,"查看详情  ›",0,details),-2,-2);
                }
                int f=c.getInt(4);
                if(me&&s.startsWith("[表情 · ")&&s.endsWith("]"))f=Brain.face(s.substring("[表情 · ".length(),s.length()-1));
                if(f>=0&&id!=revealing){ImageView img=new ImageView(this);img.setImageBitmap(sticker(f));wrap.addView(img,d(104),d(104));}
                history.addView(wrap,-1,-2);gap(history,10);
            }
        }
        scroll.post(()->{if(history!=null)scroll.scrollTo(0,history.getHeight());});
    }

    void section(String id,String name){
        reset(id);bar.addView(button(this,"‹ 返回",0,this::back));
        if(id.equals("relationship")){
            LinearLayout heading=line(this,false);
            heading.setGravity(Gravity.CENTER);
            TextView prefix=strong("称呼与",18);
            prefix.setOnLongClickListener(v->{new Persona(this).run();return true;});
            heading.addView(prefix);
            TextView word=strong("关系",18);
            word.setOnClickListener(new View.OnClickListener(){
                private int taps;
                public void onClick(View view){
                    if(++taps==5){taps=0;confirmIntimacy();}
                }
            });
            heading.addView(word);
            flex(bar,heading);
        }else{
            TextView title=strong(name,18);title.setGravity(Gravity.CENTER);flex(bar,title);
        }
        gap(bar,66);
        scroll=new ScrollView(this);root.addView(scroll,-1,-1);page=line(this,true);page.setGravity(Gravity.TOP);page.setPadding(d(18),d(4),d(18),d(42));scroll.addView(page);
    }
    void note(String text){TextView t=label(this,text,13,MUTED);t.setPadding(d(3),d(7),d(3),d(12));page.addView(t,-1,-2);}
    void item(String text,Runnable r){TextView v=button(this,text,CARD,r);v.setGravity(Gravity.CENTER_VERTICAL);v.setMinHeight(d(53));v.setPadding(d(15),d(11),d(14),d(11));page.addView(v,-1,-2);gap(page,9);}
    void primary(String text,Runnable r){gap(page,14);page.addView(button(this,text,BLUE,r),-1,d(50));}
    EditText field(String name,String value,String hint,boolean multi){
        gap(page,10);page.addView(label(this,name,14,MUTED));gap(page,6);EditText e=input(this,value,hint,multi);page.addView(e,-1,-2);return e;
    }
    void toggle(String key,String name){
        Switch v=new Switch(this);v.setText(name);v.setTextSize(15);v.setTextColor(FG);v.setChecked(flag(key));v.setOnCheckedChangeListener((b,on)->{put(key,on?"1":"0");if(!on&&(key.equals("plus_images")||key.equals("vision_review")))Review.clear();});page.addView(v,-1,d(52));
    }
    void confirmIntimacy(){
        if(busy||Brain.pending!=null){toast("请等待当前回复");return;}
        boolean enabling=!Intimacy.enabled();
        new AlertDialog.Builder(this).setTitle(enabling?"切换对话方式？":"恢复默认对话？")
            .setMessage(enabling?"仅限成年人。你扮演旅行者，与她都是成年人，彼此非常亲密。她会按自己的意愿用含蓄的台词或（动作）回应，也可以主动亲近，双方都可以随时停下。模型仍可能拒绝。\n\n模型建议：推荐使用 GPT 系列。使用 DeepSeek、Qwen（通义千问）等模型时，部分亲密请求可能被拦截，影响互动体验。实际效果取决于模型版本和服务商。\n\n普通长期记忆继续生效，亲密对话新增的记忆单独保存，可在记忆页管理自动写入。关闭模式只隐藏，不删除。文字、截图或相册图片及相关记忆会发给所选 AI（包括视觉模型），保存在本机，并可出现在浮窗、诊断及导出日志中。关闭会隐藏这些消息，再开启可继续。清空聊天会同时删除两种模式的记录。":"关闭后隐藏本区记录，不会删除。")
            .setNegativeButton("取消",null)
            .setPositiveButton(enabling?"我已满 18 岁，开启":"关闭",(dialog,which)->{
                if(busy||Brain.pending!=null){toast("请等待当前回复");return;}
                finishReply();
                if(!enabling)Scene.clear();
                Review.clear();put(Intimacy.KEY,enabling?"1":"0");
            }).show();
    }
    void settings(){
        section("settings","设置");note("哥伦比娅   /   Plus "+BuildConfig.VERSION_NAME);
        item("AI 接口与模型                                   ›",this::api);
        item("人设与角色卡                                      ›",new Persona(this));
        item("称呼与关系                                        ›",this::relationship);
        item("长期记忆                                            ›",this::memory);
        item("桌宠与悬浮窗                                    ›",this::overlay);
        item("主动聊天、天气与提醒                     ›",this::care);
        item("聊天日志与诊断                              ›",this::diagnostics);
        note("记忆和聊天记录保存在这台手机。配置 AI 后，你选择的服务会收到聊天所需的上下文，包括称呼与关系、相关记忆、近期对话、时间、电量和天气。屏幕观察首次授权后默认保持 30 分钟，期间可跨应用截图，确认发送后才上传。");
        note("诊断记录"+(flag("diagnostics")?"已开启":"已关闭")+"。开启后会在本机保存模型请求和返回的文字，可在「聊天日志与诊断」中管理。");
        item("清空聊天记录",()->confirm("删除两种模式的全部聊天记录和诊断信息？长期记忆会保留。",()->{Review.clear();Scene.clear();db.delete("entries","kind!='fact'",null);prefs.edit().remove("session").apply();toast("已清空对话");}));
        note("返回上一页时，输入框里的更改需要先保存。开关即时生效。");
    }
    void confirm(String s,Runnable r){new AlertDialog.Builder(this).setMessage(s).setNegativeButton("取消",null).setPositiveButton("确定",(a,b)->{if(!busy&&Brain.pending==null)r.run();else toast("请等待当前回复");}).show();}
    String val(EditText v){return v.getText().toString().trim();}
    void diagnostics(){
        section("diagnostics","聊天日志与诊断");
        toggle("diagnostics","在本机记录 AI 请求与回复详情");
        note("开启后记录关系称呼、相关记忆、近期对话、模型返回、处理过程和报错。关闭后只保留普通聊天记录及已有诊断信息。");
        primary(Intimacy.enabled()?"导出全部聊天日志":"导出普通聊天日志",()->{
            if(Diagnostics.exporting){toast("正在导出，请稍候");return;}
            new AlertDialog.Builder(this).setTitle(Intimacy.enabled()?"导出全部聊天与诊断信息？":"导出普通聊天与诊断信息？")
                .setMessage("将保存为明文 TXT，包含私人对话、关系称呼和发给模型的记忆。应用会排除图片数据和接口密钥，分享前仍请检查敏感内容。")
                .setNegativeButton("取消",null).setPositiveButton("选择保存位置",(dlg,i)->{
                    String name="哥伦比娅-聊天诊断-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))+".txt";
                    try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain").putExtra(Intent.EXTRA_TITLE,name),EXPORT_LOG);}
                    catch(ActivityNotFoundException e){toast("未找到系统文件保存工具");}
                }).show();
        });
        note("只导出当前可见的对话。每条回复下有对应的诊断详情。升级前或关闭记录时的消息无法补录接口数据。");
        note("排查时先找问题回复，比较「模型正文（处理前）」和聊天原文，再核对关系称呼、相关记忆和请求中的对话历史。");
        note("点失败消息下的「查看详情」可查看服务商原文。错误详情随失败消息保存在本机，关闭诊断也能查看。删除消息或清空诊断可移除详情。");
        note("历史请求可能包含后来删除的对话或记忆。可单独清空诊断信息，清空聊天也会删除全部诊断。已经导出的文件需自行保管。");
        item("仅清空诊断信息",()->confirm("保留聊天和记忆，删除本机全部请求与回复详情？",()->{
            db.delete("diagnostics",null,null);db.delete("error_details",null,null);toast("诊断信息已清空");
        }));
    }
    void api(){new AiSettings(this);}
    void relationship(){
        section("relationship","称呼与关系");
        EditText rel=field("她怎么称呼你、你们是什么关系",Persona.relation(),"例如：叫我小月，我们是好朋友",true);
        rel.setMinLines(3);
        note("这里只设置你们之间的称呼和关系。留空恢复为旅行者「空」。完整人设请到「人设与角色卡」中编辑。");
        primary("保存关系",()->{
            String value=stripWhitespace(rel.getText().toString());
            put("relation",value.isEmpty()?"自然相处":value);
            toast("关系已保存");settings();
        });
    }
    Boolean memoryBoth;
    void memoryDocument(boolean export){
        memoryBoth=Intimacy.enabled();
        Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
        if(export)intent.putExtra(Intent.EXTRA_TITLE,"哥伦比娅-长期记忆.json");
        try{startActivityForResult(intent,export?EXPORT_MEMORY:IMPORT_MEMORY);}
        catch(ActivityNotFoundException e){toast("未找到文件选择器");}
    }
    void memory(){memory(FactStore.text());}
    void memory(FactStore store){
        if(!store.visible()){memory(FactStore.NORMAL);return;}
        boolean intimate=store==FactStore.PRIVATE;
        section("memory",intimate?"亲密记忆 · 18+":"长期记忆");
        if(Intimacy.enabled())item(intimate?"查看普通记忆   ›":"查看亲密记忆（18+）   ›",
            ()->memory(intimate?FactStore.NORMAL:FactStore.PRIVATE));
        note("重要约定未提取时可能额外请求一次 AI，仅使用本区近期文字。长按聊天消息可多选总结或保留原文。");
        toggle(store.learnKey,intimate?"自动记住亲密对话中的重要信息":"自动记住重要信息");
        note(intimate?"普通记忆仍生效，这里的记忆在开启 18+ 后用于主动文字和图片对话。可说“记住……”或手动添加；自动提取取决于模型。关闭模式只隐藏，清空聊天不删除。开启时导出会同时包含两区记忆。"
            :"普通记忆在两种文字模式下都生效。可说“记住我喜欢下雨天”。置顶优先提供给 AI，删除记忆不删除原文。");
        item(intimate?"＋  添加亲密记忆":"＋  添加记忆",()->fact(store,-1,"",false));
        boolean both=Intimacy.enabled();
        item(both?"导出全部长期记忆":"导出长期记忆",()->confirm(both?
            "普通和亲密记忆及置顶状态将一起写入一个明文 JSON，含私人内容，请妥善保管。":"仅导出普通记忆和置顶状态，文件为明文 JSON。",
            ()->{if(both==Intimacy.enabled())memoryDocument(true);}));
        item("导入长期记忆",()->memoryDocument(false));
        try(Cursor c=db.rawQuery(store.list,null)){
            if(c.getCount()==0)note(intimate?"还没有亲密记忆。":"还没有记忆。你们的故事从这里开始。");
            while(c.moveToNext()){
                long id=c.getLong(0);String s=c.getString(1);boolean pin=c.getInt(2)==1;
                item((pin?"★  ":"")+s,()->fact(store,id,s,pin));
            }
        }
        if(!get("relation","").isEmpty())note("称呼和关系请在「称呼与关系」中设置。");
        String label=intimate?"亲密长期记忆":"普通长期记忆";
        gap(page,10);item("清空"+label,()->confirm("只删除"+label+"？此操作不可撤销。",()->{
            if(store.visible()){db.delete(store.table,FactStore.FACT,null);memory(store);}
        }));
    }
    void fact(FactStore store,long id,String s,boolean pin){
        if(!store.visible())return;
        LinearLayout l=line(this,true);l.setPadding(d(20),d(8),d(20),0);EditText e=input(this,s,"想让她记住什么？",true);e.setMaxLines(7);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(400)});l.addView(e,-1,-2);
        CheckBox check=new CheckBox(this);check.setText("置顶");check.setChecked(pin);l.addView(check);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(store==FactStore.PRIVATE?"亲密记忆 · 18+":"普通长期记忆").setView(l).setNegativeButton("取消",null).setPositiveButton("保存",(a,i)->{
            if(!store.visible()||val(e).isEmpty())return;
            int p=check.isChecked()?1:0;
            if(id<0)db.execSQL(store.insert,new Object[]{val(e),System.currentTimeMillis(),p});
            else db.execSQL(store.update,new Object[]{val(e),p,id});
            if(screen.equals("memory"))memory(store);else toast("记住了");
        });
        if(id>=0)b.setNeutralButton("忘记",(a,i)->confirm("忘记这条记忆？",()->{
            if(store.visible()){db.delete(store.table,FactStore.BY_ID,new String[]{""+id});memory(store);}
        }));
        b.show();
    }
    void overlay(){
        section("overlay","桌宠与悬浮窗");
        note("轻点悬浮回复，双击互动，拖动换位置，长按打开菜单。进入应用后悬浮宠物会暂时收起。");
        TextView size=strong("桌宠大小  "+num("size",164)+" dp",16);page.addView(size);SeekBar slider=new SeekBar(this);slider.setMax(140);slider.setProgress((int)num("size",164)-92);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int i,boolean user){size.setText("桌宠大小  "+(i+92)+" dp");put("size",""+(i+92));}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
        });page.addView(slider,-1,d(50));
        toggle("walk","偶尔在屏幕上走动");toggle("boot","开机恢复上次运行状态");
        EditText screenMinutes=field("屏幕观察保持时长（分钟）",get("screen_minutes","30"),"5 至 120，默认 30",false);
        screenMinutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        primary("保存屏幕观察设置",()->{
            int n;try{n=Integer.parseInt(val(screenMinutes));if(n<5||n>120)throw new Exception();}
            catch(Exception ex){toast("屏幕观察时长应为 5 至 120 分钟");return;}
            put("screen_minutes",""+n);toast("屏幕观察时长已保存："+n+" 分钟");
        });
        primary("开启悬浮桌宠",this::floating);gap(page,10);
        item("仅运行后台陪伴",()->enable(false));item("停止悬浮和后台陪伴",()->{put("enabled","0");stopService(new Intent(this,PetService.class));toast("已停止");});
        item("系统应用设置",()->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
        note("澎湃 OS 如限制后台运行，可在权限管理中允许悬浮窗、后台弹出界面、自启动，省电策略选无限制。");
    }
    void care(){
        section("care","陪伴与提醒");
        note("后台状态 · "+(pet==null?"已停止":"运行中")+"。需开启悬浮桌宠或后台陪伴。");
        toggle("auto","主动聊天与记忆关怀");
        note("08:00–23:00 亮屏解锁时，按最后一次对话结束后的间隔主动问候。你回复前不重复追问。");
        EditText min=field("多久没聊天后主动找你（分钟）",get("interval","120"),"10 至 1440",false);min.setInputType(InputType.TYPE_CLASS_NUMBER);
        toggle("daily","早晚安、用餐作息与喝水提醒");
        note("主动问候和作息提醒使用近期普通对话。已配置 AI 时会消耗接口额度，未配置时使用本地台词。聊天中或输入时不打断；作息提醒等对话停顿 3 分钟，超过 10 分钟不补发。自定义事项仍按时本地提醒。");
        EditText custom=field("每日自定义提醒 · 每行一条",get("custom",""),"14:30 午休结束\n20:00 记得散步",true);
        EditText city=field("天气城市",get("city",""),"如 上海，留空关闭",false);
        note("使用 Open-Meteo 查询城市天气，不读取定位。后台提醒受系统休眠限制，可能延迟。");
        primary("保存陪伴设置",()->{
            int n;try{n=Integer.parseInt(val(min));if(n<10||n>1440)throw new Exception();}catch(Exception ex){toast("间隔应为 10 至 1440 分钟");return;}
            if(!val(custom).isEmpty())for(String s:val(custom).split("\n"))if(!s.matches("([01]\\d|2[0-3]):[0-5]\\d .+")){toast("提醒格式为 14:30 午休结束");return;}
            put("interval",""+n);put("custom",val(custom));put("city",val(city));put("weather","");put("meteo","0");put("attempt",""+System.currentTimeMillis());Brain.fetch(val(city));toast("已保存");settings();
        });
        gap(page,10);item("仅开启后台陪伴",()->enable(false));
    }
}
