package com.example.sistematicket.sync

import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.ColaTickets
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.Sesion

/**
 * Envía al servidor los tickets que quedaron guardados en el teléfono.
 * Lo usa [TrabajoSincronizacion], pero no depende de Android, así que se puede probar con pruebas unitarias.
 * Hace llamadas de red: no llamarlo en el hilo principal.
 */
class SincronizadorTickets(
    private val cola: ColaTickets,
    private val servidor: Servidor
) {

    enum class Resultado {
        /** No queda nada por enviar (o no hay sesión abierta). */
        TERMINADO,

        /** Sin conexión o el servidor falló: hay que intentarlo más tarde. */
        REINTENTAR,

        /** El token venció: se cerró la sesión y los tickets esperan al próximo inicio de sesión. */
        SESION_EXPIRADA
    }

    fun sincronizar(): Resultado {
        val usuario = Sesion.usuario ?: return Resultado.TERMINADO

        for (ticket in cola.porEnviar(usuario.id)) {
            try {
                servidor.crearTicket(ticket)
                cola.quitar(ticket.idCliente)
            } catch (e: ApiException) {
                when {
                    e.codigo == 401 -> {
                        Sesion.cerrar()
                        return Resultado.SESION_EXPIRADA
                    }
                    e.codigo == 0 || e.codigo >= 500 -> return Resultado.REINTENTAR
                    // 400 u otro rechazo: reintentar no lo va a arreglar
                    else -> cola.marcarError(ticket.idCliente, e.message ?: "El servidor rechazó el ticket")
                }
            }
        }
        return Resultado.TERMINADO
    }
}
