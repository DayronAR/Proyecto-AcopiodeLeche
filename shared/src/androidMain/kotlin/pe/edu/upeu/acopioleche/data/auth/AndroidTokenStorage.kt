package pe.edu.upeu.acopioleche.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * `EncryptedSharedPreferences` respaldado por Android Keystore (RNF-02, Fase 2): la clave de
 * cifrado nunca sale del hardware/keystore del dispositivo, a diferencia de un archivo propio con
 * una clave guardada al lado (ver `DesktopTokenStorage`, el respaldo del target secundario).
 */
class AndroidTokenStorage(
    context: Context,
) : TokenStorage {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            NOMBRE_ARCHIVO,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun guardar(usuarioId: String, token: String) {
        prefs.edit()
            .putString(CLAVE_USUARIO_ID, usuarioId)
            .putString(CLAVE_TOKEN, token)
            .apply()
    }

    override fun leer(): SesionToken? {
        val usuarioId = prefs.getString(CLAVE_USUARIO_ID, null) ?: return null
        val token = prefs.getString(CLAVE_TOKEN, null) ?: return null
        return SesionToken(usuarioId = usuarioId, token = token)
    }

    override fun limpiar() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val NOMBRE_ARCHIVO = "acopioleche_sesion_cifrada"
        const val CLAVE_USUARIO_ID = "usuario_id"
        const val CLAVE_TOKEN = "token"
    }
}
