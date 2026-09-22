package pe.edu.upeu.acopioleche.domain.repository

import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import pe.edu.upeu.acopioleche.domain.model.Usuario

interface UsuarioRepository {
    fun observarUsuarios(): Flow<List<Usuario>>

    suspend fun buscarPorNombreUsuario(nombreUsuario: String): Usuario?

    suspend fun buscarPorId(usuarioId: String): Usuario?

    suspend fun registrarIntentoFallido(usuarioId: String, momento: Instant)

    suspend fun registrarLoginExitoso(usuarioId: String)

    suspend fun reiniciarIntentos(usuarioId: String)

    /**
     * Fase 2 (login remoto): guarda/actualiza el usuario tal como lo confirmó el servidor en un
     * login exitoso (rol, nombre completo, centro/proveedor asignados y el hash local de la
     * contraseña recién verificada — ver [pe.edu.upeu.acopioleche.domain.service.PasswordHasher]),
     * con [Usuario.autenticadoRemotamente] en `true`. Upsert por [Usuario.id]: reemplaza cualquier
     * fila previa con el mismo id, igual que el resto de entidades sincronizadas por UUID.
     */
    suspend fun guardarUsuarioRemoto(usuario: Usuario)
}
