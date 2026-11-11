package com.hrsthrt74.nshelf.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * 用户设置。
 *
 * 加设置项时只需要动两处：这里加字段，[SettingsRepository.settings] 里补一行映射。
 * 读取方拿到的永远是一份完整的 [AppSettings]，不用关心某个键存不存在。
 */
data class AppSettings(
    /** VPN 提示里勾过「不再提示」，以后不再拦扫码。 */
    val vpnHintDismissed: Boolean = false,
)

/**
 * DataStore 一个进程只能有一个实例，所以挂在 Context 上：第一次读到的时候创建，之后复用。
 * 文件名固定为 settings —— 以后所有设置项都写进这一个文件。
 */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 设置仓库。
 *
 * 现在只有「VPN 提示不再显示」一个开关，但没走 SharedPreferences：
 * 后面要写设置页时，往 [AppSettings] 加字段、在 [settings] 里加一行映射就行，
 * 已经订阅了这个流的页面一行都不用改。
 */
class SettingsRepository(private val context: Context) {

    /**
     * 设置的流。页面用 `collectAsStateWithLifecycle` 订阅：
     * 写完之后 DataStore 会自己把新值推过来，所以 UI 不用另存一份状态，也不会两边不同步。
     */
    val settings: Flow<AppSettings> = context.settingsDataStore.data
        // 文件损坏 / 读不出来时按默认设置继续跑，别让页面崩在这儿
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            AppSettings(vpnHintDismissed = prefs[Keys.VpnHintDismissed] ?: false)
        }

    /**
     * 记住「VPN 提示别再弹了」。
     *
     * TODO(设置-调试页)：那边写好后要加一个「清除不再提醒」的入口，直接调
     *  `setVpnHintDismissed(false)` 就行，不需要另外加接口。现在还没有设置页，先把位置记在这儿。
     */
    suspend fun setVpnHintDismissed(dismissed: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.VpnHintDismissed] = dismissed }
    }

    /** 存进 DataStore 的键名。改名等于丢用户已存的设置，别随便动。 */
    private object Keys {
        val VpnHintDismissed = booleanPreferencesKey("vpn_hint_dismissed")
    }
}
