package com.saerling.codice.trabajo

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.saerling.codice.CodiceApp
import java.util.concurrent.TimeUnit

/**
 * Cola de segundo plano: con el celular cargando, la Musa lee las escenas
 * que cambiaste (sinopsis, entidades, hechos y continuidad).
 * Es lo que alimenta la tarjeta "Mientras cargabas el celular".
 */
class TrabajoMusa(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as CodiceApp
        if (app.repo.actual.ajustes.iaApagada || !app.asegurarMotor()) return Result.success()
        return try {
            app.musa.revisarPendientes(limite = 5)
            app.repo.guardarAhora()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val NOMBRE = "musa-segundo-plano"

        fun programar(ctx: Context) {
            val pedido = PeriodicWorkRequestBuilder<TrabajoMusa>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresCharging(true)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
