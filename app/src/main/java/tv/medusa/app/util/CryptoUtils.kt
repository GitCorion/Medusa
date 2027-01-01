package tv.medusa.app.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de credenciales con AES/GCM usando una clave guardada en el Android Keystore
 * (respaldada por hardware cuando el dispositivo lo soporta).
 *
 * Los valores cifrados se guardan con el prefijo `enc:` seguido de `base64(iv + ciphertext)`.
 * Los valores legacy en claro (sin prefijo) se devuelven tal cual, de modo que la migración
 * es transparente.
 */
object CryptoUtils {

    private const val KEY_ALIAS = "medusa_credentials_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE_BYTES = 12
    private const val TAG_SIZE_BITS = 128
    private const val PREFIX = "enc:"
    private const val FALLBACK_PREFIX = "loc:"
    private const val FALLBACK_PREFS = "medusa_fallback_keystore"
    private const val FALLBACK_KEY_PREF = "aes_key_b64"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var fallbackKeyCache: SecretKey? = null

    // Caché en memoria para evitar pérdida de credenciales por fallos transitorios
    // del KeyStore durante suspensión o despertar de Android TV (deep sleep / HDMI switch).
    private val decryptedCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Inicializa el contexto de aplicación para habilitar el almacenamiento de respaldo
     * cuando AndroidKeyStore no está disponible (p. ej., en entornos Samsung Tizen).
     */
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    /**
     * Cifra [plaintext]. Devuelve "" si está vacío.
     *
     * Usa AndroidKeyStore (`enc:`) como primera opción. Si el Keystore no está disponible
     * (p. ej., Samsung Tizen), usa una clave AES-256-GCM local en almacenamiento privado (`loc:`).
     */
    fun encrypt(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        return try {
            encryptWithKey(plaintext, getOrCreateKey(), PREFIX)
        } catch (e: Exception) {
            android.util.Log.w("CryptoUtils", "AndroidKeyStore no disponible; usando clave local de respaldo", e)
            val fallbackKey = getOrCreateFallbackKey()
                ?: throw IllegalStateException("No se pudo cifrar la credencial con Keystore ni con respaldo local", e)
            encryptWithKey(plaintext, fallbackKey, FALLBACK_PREFIX)
        }
    }

    private fun encryptWithKey(plaintext: String, key: SecretKey, prefix: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        val result = prefix + Base64.encodeToString(combined, Base64.NO_WRAP)
        decryptedCache[result] = plaintext
        return result
    }

    /**
     * Descifra un valor almacenado:
     * - Vacío → "".
     * - Sin prefijo `enc:` → valor legacy en claro, se devuelve tal cual.
     * - Con prefijo → se descifra con Keystore o se recupera de la caché en memoria.
     */
    fun decryptStored(stored: String): String {
        if (stored.isBlank()) return ""
        if (!stored.startsWith(PREFIX) && !stored.startsWith(FALLBACK_PREFIX)) return stored

        // 1. Comprobar caché en memoria primero
        decryptedCache[stored]?.let { return it }

        if (stored.startsWith(FALLBACK_PREFIX)) {
            val key = getExistingFallbackKey() ?: return ""
            val decrypted = tryDecryptWithKey(stored, FALLBACK_PREFIX, key)
            if (decrypted != null) {
                decryptedCache[stored] = decrypted
                return decrypted
            }
            android.util.Log.w("CryptoUtils", "No se pudo descifrar credencial con clave local de respaldo.")
            return ""
        }

        // 2. Intentar descifrado con Keystore
        val decrypted = tryDecrypt(stored)
        if (decrypted != null) {
            decryptedCache[stored] = decrypted
            return decrypted
        }

        // 3. Reintento tras recargar KeyStore si falló por despertar del dispositivo
        val retryDecrypted = try {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            tryDecrypt(stored)
        } catch (_: Exception) {
            null
        }

        if (retryDecrypted != null) {
            decryptedCache[stored] = retryDecrypted
            return retryDecrypted
        }

        android.util.Log.w("CryptoUtils", "No se pudo descifrar credencial almacenada tras reintento.")
        return ""
    }

    private fun tryDecrypt(stored: String): String? {
        // Fail-closed: si la clave no existe (p. ej. Keystore desincronizado tras un
        // reinicio de TV), NO se genera una nueva. Generarla sobrescribiría la anterior y
        // dejaría ilegibles todas las credenciales guardadas.
        val key = getExistingKey() ?: run {
            android.util.Log.w("CryptoUtils", "Clave del Keystore no disponible; se aborta el descifrado.")
            return null
        }
        return tryDecryptWithKey(stored, PREFIX, key)
    }

    private fun tryDecryptWithKey(stored: String, prefix: String, key: SecretKey): String? {
        return try {
            val combined = Base64.decode(stored.removePrefix(prefix), Base64.NO_WRAP)
            if (combined.size <= IV_SIZE_BYTES) return null
            val iv = combined.copyOfRange(0, IV_SIZE_BYTES)
            val ciphertext = combined.copyOfRange(IV_SIZE_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun getExistingFallbackKey(): SecretKey? {
        fallbackKeyCache?.let { return it }
        val ctx = appContext ?: return null
        val b64 = ctx.getSharedPreferences(FALLBACK_PREFS, Context.MODE_PRIVATE)
            .getString(FALLBACK_KEY_PREF, null) ?: return null
        return try {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            SecretKeySpec(bytes, "AES").also { fallbackKeyCache = it }
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateFallbackKey(): SecretKey? {
        getExistingFallbackKey()?.let { return it }
        val ctx = appContext ?: return null
        return try {
            val generator = KeyGenerator.getInstance("AES")
            generator.init(256)
            val key = generator.generateKey()
            val b64 = Base64.encodeToString(key.encoded, Base64.NO_WRAP)
            ctx.getSharedPreferences(FALLBACK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(FALLBACK_KEY_PREF, b64)
                .apply()
            fallbackKeyCache = key
            key
        } catch (e: Exception) {
            android.util.Log.e("CryptoUtils", "No se pudo generar clave local de respaldo", e)
            null
        }
    }

    /** Vacía la caché de credenciales en claro. Llamar al cerrar sesión. */
    fun clearCache() {
        decryptedCache.clear()
    }

    private fun getExistingKey(): SecretKey? = try {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    } catch (_: Exception) {
        null
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
