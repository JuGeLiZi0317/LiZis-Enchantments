package com.lizi.enchantments.client.util;

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 零外部依赖的纯 Java 汉字拼音搜索工具（仅 {@code Dist.CLIENT}）。
 * <p>
 * 基于 Java 原生 {@code GB2312} 一级汉字（3,755 字，按全拼严格递增排序）构建二分查表，
 * 并内置覆盖 Minecraft 原版与模组高频二级汉字及常见多音字的补充映射表，
 * 支持中文原文、英文注册 ID、完整拼音（无空格）及拼音首字母的多维即时检索。
 */
@OnlyIn(Dist.CLIENT)
public final class PinyinSearchHelper {

    /**
     * GB2312 一级汉字（0xB0A1 ~ 0xD7F9）共 396 个音节起始码点（有符号偏移：{@code unsignedCode - 65536}）。
     */
    private static final int[] GB2312_PINYIN_CODES = {
            -20319, -20317, -20304, -20295, -20292, -20283, -20265, -20257, -20242, -20230,
            -20051, -20036, -20032, -20026, -20002, -19990, -19986, -19982, -19976, -19805,
            -19784, -19775, -19774, -19763, -19756, -19751, -19746, -19741, -19739, -19728,
            -19725, -19715, -19540, -19531, -19525, -19515, -19500, -19484, -19479, -19467,
            -19289, -19288, -19281, -19275, -19270, -19263, -19261, -19249, -19243, -19242,
            -19238, -19235, -19227, -19224, -19218, -19212, -19038, -19023, -19018, -19006,
            -19003, -18996, -18977, -18961, -18952, -18783, -18774, -18773, -18763, -18756,
            -18741, -18735, -18731, -18722, -18710, -18697, -18696, -18526, -18518, -18501,
            -18490, -18478, -18463, -18448, -18447, -18446, -18239, -18237, -18231, -18220,
            -18211, -18201, -18184, -18183, -18181, -18012, -17997, -17988, -17970, -17964,
            -17961, -17950, -17947, -17931, -17928, -17922, -17759, -17752, -17733, -17730,
            -17721, -17703, -17701, -17697, -17692, -17683, -17676, -17496, -17487, -17482,
            -17468, -17454, -17433, -17427, -17417, -17202, -17185, -16983, -16970, -16942,
            -16915, -16733, -16708, -16706, -16689, -16664, -16657, -16647, -16474, -16470,
            -16465, -16459, -16452, -16448, -16433, -16429, -16427, -16423, -16419, -16412,
            -16407, -16403, -16401, -16393, -16220, -16216, -16212, -16205, -16202, -16187,
            -16180, -16171, -16169, -16158, -16155, -15959, -15958, -15944, -15933, -15920,
            -15915, -15903, -15889, -15878, -15707, -15701, -15681, -15667, -15661, -15659,
            -15652, -15640, -15631, -15625, -15454, -15448, -15436, -15435, -15419, -15416,
            -15408, -15394, -15385, -15377, -15375, -15369, -15363, -15362, -15183, -15180,
            -15165, -15158, -15153, -15150, -15149, -15144, -15143, -15141, -15140, -15139,
            -15128, -15121, -15119, -15117, -15110, -15109, -14941, -14937, -14933, -14930,
            -14929, -14928, -14926, -14922, -14921, -14914, -14908, -14902, -14894, -14889,
            -14882, -14873, -14871, -14857, -14678, -14674, -14670, -14668, -14663, -14654,
            -14645, -14630, -14594, -14429, -14407, -14399, -14384, -14379, -14368, -14355,
            -14353, -14345, -14170, -14159, -14151, -14149, -14145, -14140, -14137, -14135,
            -14125, -14123, -14122, -14112, -14109, -14099, -14097, -14094, -14092, -14090,
            -14087, -14083, -13917, -13914, -13910, -13907, -13906, -13905, -13896, -13894,
            -13878, -13870, -13859, -13847, -13831, -13658, -13611, -13601, -13406, -13404,
            -13400, -13398, -13395, -13391, -13387, -13383, -13367, -13359, -13356, -13343,
            -13340, -13329, -13326, -13318, -13147, -13138, -13120, -13107, -13096, -13095,
            -13091, -13076, -13068, -13063, -13060, -12888, -12875, -12871, -12860, -12858,
            -12852, -12849, -12838, -12831, -12829, -12812, -12802, -12607, -12597, -12594,
            -12585, -12556, -12359, -12346, -12320, -12300, -12120, -12099, -12089, -12074,
            -12067, -12058, -12039, -11867, -11861, -11847, -11831, -11798, -11781, -11604,
            -11589, -11536, -11358, -11340, -11339, -11324, -11303, -11097, -11077, -11067,
            -11055, -11052, -11045, -11041, -11038, -11024, -11020, -11019, -11018, -11014,
            -10838, -10832, -10815, -10800, -10790, -10780, -10764, -10587, -10544, -10533,
            -10519, -10331, -10329, -10328, -10322, -10315, -10309, -10307, -10296, -10281,
            -10274, -10270, -10262, -10260, -10256, -10254
    };

    private static final String[] GB2312_PINYIN_STRINGS = {
            "a", "ai", "an", "ang", "ao", "ba", "bai", "ban", "bang", "bao",
            "bei", "ben", "beng", "bi", "bian", "biao", "bie", "bin", "bing", "bo",
            "bu", "ca", "cai", "can", "cang", "cao", "ce", "ceng", "cha", "chai",
            "chan", "chang", "chao", "che", "chen", "cheng", "chi", "chong", "chou", "chu",
            "chuai", "chuan", "chuang", "chui", "chun", "chuo", "ci", "cong", "cou", "cu",
            "cuan", "cui", "cun", "cuo", "da", "dai", "dan", "dang", "dao", "de",
            "deng", "di", "dian", "diao", "die", "ding", "diu", "dong", "dou", "du",
            "duan", "dui", "dun", "duo", "e", "en", "er", "fa", "fan", "fang",
            "fei", "fen", "feng", "fo", "fou", "fu", "ga", "gai", "gan", "gang",
            "gao", "ge", "gei", "gen", "geng", "gong", "gou", "gu", "gua", "guai",
            "guan", "guang", "gui", "gun", "guo", "ha", "hai", "han", "hang", "hao",
            "he", "hei", "hen", "heng", "hong", "hou", "hu", "hua", "huai", "huan",
            "huang", "hui", "hun", "huo", "ji", "jia", "jian", "jiang", "jiao", "jie",
            "jin", "jing", "jiong", "jiu", "ju", "juan", "jue", "jun", "ka", "kai",
            "kan", "kang", "kao", "ke", "ken", "keng", "kong", "kou", "ku", "kua",
            "kuai", "kuan", "kuang", "kui", "kun", "kuo", "la", "lai", "lan", "lang",
            "lao", "le", "lei", "leng", "li", "lia", "lian", "liang", "liao", "lie",
            "lin", "ling", "liu", "long", "lou", "lu", "lv", "luan", "lue", "lun",
            "luo", "ma", "mai", "man", "mang", "mao", "me", "mei", "men", "meng",
            "mi", "mian", "miao", "mie", "min", "ming", "miu", "mo", "mou", "mu",
            "na", "nai", "nan", "nang", "nao", "ne", "nei", "nen", "neng", "ni",
            "nian", "niang", "niao", "nie", "nin", "ning", "niu", "nong", "nu", "nv",
            "nuan", "nue", "nuo", "o", "ou", "pa", "pai", "pan", "pang", "pao",
            "pei", "pen", "peng", "pi", "pian", "piao", "pie", "pin", "ping", "po",
            "pu", "qi", "qia", "qian", "qiang", "qiao", "qie", "qin", "qing", "qiong",
            "qiu", "qu", "quan", "que", "qun", "ran", "rang", "rao", "re", "ren",
            "reng", "ri", "rong", "rou", "ru", "ruan", "rui", "run", "ruo", "sa",
            "sai", "san", "sang", "sao", "se", "sen", "seng", "sha", "shai", "shan",
            "shang", "shao", "she", "shen", "sheng", "shi", "shou", "shu", "shua", "shuai",
            "shuan", "shuang", "shui", "shun", "shuo", "si", "song", "sou", "su", "suan",
            "sui", "sun", "suo", "ta", "tai", "tan", "tang", "tao", "te", "teng",
            "ti", "tian", "tiao", "tie", "ting", "tong", "tou", "tu", "tuan", "tui",
            "tun", "tuo", "wa", "wai", "wan", "wang", "wei", "wen", "weng", "wo",
            "wu", "xi", "xia", "xian", "xiang", "xiao", "xie", "xin", "xing", "xiong",
            "xiu", "xu", "xuan", "xue", "xun", "ya", "yan", "yang", "yao", "ye",
            "yi", "yin", "ying", "yo", "yong", "you", "yu", "yuan", "yue", "yun",
            "za", "zai", "zan", "zang", "zao", "ze", "zei", "zen", "zeng", "zha",
            "zhai", "zhan", "zhang", "zhao", "zhe", "zhen", "zheng", "zhi", "zhong", "zhou",
            "zhu", "zhua", "zhuai", "zhuan", "zhuang", "zhui", "zhun", "zhuo", "zi", "zong",
            "zou", "zu", "zuan", "zui", "zun", "zuo"
    };

    @Nullable
    private static final Charset GB2312_CHARSET = resolveGb2312Charset();

    /**
     * Minecraft 原版与模组高频二级汉字（及关键专用字）补充拼音表。
     */
    private static final Map<Character, String> EXTRA_HANZI_PINYIN = buildExtraHanziMap();

    /**
     * 常见多音字的备选读音（用于在主读音之外同时支持玩家习惯拼法，如「弹反」支持 tanfan / danfan）。
     */
    private static final Map<Character, String> POLYPHONIC_ALT_PINYIN = buildPolyphonicAltMap();

    private PinyinSearchHelper() {
    }

    @Nullable
    private static Charset resolveGb2312Charset() {
        if (Charset.isSupported("GB2312")) {
            return Charset.forName("GB2312");
        }
        if (Charset.isSupported("GBK")) {
            return Charset.forName("GBK");
        }
        return null;
    }

    private static Map<Character, String> buildExtraHanziMap() {
        Map<Character, String> m = new HashMap<>(160);
        // 明确指定的核心高频字与武器/附魔/元素/奇幻类二级汉字
        m.put('镐', "gao");
        m.put('戟', "ji");
        m.put('鞘', "qiao");
        m.put('熔', "rong");
        m.put('陨', "yun");
        m.put('诀', "jue");
        m.put('斩', "zhan");
        m.put('铠', "kai");
        m.put('弩', "nu");
        m.put('烬', "jin");
        m.put('瞬', "shun");
        m.put('雳', "li");
        m.put('飓', "ju");
        m.put('魅', "mei");
        m.put('凋', "diao");
        m.put('淬', "cui");
        m.put('铭', "ming");
        m.put('祛', "qu");
        m.put('漩', "xuan");

        // 常见战斗/魔法/自然/矿物/装备类二级汉字
        m.put('噬', "shi");
        m.put('弑', "shi");
        m.put('穹', "qiong");
        m.put('冥', "ming");
        m.put('煌', "huang");
        m.put('黯', "an");
        m.put('岚', "lan");
        m.put('霆', "ting");
        m.put('曜', "yao");
        m.put('曦', "xi");
        m.put('晖', "hui");
        m.put('霄', "xiao");
        m.put('啸', "xiao");
        m.put('溟', "ming");
        m.put('炽', "chi");
        m.put('炙', "zhi");
        m.put('冽', "lie");
        m.put('凛', "lin");
        m.put('罡', "gang");
        m.put('煞', "sha");
        m.put('砾', "li");
        m.put('磐', "pan");
        m.put('棱', "leng");
        m.put('铸', "zhu");
        m.put('锻', "duan");
        m.put('焚', "fen");
        m.put('灼', "zhuo");
        m.put('渊', "yuan");
        m.put('漪', "yi");
        m.put('澜', "lan");
        m.put('汐', "xi");
        m.put('飙', "biao");
        m.put('镰', "lian");
        m.put('箓', "lu");
        m.put('篆', "zhuan");
        m.put('镌', "juan");
        m.put('涤', "di");
        m.put('戮', "lu");
        m.put('诛', "zhu");
        m.put('撼', "han");
        m.put('魇', "yan");
        m.put('魑', "chi");
        m.put('魍', "wang");
        m.put('魉', "liang");
        m.put('傀', "kui");
        m.put('儡', "lei");
        m.put('翎', "ling");
        m.put('麟', "lin");
        m.put('麒', "qi");
        m.put('凰', "huang");
        m.put('蛟', "jiao");
        m.put('鲲', "kun");
        m.put('鹏', "peng");
        m.put('隼', "sun");
        m.put('蝠', "fu");
        m.put('蛛', "zhu");
        m.put('蝎', "xie");
        m.put('蟒', "mang");
        m.put('蜥', "xi");
        m.put('瘴', "zhang");
        m.put('曳', "ye");
        m.put('掣', "che");
        m.put('镖', "biao");
        m.put('矢', "shi");
        m.put('镝', "di");
        m.put('锷', "e");
        m.put('锹', "qiao");
        m.put('凿', "zao");
        m.put('锚', "mao");
        m.put('匣', "xia");
        m.put('鼎', "ding");
        m.put('砧', "zhen");
        m.put('樽', "zun");
        m.put('盏', "zhan");
        m.put('珀', "po");
        m.put('珏', "jue");
        m.put('琉', "liu");
        m.put('翡', "fei");
        m.put('瑙', "nao");
        m.put('琥', "hu");
        m.put('锭', "ding");
        m.put('屑', "xie");
        m.put('钚', "bu");
        m.put('钋', "po");
        m.put('铀', "you");
        m.put('钍', "tu");
        m.put('钛', "tai");
        m.put('钨', "wu");
        m.put('铬', "ge");
        m.put('钴', "gu");
        m.put('镍', "nie");
        m.put('铂', "bo");
        m.put('湮', "yan");
        m.put('寰', "huan");
        m.put('彗', "hui");
        m.put('璀', "cui");
        m.put('璨', "can");
        m.put('熠', "yi");
        m.put('炫', "xuan");
        m.put('绯', "fei");
        m.put('绛', "jiang");
        m.put('黛', "dai");
        m.put('瑾', "jin");
        m.put('瑜', "yu");
        m.put('瑶', "yao");
        m.put('璇', "xuan");
        m.put('玑', "ji");
        m.put('珩', "heng");
        m.put('琪', "qi");
        m.put('琳', "lin");
        m.put('琅', "lang");
        m.put('琰', "yan");
        m.put('琛', "chen");
        m.put('瑛', "ying");
        m.put('掠', "lue");
        return Map.copyOf(m);
    }

    private static Map<Character, String> buildPolyphonicAltMap() {
        Map<Character, String> m = new HashMap<>(16);
        m.put('弹', "tan");   // 弹反/弹跳/弹簧（GB2312 主音为 dan）
        m.put('重', "chong"); // 多重射击（GB2312 主音为 zhong）
        m.put('行', "hang");
        m.put('降', "xiang");
        m.put('长', "zhang");
        m.put('血', "xie");
        m.put('传', "zhuan");
        m.put('调', "tiao");
        m.put('秘', "bi");
        m.put('还', "hai");
        m.put('着', "zhuo");
        return Map.copyOf(m);
    }

    /**
     * 规范化用户输入的搜索词（去首尾空白并转小写）。
     */
    public static String normalizeQuery(@Nullable String rawQuery) {
        return rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 查询单个汉字的主拼音（小写无音调）；非汉字或未收录字符返回 {@code null}。
     */
    @Nullable
    public static String lookupHanziPinyin(char ch) {
        String extra = EXTRA_HANZI_PINYIN.get(ch);
        if (extra != null) {
            return extra;
        }
        if (GB2312_CHARSET == null || ch < 0x4E00 || ch > 0x9FFF) {
            return null;
        }
        byte[] bytes = String.valueOf(ch).getBytes(GB2312_CHARSET);
        if (bytes.length != 2) {
            return null;
        }
        int code = ((bytes[0] & 0xFF) << 8) + (bytes[1] & 0xFF) - 65536;
        if (code < -20319 || code > -10247) {
            return null;
        }
        int lo = 0;
        int hi = GB2312_PINYIN_CODES.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (GB2312_PINYIN_CODES[mid] <= code) {
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return hi >= 0 ? GB2312_PINYIN_STRINGS[hi] : null;
    }

    /**
     * 将文本转换为无空格全拼（保留英文字母与数字的小写形式）。
     */
    public static String toFullPinyin(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length() * 3);
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            String py = lookupHanziPinyin(ch);
            if (py != null) {
                out.append(py);
            } else if (Character.isLetterOrDigit(ch)) {
                out.append(Character.toLowerCase(ch));
            }
        }
        return out.toString();
    }

    /**
     * 将文本转换为拼音首字母串（保留英文字母与数字的小写形式）。
     */
    public static String toInitials(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            String py = lookupHanziPinyin(ch);
            if (py != null && !py.isEmpty()) {
                out.append(py.charAt(0));
            } else if (Character.isLetterOrDigit(ch)) {
                out.append(Character.toLowerCase(ch));
            }
        }
        return out.toString();
    }

    /**
     * 为单条附魔/词条构建预缓存搜索索引，避免渲染或键入期间重复计算拼音。
     *
     * @param displayName 本地化主名称（用于原文匹配与全拼/首字母索引）
     * @param extraTexts  额外检索文本（如注册 ID、模组名、描述正文等）
     */
    public static SearchIndex buildIndex(@Nullable String displayName, String... extraTexts) {
        String safeName = displayName == null ? "" : displayName;
        String lowerName = safeName.toLowerCase(Locale.ROOT);

        StringBuilder secondary = new StringBuilder();
        if (extraTexts != null) {
            for (String extra : extraTexts) {
                if (extra != null && !extra.isEmpty()) {
                    if (!secondary.isEmpty()) {
                        secondary.append('\n');
                    }
                    secondary.append(extra.toLowerCase(Locale.ROOT));
                }
            }
        }

        StringBuilder full = new StringBuilder(safeName.length() * 3);
        StringBuilder initials = new StringBuilder(safeName.length());
        StringBuilder altFull = new StringBuilder(safeName.length() * 3);
        StringBuilder altInitials = new StringBuilder(safeName.length());
        boolean hasAlt = false;

        for (int i = 0; i < safeName.length(); i++) {
            char ch = safeName.charAt(i);
            String py = lookupHanziPinyin(ch);
            if (py != null && !py.isEmpty()) {
                full.append(py);
                initials.append(py.charAt(0));
                String alt = POLYPHONIC_ALT_PINYIN.get(ch);
                if (alt != null && !alt.isEmpty()) {
                    hasAlt = true;
                    altFull.append(alt);
                    altInitials.append(alt.charAt(0));
                } else {
                    altFull.append(py);
                    altInitials.append(py.charAt(0));
                }
            } else if (Character.isLetterOrDigit(ch)) {
                char lower = Character.toLowerCase(ch);
                full.append(lower);
                initials.append(lower);
                altFull.append(lower);
                altInitials.append(lower);
            }
        }

        return new SearchIndex(
                lowerName,
                secondary.toString(),
                full.toString(),
                initials.toString(),
                hasAlt ? altFull.toString() : "",
                hasAlt ? altInitials.toString() : ""
        );
    }

    /**
     * 预缓存的词条多维搜索索引。
     */
    public record SearchIndex(
            String lowerName,
            String lowerExtra,
            String fullPinyin,
            String initials,
            String altFullPinyin,
            String altInitials
    ) {
        /**
         * 判断规范化（已 trim 且小写）的查询词是否命中中文原文 / 英文 ID / 全拼 / 首字母任一维度。
         */
        public boolean matches(String normalizedQuery) {
            if (normalizedQuery == null || normalizedQuery.isEmpty()) {
                return true;
            }
            if (this.matchesToken(normalizedQuery)) {
                return true;
            }
            // 支持带空格的多词组合查询（例如 "lizi jz" 或 "jian xian"），全部命中即通过
            if (normalizedQuery.indexOf(' ') >= 0) {
                String[] tokens = normalizedQuery.split("\\s+");
                boolean anyToken = false;
                for (String token : tokens) {
                    if (token.isEmpty()) {
                        continue;
                    }
                    anyToken = true;
                    if (!this.matchesToken(token)) {
                        return false;
                    }
                }
                return anyToken;
            }
            return false;
        }

        private boolean matchesToken(String token) {
            if (this.lowerName.contains(token)
                    || this.lowerExtra.contains(token)
                    || this.fullPinyin.contains(token)
                    || this.initials.contains(token)) {
                return true;
            }
            return !this.altFullPinyin.isEmpty()
                    && (this.altFullPinyin.contains(token) || this.altInitials.contains(token));
        }
    }
}
