package cn.moon.pet;

import android.database.Cursor;
import android.graphics.Rect;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static cn.moon.pet.Design.*;
import static cn.moon.pet.Moon.*;

// A single floating window keeps the reply scrollable and the composer visible.
final class QuickChat extends LinearLayout {
    final PetService owner;
    final ScrollView reader;
    final TextView message,send;
    final EditText field;
    final int heightLimit;
    QuickChat(PetService service,String text,boolean typing,int availableHeight){
        super(service);
        owner=service;
        heightLimit=Math.min(d(520),availableHeight*(typing?41:70)/100);
        setOrientation(VERTICAL);
        setBackground(box(CARD,18));
        setPadding(d(10),d(5),d(10),d(12));
        LinearLayout head=line(service,false);
        TextView title=label(service,"  哥伦比娅",15,FG);
        title.setSingleLine();
        flex(head,title);
        head.addView(button(service,"完整聊天",0,()->owner.launch(false)));
        head.addView(button(service,"关闭",0,owner::clear));
        addView(head,-1,-2);
        reader=new ScrollView(service);
        reader.setScrollbarFadingEnabled(false);
        reader.setVerticalScrollBarEnabled(true);
        message=label(service,"",15,FG);
        message.setPadding(d(8),d(4),d(12),d(12));
        reader.addView(message,-1,-2);
        LayoutParams readingArea=new LayoutParams(-1,-2,1);
        readingArea.bottomMargin=d(8);
        addView(reader,readingArea);
        LinearLayout row=line(service,false);
        field=input(service,"","和她说点什么…",false);
        field.setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4000)});
        flex(row,field);gap(row,6);
        send=button(service,"发送",BLUE,this::submit);
        row.addView(send);addView(row,-1,-2);
        field.setOnEditorActionListener((v,i,e)->{submit();return true;});
        long failureId=-1;
        if(text==null){
            try(Cursor c=db.rawQuery("select body,id,kind from entries where kind in ('her','screenReply','photoReply','error'"+(Intimacy.enabled()?",'intimate_her'":"")+") order by id desc limit 1",null)){
                if(c.moveToFirst()){text=ChatTone.display(c.getString(2),c.getString(0));if(c.getString(2).equals("error"))failureId=c.getLong(1);}
            }
        }
        if(failureId>=0)displayError(text,ApiErrors.lookup(failureId));else display(text);
        setFocusableInTouchMode(true);
    }
    void displayError(String text,String details){
        display(text+"\n查看详情  ›");
        message.setOnClickListener(v->display(text+"\n\n"+details));
    }
    void display(String text){
        message.setOnClickListener(null);
        message.setClickable(false);
        message.setText(text);
        reader.setVisibility(message.length()>0?VISIBLE:GONE);
        reader.scrollTo(0,0);
        updateSending();
    }
    void updateSending(){
        send.setText(busy?"等待中":"发送");
        send.setEnabled(!busy);
        send.setAlpha(busy?.6f:1);
    }
    void submit(){
        String s=field.getText().toString().trim();
        if(s.isEmpty()||owner.extra!=this)return;
        if(busy){toast("等她说完就能发送，打好的字会保留");return;}
        owner.clear();
        Brain.send(s,null,false);
    }
    @Override protected void onMeasure(int w,int h){
        int bound=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?heightLimit:Math.min(heightLimit,MeasureSpec.getSize(h));
        super.onMeasure(w,MeasureSpec.makeMeasureSpec(bound,MeasureSpec.AT_MOST));
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_OUTSIDE){owner.clear();return true;}
        return super.dispatchTouchEvent(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getKeyCode()!=KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(e);
        if(e.getAction()==KeyEvent.ACTION_UP)owner.clear();
        return true;
    }
    void open(boolean typing){
        Rect bounds=windowBounds(owner.wm);
        WindowManager.LayoutParams p=owner.params(Math.min(bounds.width()-d(20),d(354)),-2);
        p.flags&=~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        p.flags|=WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
            (typing?WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE:WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        p.x=(bounds.width()-p.width)/2;
        p.y=Math.min(d(56),bounds.height()/14);
        owner.wm.addView(this,p);
        owner.extra=this;owner.writing=true;
        if(typing){
            field.requestFocus();
            field.postDelayed(()->{
                if(owner.extra==this)owner.getSystemService(InputMethodManager.class).showSoftInput(field,0);
            },180);
        }else requestFocus();
    }
}
