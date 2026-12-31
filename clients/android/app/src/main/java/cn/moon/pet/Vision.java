package cn.moon.pet;
import java.util.*;
import java.util.regex.*;
import android.database.Cursor;
import org.json.*;

final class Vision {
    static final String TABLE="CREATE TABLE IF NOT EXISTS plus_frames(reply INTEGER NOT NULL,slot INTEGER NOT NULL,note TEXT NOT NULL,PRIMARY KEY(reply,slot))";
    static final String CLEAN="CREATE TRIGGER IF NOT EXISTS plus_frames_clean AFTER DELETE ON plus_image_notes BEGIN DELETE FROM plus_frames WHERE reply=OLD.reply; END";
    static final String SAVE="INSERT OR REPLACE INTO plus_frames SELECT reply,?,? FROM plus_image_notes WHERE reply=?";
    // The subquery bounds image and text turns together. Only the current mode's questions can steer focus.
    static final String READ="SELECT e.id,e.kind,CASE WHEN e.kind=? THEN e.body ELSE '' END,f.slot,f.note FROM "+
        "(SELECT id,kind,body FROM entries WHERE kind IN ('me','her','photo','screen','photoReply','screenReply','intimate_me','intimate_her','intimate_photo','intimate_screen','intimate_photoReply','intimate_screenReply') ORDER BY id DESC LIMIT 18) e "+
        "LEFT JOIN plus_image_notes n ON n.source=e.id LEFT JOIN plus_frames f ON f.reply=n.reply "+
        "WHERE e.kind IN ('photo','screen',?) ORDER BY e.id DESC,f.slot";
    static final String EMPTY="细节未可靠记录，勿猜";
    static final Pattern PART=Pattern.compile("(?m)(?:^|[;；|]|(?<=\\s))\\h*(?:[-*#]\\h*)?(?:第?([1-6一二三四五六])张(?:图)?|图\\h*([1-6一二三四五六]))\\h*[：:]");
    static final Pattern REF=Pattern.compile("(?:第\\s*([1-6一二三四五六])\\s*(?:张|幅)|图\\s*([1-6一二三四五六])(?![0-9]))");
    static int number(Matcher m){
        char c=(m.group(1)==null?m.group(2):m.group(1)).charAt(0);
        return c<128?c-'0':"一二三四五六".indexOf(c)+1;
    }
    static String[] parse(String raw,int count,String fallback){
        String[] out=new String[count];
        Arrays.fill(out,EMPTY);
        Matcher open=ChatTone.OPEN.matcher(raw);
        if(!open.find()){
            if(count==1&&!fallback.isEmpty())out[0]=fallback;
            return out;
        }
        int start=open.end();
        Matcher close=ChatTone.CLOSE.matcher(raw);
        String body=raw.substring(start,close.find(start)?close.start():raw.length());
        Matcher m=PART.matcher(body);
        int pos=0,index=-1;
        boolean[] seen=new boolean[count];
        while(m.find()){
            if(index>=0)put(out,seen,index,body.substring(pos,m.start()));
            index=number(m)-1;
            pos=m.end();
        }
        if(index>=0)put(out,seen,index,body.substring(pos));
        else if(count==1)put(out,seen,0,body);
        return out;
    }
    static void put(String[] out,boolean[] seen,int i,String value){
        if(i>=out.length)return;
        String s=ChatTone.note(value);
        out[i]=seen[i]||s.isEmpty()?EMPTY:s;
        seen[i]=true;
    }
    static String summary(String[] notes){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<notes.length;i++){
            String n=notes[i];
            int end=n.offsetByCodePoints(0,Math.min(100,n.codePointCount(0,n.length())));
            b.append("图").append(i+1).append("：").append(n,0,end).append(end<n.length()?"…；":"；");
        }
        return b.toString();
    }
    static String resolve(List<List<String>> groups,List<String> questions){
        if(groups.isEmpty()||groups.get(0).isEmpty())return "";
        List<String> latest=groups.get(0);
        List<String> pool=new ArrayList<>(latest);
        if(latest.size()==1){
            for(int i=1;i<groups.size()&&groups.get(i).size()==1;i++)pool.add(0,groups.get(i).get(0));
        }
        Set<Integer> focus=new LinkedHashSet<>();
        boolean previous=false,compare=false;
        for(String q:questions){
            if(q.matches("(?s).*(换个话题|不聊图|不说这个|别再提图|先不谈图).*"))return "";
            previous=q.matches("(?s).*(上一张|上张图|前一张|上一组|前一组).*");
            compare=q.matches("(?s).*(对比|比较|区别|不同|差别|哪张|哪一张|两张|几张|各自|分别|这组图).*");
            Matcher m=REF.matcher(q);
            while(m.find())focus.add(number(m));
            if(q.contains("最后一张"))focus.add(pool.size());
            if(!focus.isEmpty()||previous||compare||q.matches("(?s).*(刚刚的图|最新一张|刚发的图).*"))break;
        }
        StringBuilder b=new StringBuilder();
        if(previous){
            if(groups.size()<2||groups.get(1).isEmpty())return "上一组没有可用笔记，不要错用当前图。";
            append(b,groups.get(1),focus,"上一组");
            if(!compare)return b.toString();
            pool=latest;
        }
        if(!compare&&focus.isEmpty()&&latest.size()==1)focus.add(pool.size());
        append(b,pool,focus,pool.size()==latest.size()?"最近一组":"近期单图按先后");
        return b.toString();
    }
    static void append(StringBuilder b,List<String> group,Set<Integer> focus,String name){
        for(int i:focus)if(i>group.size())b.append("图").append(i).append("无记录；");
        for(int i=0;i<group.size();i++)if(focus.isEmpty()||focus.contains(i+1)){
            String n=group.get(i);
            int limit=focus.isEmpty()?Math.max(350,3600/group.size()):1200;
            b.append(name).append("图").append(i+1).append("：")
             .append(n,0,n.offsetByCodePoints(0,Math.min(limit,n.codePointCount(0,n.length())))).append("；");
        }
    }
    static void attach(JSONArray turns,String input,boolean intimate,boolean picture)throws JSONException{
        if(!ChatTone.ready||!Moon.flag("plus_images")||turns.length()==0)return;
        String me=intimate?"intimate_me":"me";
        List<List<String>> groups=new ArrayList<>();
        List<String> questions=new ArrayList<>();
        questions.add(input);
        long source=-1;
        try(Cursor c=Moon.db.rawQuery(intimate?READ.replace("e.kind IN ('photo','screen',?)","e.kind IN ('photo','screen','intimate_photo','intimate_screen',?)"):READ,new String[]{me,me})){
            while(c.moveToNext()){
                if(me.equals(c.getString(1))){
                    if(source==-1&&questions.size()<7&&!questions.get(0).equals(c.getString(2)))
                        questions.add(c.getString(2));
                    continue;
                }
                if(source!=c.getLong(0)){
                    boolean current=picture&&source==-1;
                    source=c.getLong(0);
                    if(current)continue;
                    groups.add(new ArrayList<>());
                }
                if(!c.isNull(3)&&!groups.isEmpty())groups.get(groups.size()-1).add(c.getString(4));
            }
        }catch(android.database.SQLException ignored){return;}
        if(picture&&!input.matches("(?s).*(比较|对比|不同|上一|前一|之前|刚才|刚刚|区别|差别|上次|那张|另一张|上张).*"))return;
        String context=resolve(groups,questions);
        if(context.isEmpty())return;
        for(int i=turns.length()-1;i>=0;i--){
            JSONObject item=turns.getJSONObject(i);
            if("user".equals(item.optString("role"))){
                item.put("content","〔先前画面资料，仅作背景〕"+context+"\n"+item.getString("content"));
                return;
            }
        }
    }

    static int edge(int side,int other){
        int longest=Math.max(side,other);
        return longest<=1600?side:Math.max(1,Math.round(1600f*side/longest));
    }
}
