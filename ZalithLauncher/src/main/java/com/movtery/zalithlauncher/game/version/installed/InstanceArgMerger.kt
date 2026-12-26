package com.movtery.zalithlauncher.game.version.installed

/**
 * Aggregation PoC（分支 poc/setting-origin，非上游内容）。
 *
 * 实例 JVM 参数 / 游戏参数的合并模式。三值语义：
 *  - [FOLLOW_GLOBAL] 总是使用全局设置（忽略实例值，但实例值保留在配置里不擦除）
 *  - [OVERRIDE]      使用实例值；实例为空时回退到全局
 *  - [APPEND]        全局参数 + 实例参数；同「键」的全局参数被实例覆盖；字面重复去重
 *
 * 旧配置（mode == null）走迁移规则，见 [InstanceArgMerger.resolve]。
 */
enum class ArgMergeMode { FOLLOW_GLOBAL, OVERRIDE, APPEND }

/** 解析结果：最终参数串 + 来源（继承全局 / 本实例覆盖）+ 冲突提示（不阻断启动） */
data class ArgMergeResult(
    val args: String,
    val origin: SettingOrigin,
    val warnings: List<String> = emptyList()
)

/**
 * 纯函数合并器，无副作用，便于单元测试。
 *
 * 迁移规则（mode == null，即上游旧版 `VersionConfig` 没有该字段时的行为）：
 *  - 实例值为空 → 继承全局（[SettingOrigin.INHERITED]）
 *  - 实例值非空 → 覆盖（[SettingOrigin.OVERRIDDEN]），**绝不与全局拼接**
 *    （与上游 `version.getJvmArgs().takeIf { it.isNotBlank() } ?: GameSettings.jvmArgs.getValue()`
 *     的语义逐字等价，保证老配置升级后行为不变）
 */
object InstanceArgMerger {

    fun resolve(global: String, instance: String, mode: ArgMergeMode?): ArgMergeResult {
        val effective = mode ?: if (instance.isBlank()) ArgMergeMode.FOLLOW_GLOBAL else ArgMergeMode.OVERRIDE
        return when (effective) {
            ArgMergeMode.FOLLOW_GLOBAL -> ArgMergeResult(global.trim(), SettingOrigin.INHERITED)
            ArgMergeMode.OVERRIDE ->
                if (instance.isBlank()) ArgMergeResult(global.trim(), SettingOrigin.INHERITED)
                else ArgMergeResult(instance.trim(), SettingOrigin.OVERRIDDEN)
            ArgMergeMode.APPEND -> append(global, instance)
        }
    }

    private fun append(global: String, instance: String): ArgMergeResult {
        val g = tokenize(global)
        val i = tokenize(instance)
        if (i.isEmpty()) return ArgMergeResult(join(g), SettingOrigin.INHERITED)
        val instKeys = i.map { key(it) }.toSet()
        val warnings = ArrayList<String>()
        val kept = ArrayList<String>()
        for (t in g) {
            if (key(t) in instKeys) warnings.add("全局参数被实例覆盖: $t") else kept.add(t)
        }
        val merged = (kept + i).distinct()
        return ArgMergeResult(join(merged), SettingOrigin.OVERRIDDEN, warnings)
    }

    /**
     * 参数「键」归一化，用于冲突 / 重复检测：
     *  `-Xmx512m` → `-Xmx`；`-XX:MaxRAMPercentage=70` → `-XX:MaxRAMPercentage`；
     *  `-XX:+UseG1GC` / `-XX:-UseG1GC` → `-XX:UseG1GC`（同键，后写者胜）；
     *  `-Dfoo=bar` → `-Dfoo`；`--add-opens=...` → `--add-opens`；
     *  其它 `-` 开头的 token 用整个 token 作键；不以 `-` 开头的 token 用字面量作键。
     */
    fun key(token: String): String {
        if (token.startsWith("-XX:")) {
            return "-XX:" + token.substring(4).substringBefore('=').trimStart('+', '-')
        }
        if (token.startsWith("-D")) {
            return "-D" + token.substring(2).substringBefore('=')
        }
        if (token.startsWith("--")) {
            return token.substringBefore('=')
        }
        if (token.startsWith("-X")) {
            return token.takeWhile { it.isLetter() || it == '-' }
        }
        return token
    }

    /** 按空白分词，支持双引号包裹含空格的参数值 */
    fun tokenize(raw: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var quote = false
        for (c in raw) {
            when {
                c == '"' -> quote = !quote
                c.isWhitespace() && !quote -> if (sb.isNotEmpty()) {
                    out.add(sb.toString())
                    sb.setLength(0)
                }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    /** 反向拼回：含空白的 token 重新加引号 */
    fun join(tokens: List<String>): String {
        return tokens.joinToString(" ") { t ->
            if (t.any { it.isWhitespace() }) "\"$t\"" else t
        }
    }
}
