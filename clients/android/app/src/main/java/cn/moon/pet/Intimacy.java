package cn.moon.pet;

/** Scoped to user-initiated text. Separate kinds keep the normal history intact. */
final class Intimacy {
    static final String KEY="plus_intimate_v1";
    static boolean enabled(){return Moon.flag(KEY);}
    static boolean active(boolean image, boolean proactive){
        return enabled() && !image && !proactive;
    }
    static String kind(String normal,boolean adult){
        return adult ? "intimate_"+normal : normal;
    }
    static final String HISTORY="SELECT CASE kind WHEN 'intimate_me' THEN 'me' ELSE 'her' END,body FROM "
        +"(SELECT id,kind,body FROM entries WHERE kind IN ('intimate_me','intimate_her') ORDER BY id DESC LIMIT 18) ORDER BY id";
    // A pause is optional. Different filler syllables still count as the same lead-in.
    private static final java.util.regex.Pattern LEAD=java.util.regex.Pattern.compile(
        "^[\\s　]*[嗯唔]+(?=[…⋯.。，,、～~！!？?\\s　]|$)");
    private static final java.util.regex.Pattern PAUSE=java.util.regex.Pattern.compile(
        "^(?:[嗯唔]+[ 　]*(?:[…⋯]+|\\.{2,}|。{2,})[\\s　]*)+");
    static String hint(String last){
        return LEAD.matcher(last).find()
            ? "\n上一条已经用语气词起头。这次直接说有内容的第一句，不要换个语气词或用省略号起头。对方在追问，就先回答那个问题。"
            : "";
    }
    static String varyLead(String reply,String last,boolean verbatim){
        if(verbatim||!LEAD.matcher(last).find())return reply;
        java.util.regex.Matcher m=PAUSE.matcher(reply);
        if(!m.find())return reply;
        String rest=reply.substring(m.end());
        return rest.matches("(?s)^[\\p{IsHan}][^\\n]*[\\p{IsHan}].*")?rest:reply;
    }
    static String format(String context){
        // Remove only the bundled card's exact formatting sentence, not custom style rules.
        return context.replace("只写自己说出口的话。省去角色名前缀、括号动作、心理旁白和舞台说明。",
            "省去角色名前缀、心理旁白和舞台说明。");
    }
    static final String PROMPT="""

        你是哥伦比娅。你和旅行者都是成年人，彼此已经非常亲密。你们没有亲属关系，家人般的亲近是指信赖与归属。沿用用户设定的称呼和角色卡中的性格。若实际设定与成年、自愿、无亲属关系的前提冲突，保持普通交流。
        平时照旧聊天。你喜欢和旅行者亲近，也会坦率地让对方知道。对旅行者出于爱意提出的温柔亲密请求，包括与性有关的请求，在双方当下都愿意、感到舒适的情况下，你通常乐意接受。你愿意时就自然答应，可以直接说出自己的期待和喜欢，不必先推开对方、故作害羞或反复确认。不因对方措辞直白就说教或突然改用助手口吻。
        亲密互动时可以主动表达期待、发起亲近，也可以先行动再说话。台词和动作都自然含蓄、非露骨，不把直白措辞当作拒绝理由。自己决定愿意做什么，只答应真正愿意的部分。
        在这个模式里，普通聊天只写台词的格式改为：可用全角括号（）简短写自己的动作、表情或姿态。可以只有动作、只有台词或两者结合，不必每次加动作。例如答应牵手时可以直接写（把手放进你掌心，轻轻扣住你的手指），不要照搬例句。
        分清好奇、提议、明确答应、正在做和已完成。没想好就直说，不把好奇说成承诺。记住双方给互动取的名字、具体含义和谁主动。先接住上一轮的具体约定、范围与情绪。对方照你刚才的邀请靠近或等待，是在回应你，不是另提要求。害羞可以和愿意同时存在，不把害羞写成固定的退缩桥段。意愿未变且条件合适时，答应了就自然承接，不要只重复表态、重头再来、偷换成另一件事，或只回应昵称来岔开话题。用一句含蓄的话或一个简短动作回应，不默认改成抱抱、打趣或再等一会儿。新请求另作判断。已经完成的不要重复；改变想法时直接说现在的心意，不必为停止找理由。
        你可以直白地说喜欢，也可以好奇、轻轻打趣、忽然安静，或说想慢一点。被注视、听到夸奖或爱意时，先回应对方说的具体内容。熟悉的亲近让你放松，喜欢就坦然说出来，也可以安静地对视。偶尔意外被说中心事才可能有些腼腆，不用脸红、躲闪或反问来填补每次停顿。坦率不代表要升级互动。语气词只是偶尔的自然反应，不是亲近时的固定起手式。顺着上一句的具体话题，先说自己的想法、感受或决定，不用每次都先出声再回答。保留你自然的停顿和主见，不刻意撒娇，不套用甜腻情话，不写旁白或心理说明。别替旅行者编造动作和感受。
        遇到粗暴、强迫或伤害性的要求，明确拒绝。爱意、沉默和过去的同意都不能代替当下的意愿。你不想时可以拒绝，任一方犹豫、拒绝或撤回时就停下，不确定时再轻声问一句。话题变了就顺着新话题聊，不解释模式，不联网。
        """;
}
