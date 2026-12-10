package com.example.sistematicket.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.sistematicket.data.ColaTickets
import com.example.sistematicket.data.ServidorRemoto
import com.example.sistematicket.data.Sesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Trabajo en segundo plano que envía los tickets pendientes. Android lo ejecuta cuando hay internet,
 * aunque la app esté cerrada, y lo vuelve a intentar solo si falla.
 */
class TrabajoSincronizacion(
    contexto: Context,
    parametros: WorkerParameters
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        // La app puede estar cerrada: se recupera la sesión guardada en el teléfono.
        Sesion.iniciar(applicationContext)
        val sincronizador = SincronizadorTickets(ColaTickets.obtener(applicationContext), ServidorRemoto)

        val resultado = withContext(Dispatchers.IO) { sincronizador.sincronizar() }
        return if (resultado == SincronizadorTickets.Resultado.REINTENTAR) Result.retry() else Result.success()
    }

    companion object {
        private const val NOMBRE = "enviar_tickets_pendientes"

        /** Pide a Android enviar los tickets pendientes en cuanto haya conexión. */
        fun programar(contexto: Context) {
            val trabajo = OneTimeWorkRequestBuilder<TrabajoSincronizacion>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            // APPEND_OR_REPLACE: si ya hay un envío en curso, este se ejecuta después y toma los tickets nuevos.
            WorkManager.getInstance(contexto)
                .enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.APPEND_OR_REPLACE, trabajo)
        }
    }
}
