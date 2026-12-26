/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.version.installed

import android.content.Context
import android.os.Parcelable
import androidx.annotation.Keep
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.launch.LogName
import com.movtery.zalithlauncher.game.path.getVersionsHome
import com.movtery.zalithlauncher.game.renderer.SimpleRendererInfo
import com.movtery.zalithlauncher.game.support.touch_controller.VibrationHandler
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.unit.getOrMin
import com.movtery.zalithlauncher.ui.screens.content.elements.QuickPlay
import com.movtery.zalithlauncher.utils.GSON
import com.movtery.zalithlauncher.utils.file.readText
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings
import com.movtery.zalithlauncher.utils.string.isNotEmptyOrBlank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.min

/** Aggregation PoC：一项实例设置的来源——继承全局 / 本实例覆盖 */
enum class SettingOrigin { INHERITED, OVERRIDDEN }

/** Aggregation PoC：解析后的设置值与来源 */
data class ResolvedSetting<T>(val value: T, val origin: SettingOrigin)

private const val TAG = "Version"

/**
 * Minecraft 版本，由版本名称进行区分
 * @param versionName 版本名称
 * @param gameHome 版本所在的游戏目录（.minecraft）
 * @param versionConfig 独立版本的配置
 * @param versionInfo 版本信息
 * @param isValid 版本的有效性
 * @param versionType 版本的类型
 */
@Keep
@Parcelize
class Version(
    private val versionName: String,
    private val gameHome: String,
    private val versionConfig: VersionConfig,
    private val versionInfo: VersionInfo?,
    private val isValid: Boolean,
    val versionType: VersionType,
    /**
     * 预先构建的启动清单 JSON
     */
    var launchManifest: String? = null,
    /**
     * 控制是否将当前账号视为离线账号启动游戏
     */
    var offlineAccountLogin: Boolean = false,
    /**
     * 快速启动
     */
    var quickPlaySingle: QuickPlay? = null,
    /**
     * 启用控制代理
     */
    var enableTouchProxy: Boolean = false,
    /**
     * 是否检测到自实现 FPE 模拟的模组
     */
    var fpeEmulatorModDetected: Boolean = false,
): Parcelable {
    /**
     * 当前版本是否被置顶
     */
    @IgnoredOnParcel
    var pinnedState by mutableStateOf(versionConfig.pinned)
        private set

    @IgnoredOnParcel
    var rendererInfo by mutableStateOf<SimpleRendererInfo?>(null)
        private set

    /**
     * 设置版本的置顶状态并保存
     */
    fun setPinnedAndSave(value: Boolean) {
        this.versionConfig.setPinnedAndSave(value) { state ->
            this.pinnedState = state
        }
    }

    /**
     * 启动游戏前设置的渲染器信息
     */
    fun setRendererInfo(name: String, isPlugin: Boolean) {
        this.rendererInfo = SimpleRendererInfo(name, isPlugin)
    }



    /**
     * @return 版本所在的游戏目录（.minecraft）
     */
    fun getGameHome(): String = gameHome

    /**
     * @return 获取版本所属的版本文件夹
     */
    fun getVersionsFolder(): String = getVersionsHome(gameHome)

    /**
     * @return 获取版本文件夹
     */
    fun getVersionPath(): File = File(getVersionsFolder(), versionName)

    /**
     * @return 获取版本名称
     */
    fun getVersionName(): String = versionName

    override fun toString(): String = getVersionPath().absolutePath

    /**
     * @return 启动器版本标识文件夹
     */
    fun getZalithVersionPath(): File = File(getVersionPath(), BuildKeys.LAUNCHER_IDENTIFIER)

    /**
     * @return 游戏的上一次运行日志
     */
    fun getLatestLog(): File = File(getZalithVersionPath(), LogName.GAME.fileName)

    /**
     * @return 获取版本设置的图标
     */
    fun getVersionIconFile(): File = File(getZalithVersionPath(), "VersionIcon.png")

    /**
     * 获取继承（inheritsFrom）版本的客户端 jar 文件
     * @param inheritsFrom 版本声明的继承目标
     * @return 继承目标未声明或文件不存在时返回 null
     */
    fun getInheritedClientJar(inheritsFrom: String?): File? =
        inheritsFrom?.let { File(File(getVersionsFolder(), it), "$it.jar") }
            ?.takeIf { jar -> jar.exists() }

    /**
     * @return 获取客户端 jar 文件
     */
    fun getClientJar(): File = File(getVersionPath(), "$versionName.jar")

    /**
     * @return 获取版本隔离配置
     */
    fun getVersionConfig() = versionConfig

    /**
     * @return 获取版本信息
     */
    fun getVersionInfo() = versionInfo

    /**
     * @return 版本描述是否可用
     */
    fun isSummaryValid(): Boolean {
        val summary = versionConfig.versionSummary
        return summary.isNotEmptyOrBlank()
    }

    /**
     * @return 获取版本描述
     */
    fun getVersionSummary(): String {
        if (!isValid()) throw IllegalStateException("The version is invalid!")
        return if (isSummaryValid()) versionConfig.versionSummary else versionInfo!!.getInfoString()
    }

    /**
     * @return 版本的有效性：是否存在版本JSON文件、版本文件夹是否存在
     */
    fun isValid() = isValid && getVersionPath().exists()

    /** PoC：SettingState 三态（FOLLOW_GLOBAL / ENABLE / DISABLE）的来源解析 */
    fun resolveIsolation(): ResolvedSetting<Boolean> = when (versionConfig.isolationType) {
        SettingState.FOLLOW_GLOBAL -> ResolvedSetting(GameSettings.versionIsolation.getValue(), SettingOrigin.INHERITED)
        SettingState.ENABLE -> ResolvedSetting(true, SettingOrigin.OVERRIDDEN)
        SettingState.DISABLE -> ResolvedSetting(false, SettingOrigin.OVERRIDDEN)
    }

    /**
     * @return 是否开启了版本隔离
     */
    fun isIsolation(): Boolean = resolveIsolation().value

    /**
     * @return 是否跳过游戏完整性检查
     */
    fun skipGameIntegrityCheck() = versionConfig.skipGameIntegrityCheck()

    /**
     * @return 获取版本的游戏文件夹路径（若开启了版本隔离，则路径为版本文件夹）
     */
    fun getGameDir(): File {
        return if (versionConfig.isIsolation()) getVersionPath()
        //未开启版本隔离可以使用自定义路径，如果自定义路径为空（则为未设置），那么返回默认游戏路径（.minecraft/）
        else if (versionConfig.customPath.isNotEmpty()) File(versionConfig.customPath)
        else File(gameHome)
    }

    private fun String.getValueOrDefault(default: String): String = this.takeIf { it.isNotEmpty() } ?: default

    /**
     * Aggregation PoC：把「本实例是否覆盖某项设置」显式解析出来（继承全局？本实例覆盖？），
     * 供界面标注来源。解析语义与原 getter 完全一致（原 getter 现在取其 value）。
     */
    fun resolveRenderer(): ResolvedSetting<String> {
        val global = RendererSettings.renderer.getValue()
        val override = versionConfig.renderer.takeIf { it.isNotEmpty() }
        return if (override != null) ResolvedSetting(override, SettingOrigin.OVERRIDDEN)
        else ResolvedSetting(global, SettingOrigin.INHERITED)
    }

    fun getRenderer(): String = resolveRenderer().value

    fun isSfpewPluginLayerEnabled(): Boolean = versionConfig.isSfpewPluginLayerEnabled()

    fun isSfpewRelaxedContextEnabled(): Boolean = versionConfig.isSfpewRelaxedContextEnabled()

    fun isZinkPreferSystemDriverEnabled(): Boolean = versionConfig.isZinkPreferSystemDriverEnabled()

    fun resolveDriver(): ResolvedSetting<String> {
        val global = RendererSettings.vulkanDriver.getValue()
        val override = versionConfig.driver.takeIf { it.isNotEmpty() }
        return if (override != null) ResolvedSetting(override, SettingOrigin.OVERRIDDEN)
        else ResolvedSetting(global, SettingOrigin.INHERITED)
    }

    fun getDriver(): String = resolveDriver().value

    fun resolveGraphicsApi(): ResolvedSetting<GraphicsApi> {
        val global = RendererSettings.graphicsApi.getValue()
        val override = versionConfig.graphicsApi
        return if (override != null) ResolvedSetting(override, SettingOrigin.OVERRIDDEN)
        else ResolvedSetting(global, SettingOrigin.INHERITED)
    }

    fun getGraphicsApi(): GraphicsApi = resolveGraphicsApi().value

    fun getControlPath(): File? = versionConfig.control
        .getValueOrDefault(ControlSettings.controlLayout.getValue())
        .takeIf { it.isNotEmpty() }
        ?.let { fileName -> File(PathManager.DIR_CONTROL_LAYOUTS, fileName) }

    /** Aggregation PoC：javaRuntime 单值，不存在合并冲突；空 = 继承全局 */
    fun resolveJavaRuntime(): ResolvedSetting<String> {
        val instance = versionConfig.javaRuntime.trim()
        return if (instance.isEmpty()) ResolvedSetting(GameSettings.javaRuntime.getValue(), SettingOrigin.INHERITED)
        else ResolvedSetting(instance, SettingOrigin.OVERRIDDEN)
    }

    fun getJavaRuntime(): String = resolveJavaRuntime().value

    /**
     * Aggregation PoC：jvmArgs 走 [InstanceArgMerger] 的合并规则。
     * mode 暂传 null（旧配置迁移规则：空继承全局、非空覆盖且不拼接），
     * 与上游 `takeIf { it.isNotBlank() } ?: GameSettings.jvmArgs.getValue()` 等价。
     */
    fun resolveJvmArgs(): ArgMergeResult =
        InstanceArgMerger.resolve(GameSettings.jvmArgs.getValue(), versionConfig.jvmArgs, null)

    fun getJvmArgs(): String = resolveJvmArgs().args

    /** Aggregation PoC：gameArgs 合并规则同 jvmArgs；上游启动链尚未消费 getGameArgs()，故不改运行行为 */
    fun resolveGameArgs(): ArgMergeResult =
        InstanceArgMerger.resolve(GameSettings.gameArgs.getValue(), versionConfig.gameArgs, null)

    fun getGameArgs(): String = resolveGameArgs().args

    fun getCustomInfo(): String = versionConfig.customInfo.getValueOrDefault(GameSettings.versionCustomInfo.getValue())
        .replace("[zl_version]", BuildConfig.VERSION_NAME)

    fun getServerIp(): String? = versionConfig.serverIp.takeIf { it.isNotEmptyOrBlank() }

    fun resolveRamAllocation(context: Context = GlobalContext): ResolvedSetting<Int> {
        val global = GameSettings.ramAllocation.getOrMin()
        val override = versionConfig.ramAllocation.takeIf { it >= 256 }
        return if (override != null) ResolvedSetting(min(override, getMaxMemoryForSettings(context)), SettingOrigin.OVERRIDDEN)
        else ResolvedSetting(global, SettingOrigin.INHERITED)
    }

    fun getRamAllocation(context: Context = GlobalContext): Int = resolveRamAllocation(context).value

    fun getTouchVibrateDuration(): Int? = versionConfig.touchVibrateDuration.takeIf { it >= 80 }

    fun getTouchVibrateKind(): VibrationHandler.VibrateKind = versionConfig.touchVibrateKind ?: VibrationHandler.VibrateKind.default
}

/** 通过版本文件夹获取启动器版本标识文件夹 */
fun getZalithVersionPath(versionFolder: File): File = File(versionFolder, BuildKeys.LAUNCHER_IDENTIFIER)

/** 通过版本文件夹获取版本图标文件 */
fun getVersionIconFile(versionFolder: File): File = File(getZalithVersionPath(versionFolder), "VersionIcon.png")

/** 26.2-snapshot-1 */
private const val VULKAN_RUNTIME_WORLD_VERSION = 4883

/**
 * 游戏是否带有 Vulkan 后端
 */
suspend fun Version.hasVulkanBackend(): Boolean {
    return withContext(Dispatchers.IO) {
        val clientJar = getClientJar()
        if (!clientJar.exists()) return@withContext false
        runCatching {
            //在客户端中读取数据版本
            ZipFile(clientJar).use { zip ->
                val worldVersion = zip.getEntry("version.json")
                    ?.readText(zip)
                    ?.let { GSON.fromJson(it, JsonObject::class.java) }
                    //https://zh.minecraft.wiki/w/%E7%89%88%E6%9C%AC%E4%BF%A1%E6%81%AF%E6%96%87%E4%BB%B6%E6%A0%BC%E5%BC%8F
                    ?.get("world_version")?.asInt
                worldVersion != null && worldVersion >= VULKAN_RUNTIME_WORLD_VERSION
            }
        }.onFailure { e ->
            Logger.warning(TAG, "Unable to determine the data version of this client Jar, possibly due to an outdated version.", e)
        }.getOrDefault(false)
    }
}