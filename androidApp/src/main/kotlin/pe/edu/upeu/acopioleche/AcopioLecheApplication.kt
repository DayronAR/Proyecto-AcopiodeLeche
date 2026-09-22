package pe.edu.upeu.acopioleche

import android.app.Application
import java.io.File
import org.osmdroid.config.Configuration
import pe.edu.upeu.acopioleche.data.auth.AndroidTokenStorage
import pe.edu.upeu.acopioleche.data.sqldelight.AndroidDatabaseDriverFactory
import pe.edu.upeu.acopioleche.data.sync.AndroidConnectivityObserver
import pe.edu.upeu.acopioleche.di.ServiceLocator

class AcopioLecheApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(
            driverFactory = AndroidDatabaseDriverFactory(context = this),
            connectivityObserver = AndroidConnectivityObserver(context = this),
            tokenStorage = AndroidTokenStorage(context = this),
            baseUrlBackend = resolverBaseUrlBackend(),
            baseUrlV1Backend = resolverBaseUrlV1Backend(),
        )
        configurarOsmdroid()
        programarSincronizacionPeriodica(context = this)
    }

    /**
     * Política de uso de tiles de OpenStreetMap: exige un User-Agent que identifique a la
     * aplicación (no el default de osmdroid, que OSM puede bloquear). Se usa el applicationId
     * en vez de un string libre para que quede ligado 1:1 al paquete real sin mantenimiento.
     *
     * La ruta de caché se fija explícitamente al almacenamiento privado de la app (`cacheDir`)
     * para no depender de `WRITE_EXTERNAL_STORAGE` (innecesario y no declarado en el manifest).
     * osmdroid solo escribe ahí los mosaicos que el usuario efectivamente visualiza — no hay
     * ninguna descarga masiva ni pre-cacheo de regiones.
     */
    private fun configurarOsmdroid() {
        val configuracion = Configuration.getInstance()
        configuracion.userAgentValue = applicationContext.packageName
        configuracion.osmdroidBasePath = File(cacheDir, "osmdroid")
        configuracion.osmdroidTileCache = File(configuracion.osmdroidBasePath, "tiles")
    }
}
