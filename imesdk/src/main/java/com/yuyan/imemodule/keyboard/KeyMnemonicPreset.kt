package com.yuyan.imemodule.keyboard

val doubleFlyMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "iu",
    51 to "ei",
    46 to "uan van",
    48 to "ue ve",
    53 to "un vn",
    49 to "sh",
    37 to "ch",
    43 to "uo",
    44 to "ie",
    47 to "iong ong",
    32 to "ai",
    34 to "en",
    35 to "eng",
    36 to "ang",
    38 to "an",
    39 to "ing uai",
    40 to "iang uang",
    75 to "分词",
    54 to "ou",
    52 to "ia ua",
    31 to "ao",
    50 to "ui zh",
    30 to "in",
    42 to "iao",
    41 to "ian",
)

val doubleNaturalMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "iu",
    51 to "ia ua",
    46 to "uan van",
    48 to "ue ve",
    53 to "uai ing",
    49 to "sh",
    37 to "ch",
    43 to "uo",
    44 to "un vn",
    47 to "iong ong",
    32 to "iang uang",
    34 to "en",
    35 to "eng",
    36 to "ang",
    38 to "an",
    39 to "ao",
    40 to "ai",
    75 to "分词",
    54 to "ei",
    52 to "ie",
    31 to "iao",
    50 to "ui zh",
    30 to "ou",
    42 to "in",
    41 to "ian",
)

val doubleAbcMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "ei",
    51 to "ian",
    33 to "ch",
    46 to "iu er",
    48 to "iang uang",
    53 to "ing",
    43 to "uo",
    44 to "uan",
    29 to "zh",
    47 to "iong ong",
    32 to "ia ua",
    34 to "en",
    35 to "eng",
    36 to "ang",
    38 to "an",
    39 to "ao",
    40 to "ai",
    75 to "分词",
    54 to "iao",
    52 to "ie",
    31 to "in uai",
    50 to "ve sh",
    30 to "ou",
    42 to "un",
    41 to "ue ui",
)

val doubleZiguangMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "ao",
    51 to "en",
    46 to "an",
    48 to "eng",
    53 to "in uai",
    49 to "zh",
    37 to "sh",
    43 to "uo",
    44 to "ai",
    29 to "ch",
    47 to "ang",
    32 to "ie",
    34 to "ian",
    35 to "iang uang",
    36 to "ong iong",
    38 to "iu er",
    39 to "ei",
    40 to "uan",
    54 to "ou",
    52 to "ia ua",
    30 to "iao",
    42 to "ui ve ue",
    41 to "un",
)

val doubleMSMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "iu",
    51 to "ia ua",
    46 to "uan er",
    48 to "ue",
    53 to "uai v",
    49 to "sh",
    37 to "ch",
    43 to "uo",
    44 to "un",
    47 to "ong iong",
    32 to "iang uang",
    34 to "en",
    35 to "eng",
    36 to "ang",
    38 to "an",
    39 to "ao",
    40 to "ai",
    54 to "ei",
    52 to "ie",
    31 to "iao",
    50 to "ve ui zh",
    30 to "ou",
    42 to "in",
    41 to "ian",
)

val doubleSogouMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "iu",
    51 to "ia ua",
    46 to "uan er",
    48 to "ue ve",
    53 to "uai v",
    49 to "sh",
    37 to "ch",
    43 to "uo",
    44 to "un",
    47 to "ong iong",
    32 to "iang uang",
    34 to "en",
    35 to "eng",
    36 to "ang",
    38 to "an",
    39 to "ao",
    40 to "ai",
    54 to "ei",
    52 to "ie",
    31 to "iao",
    50 to "ui zh",
    30 to "ou",
    42 to "in",
    41 to "ian",
)

val lx17MnemonicPreset: Map<Int, String> = hashMapOf(
    36 to "a ia ua",
    47 to "en in",
    54 to "ang iao",
    30 to "ao iong",
    52 to "uai uan",
    41 to "ie uo",
    40 to "ai ue",
    32 to "u",
    53 to "eng ing",
    51 to "e",
    38 to "i",
    42 to "an",
    31 to "iang ui",
    45 to "ian uang",
    35 to "ei un",
    34 to "iu ou",
    48 to "er ong",
)

/**
 * 首道双拼 韵母助记（26 键）：键码 → 该键承担的韵母，zh/ch/sh 落在 V/I/E 上。
 * 与 double_pinyin_shoudao.prism.bin 的韵母表一一对应（q:iu w:ua e:e+sh r:ie t:uan y:ang …）。
 */
val doubleShoudaoMnemonicPreset: Map<Int, String> = hashMapOf(
    45 to "iu",        // Q
    51 to "ua",        // W
    33 to "e sh",      // E：sh 声母 + e
    46 to "ie",        // R
    48 to "uan",       // T
    53 to "ang",       // Y
    49 to "u",         // U
    37 to "i ch",      // I：ch 声母 + i
    43 to "o uo",      // O
    44 to "iao",       // P
    29 to "a",         // A
    47 to "ou",        // S
    32 to "ao",        // D
    34 to "eng",       // F
    35 to "uai ing",   // G
    36 to "ong iong",  // H
    38 to "an",        // J
    39 to "en ia",     // K
    40 to "ai ue",     // L
    54 to "un",        // Z
    52 to "iang uang", // X
    31 to "in",        // C
    50 to "ü ui zh",   // V：zh 声母 + ü + ui
    30 to "üe",        // B
    42 to "ian",       // N
    41 to "ei",        // M
)

/**
 * 格道17键 韵母助记：键码 → 该格承担的韵母。
 * 顺序与格道官方键位图一致（z: en iang / s: eng ie / c: a ia / f: ang ua er …），
 * 与 prism 里的韵母表一一对应，改映射时必须和 assets 里的 double_pinyin_gedao.prism.bin 一起改。
 */
val lx17GedaoMnemonicPreset: Map<Int, String> = hashMapOf(
    54 to "en iang",   // Zh
    47 to "eng ie",    // Sh
    31 to "a ia",      // Ch
    34 to "ang ua er", // ZF
    51 to "an",        // SW
    41 to "uan v o",   // CM
    40 to "ai ue",     // L
    32 to "u",         // D
    53 to "uo ing",    // Y
    42 to "e",         // NH
    38 to "i",         // J
    48 to "iu ong",    // TR
    44 to "uai un ei", // PK
    45 to "uang ian",  // Q~
    35 to "ui in",     // G
    30 to "iong ao",   // B
    52 to "iao ou",    // X
)

/** 17 键键盘当前方案的韵母助记 */
fun lx17MnemonicFor(code: Int): String =
    if (Lx17Scheme.isGedao) lx17GedaoMnemonicPreset[code] ?: "" else lx17MnemonicPreset[code] ?: ""
