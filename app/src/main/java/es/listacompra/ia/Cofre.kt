package es.listacompra.ia

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cifra y descifra con una llave que no sale del móvil. `cifrar` devuelve el IV seguido del texto cifrado. */
interface Cifrador {
    fun cifrar(datos: ByteArray): ByteArray
    fun descifrar(datos: ByteArray): ByteArray
}

/** Dónde queda el texto cifrado (en el móvil, unas preferencias propias). */
interface Guardado {
    fun leer(nombre: String): String?
    fun poner(nombre: String, valor: String)
    fun quitar(nombre: String)
    fun tiene(nombre: String): Boolean
}

/**
 * Las claves de IA del usuario, cifradas con AES-GCM y una llave del almacén de claves de Android (no sale del
 * móvil ni se puede exportar). En las preferencias solo queda el texto cifrado.
 */
class Cofre(private val guardado: Guardado, private val cifrador: Cifrador) {

    constructor(contexto: Context) : this(PreferenciasDelCofre(contexto), CifradorDelAlmacen())

    fun guardar(nombre: String, valor: String?) {
        if (valor.isNullOrBlank()) {
            guardado.quitar(nombre)
            return
        }
        val datos = cifrador.cifrar(valor.trim().toByteArray(Charsets.UTF_8))
        guardado.poner(nombre, Base64.getEncoder().encodeToString(datos))
    }

    /**
     * La clave en claro, o null si no hay. Si está guardada pero ya no se puede descifrar (p. ej. tras restaurar una
     * copia de seguridad en otro móvil: el texto cifrado vuelve, la llave del almacén no), se olvida para que Ajustes
     * no la dé por guardada.
     */
    fun leer(nombre: String): String? {
        val texto = guardado.leer(nombre) ?: return null
        return try {
            String(cifrador.descifrar(Base64.getDecoder().decode(texto)), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            olvidar(nombre)
        } catch (e: IllegalArgumentException) {  // texto que no es Base64
            olvidar(nombre)
        } catch (e: IndexOutOfBoundsException) {  // más corto que el IV
            olvidar(nombre)
        } catch (e: Exception) {
            null  // fallo del almacén que puede ser pasajero: no se borra nada
        }
    }

    private fun olvidar(nombre: String): String? {
        guardado.quitar(nombre)
        return null
    }

    fun tiene(nombre: String): Boolean = guardado.tiene(nombre)

    /** Al arrancar: las claves que estaban guardadas y ya no se pueden descifrar (se olvidan; hay que volver a pegarlas). */
    fun descartarIlegibles(): List<String> = listOf(GEMINI, CLAUDE).filter { tiene(it) && leer(it) == null && !tiene(it) }

    companion object {
        const val GEMINI = "gemini"
        const val CLAUDE = "claude"
    }
}

/** Las preferencias «cofre» (fuera de las copias de seguridad: la llave del almacén no viaja con ellas). */
private class PreferenciasDelCofre(contexto: Context) : Guardado {
    private val prefs = contexto.getSharedPreferences("cofre", Context.MODE_PRIVATE)
    override fun leer(nombre: String): String? = prefs.getString(nombre, null)
    override fun poner(nombre: String, valor: String) = prefs.edit().putString(nombre, valor).apply()
    override fun quitar(nombre: String) = prefs.edit().remove(nombre).apply()
    override fun tiene(nombre: String): Boolean = prefs.contains(nombre)
}

/** AES-GCM con la llave del almacén de claves de Android (se crea la primera vez). */
private class CifradorDelAlmacen : Cifrador {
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

    override fun cifrar(datos: ByteArray): ByteArray {
        val cifrador = Cipher.getInstance(TRANSFORMACION).apply { init(Cipher.ENCRYPT_MODE, llave()) }
        return cifrador.iv + cifrador.doFinal(datos)
    }

    override fun descifrar(datos: ByteArray): ByteArray {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, datos.copyOfRange(0, 12)))
        return cifrador.doFinal(datos.copyOfRange(12, datos.size))
    }

    private companion object {
        const val ALIAS = "listacompra_claves_ia"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
    }
}
