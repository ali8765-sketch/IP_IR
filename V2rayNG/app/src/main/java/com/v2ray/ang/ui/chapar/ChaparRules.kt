package com.v2ray.ang.ui.chapar

import com.v2ray.ang.handler.MmkvManager

/** Whether the user of this phone agreed not to misuse the service (D-073). Asked before the first Connect. Both
 *  calls work on MMKV's memory and are quick enough for the main thread. */
interface RulesStore {
    fun accepted(): Boolean
    fun accept()
}

class MmkvRulesStore : RulesStore {
    override fun accepted(): Boolean = MmkvManager.decodeSettingsBool(KEY, false)

    override fun accept() {
        MmkvManager.encodeSettings(KEY, true)
    }

    private companion object {
        const val KEY = "chapar_rules_accepted"
    }
}
