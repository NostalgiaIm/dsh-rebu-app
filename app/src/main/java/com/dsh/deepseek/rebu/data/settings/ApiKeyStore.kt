/**
 * 文件职责：在 Android 加密存储中保存用户提供的 API Key。
 *
 * 使用 AndroidX Security Crypto 加密 SharedPreferences 文件，
 * 不把密钥写进 BuildConfig、资源文件、日志或会话数据库。
 */

package com.dsh.deepseek.rebu.data.settings

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/* ========================================================================== */
/* §1 密钥仓库                                                                 */
/* ========================================================================== */

class ApiKeyStore(
    private val context: Context,
) {

    private val writeMutex = Mutex()

    private val mutableApiKey = MutableStateFlow(readStoredKey())

    val apiKey: StateFlow<String?> = mutableApiKey.asStateFlow()

    private val encryptedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "deepseek-secure-preferences",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private val keyName = "deepseek_api_key"

    /** 保存新密钥，空白输入按删除处理。 */
    suspend fun save(value: String) {
        val normalized = value.trim()

        writeMutex.withLock {
            if (normalized.isEmpty()) {
                encryptedPreferences.edit().remove(keyName).apply()
            } else {
                encryptedPreferences.edit().putString(keyName, normalized).apply()
            }
            mutableApiKey.value = normalized.ifEmpty { null }
        }
    }

    /** 删除已保存密钥。 */
    suspend fun clear() {
        writeMutex.withLock {
            encryptedPreferences.edit().remove(keyName).apply()
            mutableApiKey.value = null
        }
    }

    private fun readStoredKey(): String? {
        return encryptedPreferences.getString(keyName, null)
    }
}
