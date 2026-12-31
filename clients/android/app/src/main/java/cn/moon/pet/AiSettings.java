package cn.moon.pet;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static cn.moon.pet.Design.*;
import static cn.moon.pet.Moon.*;
import static cn.moon.pet.ApiFormat.*;

final class AiSettings {
    record Preset(String category,String name,String url,ApiFormat format,List<String> chatIds,List<String> imageIds){
        Preset(String category,String name,String url,ApiFormat format,List<String> both){
            this(category,name,url,format,both,both);
        }
        // Keep one ranking for both menus when a few entries only accept text.
        Preset(String category,String name,String url,ApiFormat format,List<String> chatIds,Set<String> textOnly){
            this(category,name,url,format,chatIds,chatIds.stream().filter(id->!textOnly.contains(id)).collect(java.util.stream.Collectors.toList()));
        }
        String model(){return chatIds.get(0);}
        String vision(){return imageIds.get(0).equals(model())?"":imageIds.get(0);}
    }
    static final String CN="国内服务",GLOBAL="海外服务",HUB="聚合平台",CUSTOM="完全自定义";
    // The first choice supplies the default on explicit selection. Never overwrite saved IDs on load.
    static final Preset[] presets={
        new Preset(CN,"DeepSeek","https://api.deepseek.com",CHAT,
            List.of("deepseek-flash","deepseek-v4-pro"),
            List.of("deepseek-flash")),
        new Preset(CN,"通义千问","https://dashscope.aliyuncs.com/compatible-mode/v1",CHAT,
            List.of("qwen4-max","qwen3.8-flash","qwen4-35b-a3b","qwen3.7-plus",
                "qwen3.8-max","qwen3.8-omni-flash","qwen3.7-flash","qwen3.6-plus",
                "qwen3.6-flash","qwen3.6-27b","qwen3.6-35b-a3b")),
        new Preset(CN,"Kimi","https://api.moonshot.cn/v1",CHAT,
            List.of("kimi-k3.1-pro","kimi-k3.1-pro-highspeed","kimi-k3")),
        new Preset(CN,"智谱 GLM","https://open.bigmodel.cn/api/paas/v4",CHAT,
            List.of("glm-5.4","glm-5.3-flash","glm-5.3-flashx","glm-5.3",
                "glm-5.2","glm-5.1","glm-5v-turbo","glm-5-turbo",
                "glm-4.7-flash","glm-4.7","glm-4.6v-flash","glm-4.6v"),
            List.of("glm-5.4","glm-5.3-flash","glm-5.3-flashx","glm-5v-turbo",
                "glm-4.6v-flash","glm-4.6v")),
        new Preset(CN,"豆包 · 火山方舟","https://ark.cn-beijing.volces.com/api/v3",CHAT,
            List.of("doubao-seed-2-2-turbo-261215","doubao-seed-2-1-pro-260915","doubao-seed-2-1-lite-260915","doubao-seed-character-260628",
                "doubao-seed-2-1-turbo-260628","doubao-seed-2-0-mini-260428","deepseek-v4-1-flash-261214","glm-5-4-261123",
                "kimi-k3-1-pro-261024")),
        new Preset(CN,"腾讯混元","https://api.hunyuan.cloud.tencent.com/v1",CHAT,
            List.of("hunyuan-turbos-latest","hunyuan-t1-latest","hunyuan-lite"),
            List.of("hunyuan-vision")),
        new Preset(CN,"百度千帆","https://qianfan.baidubce.com/v2",CHAT,
            List.of("ernie-5.5-flash-preview","ernie-5.1","ernie-light-dt-1.0","deepseek-v4.1-flash-1214",
                "deepseek-v4.1-flash","glm-5.4","glm-5.3-flash","minimax-m4",
                "deepseek-v4-pro-0813"),
            List.of("deepseek-v4.1-flash-1214","deepseek-v4.1-flash","internvl3-38b")),
        new Preset(CN,"小米 MiMo","https://api.xiaomimimo.com/v1",CHAT,
            List.of("mimo-v2.6-flash","mimo-v2.6-pro","mimo-v2.6-pro-ultraspeed")),
        new Preset(GLOBAL,"OpenAI GPT","https://api.openai.com/v1",CHAT,
            List.of("gpt-6.3-astra","gpt-6.2-sol","gpt-6-luna","gpt-6.2-astra",
                "gpt-6.1-terra","gpt-6.1-sol","gpt-6-sol","gpt-6-astra",
                "gpt-5.6-luna","gpt-5.6-sol","gpt-5.6-terra","gpt-5.5",
                "gpt-5.4-mini","gpt-5.4")),
        new Preset(GLOBAL,"Claude","https://api.anthropic.com/v1",CLAUDE,
            List.of("claude-sonnet-5-6","claude-opus-5-6","claude-haiku-5-5","claude-opus-5-5",
                "claude-sonnet-5-5","claude-fable-5-2","claude-opus-5","claude-sonnet-5",
                "claude-opus-4-8","claude-sonnet-4-6","claude-haiku-4-5")),
        new Preset(GLOBAL,"Gemini","https://generativelanguage.googleapis.com/v1beta",GEMINI,
            List.of("gemini-helium","gemini-4-neon","gemini-4-carbon","gemini-4-hydrogen",
                "gemini-3.8-flash","gemini-flash-latest","gemini-pro-latest","gemini-flash-lite-latest",
                "gemini-3.5-flash-lite","gemini-3.6-flash")),
        new Preset(GLOBAL,"Grok","https://api.x.ai/v1",CHAT,
            List.of("grok-4.7","grok-4.6","grok-4.5","grok-4.3")),
        new Preset(GLOBAL,"Mistral","https://api.mistral.ai/v1",CHAT,
            List.of("mistral-5-flash","mistral-5-nano","mistral-large-latest","mistral-large-4",
                "mistral-small-latest","ministral-14b-latest","ministral-8b-latest","ministral-3b-latest")),
        new Preset(GLOBAL,"Groq","https://api.groq.com/openai/v1",CHAT,
            List.of("qwen/qwen3.8-27b","openai/gpt-oss-120b","openai/gpt-oss-20b"),
            List.of("qwen/qwen3.8-27b")),
        new Preset(HUB,"腾讯 TokenHub","https://tokenhub.tencentmaas.com/v1",CHAT,
            List.of("hy4-flash","hy4","deepseek-v4.1-flash-1214","glm-5.4",
                "kimi-k3.1-pro","minimax-m4","mimo-v2.6-flash","glm-5.3-flash",
                "deepseek-v4-pro"),
            Set.of("deepseek-v4-pro")),
        new Preset(HUB,"硅基流动","https://api.siliconflow.cn/v1",CHAT,
            List.of("deepseek-ai/DeepSeek-V4.1-Flash","zai-org/GLM-5.3-Flash","Qwen/Qwen3.8-27B","deepseek-ai/DeepSeek-V4-Pro",
                "zai-org/GLM-5.3","Qwen/Qwen3.6-35B-A3B","Qwen/Qwen3.6-27B","Qwen/Qwen3-VL-32B-Instruct",
                "Qwen/Qwen3-VL-8B-Instruct","Qwen/Qwen3-8B","Qwen/Qwen3-32B","deepseek-ai/DeepSeek-V3.2"),
            Set.of("deepseek-ai/DeepSeek-V4-Pro","zai-org/GLM-5.3","Qwen/Qwen3-8B","Qwen/Qwen3-32B","deepseek-ai/DeepSeek-V3.2")),
        new Preset(HUB,"OpenRouter","https://openrouter.ai/api/v1",CHAT,
            List.of("deepseek/deepseek-v4.1-flash-1214","openai/gpt-6.3-astra","tencent/hy4.1-flash","openai/gpt-6-luna",
                "moonshotai/kimi-k3.2-flash","anthropic/claude-sonnet-5.6","anthropic/claude-opus-5.6","google/gemini-helium",
                "z-ai/glm-5.3-flash","moonshotai/kimi-k3.1-pro","meta/muse-ember-1.1","deepseek/deepseek-v4.1-flash",
                "anthropic/claude-opus-5.5","nvidia/nemotron-3.5-super-vl:free","z-ai/glm-5.4","google/gemini-4-neon",
                "openai/gpt-6.2-sol","openai/gpt-6.2-astra","openai/gpt-6.1-terra","openai/gpt-6.1-sol",
                "openai/gpt-6-sol","openai/gpt-6-astra","anthropic/claude-haiku-5.5","qwen/qwen4-max",
                "qwen/qwen3.8-flash","minimax/minimax-m4","x-ai/grok-4.7","xiaomi/mimo-v2.6-flash",
                "mistralai/mistral-5-flash","deepseek/deepseek-v4-pro-0813"),
            Set.of("deepseek/deepseek-v4-pro-0813")),
        new Preset(HUB,"OpenCode Go","https://opencode.ai/inference/go/openai/v1",CHAT,
            List.of("deepseek-v4.1-flash","kimi-k3.2-flash","gpt-6-luna","glm-5.3-flash",
                "kimi-k3.1-pro","glm-5.4","deepseek-v4.1-flash-fast","qwen4-max",
                "hy4-flash","minimax-m4","claude-haiku-5-5","gemini-4-argon",
                "grok-4.7","mimo-v2.6-flash","mimo-v2.6-pro","deepseek-v4-pro",
                "glm-5.3","glm-5.3-fast","kimi-k3.1-pro-fast","hy4",
                "kimi-k3","qwen3.8-flash","qwen3.8-max","qwen3.7-plus",
                "step-5","muse-ember-1.1","longcat-2.5","minimax-m3.1-flash",
                "gpt-5.6-luna","subq-savant-1.5","minimax-m3"),
            Set.of("deepseek-v4-pro","glm-5.3","glm-5.3-fast")),
        new Preset(HUB,"OpenCode Console","https://opencode.ai/inference/openai/v1",CHAT,
            List.of("deepseek-v4.1-flash","gpt-6.3-astra","claude-sonnet-5-6","claude-opus-5-6",
                "gemini-helium","gpt-6-luna","deepseek-v4.1-flash-free","kimi-k3.1-pro",
                "glm-5.3-flash","claude-opus-5-5","gemini-4-neon","gpt-6.2-sol",
                "gpt-6.2-astra","gpt-6.1-sol","gpt-6-sol","gpt-6-astra",
                "deepseek-v4.1-flash-fast","deepseek-v4-pro","claude-haiku-5-5","gemini-4-carbon",
                "gemini-4-hydrogen","qwen3.8-flash","grok-4.7","hy4",
                "muse-ember-1.1","mimo-v2.6-flash-free","gpt-5.6-luna","gpt-5.4-mini"),
            Set.of("deepseek-v4-pro"))
    };
    static Preset find(String name){
        for(Preset p:presets)if(p.name.equals(name))return p;
        return null;
    }
    static List<String> choices(String name,boolean image){
        Preset p=find(name);
        if(p==null)return List.of();
        return image?p.imageIds:p.chatIds;
    }
    final Main a;
    final EditText url,model,key,vision;
    final List<TextView> modelMenus=new ArrayList<>(2);
    final TextView provider,protocol,details,checkText,checkImage,result,showDetails;
    String testDetail;
    int revision;
    boolean testing;
    final CheckBox exact,session;
    String name=get("provider",CUSTOM);
    ApiFormat format=ApiFormat.current();

    AiSettings(Main a){
        this.a=a;
        if(find(name)==null)name=CUSTOM;
        a.section("api","AI 接口与模型");
        provider=button(a,"",BLUE,this::choose);
        a.page.addView(provider,-1,d(54));
        details=label(a,"",13,MUTED);
        details.setPadding(d(4),d(9),d(4),d(10));a.page.addView(details,-1,-2);
        protocol=button(a,"",CARD,this::protocols);
        a.page.addView(protocol,-1,-2);
        url=a.field("接口地址",get("url",""),"https://api.example.com/v1",false);
        model=modelField("聊天模型",modelId(a.val(url),get("model","")),false);
        key=a.field("API Key","","",false);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        vision=modelField("视觉模型 · 发图和看屏",modelId(a.val(url),get("vision","")),true);
        gap(a.page,12);
        LinearLayout tests=line(a,false);
        checkText=button(a,"测试连接",CARD,()->test(false));
        checkImage=button(a,"测试看图",CARD,()->test(true));
        flex(tests,checkText);gap(tests,8);flex(tests,checkImage);a.page.addView(tests,-1,-2);
        result=label(a,"",13,MUTED);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        result.setPadding(d(3),d(8),d(3),0);a.page.addView(result,-1,-2);
        showDetails=button(a,"查看详情  ›",0,()->{if(testDetail!=null)ApiErrors.show(a,testDetail);});
        a.page.addView(showDetails,-2,-2);
        a.primary("保存接口",this::save);
        gap(a.page,12);
        a.toggle("screen_full","发送当前屏幕时使用原图");
        a.note("默认长边不超过 1600 像素，JPEG 85%。小字、公式看不清时可打开原图。相册不受影响。");
        a.toggle("plus_images","记住近期看图对话");
        a.note("近期 18 条消息内可引用看图提问、回复和画面笔记，不自动重发图片。多图按发送顺序编号，可问“第二张呢”或“和上一张比呢”。诊断记录可能包含笔记。关闭后不带入图片对话，清空聊天可删除记录。");
        a.toggle("vision_review","允许手动重看最近一组图片");
        a.note("需同时开启看图记忆。仅在内存保留最近一组，限 10 分钟、18 条消息和可用内存。主界面＋选图并确认才会重发。截图保留原尺寸，相册保留导入尺寸。");
        a.toggle("plus_native","模型按需联网");
        a.note("只用于文字聊天，启用后暂停 Tavily。搜索可能额外计费，请勿输入隐私。可说「不要联网」跳过本轮，主动搜索时可查看返回的来源。");
        a.item("联网搜索密钥 · Tavily  ›",new SearchSettings(a));
        a.toggle("plus_auto","Tavily 时效关键词搜索");
        a.note("关闭模型按需联网后可发送「搜索 关键词」。自动搜索会将含最新消息、实时价格等词的单条消息发给 Tavily，可能消耗额度。");
        a.toggle("identity_ref","看屏时附带哥伦比娅参考图");
        a.note("相册一次可发 1–6 张图。多图分析需要支持多张图片的视觉模型。视觉模型与聊天模型共用地址和密钥。");
        exact=option("使用完整地址，不自动补路径",flag("exact"));
        session=option("发送 OpenCode 会话 ID",flag("opencode")||a.val(url).startsWith("https://opencode.ai/"));
        a.note("自定义接口可选择协议并编辑全部字段。仅支持 HTTPS，不带查询参数。直连 opencode.ai 自动发送会话 ID，中转服务需要时请勾选。更换地址后请重新填写密钥。");
        a.item("断开 AI 并清除密钥",()->a.confirm("清除本机接口配置？",()->{
            var edit=prefs.edit();
            for(String k:new String[]{"token","url","model","vision","provider","protocol","exact","opencode","session"})edit.remove(k);
            edit.apply();a.chat();
        }));
        url.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){
                key.setText("");
                if(url.hasFocus()){
                    name=CUSTOM;
                    session.setChecked(e.toString().trim().startsWith("https://opencode.ai/"));
                }
                update();
            }
        });
        TextWatcher resetResult=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){changed();}
        };
        for(EditText field:new EditText[]{model,vision,key})field.addTextChangedListener(resetResult);
        exact.setOnCheckedChangeListener((v,on)->update());
        session.setOnCheckedChangeListener((v,on)->changed());
        update();
    }
    EditText modelField(String title,String id,boolean image){
        gap(a.page,10);a.page.addView(label(a,title,14,MUTED));gap(a.page,6);
        LinearLayout row=line(a,false);a.page.addView(row,-1,-2);
        EditText field=input(a,id,image?"留空使用聊天模型":"手动输入模型 ID",false);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        flex(row,field);
        TextView menu=button(a,"预设 ▾",CARD,()->showModels(row,field,image));
        menu.setContentDescription(image?"选择视觉模型预设":"选择聊天模型预设");
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
        params.setMarginStart(d(6));
        row.addView(menu,params);
        modelMenus.add(menu);
        return field;
    }
    void showModels(View anchor,EditText field,boolean image){
        List<String> ids=choices(name,image);
        if(ids.isEmpty())return;
        ArrayList<String> labels=new ArrayList<>(ids);
        if(image)labels.add(0,"跟随聊天模型");
        ListPopupWindow popup=new ListPopupWindow(a);
        popup.setAnchorView(anchor);popup.setModal(true);popup.setWidth(anchor.getWidth());
        popup.setBackgroundDrawable(box(CARD,12));
        popup.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,labels){
            @Override public View getView(int position,View recycled,ViewGroup parent){
                String text=getItem(position);
                String value=image&&position==0?"":text;
                TextView item=label(a,text,14,value.equals(a.val(field))?LINK:FG);
                item.setMinHeight(d(48));item.setPadding(d(14),d(9),d(14),d(9));
                return item;
            }
        });
        popup.setOnItemClickListener((parent,v,index,id)->{
            String value=image&&index==0?"":labels.get(index);
            field.setText(value);field.setSelection(value.length());popup.dismiss();
        });
        popup.show();
    }
    void changed(){
        revision++;
        testDetail=null;showDetails.setVisibility(View.GONE);
        result.setTextColor(MUTED);
        result.setText(testing?"配置已修改，当前测试结束后请重新测试。":"使用当前填写的配置，无需保存。每次发一条短消息，测试看图会附蓝色色块，可能消耗额度。");
    }
    CheckBox option(String title,boolean enabled){
        CheckBox box=new CheckBox(a);box.setText(title);box.setTextColor(FG);box.setChecked(enabled);
        a.page.addView(box,-1,d(44));return box;
    }
    void update(){
        changed();
        boolean custom=find(name)==null;
        for(TextView menu:modelMenus)menu.setVisibility(custom?View.GONE:View.VISIBLE);
        provider.setText("选择 AI  ·  "+name+"   ▾");
        protocol.setText(format.label+"   ▾");
        key.setHint(!storedToken(a.val(url)).isEmpty()?"已安全保存，留空沿用":"在此输入密钥");
        String hint=exact.isChecked()?"使用填写的完整路径。":"自动补全 "+format.suffix+"。";
        if(name.equals("OpenCode Go"))hint="Go 面向编程助手，普通聊天可能受限。已启用会话 ID。";
        else if(name.startsWith("豆包"))hint="可选已开通的模型，或手动填入火山方舟的接入点 ID。";
        else if(!custom)hint+="模型可从预设选择或手动输入。";
        else if(a.val(url).isEmpty())hint="点上方选择服务商，自动填入地址和模型。也可以直接填写。";
        else hint+="请手动填写模型 ID。";
        details.setText(hint);
    }
    void protocols(){
        String[] labels=Arrays.stream(values()).map(f->f.label).toArray(String[]::new);
        new AlertDialog.Builder(a).setTitle("接口协议").setSingleChoiceItems(labels,format.ordinal(),(dlg,i)->{
            format=values()[i];update();dlg.dismiss();
        }).show();
    }
    void choose(){
        ScrollView scroll=new ScrollView(a);
        LinearLayout list=line(a,true);
        list.setPadding(d(16),d(12),d(16),d(4));scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("选择 AI 服务商").setView(scroll).setNegativeButton("取消",null).create();
        list.addView(button(a,CUSTOM+"  ·  手动填写",name.equals(CUSTOM)?BLUE:CARD,()->{
            selectCustom();dialog.dismiss();
        }),-1,-2);
        for(String group:new String[]{CN,GLOBAL,HUB}){
            TextView heading=label(a,group,13,LINK);list.addView(heading,-1,d(40));
            LinearLayout row=null;
            for(Preset p:presets){
                if(!p.category.equals(group))continue;
                if(row==null){row=line(a,false);list.addView(row,-1,-2);}
                else gap(row,8);
                TextView b=button(a,p.name,p.name.equals(name)?BLUE:CARD,()->{
                    select(p);dialog.dismiss();
                });
                b.setMinHeight(d(48));b.setPadding(d(4),d(6),d(4),d(6));flex(row,b);
                if(row.getChildCount()==3){row=null;gap(list,7);}
            }
        }
        dialog.show();
    }
    void selectCustom(){
        Preset old=find(name);
        name=CUSTOM;
        if(old!=null){
            if(old.url.equals(a.val(url)))url.setText("");
            if(old.chatIds.contains(a.val(model)))model.setText("");
            if(old.imageIds.contains(a.val(vision)))vision.setText("");
            if(old.url.startsWith("https://opencode.ai/"))session.setChecked(false);
        }
        update();
    }
    void select(Preset p){
        url.clearFocus();url.setText(p.url);model.setText(p.model());vision.setText(p.vision());
        name=p.name;format=p.format;exact.setChecked(false);session.setChecked(p.url.startsWith("https://opencode.ai/"));
        update();a.scroll.smoothScrollTo(0,0);
    }
    record Config(String address,String chatId,String imageId,ApiFormat protocol,boolean exact,boolean session){
        String modelFor(boolean visual){return visual&&!imageId.isEmpty()?imageId:chatId;}
    }
    Config config(){
        String address=a.val(url);
        return new Config(address,modelId(address,a.val(model)),modelId(address,a.val(vision)),
            format,exact.isChecked(),session.isChecked());
    }
    static String storedToken(String address){
        return address.equals(get("url",""))?get("token",""):"";
    }
    static String validationError(String k,String id){
        if(id.isEmpty())return "请输入聊天模型";
        if(!k.matches("[!-~]*"))return "请检查 API Key 中的空格或特殊字符";
        return null;
    }
    void test(boolean visual){
        if(testing)return;
        Config c=config();
        String modelId=c.modelFor(visual);
        String typed=a.val(key);
        String problem=validationError(typed,modelId);
        if(problem!=null){toast(problem);return;}
        java.net.URL endpoint;
        try{endpoint=c.protocol.endpoint(c.address,modelId,c.exact);}
        catch(java.io.IOException e){toast(e.getMessage());return;}
        String stored=typed.isEmpty()?storedToken(c.address):"";
        testDetail=null;showDetails.setVisibility(View.GONE);
        testing=true;
        int snapshot=revision;
        checkText.setEnabled(false);checkImage.setEnabled(false);
        TextView target=visual?checkImage:checkText;
        target.setText("测试中…");
        result.setTextColor(MUTED);result.setText("正在测试 "+modelId+"…");
        pool.execute(()->{
            long start=android.os.SystemClock.elapsedRealtime();
            String failure=null,info=null,secret="";
            try{
                secret=typed.isEmpty()?crypt(stored,false):typed;
                Brain.probe(c.protocol,endpoint,modelId,secret,c.session,visual);
            }catch(Exception e){
                failure=ApiErrors.describe(e,visual?1:0);
                info=ApiErrors.details(e,secret);
            }
            long elapsed=android.os.SystemClock.elapsedRealtime()-start;
            String error=failure,detail=info;
            ui.post(()->{
                if(a.isDestroyed()||a.isFinishing()||!result.isAttachedToWindow())return;
                testing=false;
                target.setText(visual?"测试看图":"测试连接");
                checkText.setEnabled(true);checkImage.setEnabled(true);
                if(snapshot!=revision){changed();return;}
                testDetail=detail;
                showDetails.setVisibility(detail==null?View.GONE:View.VISIBLE);
                result.setTextColor(error==null?0xff8ce2b7:PINK);
                String status=error==null?(visual?"图片请求已收到回复":"连接成功"):"测试失败 · "+error;
                result.setText(status+"\n"+modelId+"  ·  "+elapsed+" 毫秒");
            });
        });
    }
    void save(){
        if(busy||Brain.pending!=null){toast("请等待当前回复");return;}
        Config c=config();
        String address=c.address,id=c.chatId,image=c.imageId,k=a.val(key);
        String problem=validationError(k,id);
        if(problem!=null){toast(problem);return;}
        try{
            c.protocol.endpoint(address,id,c.exact);
            if(!image.isEmpty())c.protocol.endpoint(address,image,c.exact);
        }catch(java.io.IOException e){toast(e.getMessage());return;}
        try{
            boolean same=address.equals(get("url",""));
            String token=k.isEmpty()?storedToken(address):crypt(k,true);
            var edit=prefs.edit().putString("provider",name).putString("url",address).putString("model",id)
                .putString("vision",image).putString("token",token).putString("protocol",c.protocol.name())
                .putString("exact",c.exact?"1":"0").putString("opencode",c.session?"1":"0");
            if(!same||!k.isEmpty())edit.remove("session");
            edit.apply();
            toast("接口已保存");a.chat();
        }catch(Exception e){toast("设备密钥保存失败");}
    }
}
