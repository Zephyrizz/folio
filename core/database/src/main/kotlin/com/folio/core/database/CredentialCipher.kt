package com.folio.core.database

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.nio.charset.StandardCharsets

interface CredentialCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
}

/**
 * Hardware-backed AEAD cipher using Android Keystore + Google Tink (`AES256_GCM`).
 * Never stores plaintext passwords or raw session tokens/cookies in Room.
 */
class TinkAndroidKeystoreCipher(
    context: Context,
) : CredentialCipher {
    private val appContext = context.applicationContext

    private val aead: Aead by lazy {
        AeadConfig.register()
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(appContext, KEYSET_NAME, PREF_FILE_NAME)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
        @Suppress("DEPRECATION")
        keysetHandle.getPrimitive(Aead::class.java)
    }

    override fun encrypt(plainText: String): String {
        val bytes = aead.encrypt(
            plainText.toByteArray(StandardCharsets.UTF_8),
            ASSOCIATED_DATA,
        )
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    override fun decrypt(cipherText: String): String {
        val encrypted = Base64.decode(cipherText, Base64.NO_WRAP)
        val decrypted = aead.decrypt(encrypted, ASSOCIATED_DATA)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    companion object {
        private const val KEYSET_NAME = "folio_tink_keyset"
        private const val PREF_FILE_NAME = "folio_tink_prefs"
        private const val MASTER_KEY_URI = "android-keystore://folio_master_key"
        private val ASSOCIATED_DATA = "folio_account_credentials_v1".toByteArray(StandardCharsets.UTF_8)
    }
}
