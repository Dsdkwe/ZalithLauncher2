package com.movtery.zalithlauncher.game.version.installed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Aggregation PoC 单元测试（分支 poc/setting-origin）。
 * 重点验证「旧配置迁移不改变行为」与「APPEND 不做无条件拼接」。
 */
class InstanceArgMergerTest {

    @Test
    fun legacy_nullMode_blankInstance_inheritsGlobal() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G", instance = "", mode = null)
        assertEquals("-Xmx2G", r.args)
        assertEquals(SettingOrigin.INHERITED, r.origin)
        assertTrue(r.warnings.isEmpty())
    }

    @Test
    fun legacy_nullMode_nonBlankInstance_overridesWithoutConcatenation() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G -XX:+UseG1GC", instance = "-Dfoo=1", mode = null)
        assertEquals("-Dfoo=1", r.args)
        assertEquals(SettingOrigin.OVERRIDDEN, r.origin)
        assertTrue(r.warnings.isEmpty())
    }

    @Test
    fun legacy_nullMode_whitespaceOnlyInstance_treatedAsBlank() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G", instance = "   ", mode = null)
        assertEquals("-Xmx2G", r.args)
        assertEquals(SettingOrigin.INHERITED, r.origin)
    }

    @Test
    fun followGlobal_ignoresNonBlankInstance() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G", instance = "-Xmx8G", mode = ArgMergeMode.FOLLOW_GLOBAL)
        assertEquals("-Xmx2G", r.args)
        assertEquals(SettingOrigin.INHERITED, r.origin)
    }

    @Test
    fun override_blankInstance_fallsBackToGlobal() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G", instance = "", mode = ArgMergeMode.OVERRIDE)
        assertEquals("-Xmx2G", r.args)
        assertEquals(SettingOrigin.INHERITED, r.origin)
    }

    @Test
    fun append_sameKey_instanceWinsAndGlobalDropped() {
        val r = InstanceArgMerger.resolve(
            global = "-Xmx2G -XX:+UseG1GC",
            instance = "-Xmx4G",
            mode = ArgMergeMode.APPEND
        )
        assertEquals("-XX:+UseG1GC -Xmx4G", r.args)
        assertEquals(SettingOrigin.OVERRIDDEN, r.origin)
        assertEquals(1, r.warnings.size)
        assertTrue(r.warnings[0].contains("-Xmx2G"))
    }

    @Test
    fun append_literalDuplicatesRemoved() {
        val r = InstanceArgMerger.resolve(
            global = "-Dfoo=1 -Dbar=2",
            instance = "-Dbar=2",
            mode = ArgMergeMode.APPEND
        )
        assertEquals("-Dfoo=1 -Dbar=2", r.args)
    }

    @Test
    fun append_differentValueSameKey_instanceWins() {
        val r = InstanceArgMerger.resolve(
            global = "-Dbar=2",
            instance = "-Dbar=3",
            mode = ArgMergeMode.APPEND
        )
        assertEquals("-Dbar=3", r.args)
        assertEquals(1, r.warnings.size)
    }

    @Test
    fun append_blankInstance_inheritsGlobal() {
        val r = InstanceArgMerger.resolve(global = "-Xmx2G", instance = "  ", mode = ArgMergeMode.APPEND)
        assertEquals("-Xmx2G", r.args)
        assertEquals(SettingOrigin.INHERITED, r.origin)
    }

    @Test
    fun append_xxToggleSignNormalizedToSameKey() {
        val r = InstanceArgMerger.resolve(
            global = "-XX:+UseG1GC",
            instance = "-XX:-UseG1GC",
            mode = ArgMergeMode.APPEND
        )
        assertEquals("-XX:-UseG1GC", r.args)
        assertEquals(1, r.warnings.size)
    }

    @Test
    fun tokenizeAndJoin_preserveQuotedValueWithSpace() {
        val r = InstanceArgMerger.resolve(
            global = "-Dx=1",
            instance = "-Dmsg=\"hello world\"",
            mode = ArgMergeMode.APPEND
        )
        assertEquals("-Dx=1 -Dmsg=hello world", r.args.replace("\"", ""))
        assertEquals(listOf("-Dx=1", "-Dmsg=hello world"), InstanceArgMerger.tokenize(r.args))
        // join() 对整个含空白的 token 加引号，即 -Dmsg="..." 变为 "-Dmsg=hello world"
        assertTrue(r.args.contains("\"-Dmsg=hello world\""))
        assertEquals("-Dx=1 \"-Dmsg=hello world\"", r.args)
    }

    @Test
    fun keyNormalization() {
        assertEquals("-Xmx", InstanceArgMerger.key("-Xmx512m"))
        assertEquals("-Xss", InstanceArgMerger.key("-Xss20m"))
        assertEquals("-XX:MaxRAMPercentage", InstanceArgMerger.key("-XX:MaxRAMPercentage=70"))
        assertEquals("-XX:UseG1GC", InstanceArgMerger.key("-XX:+UseG1GC"))
        assertEquals("-XX:UseG1GC", InstanceArgMerger.key("-XX:-UseG1GC"))
        assertEquals("-Dfoo", InstanceArgMerger.key("-Dfoo=bar"))
        assertEquals("--add-opens", InstanceArgMerger.key("--add-opens=java.base/java.lang=ALL-UNNAMED"))
        assertEquals("plain", InstanceArgMerger.key("plain"))
    }
}