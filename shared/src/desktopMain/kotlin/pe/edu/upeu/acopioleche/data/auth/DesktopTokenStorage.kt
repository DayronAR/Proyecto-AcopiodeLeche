package pe.edu.upeu.acopioleche.data.auth

import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Desktop no tiene un Keystore de sistema como Android (ver `AndroidTokenStorage`): esto cifra el
 * token con AES-256 usando una clave generada al azar la primera vez y guardada en un archivo
 * separado, en el mismo directorio. Es cifrado en reposo real (RNF-02: nunca texto plano en el
 * archivo de sesión), pero no tiene la misma garantía que un Keystore de hardware — quien tenga
 * acceso de lectura a ambos archivos puede descifrarlo. Desktop es el target secundario de este
 * proyecto (ver docs/modelo-dominio.md); es un respaldo razonable para ese alcance, no el mismo
 * nivel de seguridad que Android.
 */
class DesktopTokenStorage(
    directorio: File = File(System.getProperty("user.home"), ".acopioleche"),
) : TokenStorage {

    private val archivoDatos = File(directorio, "sesion.enc")
    private val archivoClave = File(directorio, "sesion.key")

    init {
        directorio.mkdirs()
    }

    override fun guardar(usuarioId: String, token: String) {
        val clave = obtenerOCrearClave()
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMACION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(clave, "AES"), IvParameterSpec(iv))
        val cifrado = cipher.doFinal("$usuarioId\n$token".encodeToByteArray())
        archivoDatos.writeBytes(iv + cifrado)
    }

    override fun leer(): SesionToken? {
        if (!archivoDatos.exists() || !archivoClave.exists()) return null
        return runCatching {
            val clave = obtenerOCrearClave()
            val contenido = archivoDatos.readBytes()
            val iv = contenido.copyOfRange(0, 16)
            val cifrado = contenido.copyOfRange(16, contenido.size)
            val cipher = Cipher.getInstance(TRANSFORMACION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(clave, "AES"), IvParameterSpec(iv))
            val (usuarioId, token) = cipher.doFinal(cifrado).decodeToString().split("\n", limit = 2)
            SesionToken(usuarioId = usuarioId, token = token)
        }.getOrNull()
    }

    override fun limpiar() {
        archivoDatos.delete()
    }

    private fun obtenerOCrearClave(): ByteArray {
        if (archivoClave.exists()) return archivoClave.readBytes()
        val clave = ByteArray(32).also { SecureRandom().nextBytes(it) }
        archivoClave.writeBytes(clave)
        return clave
    }

    private companion object {
        const val TRANSFORMACION = "AES/CBC/PKCS5Padding"
    }
}
