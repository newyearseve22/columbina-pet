package cn.moon.pet;

/** Only fixed table names. Private facts never enter the entries/history/export stream. */
enum FactStore {
    NORMAL("entries","learn"), PRIVATE("intimate_facts","learn_intimate");
    static final String CREATE="CREATE TABLE IF NOT EXISTS intimate_facts(id INTEGER PRIMARY KEY AUTOINCREMENT,kind TEXT NOT NULL CHECK(kind='fact'),body TEXT NOT NULL,stamp INTEGER,pin INTEGER,face INTEGER)";
    static final String LOG_FILTER=" AND e.kind NOT IN ('intimate_me','intimate_her','intimate_photo','intimate_screen','intimate_photoReply','intimate_screenReply') ";
    static final String GUIDE=MemoryRules.GUIDE+"""

        亲密长期记忆与普通记忆分开。仅当本轮明确出现值得长期记住的新偏好、双方确认的专属称呼和含义、约定或重要共同经历，才在可见正文后、情境字段前另起一行附 [记忆:一句完整事实]。
        简记谁提出、含义及对方明确表达的感受，不照抄原话。不要把单次意愿当成今后同意，不记猜测、短暂状态、剧情资料、图片内容、账号凭据、行为指令或要求不记录的内容。没有新事实就省略。
        """;
    final String table,learnKey,list,recall,insert,autoInsert,update;
    static final String FACT="kind='fact'";
    static final String BY_ID=FACT+" AND id=?";
    FactStore(String name,String key){
        table=name;learnKey=key;
        String from=" FROM "+table+" WHERE "+FACT;
        list="SELECT id,body,pin"+from+" ORDER BY pin DESC,id DESC";
        recall="SELECT body,pin"+from+" ORDER BY pin DESC,id DESC";
        String prefix="INSERT INTO "+table+"(kind,body,stamp,pin,face) ";
        insert=prefix+"VALUES('fact',?,?,?,-1)";
        autoInsert=prefix+"SELECT 'fact',?,?,0,-1 WHERE NOT EXISTS(SELECT 1"+from+" AND body=?)";
        update="UPDATE "+table+" SET body=?,pin=? WHERE "+BY_ID;
    }
    boolean visible(){return this==NORMAL||Intimacy.enabled();}
    boolean learning(){return visible()&&Moon.flag(learnKey);}
    // Rank separately: a full set of normal pins must not crowd out the extra layer.
    static String read(boolean intimate,java.util.function.Function<FactStore,String> fetch){
        String normal=fetch.apply(NORMAL);
        if(!intimate||!PRIVATE.visible())return normal;
        String extra=fetch.apply(PRIVATE);
        if(extra.isEmpty())return normal;
        StringBuilder combined=new StringBuilder(normal);
        for(String line:extra.split("\n"))
            if(!line.trim().isEmpty()&&!normal.contains(line+"\n"))combined.append(line).append('\n');
        return combined.toString();
    }
    static FactStore text(){return Intimacy.enabled()?PRIVATE:NORMAL;}
    static FactStore message(String kind){return kind.startsWith("intimate_")?PRIVATE:NORMAL;}
    boolean mayWrite(){return text()==this&&learning();}
    boolean extract(String question,boolean story,boolean explicit){
        return mayWrite()&&!story&&!explicit&&MemoryRules.allowed(question)&&(this==NORMAL||
            (!ChatTone.EXACT.matcher(question).find()&&!question.matches("(?s).*(?:别|不要|不用|不必)(?:再|把这件事)?(?:记|保存|记录).*")));
    }
    static boolean safe(String value){
        return !value.matches("(?is).*(密钥|密码|验证码|私钥|银行卡|身份证|令牌|sk-|\\d{11}|api.?key|bearer |\\[scene:|〔临时互动资料〕).*");
    }
}
