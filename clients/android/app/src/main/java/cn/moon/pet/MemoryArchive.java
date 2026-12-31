package cn.moon.pet;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class MemoryArchive {
    static final String FORMAT = "columbina.memory";
    static final int MAX_BYTES = 4_000_000;

    static void validate(String text) throws IOException {
        if (text.trim().isEmpty() || text.length() > 400)
            throw new IOException("无效的记忆文本");
    }

    final Map<String,Boolean> normal,extra;
    MemoryArchive(JSONObject data,boolean both)throws Exception{
        if(!FORMAT.equals(data.opt("format"))||!(data.opt("version") instanceof Number))throw new IOException();
        double version=data.getDouble("version");
        if(version!=1&&version!=2)throw new IOException();
        normal=decode(data.getJSONArray("items"));
        extra=version==2&&both?decode(data.getJSONArray("intimate")):Collections.emptyMap();
    }
    static byte[] encode(JSONArray normal,JSONArray extra)throws Exception{
        JSONObject data=new JSONObject().put("format",FORMAT).put("version",extra==null?1:2).put("items",normal);
        if(extra!=null)data.put("intimate",extra);
        byte[] bytes=data.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IOException("记忆文件超过 4 MB");
        return bytes;
    }
    static Map<String,Boolean> decode(JSONArray items)throws Exception{
        LinkedHashMap<String, Boolean> pins = new LinkedHashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (!(item.opt("text") instanceof String) || !(item.opt("pin") instanceof Boolean))
                throw new IOException("无效的记忆条目");
            String text = item.getString("text");
            validate(text);
            pins.put(text, item.getBoolean("pin") || Boolean.TRUE.equals(pins.get(text)));
        }
        return pins;
    }

}
