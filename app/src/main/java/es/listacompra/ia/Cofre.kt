package es.listacompra.ia

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Las claves de IA del usuario, cifradas con AES-GCM y una llave del almacén de claves de Android (no sale del
 * móvil ni se puede exportar). En las preferencias solo queda el texto cifrado.
 */
class Cofre(contexto: Context) {
    private val prefs = contexto.getSharedPreferences("cofre", Context.MODE_PRIVATE)

    private fun llave(): SecretKey {
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generador.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return generador.generateKey()
    }

    fun guardar(nombre: String, valor: String?) {
        if (valor.isNullOrBlank()) {
            prefs.edit().remove(nombre).apply()
            return
        }
        val cifrador = Cipher.getInstance(TRANSFORMACION).apply { init(Cipher.ENCRYPT_MODE, llave()) }
        val datos = cifrador.iv + cifrador.doFinal(valor.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(nombre, Base64.encodeToString(datos, Base64.NO_WRAP)).apply()
    }

    fun leer(nombre: String): String? {
        val guardado = prefs.getString(nombre, null) ?: return null
        return runCatching {
            val datos = Base64.decode(guardado, Base64.NO_WRAP)
            val cifrador = Cipher.getInstance(TRANSFORMACION)
            cifrador.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, datos.copyOfRange(0, 12)))
            String(cifrador.doFinal(datos.copyOfRange(12, datos.size)), Charsets.UTF_8)
        }.getOrNull()
    }

    fun tiene(nombre: String): Boolean = prefs.contains(nombre)

    companion object {
        private const val ALIAS = "listacompra_claves_ia"
        private const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val GEMINI = "gemini"
        const val CLAUDE = "claude"
    }
}
