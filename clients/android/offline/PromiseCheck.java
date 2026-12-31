package cn.moon.pet;
import org.json.*;
public class PromiseCheck {
 public static void main(String[] args)throws Exception{
  Moon.adult=true;
  String last="";
  for(String[] t:new String[][]{
   {"一起折纸船？","想折什么样的纸船？","已提出"},
   {"帆船可以吗？","可以，等我取张纸。","已同意"},
   {"我带纸来了","开始折纸船吧。","进行中"},
   {"然后呢","先把两边对折。","进行中"},
   {"接下来呢","翻到背面。","进行中"},
   {"停一下","好。","已暂停"}}){
   JSONArray h=new JSONArray().put(new JSONObject().put("role","user").put("content",t[0]));
   Scene.attach(h,2);
   if(!last.isEmpty()&&!h.getJSONObject(0).getString("content").contains(last+"：纸船"))throw new AssertionError(last);
   if(!Plus.prepare(new JSONArray(),t[0],"",false,false).contains("不把害羞写成固定的退缩桥段"))throw new AssertionError();
   if(!Plus.prepare(new JSONArray(),t[0],"",false,false).contains("熟悉的亲近让你放松"))throw new AssertionError();
   String raw=t[1]+"\n[scene:"+t[2]+"|纸船]";
   Scene.commit(Scene.ticket(),t[0],Scene.visible(raw),raw,1);last=t[2];
  }
  if(!SceneCheck.context(2).contains("已暂停：纸船"))throw new AssertionError();
  System.out.println("Android PASS 6 scripted turns, prompt and phase carry. Not inference.");
 }
}
