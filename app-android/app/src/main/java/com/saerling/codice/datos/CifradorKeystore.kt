package com.saerling.codice.datos

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM con una clave que nunca sale del Android Keystore. Formato: IV (12 bytes) + datos. */
class CifradorKeystore(private val hayCifrados: () -> Boolean = { false }) : Cifrador {

    private val clave: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val guardada = ks.getKey(ALIAS, null) as? SecretKey
        // Si el sistema no entrega la clave y ya hay textos cifrados, crear otra los dejaría ilegibles para siempre.
        if (guardada == null && hayCifrados()) error("el sistema no entregó la clave")
        guardada ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    override fun cifrar(datos: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMACION)
        c.init(Cipher.ENCRYPT_MODE, clave)
        return c.iv + c.doFinal(datos)
    }

    override fun descifrar(datos: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMACION)
        c.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(128, datos, 0, 12))
        return c.doFinal(datos, 12, datos.size - 12)
    }

    private companion object {
        const val ALIAS = "codice-datos"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
    }
}
