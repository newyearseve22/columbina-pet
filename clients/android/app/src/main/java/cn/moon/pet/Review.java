package cn.moon.pet;

import android.app.AlertDialog;
import android.graphics.*;
import android.widget.*;
import static cn.moon.pet.Moon.*;

// Only the UI thread owns the cache. Never attach an earlier picture to a text request.
final class Review {
    private static Bitmap[] last;
    private static long reply,deadline;
    private static int generation;
    private static final Runnable expiry=Review::clear;
    static boolean enabled(){return flag("vision_review")&&flag("plus_images");}
    static void clear(){generation++;last=null;ui.removeCallbacks(expiry);}
    static int begin(){clear();return enabled()?generation:-1;}
    static Bitmap[] copy(int ticket,Bitmap[] images){
        if(ticket<0||images.length==0)return null;
        long budget=Math.min(48000000L,Runtime.getRuntime().maxMemory()/6);
        Bitmap[] result=new Bitmap[images.length];
        for(Bitmap b:images)budget-=Math.max(b.getByteCount(),4L*b.getWidth()*b.getHeight());
        if(budget<0)return null;
        try{
            for(int i=0;i<images.length;i++){
                result[i]=images[i].copy(Bitmap.Config.ARGB_8888,false);
                if(result[i]==null)return null;
            }
            return result;
        }catch(OutOfMemoryError ignored){return null;}
    }
    static void store(int ticket,long id,Bitmap[] image){
        if(ticket!=generation||!enabled()||image==null)return;
        last=image;reply=id;deadline=android.os.SystemClock.elapsedRealtime()+600000;
        ui.postDelayed(expiry,600000);
    }
    static void prune(){if(last!=null&&!valid())clear();}
    static boolean valid(){
        if(last==null||!enabled()||android.os.SystemClock.elapsedRealtime()>=deadline)return false;
        try(android.database.Cursor c=db.rawQuery("SELECT kind FROM (SELECT id,kind FROM entries WHERE kind IN ('me','her','intimate_me','intimate_her','intimate_photo','intimate_screen','intimate_photoReply','intimate_screenReply','screen','photo','screenReply','photoReply') ORDER BY id DESC LIMIT 18) WHERE id<=? ORDER BY id DESC LIMIT 2",new String[]{""+reply})){
            if(!c.moveToFirst())return false;
            String type=c.getString(0);
            if(type.startsWith("intimate_")&&!Intimacy.enabled())return false;
            return type.endsWith("Reply")&&c.moveToNext()&&type.equals(c.getString(0)+"Reply");
        }
    }
    static void show(Main a){
        if(!valid()){clear();toast("无可重看的图片。请检查开关，图片可能已过期或超出内存限制。");return;}
        Bitmap[] group=last;
        if(group.length==1){preview(a,group,0);return;}
        String[] labels=new String[group.length];
        for(int i=0;i<labels.length;i++)labels[i]="图"+(i+1)+" · "+group[i].getWidth()+" × "+group[i].getHeight();
        new AlertDialog.Builder(a).setTitle("重看最近一组 · 选择预览").setItems(labels,(d,i)->preview(a,group,i)).show();
    }
    static void preview(Main a,Bitmap[] group,int index){
        if(last!=group||!valid()){toast("图片已过期");return;}
        Bitmap selected=group[index];
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        ImageView preview=new ImageView(a);preview.setImageBitmap(selected);preview.setAdjustViewBounds(true);
        preview.setMaxHeight(a.getResources().getDisplayMetrics().heightPixels/3);box.addView(preview,-1,-2);
        EditText question=new EditText(a);question.setHint("想让她再看哪里？");box.addView(question,-1,-2);
        new AlertDialog.Builder(a).setTitle("将图"+(index+1)+"按预览源尺寸重新发送给当前识图模型？").setView(box)
            .setNegativeButton("取消",null).setPositiveButton("重新发送",(dialog,which)->{
                if(last!=group||!valid()){toast("图片已过期");return;}
                preview.setImageDrawable(null);
                Brain.send(question.getText().toString().trim(),Brain.frames(selected),false,true);
            }).show();
    }
}
