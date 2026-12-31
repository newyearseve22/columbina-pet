package cn.moon.pet;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class MemoryFile {
    static JSONArray items(FactStore store)throws Exception{
        JSONArray items=new JSONArray();
        try(Cursor rows=Moon.db.rawQuery("select body,pin from "+store.table+" where kind='fact' order by id",null)){
            while(rows.moveToNext()){
                String text=rows.getString(0);
                MemoryArchive.validate(text);
                items.put(new JSONObject().put("text",text).put("pin",rows.getInt(1)!=0));
            }
        }
        return items;
    }
    static void check(boolean both)throws IOException{
        if(both!=Intimacy.enabled())throw new IOException("模式已切换，请重新操作");
    }
    static void exportFile(ContentResolver resolver,Uri uri,boolean both)throws Exception{
        check(both);
        byte[] bytes=MemoryArchive.encode(items(FactStore.NORMAL),both?items(FactStore.PRIVATE):null);
        check(both);
        try(OutputStream out=resolver.openOutputStream(uri,"wt")){
            if(out==null)throw new IOException();
            check(both);
            out.write(bytes);
        }
    }
    static MemoryArchive readFile(ContentResolver resolver,Uri uri,boolean both)throws Exception{
        String json=Moon.read(resolver.openInputStream(uri));
        check(both);
        return new MemoryArchive(new JSONObject(json.startsWith("\uFEFF")?json.substring(1):json),both);
    }
    static void merge(MemoryArchive archive,boolean both)throws IOException{
        check(both);
        Moon.db.beginTransaction();
        try{
            mergeStore(FactStore.NORMAL,archive.normal);
            if(both)mergeStore(FactStore.PRIVATE,archive.extra);
            check(both);
            Moon.db.setTransactionSuccessful();
        }finally{Moon.db.endTransaction();}
    }
    static void mergeStore(FactStore store,Map<String,Boolean> incoming){
            Set<String> existing = new HashSet<>();
            try (Cursor rows = Moon.db.rawQuery("select body from "+store.table+" where kind='fact'", null)) {
                while (rows.moveToNext()) existing.add(rows.getString(0));
            }
            for (Map.Entry<String, Boolean> item : incoming.entrySet()) {
                if (!existing.contains(item.getKey())) {
                    Moon.db.execSQL(store.insert,
                        new Object[]{item.getKey(), System.currentTimeMillis(), item.getValue() ? 1 : 0});
                } else if (item.getValue()) {
                    Moon.db.execSQL("update "+store.table+" set pin=1 where kind='fact' and body=? and pin=0",
                        new Object[]{item.getKey()});
                }
            }
    }
}
