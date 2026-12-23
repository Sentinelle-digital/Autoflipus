package com.sentinelledigital.autoflip.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Chiffrement local AES-256-GCM avec une clé non exportable du Keystore Android (matériel quand
 * le téléphone en a un). Format : "FLX1:" + base64(IV 12 octets + texte chiffré + tag).
 * Un texte sans préfixe est un ancien fichier en clair : il reste lisible puis est réécrit chiffré.
 * Sans Keystore (tests JVM), les données restent en clair plutôt que d'être perdues.
 */
object LocalCrypto {
    private const val PREFIX = "FLX1:"
    private const val KEY_ALIAS = "flipus_local_data_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun isEncrypted(stored: String): Boolean = stored.startsWith(PREFIX)

    private fun key(): SecretKey? = runCatching {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(
                    KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
            }
            .generateKey()
    }.getOrNull()

    fun encrypt(plain: String): String {
        val secret = key() ?: return plain
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secret) }
            val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(sealed, Base64.NO_WRAP)
        }.getOrDefault(plain)
    }

    /** Texte en clair ; lève une exception si le contenu chiffré est altéré ou la clé perdue. */
    fun decrypt(stored: String): String {
        if (!isEncrypted(stored)) return stored
        val secret = key() ?: error("Keystore unavailable")
        val sealed = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        }
        return String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES), Charsets.UTF_8)
    }
}
