"""Exercise the actual Plus touch listener bodies with JVM-only stand-ins."""
import subprocess, tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
pkg = root / 'app/src/main/java/cn/moon/pet'
main = (pkg/'Main.java').read_text('utf8')
service = (pkg/'PetService.java').read_text('utf8')

def block(src, start, end):
    a = src.index(start)
    return src[a:src.index(end, a)]

code = """
import java.util.*;
class DragTest {
    static Map<String,String> prefs=new HashMap<>();
    static void put(String k,String v){prefs.put(k,v);}
    static long num(String k,long fb){return Long.parseLong(prefs.getOrDefault(k,""+fb));}
    static String touch="tap";
    static String pick(String v){return v;}
    static class Voice {static String touchLine(){return "hi";}}
    static class MotionEvent {
        static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
        int a;float x,y;
        MotionEvent(int a,float x,float y){this.a=a;this.x=x;this.y=y;}
        int getActionMasked(){return a;}
        float getRawX(){return x;}
        float getRawY(){return y;}
        static MotionEvent obtain(MotionEvent e){return new MotionEvent(e.a,e.x,e.y);}
        void setAction(int v){a=v;}
        void recycle(){}
    }
    static class ViewConfiguration {
        static ViewConfiguration get(Object host){return new ViewConfiguration();}
        int getScaledTouchSlop(){return 10;}
    }
    static class View {
        interface OnTouchListener {boolean onTouch(View v,MotionEvent e);}
        interface Layout {void layout(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob);}
        OnTouchListener listener; Layout layout;
        int width;float tx;
        void addOnLayoutChangeListener(Layout x){layout=x;}
        void resize(int w){width=w;layout.layout(this,0,0,w,100,0,0,0,0);}
        void setOnTouchListener(OnTouchListener x){listener=x;}
        void send(int a,int x,int y){listener.onTouch(this,new MotionEvent(a,x,y));}
        int getHeight(){return 100;}
        int getWidth(){return width;}
        void setTranslationX(float v){tx=v;}
        float getTranslationX(){return tx;}
    }
    static class Doll extends View {
        String anim="";
        void play(String s,boolean repeat){anim=s;}
        boolean isAttachedToWindow(){return true;}
    }
    static class GestureDetector {
        static class SimpleOnGestureListener {
            public boolean onSingleTapConfirmed(MotionEvent e){return false;}
            public boolean onDoubleTap(MotionEvent e){return false;}
            public void onLongPress(MotionEvent e){}
        }
        static SimpleOnGestureListener callback;
        static List<Integer> events=new ArrayList<>();
        GestureDetector(Object host,SimpleOnGestureListener l){callback=l;events.clear();}
        void onTouchEvent(MotionEvent e){events.add(e.a);}
    }
    static class Main {
        View stage=new View(); Doll doll=new Doll(); int taps;
        void speak(String s){taps++;}
        void bind(){
""" + block(main,'View stagePet=doll;', 'scroll=new ScrollView(this);scroll.setFillViewport') + """
        }
""" + block(main,'float stageLimit(', 'void pickPhoto(') + """
    }
    static class PetService {
        static class Pos {int x=20,y=40;}
        static class WM {
            void updateViewLayout(View v,Pos p){}
            void removeViewImmediate(View v){}
        }
        WM wm=new WM();Pos pos=new Pos();Doll doll=new Doll();
        int maxX=200,maxY=400,quick,menu,bubbles;
        boolean dragging;
        void quick(){quick++;} void menu(){menu++;} void clear(){} void bubble(String s){bubbles++;}
""" + block(service,'void move(int x,int y)', 'public void onConfigurationChanged') + block(service,'void remove(){','// The system picker') + block(service,'void gestures(){','void panel(') + """
    }
    static int count;
    static void test(boolean x,String label){
        if(!x)throw new AssertionError(label);
        count++;
    }
    public static void main(String[] args){
        Main m=new Main();m.bind();m.stage.resize(262);Doll d=m.doll;
        test(d.tx==0,"center");
        d.send(0,0,0);d.send(2,3,4);d.send(1,3,4);
        test(m.taps==1 && prefs.isEmpty(),"small movement counts as tap");
        d.send(0,0,0);d.send(2,6,8);
        test(d.tx==6 && d.anim.equals("被拎起悬空"),"diagonal threshold");
        d.send(1,50,0);
        test(m.taps==1 && d.anim.equals("原地蹲下") && num("stagePosition",0)==500,"release saves ratio");
        Main fresh=new Main();fresh.bind();fresh.stage.resize(462);
        test(fresh.doll.tx==100,"restore after recreation + wider screen");
        fresh.stage.resize(262);
        test(fresh.doll.tx==50,"resize back");
        d.send(0,0,0);d.send(1,-500,0);
        test(d.tx==-100 && num("stagePosition",0)==-1000,"left clamp without move");
        d.send(0,0,0);d.send(2,600,0);d.send(5,0,0);d.send(1,0,0);
        test(d.tx==100 && num("stagePosition",0)==1000 && m.taps==1,"second pointer ends gesture");
        d.send(0,0,0);d.send(3,0,0);d.send(1,0,0);
        test(m.taps==1,"cancel is not a tap");
        m.stage.resize(40);d.send(0,0,0);d.send(1,20,0);
        test(d.tx==0 && num("stagePosition",0)==1000,"zero range preserves position");
        put("stagePosition","-2000");m.stage.resize(262);
        test(d.tx==-100,"clamp saved data");
        PetService p=new PetService();p.gestures();Doll v=p.doll;
        v.send(0,1,2);v.send(2,40,60);
        test(p.dragging && p.pos.x==59 && p.pos.y==98,"overlay delta");
        test(GestureDetector.events.equals(List.of(0,3)),"cancel detector on drag");
        var cb=GestureDetector.callback;cb.onSingleTapConfirmed(null);cb.onLongPress(null);
        test(p.quick+p.menu==0,"ignore tap and menu during drag");
        v.send(1,201,600);
        test(!p.dragging && num("x",0)==200 && num("y",0)==400,"overlay save and bounds");
        test(num("stagePosition",0)==-2000,"independent storage");
        v.send(0,0,0);v.send(2,-30,-40);v.send(3,0,0);v.send(1,0,0);
        test(!p.dragging && p.pos.x==170 && p.pos.y==360,"overlay cancel");
        v.send(0,0,0);v.send(2,-20,-30);v.send(5,0,0);v.send(2,50,50);
        test(!p.dragging && num("x",0)==150 && num("y",0)==330,"overlay multitouch");
        v.send(0,0,0);v.send(2,50,60);p.remove();
        test(!p.dragging && p.doll==null,"remove during drag");
        p.doll=new Doll();p.gestures();
        cb.onSingleTapConfirmed(null);cb.onDoubleTap(null);cb.onLongPress(null);
        test(p.quick+p.bubbles+p.menu==0,"old callbacks ignored");
        p.doll.send(0,0,0);p.doll.send(1,1,1);
        test(GestureDetector.events.equals(List.of(0,1)),"tap delivered");
        cb=GestureDetector.callback;cb.onSingleTapConfirmed(null);cb.onDoubleTap(null);cb.onLongPress(null);
        test(p.quick==1 && p.menu==1 && p.bubbles==1,"current callbacks retained");
        System.out.println("Drag PASS: "+count+" offline assertions on production listener bodies");
    }
}
"""
with tempfile.TemporaryDirectory(dir=root) as tmp:
    source=Path(tmp)/'DragTest.java'
    source.write_text(code,encoding='utf8')
    subprocess.run(['javac','-encoding','UTF-8',source],check=True)
    subprocess.run(['java','-cp',tmp,'DragTest'],check=True)
