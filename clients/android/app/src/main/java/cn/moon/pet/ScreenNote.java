package cn.moon.pet;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import static cn.moon.pet.Design.*;
import static cn.moon.pet.Moon.*;

// Notification taps use a transparent host so the shade closes before capture.
// Direct floating-menu taps stay in the current application.
public class ScreenNote extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if(state!=null||!Capture.requestCapture(this))finish();
    }
    @Override public void onDestroy(){
        if(Capture.active!=null)Capture.active.hostGone(this);
        super.onDestroy();
    }

    static final class Preview extends Dialog {
        final Capture owner;
        final ImageView preview;
        final EditText field;
        final String address=get("url","");
        Bitmap shot;
        Dialog viewer;
        Preview(Capture service,Activity host,Bitmap image){
            super(host==null?service:host,android.R.style.Theme_Material_Dialog_NoActionBar);
            owner=service;
            shot=image;
            Window w=getWindow();
            if(host==null)w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setDimAmount(.36f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            Context c=getContext();
            LinearLayout card=line(c,true);
            card.setPadding(d(17),d(16),d(17),d(12));
            card.setBackground(box(CARD,20));
            Rect bounds=windowBounds(service.getSystemService(WindowManager.class));
            TextView title=label(c,"发送当前屏幕",17,FG);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(title);gap(card,8);
            preview=new ImageView(c);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setImageBitmap(image);
            preview.setBackground(box(BG,10));
            preview.setContentDescription("本次截图预览，点击查看原图");
            preview.setOnClickListener(v->showOriginal());
            card.addView(preview,-1,Math.min(d(430),bounds.height()*42/100));gap(card,4);
            TextView hint=label(c,"点按看原图 · 发送 "+(flag("screen_full")?"原图":Vision.edge(image.getWidth(),image.getHeight())+" × "+Vision.edge(image.getHeight(),image.getWidth())),13,LINK);
            hint.setGravity(Gravity.CENTER);
            hint.setMinHeight(d(30));
            hint.setOnClickListener(v->showOriginal());
            card.addView(hint,-1,-2);gap(card,6);
            field=input(c,"","想说点什么？留空也能发送",true);
            field.setMaxLines(3);
            field.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
            card.addView(field,-1,-2);gap(card,12);
            LinearLayout actions=line(c,false);
            flex(actions,button(c,"取消",0,this::dismiss));
            gap(actions,8);
            flex(actions,button(c,"发送",BLUE,this::submit));
            card.addView(actions,-1,-2);
            ScrollView scroller=new ScrollView(c);
            scroller.addView(card,-1,-2);
            setContentView(scroller);
            w.setLayout(Math.min(d(480),bounds.width()-d(24)),WindowManager.LayoutParams.WRAP_CONTENT);
            setCanceledOnTouchOutside(true);
            setOnDismissListener(dialog->owner.discard(this));
        }
        void showOriginal(){
            if(shot==null||viewer!=null||!isShowing())return;
            Dialog full=new Dialog(getContext(),android.R.style.Theme_Material_NoActionBar);
            Window w=full.getWindow();
            w.setType(getWindow().getAttributes().type);
            w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            Context c=full.getContext();
            LinearLayout body=line(c,true);
            body.setBackgroundColor(BG);
            if(android.os.Build.VERSION.SDK_INT>=30){
                w.setDecorFitsSystemWindows(false);
                body.setOnApplyWindowInsetsListener((v,insets)->{
                    Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                    v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                    return insets;
                });
            }
            ZoomImage image=new ZoomImage(c,shot);
            body.addView(image,new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout bar=line(c,false);
            bar.setPadding(d(12),d(6),d(12),d(8));
            flex(bar,label(c,"双指缩放 · 拖动查看",13,MUTED));
            bar.addView(button(c,"返回编辑",BLUE,full::dismiss));
            body.addView(bar,-1,-2);
            full.setContentView(body);
            w.setLayout(-1,-1);
            full.setOnDismissListener(dialog->{if(viewer==full)viewer=null;});
            try{full.show();viewer=full;}
            catch(WindowManager.BadTokenException e){toast("无法打开大图");}
        }
        void submit(){
            if(shot==null||owner.note!=this||!isShowing())return;
            if(!Capture.isActive()||Capture.active!=owner||!address.equals(get("url",""))||!Brain.ready()){
                dismiss();toast("授权或接口已变化，截图已丢弃");return;
            }
            if(busy||Brain.pending!=null){toast("请等她说完当前回复");return;}
            String prompt=Capture.prompt(field.getText().toString());
            Bitmap sending=shot;shot=null;
            preview.setImageDrawable(null);
            dismiss();
            Brain.send(prompt,sending,false);
        }
        void release(){
            if(viewer!=null){viewer.dismiss();viewer=null;}
            preview.setImageDrawable(null);
            if(shot!=null){shot.recycle();shot=null;}
        }
    }

    // Draw the captured pixels directly. Changing the viewport never edits the upload.
    static final class ZoomImage extends View {
        final Bitmap frame;
        final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        final ScaleGestureDetector pinch;
        final GestureDetector gestures;
        float scale,fit,x,y;
        ZoomImage(Context c,Bitmap b){
            super(c);frame=b;
            setContentDescription("截图原图，双击放大或还原");
            pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                public boolean onScale(ScaleGestureDetector g){
                    zoom(scale*g.getScaleFactor(),g.getFocusX(),g.getFocusY());
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            gestures=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
                public boolean onDown(MotionEvent e){return true;}
                public boolean onDoubleTap(MotionEvent e){
                    zoom(scale>1.05f?fit:2f,e.getX(),e.getY());return true;
                }
                public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                    if(!pinch.isInProgress()){x-=dx;y-=dy;constrain();}
                    return true;
                }
            });
        }
        protected void onSizeChanged(int w,int h,int ow,int oh){
            fit=Math.min(1f,Math.min((float)w/frame.getWidth(),(float)h/frame.getHeight()));
            scale=1f;x=(w-frame.getWidth())/2f;y=0;constrain();
        }
        void zoom(float next,float fx,float fy){
            next=Math.max(fit,Math.min(6f,next));
            x=fx-(fx-x)*next/scale;y=fy-(fy-y)*next/scale;
            scale=next;constrain();
        }
        static float bound(float offset,float room){
            return room>=0?room/2:Math.max(room,Math.min(0,offset));
        }
        void constrain(){
            x=bound(x,getWidth()-frame.getWidth()*scale);
            y=bound(y,getHeight()-frame.getHeight()*scale);
            invalidate();
        }
        public boolean onTouchEvent(MotionEvent event){
            pinch.onTouchEvent(event);gestures.onTouchEvent(event);return true;
        }
        protected void onDraw(Canvas canvas){
            if(frame.isRecycled())return;
            canvas.save();
            canvas.translate(Math.round(x),Math.round(y));canvas.scale(scale,scale);
            canvas.drawBitmap(frame,0,0,paint);canvas.restore();
        }
    }
}
