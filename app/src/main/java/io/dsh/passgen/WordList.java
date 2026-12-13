package io.dsh.passgen;

/**
 * 密码短语模式使用的常见英文单词表（纯 Java，不依赖 Android）。
 *
 * <p>所有单词均为 3~8 位小写英文字母且互不重复；短语生成时随机取用。
 * 单词表按长度分组、组内按字典序排列，便于人工核对。</p>
 */
final class WordList {

    /** 3~8 位常见小写英文单词，至少 500 个且互不重复。 */
    static final String[] WORDS = {
            // ---------------------------------------------------------- 3 位
            "act", "add", "age", "ago", "aid", "aim", "air", "all", "and", "any", "arm", "art",
            "ash", "ask", "bad", "bag", "ban", "bar", "bat", "bay", "bed", "bee", "beg", "bet",
            "big", "bit", "box", "boy", "bus", "but", "buy", "cab", "can", "cap", "car", "cat",
            "cop", "cow", "cry", "cup", "cut", "dad", "day", "did", "die", "dig", "dog", "dry",
            "due", "ear", "eat", "egg", "end", "era", "eve", "eye", "far", "fat", "few", "fit",
            "fix", "fly", "fog", "for", "fox", "fun", "gap", "gas", "get", "god", "got", "gum",
            "gun", "guy", "gym", "hat", "her", "hey", "hid", "him", "hip", "his", "hit", "hot",
            "how", "hug", "hum", "ice", "ink", "inn", "ion", "its", "jam", "jar", "jaw", "jet",
            "job", "jog", "joy", "key", "kid", "kit", "lab", "lad", "lap", "law", "lay", "leg",
            "let", "lid", "lie", "lip", "log", "lot", "low", "mad", "man", "map", "mat", "may",
            "men", "met", "mix", "mom", "mud", "mug", "net", "new", "nod", "nor", "not", "now",
            "nut", "oak", "odd", "off", "oil", "old", "one", "our", "out", "owe", "own", "pad",
            "pan", "pat", "paw", "pay", "pen", "pet", "pie", "pig", "pin", "pit", "pod", "pop",
            "pot", "pub", "put", "rag", "ram", "ran", "rap", "rat", "raw", "ray", "red", "rib",
            "rid", "rig", "rim", "rip", "rob", "rod", "rot", "row", "rub", "rug", "run", "sad",
            "saw", "say", "sea", "see", "set", "sew", "shy", "sin", "sip", "sir", "sit", "six",
            "ski", "sky", "sly", "sob", "son", "sow", "soy", "spy", "sub", "sum", "sun", "tab",
            "tag", "tan", "tap", "tar", "tax", "tea", "ten", "the", "tie", "tin", "tip", "toe",
            "ton", "too", "top", "toy", "try", "tub", "tug", "two", "urn", "use", "van", "vat",
            "vet", "via", "vow", "wag", "war", "was", "wax", "way", "web", "wet", "who", "why",
            "wig", "win", "wit", "woe", "wok", "won", "wow",
            // ---------------------------------------------------------- 4 位
            "able", "acid", "acre", "aged", "also", "area", "army", "away", "baby", "back", "bake", "bald",
            "ball", "band", "bank", "bare", "barn", "base", "bath", "bead", "beam", "bean", "bear", "beat",
            "beef", "beer", "bell", "belt", "bend", "bent", "best", "bike", "bill", "bind", "bird", "bite",
            "blue", "boat", "body", "boil", "bold", "bolt", "bomb", "bond", "bone", "book", "boot", "born",
            "boss", "both", "bowl", "burn", "busy", "cage", "cake", "call", "calm", "came", "camp", "cane",
            "cape", "card", "care", "cart", "case", "cash", "cast", "cave", "cell", "cent", "chat", "chef",
            "chip", "city", "clam", "clan", "clay", "clip", "club", "clue", "coal", "coat", "code", "coin",
            "cold", "come", "cook", "cool", "cope", "copy", "cord", "core", "corn", "cost", "cozy", "crab",
            "crew", "crop", "crow", "cube", "curl", "dark", "dart", "data", "date", "dawn", "dead", "deaf",
            "deal", "dear", "debt", "deck", "deed", "deep", "deer", "desk", "dial", "diet", "dirt", "dish",
            "disk", "dock", "doll", "dome", "done", "door", "dose", "dove", "down", "drag", "draw", "drew",
            "drip", "drop", "drug", "drum", "dual", "duck", "dull", "dumb", "dusk", "dust", "duty", "each",
            "earn", "ease", "east", "easy", "echo", "edge", "edit", "else", "even", "ever", "evil", "exam",
            "exit", "face", "fact", "fade", "fail", "fair", "fall", "fame", "farm", "fast", "fate", "fear",
            "feed", "feel", "feet", "fell", "felt", "file", "fill", "film", "find", "fine", "fire", "firm",
            "fish", "fist", "five", "flag", "flat", "flaw", "flea", "fled", "flee", "flip", "flow", "foam",
            "fold", "folk", "food", "fool", "foot", "fork", "form", "fort", "four", "free", "frog", "from",
            "fuel", "full", "fund", "gain", "game", "gate", "gear", "gene", "gift", "girl", "give", "glad",
            "goal", "goat", "gold", "golf", "gone", "good", "grab", "gram", "gray", "grew", "grid", "grim",
            "grip", "grow", "gulf", "hair", "half", "hall", "hand", "hang", "hard", "harm", "have", "hawk",
            "head", "heal", "heap", "hear", "heat", "held", "help", "herb", "here", "hero", "high", "hill",
            "hint", "hire", "hold", "hole", "holy", "home", "hook", "hope", "horn", "host", "hour", "huge",
            "hung", "hunt", "hurt", "icon", "idea", "inch", "into", "iron", "item", "jack", "jade", "jail",
            "jazz", "joke", "jump", "jury", "just", "keen", "keep", "kept", "kick", "kind", "king", "kiss",
            "knee", "knew", "knit", "knob", "knot", "know", "lace", "lack", "lady", "laid", "lake", "lamb",
            "lamp", "land", "lane", "last", "late", "lawn", "lazy", "lead", "leaf", "lean", "left", "lend",
            "lens", "less", "life", "lift", "like", "line", "link", "lion", "list", "live", "load", "loan",
            "lock", "logo", "long", "look", "loop", "lord", "lose", "loss", "lost", "loud", "love", "luck",
            "lump", "made", "mail", "main", "make", "mall", "many", "mark", "mask", "mass", "math", "meal",
            "mean", "meat", "meet", "melt", "memo", "menu", "mess", "mild", "mile", "milk", "mill", "mind",
            "mine", "mint", "miss", "mist", "mode", "move", "much", "must", "myth", "nail", "name", "navy",
            "near", "neck", "need", "neon", "nest", "news", "next", "nice", "nine", "node", "none", "noon",
            "norm", "nose", "note", "noun", "oath", "obey", "odor", "okay", "once", "only", "onto", "open",
            "oral", "oven", "over", "pack", "page", "paid", "pain", "pair", "palm", "park", "part", "pass",
            "past", "path", "peak", "pear", "peas", "peer", "pick", "pile", "pill", "pine", "pink", "pipe",
            "plan", "play", "plot", "plug", "plus", "poem", "poet", "poll", "pond", "pool", "poor", "pope",
            "pork", "port", "pose", "post", "pour", "pray", "prep", "prey", "pull", "pump", "pure", "push",
            "quit", "quiz", "race", "rack", "rail", "rain", "rake", "ramp", "rank", "rare", "rate", "read",
            "real", "rear", "rely", "rent", "rest", "rice", "rich", "ride", "ring", "rise", "risk", "road",
            "roar", "rock", "role", "roll", "roof", "room", "root", "rope", "rose", "rule", "rush", "rust",
            "safe", "said", "sail", "sale", "salt", "same", "sand", "save", "scan", "seal", "seat", "seed",
            "seek", "seem", "seen", "self", "sell", "send", "sent", "ship", "shoe", "shop", "shot", "show",
            "shut", "sick", "side", "sigh", "sign", "silk", "sing", "sink", "site", "size", "skin", "skip",
            "slam", "slap", "sled", "slip", "slow", "snap", "snow", "soap", "sock", "soda", "sofa", "soft",
            "soil", "sold", "sole", "some", "song", "soon", "sort", "soul", "soup", "sour", "spot", "star",
            "stay", "step", "stew", "stir", "stop", "such", "suit", "sung", "sure", "surf", "swim", "tail",
            "take", "tale", "talk", "tall", "tank", "tape", "task", "team", "tear", "tell", "tend", "tent",
            "term", "test", "than", "that", "them", "then", "they", "thin", "this", "thus", "tide", "tidy",
            "tile", "till", "tilt", "time", "tiny", "tire", "told", "toll", "tone", "tool", "torn", "tour",
            "town", "trap", "tree", "trim", "trio", "trip", "true", "tube", "tune", "turn", "twin", "type",
            "ugly", "unit", "upon", "urge", "used", "user", "vary", "vast", "veil", "vent", "verb", "very",
            "vest", "view", "vine", "visa", "void", "vote", "wage", "wait", "wake", "walk", "wall", "want",
            "ward", "warm", "warn", "wash", "wave", "weak", "wear", "week", "well", "went", "were", "west",
            "what", "when", "whom", "wide", "wife", "wild", "will", "wind", "wine", "wing", "wire", "wise",
            "wish", "with", "wolf", "wood", "wool", "word", "wore", "work", "worm", "wrap", "yard", "yarn",
            "year", "your", "zero", "zone", "zoom",
    };

    private WordList() {
    }

    /** 单词表长度；短语模式的熵计算与 UI 展示使用。 */
    public static int wordListSize() {
        return WORDS == null ? 0 : WORDS.length;
    }
}
