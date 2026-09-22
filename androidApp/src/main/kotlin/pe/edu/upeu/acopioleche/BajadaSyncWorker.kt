package pe.edu.upeu.acopioleche

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import pe.edu.upeu.acopioleche.di.ServiceLocator

/**
 * Bajada periódica (Fase 3, RNF-03, `docs/api-contrato.md`): WorkManager, no un timer en memoria
 * de la app — sigue corriendo aunque el proceso muera, y [Constraints.NetworkType.CONNECTED]
 * asegura que solo se ejecute con red. `ServiceLocator.bajadaSyncManager` ya es seguro de llamar
 * sin sesión activa (un 401/403 se reporta como error sin lanzar, ver [pe.edu.upeu.acopioleche.data.sync.BajadaSyncManager]).
 */
class BajadaSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val resultado = ServiceLocator.bajadaSyncManager.sincronizar()
        return if (resultado.error == null) Result.success() else Result.retry()
    }
}

private const val NOMBRE_TRABAJO_BAJADA = "bajada-periodica"

/**
 * 15 minutos es el mínimo que WorkManager permite para trabajo periódico.
 * [ExistingPeriodicWorkPolicy.KEEP]: si ya había una programación (reinicio de la app), no la
 * duplica ni reinicia su temporizador.
 */
internal fun programarSincronizacionPeriodica(context: Context) {
    val restricciones = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val solicitud = PeriodicWorkRequestBuilder<BajadaSyncWorker>(15, TimeUnit.MINUTES)
        .setConstraints(restricciones)
        .build()
    WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(NOMBRE_TRABAJO_BAJADA, ExistingPeriodicWorkPolicy.KEEP, solicitud)
}
