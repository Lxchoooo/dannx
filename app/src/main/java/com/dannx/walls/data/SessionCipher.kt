package com.dannx.walls.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra los valores de sesión antes de guardarlos en preferencias.
 *
 * Formato guardado: `v1:<iv en base64>:<ciphertext en base64>`. Un valor sin
 * el prefijo es texto plano de una versión anterior y quien guarda decide
 * cómo tratarlo (migración). Un valor `v1:` que no se puede descifrar
 * devuelve `null`: la sesión se trata como cerrada, nunca como texto revuelto.
 */
interface SessionCipher {
    fun encrypt(plain: String): String
    fun decrypt(stored: String): String?
}

/**
 * AES-GCM con una clave generada y guardada por el Android Keystore del
 * dispositivo. La clave no sale del hardware: en disco solo queda el
 * ciphertext junto a su IV. Si la clave se pierde o el valor guardado se
 * altera, [decrypt] devuelve `null` y la sesión se cierra sola.
 */
class KeystoreSessionCipher(
    private val alias: String = ALIAS,
) : SessionCipher {

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ciphertext = Base64.encodeToString(
            cipher.doFinal(plain.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP,
        )
        return "$PREFIX$iv:$ciphertext"
    }

    override fun decrypt(stored: String): String? {
        if (!stored.startsWith(PREFIX)) return null
        val parts = stored.removePrefix(PREFIX).split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (error: Exception) {
            null
        }
    }

    private val keyLock = Any()

    // La clave se resuelve una vez por proceso: cargar el almacén en cada
    // lectura de sesión era trabajo de más en el arranque y en cada
    // renovación, justo donde la actividad todavía no respondió el primer
    // frame. El ciphertext no cambia; solo se evita repetir la carga.
    @Volatile
    private var cachedKey: SecretKey? = null

    private fun secretKey(): SecretKey {
        cachedKey?.let { return it }
        return synchronized(keyLock) {
            cachedKey?.let { return@synchronized it }
            loadOrCreateKey().also { cachedKey = it }
        }
    }

    private fun loadOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        const val PREFIX = "v1:"
        private const val ALIAS = "dannx_session_tokens_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_TAG_BITS = 128

        fun isEncrypted(stored: String?): Boolean = stored?.startsWith(PREFIX) == true
    }
}
