package pe.edu.upeu.acopioleche.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pe.edu.upeu.acopioleche.data.auth.TokenStorage
import pe.edu.upeu.acopioleche.data.remote.HttpClientFactory
import pe.edu.upeu.acopioleche.data.remote.NetworkConfig
import pe.edu.upeu.acopioleche.data.remote.api.EntregaApi
import pe.edu.upeu.acopioleche.data.remote.api.ProveedorApi
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.data.remote.v1.NetworkConfigV1
import pe.edu.upeu.acopioleche.data.remote.v1.SyncApiV1
import pe.edu.upeu.acopioleche.data.sql.SqlAnalisisCalidadRepository
import pe.edu.upeu.acopioleche.data.sql.SqlAsistenciaRepository
import pe.edu.upeu.acopioleche.data.sql.SqlCapacitacionCorrectivaRepository
import pe.edu.upeu.acopioleche.data.sql.SqlCentroAcopioRepository
import pe.edu.upeu.acopioleche.data.sql.SqlEntregaRepository
import pe.edu.upeu.acopioleche.data.sql.SqlEquipoCampoRepository
import pe.edu.upeu.acopioleche.data.sql.SqlEstadoSincronizacionRepository
import pe.edu.upeu.acopioleche.data.sql.SqlInsumoRepository
import pe.edu.upeu.acopioleche.data.sql.SqlLiquidacionRepository
import pe.edu.upeu.acopioleche.data.sql.SqlNotificacionRepository
import pe.edu.upeu.acopioleche.data.sql.SqlPagoRepository
import pe.edu.upeu.acopioleche.data.sql.SqlPrecioTemporadaRepository
import pe.edu.upeu.acopioleche.data.sql.SqlProduccionDerivadoRepository
import pe.edu.upeu.acopioleche.data.sql.SqlProveedorRepository
import pe.edu.upeu.acopioleche.data.sql.SqlRangoCalidadRepository
import pe.edu.upeu.acopioleche.data.sql.SqlReunionRepository
import pe.edu.upeu.acopioleche.data.sql.SqlRutaRepository
import pe.edu.upeu.acopioleche.data.sql.SqlSancionRepository
import pe.edu.upeu.acopioleche.data.sql.SqlUsuarioRepository
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase
import pe.edu.upeu.acopioleche.data.sqldelight.DatabaseDriverFactory
import pe.edu.upeu.acopioleche.data.sync.AutoSyncController
import pe.edu.upeu.acopioleche.data.sync.BajadaSyncManager
import pe.edu.upeu.acopioleche.data.sync.ConnectivityObserver
import pe.edu.upeu.acopioleche.data.sync.EntregaSyncManager
import pe.edu.upeu.acopioleche.data.sync.ProveedorSyncManager
import pe.edu.upeu.acopioleche.data.sync.SincronizadorDeEntidad
import pe.edu.upeu.acopioleche.data.sync.SyncCoordinator
import pe.edu.upeu.acopioleche.domain.repository.AnalisisCalidadRepository
import pe.edu.upeu.acopioleche.domain.repository.AsistenciaRepository
import pe.edu.upeu.acopioleche.domain.repository.CapacitacionCorrectivaRepository
import pe.edu.upeu.acopioleche.domain.repository.CentroAcopioRepository
import pe.edu.upeu.acopioleche.domain.repository.EntregaRepository
import pe.edu.upeu.acopioleche.domain.repository.EquipoCampoRepository
import pe.edu.upeu.acopioleche.domain.repository.EstadoSincronizacionRepository
import pe.edu.upeu.acopioleche.domain.repository.InsumoRepository
import pe.edu.upeu.acopioleche.domain.repository.LiquidacionRepository
import pe.edu.upeu.acopioleche.domain.repository.NotificacionRepository
import pe.edu.upeu.acopioleche.domain.repository.PagoRepository
import pe.edu.upeu.acopioleche.domain.repository.PrecioTemporadaRepository
import pe.edu.upeu.acopioleche.domain.repository.ProduccionDerivadoRepository
import pe.edu.upeu.acopioleche.domain.repository.ProveedorRepository
import pe.edu.upeu.acopioleche.domain.repository.RangoCalidadRepository
import pe.edu.upeu.acopioleche.domain.repository.ReunionRepository
import pe.edu.upeu.acopioleche.domain.repository.RutaRepository
import pe.edu.upeu.acopioleche.domain.repository.SancionRepository
import pe.edu.upeu.acopioleche.domain.repository.UsuarioRepository
import pe.edu.upeu.acopioleche.domain.service.ReglasNegocio

/**
 * Localizador de servicios deliberadamente simple para esta versión exploratoria: no hay
 * inyección de dependencias con frameworks (Koin/Hilt) todavía. Cada plataforma llama a [init]
 * una sola vez al arrancar (`AcopioLecheApplication.onCreate()` en Android, `main()` en
 * Desktop) con el [DatabaseDriverFactory] que le corresponde, antes de que cualquier pantalla
 * toque `ServiceLocator.*Repository`. Ver docs/modelo-dominio.md, sección "Decisiones de
 * arquitectura".
 *
 * Antes de la Fase 2, esto exponía implementaciones en memoria (`data/fake`) que se reiniciaban
 * en cada arranque. Ahora expone implementaciones reales con SQLDelight (RNF-03): los mismos
 * datos sobreviven al cierre de la app. Las `Fake*` se conservan como implementación alternativa
 * para tests, no se usan aquí.
 */
object ServiceLocator {
    private lateinit var database: AcopioLecheDatabase
    private lateinit var connectivityObserver: ConnectivityObserver

    /** Vive mientras viva el proceso: la usan la sincronización automática y el HttpClient. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var tokenStorage: TokenStorage

    /**
     * [baseUrlBackend] lo arma cada plataforma antes de llamar acá (ver `NetworkConfig.kt`):
     * Android resuelve entre `BuildConfig.DEV_SERVER_HOST`/`RELEASE_API_BASE_URL` según el tipo
     * de build, Desktop usa `localhost` fijo. Este objeto no decide esa lógica, solo la aplica.
     * [baseUrlV1Backend] es la base de `/api/v1` (login + bajada, `docs/api-contrato.md`) —
     * distinta a propósito, ver [NetworkConfigV1]. [tokenStorage] guarda el token de sesión
     * cifrado (Fase 2, RNF-02) — `AndroidTokenStorage`/`DesktopTokenStorage` según la plataforma.
     */
    fun init(
        driverFactory: DatabaseDriverFactory,
        connectivityObserver: ConnectivityObserver,
        tokenStorage: TokenStorage,
        baseUrlBackend: String,
        baseUrlV1Backend: String,
    ) {
        if (::database.isInitialized) return
        database = AcopioLecheDatabase(driverFactory.createDriver())
        this.connectivityObserver = connectivityObserver
        this.tokenStorage = tokenStorage
        NetworkConfig.baseUrl = baseUrlBackend
        NetworkConfigV1.baseUrl = baseUrlV1Backend
        autoSyncController.iniciar(applicationScope)
        applicationScope.launch { sesionManager.restaurarSesionSiExiste() }
    }

    val entregaRepository: EntregaRepository by lazy { SqlEntregaRepository(database) }
    val proveedorRepository: ProveedorRepository by lazy { SqlProveedorRepository(database) }
    val centroAcopioRepository: CentroAcopioRepository by lazy { SqlCentroAcopioRepository(database) }
    val analisisCalidadRepository: AnalisisCalidadRepository by lazy { SqlAnalisisCalidadRepository(database) }
    val equipoCampoRepository: EquipoCampoRepository by lazy { SqlEquipoCampoRepository(database) }
    val reunionRepository: ReunionRepository by lazy { SqlReunionRepository(database) }
    val asistenciaRepository: AsistenciaRepository by lazy { SqlAsistenciaRepository(database) }
    val usuarioRepository: UsuarioRepository by lazy { SqlUsuarioRepository(database) }
    val sancionRepository: SancionRepository by lazy { SqlSancionRepository(database) }
    val capacitacionCorrectivaRepository: CapacitacionCorrectivaRepository by lazy { SqlCapacitacionCorrectivaRepository(database) }
    val liquidacionRepository: LiquidacionRepository by lazy { SqlLiquidacionRepository(database) }
    val notificacionRepository: NotificacionRepository by lazy { SqlNotificacionRepository(database) }
    val rutaRepository: RutaRepository by lazy { SqlRutaRepository(database) }
    val precioTemporadaRepository: PrecioTemporadaRepository by lazy { SqlPrecioTemporadaRepository(database) }
    val pagoRepository: PagoRepository by lazy { SqlPagoRepository(database) }
    val produccionDerivadoRepository: ProduccionDerivadoRepository by lazy { SqlProduccionDerivadoRepository(database) }
    val insumoRepository: InsumoRepository by lazy { SqlInsumoRepository(database) }
    val rangoCalidadRepository: RangoCalidadRepository by lazy { SqlRangoCalidadRepository(database) }
    val estadoSincronizacionRepository: EstadoSincronizacionRepository by lazy { SqlEstadoSincronizacionRepository(database) }

    /** Reglas de negocio parametrizables (ver `ReglasNegocio`), únicas para toda la app. */
    val reglasNegocio: ReglasNegocio by lazy { ReglasNegocio() }

    // --- Red y sincronización offline-first (Proveedor: piloto Fase 1; Entrega: Fase 2, solo
    // push) --- Ver docs/sincronizacion.md. Para replicar el patrón con AnalisisCalidad/
    // RutaAcopio/Liquidacion: agregar su `*Api` + `*SyncManager` acá y sumarlo a la lista de
    // `syncCoordinator`; nada más de esta capa necesita cambiar.
    private val httpClient by lazy { HttpClientFactory.create() }
    private val proveedorApi by lazy { ProveedorApi(httpClient) }
    val proveedorSyncManager: SincronizadorDeEntidad by lazy { ProveedorSyncManager(proveedorRepository, proveedorApi) }
    private val entregaApi by lazy { EntregaApi(httpClient) }
    val entregaSyncManager: SincronizadorDeEntidad by lazy { EntregaSyncManager(entregaRepository, entregaApi) }

    // --- `/api/v1`: login remoto + bajada incremental (Fase 2/3, docs/api-contrato.md). Mismo
    // `httpClient` que el piloto (mismo mecanismo de Authorization Bearer vía AuthTokenProvider),
    // pero con la base URL propia de NetworkConfigV1 — coexisten, no se reemplazan.
    val authApiV1 by lazy { AuthApiV1(httpClient) }
    private val syncApiV1 by lazy { SyncApiV1(httpClient) }
    val sesionManager: SesionManager by lazy { SesionManager(authApiV1, tokenStorage, usuarioRepository) }
    val bajadaSyncManager: BajadaSyncManager by lazy {
        BajadaSyncManager(
            syncApi = syncApiV1,
            rutaRepository = rutaRepository,
            proveedorRepository = proveedorRepository,
            centroAcopioRepository = centroAcopioRepository,
            precioTemporadaRepository = precioTemporadaRepository,
            rangoCalidadRepository = rangoCalidadRepository,
            estadoSincronizacionRepository = estadoSincronizacionRepository,
            sesionManager = sesionManager,
        )
    }

    // Orden intencional: Entrega referencia proveedorId con FK en el backend, así que un
    // proveedor recién creado offline debe llegar al servidor ANTES de que se intente subir
    // cualquier entrega suya (si no, el PUT de la entrega fallaría por violación de FK). La
    // bajada es de solo lectura y no comparte ninguna dependencia de orden con las otras dos.
    val syncCoordinator: SyncCoordinator by lazy {
        SyncCoordinator(sincronizadores = listOf(bajadaSyncManager, proveedorSyncManager, entregaSyncManager))
    }
    private val autoSyncController by lazy { AutoSyncController(connectivityObserver, syncCoordinator) }
}
