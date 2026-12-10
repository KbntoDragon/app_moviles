package com.example.sistematicket.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.ColaTickets
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.ServidorRemoto
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.data.Ticket
import com.example.sistematicket.data.TicketPendiente
import com.example.sistematicket.sync.TrabajoSincronizacion
import com.example.sistematicket.util.Validaciones
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class NuevoTicketUiState(
    val titulo: String = "",
    val descripcion: String = "",
    val categoria: String = "",
    val prioridad: String = "Media",
    val errorTitulo: String? = null,
    val errorDescripcion: String? = null,
    val errorCategoria: String? = null,
    val guardando: Boolean = false
)

class TicketViewModel @JvmOverloads constructor(
    application: Application,
    private val servidor: Servidor = ServidorRemoto,
    private val cola: ColaTickets = ColaTickets.obtener(application),
    private val programarEnvio: () -> Unit = { TrabajoSincronizacion.programar(application) },
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    private val _tickets = MutableStateFlow<List<Ticket>>(emptyList())
    val tickets: StateFlow<List<Ticket>> = _tickets.asStateFlow()

    private val _filtroEstado = MutableStateFlow<String?>(null)
    val filtroEstado: StateFlow<String?> = _filtroEstado.asStateFlow()

    val ticketsFiltrados: StateFlow<List<Ticket>> =
        combine(_tickets, _filtroEstado) { lista, filtro ->
            if (filtro == null) lista else lista.filter { it.estado == filtro }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Tickets del usuario conectado guardados en el teléfono que aún no llegan al servidor.
     * Si la lista del servidor ya trae alguno (se envió pero se cortó la respuesta), no se muestra dos veces.
     */
    val pendientes: StateFlow<List<TicketPendiente>> =
        combine(cola.tickets, Sesion.usuarioActual, _tickets) { enCola, usuario, delServidor ->
            val yaEnviados = delServidor.mapNotNullTo(HashSet()) { it.idCliente }
            enCola.filter { it.usuarioId == usuario?.id && it.idCliente !in yaEnviados }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _nuevo = MutableStateFlow(NuevoTicketUiState())
    val nuevo: StateFlow<NuevoTicketUiState> = _nuevo.asStateFlow()

    private val _detalle = MutableStateFlow<Ticket?>(null)
    val detalle: StateFlow<Ticket?> = _detalle.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        // Cuando el envío automático saca un ticket de la cola, ya está en el servidor: se recarga la lista.
        viewModelScope.launch {
            var anteriores = emptySet<String>()
            cola.tickets.collect { lista ->
                val actuales = lista.mapTo(HashSet()) { it.idCliente }
                if (!actuales.containsAll(anteriores)) recargarLista()
                anteriores = actuales
            }
        }
    }

    private suspend fun <T> api(llamada: () -> T): T? =
        try {
            withContext(io) { llamada() }
        } catch (e: ApiException) {
            // Token vencido: se cierra la sesión y la app vuelve al login.
            if (e.codigo == 401) Sesion.cerrar()
            _error.value = e.message
            null
        }

    fun errorMostrado() {
        _error.value = null
    }

    fun cargarTickets() {
        val usuario = Sesion.usuario ?: return
        // Al abrir la lista (o volver a la app) se reintenta el envío de lo que haya quedado pendiente.
        if (cola.porEnviar(usuario.id).isNotEmpty()) programarEnvio()
        recargarLista()
    }

    private fun recargarLista() {
        if (Sesion.usuario == null) return
        viewModelScope.launch {
            api { servidor.listarTickets() }?.let { _tickets.value = it }
        }
    }

    fun filtrar(estado: String?) {
        _filtroEstado.value = estado
    }

    fun onTitulo(valor: String) = _nuevo.update { it.copy(titulo = valor, errorTitulo = null) }

    fun onDescripcion(valor: String) =
        _nuevo.update { it.copy(descripcion = valor, errorDescripcion = null) }

    fun onCategoria(valor: String) =
        _nuevo.update { it.copy(categoria = valor, errorCategoria = null) }

    fun onPrioridad(valor: String) = _nuevo.update { it.copy(prioridad = valor) }

    /**
     * El ticket se guarda primero en el teléfono y después se envía en segundo plano.
     * Así no se pierde aunque no haya internet o la conexión se corte a mitad del envío.
     */
    fun crearTicket(onExito: () -> Unit) {
        val estado = _nuevo.value
        if (estado.guardando) return

        val conErrores = estado.copy(
            errorTitulo = Validaciones.titulo(estado.titulo),
            errorDescripcion = Validaciones.descripcion(estado.descripcion),
            errorCategoria = Validaciones.seleccion(estado.categoria, "una categoría")
        )
        if (conErrores.errorTitulo != null || conErrores.errorDescripcion != null ||
            conErrores.errorCategoria != null
        ) {
            _nuevo.value = conErrores
            return
        }
        val usuario = Sesion.usuario ?: return

        val ticket = TicketPendiente(
            idCliente = UUID.randomUUID().toString(),
            usuarioId = usuario.id,
            titulo = estado.titulo.trim(),
            descripcion = estado.descripcion.trim(),
            categoria = estado.categoria,
            prioridad = estado.prioridad,
            fechaCreacion = System.currentTimeMillis()
        )

        _nuevo.update { it.copy(guardando = true) }
        viewModelScope.launch {
            try {
                withContext(io) { cola.agregar(ticket) }
            } catch (e: IOException) {
                _nuevo.update { it.copy(guardando = false) }
                _error.value = "No se pudo guardar el ticket en el teléfono"
                return@launch
            }
            programarEnvio()
            _nuevo.value = NuevoTicketUiState()
            onExito()
        }
    }

    /** Quita de la cola un ticket que el servidor rechazó. */
    fun descartarPendiente(idCliente: String) {
        viewModelScope.launch {
            try {
                withContext(io) { cola.quitar(idCliente) }
            } catch (e: IOException) {
                _error.value = "No se pudo descartar el ticket"
            }
        }
    }

    fun cargarDetalle(id: Long) {
        _detalle.value = null
        viewModelScope.launch {
            _detalle.value = api { servidor.obtenerTicket(id) }
        }
    }

    fun cambiarEstado(estado: String) {
        val ticket = _detalle.value ?: return
        viewModelScope.launch {
            api { servidor.cambiarEstado(ticket.id, estado) }?.let {
                _detalle.value = it
                recargarLista()
            }
        }
    }

    fun eliminarTicket(onExito: () -> Unit) {
        val ticket = _detalle.value ?: return
        viewModelScope.launch {
            api { servidor.eliminarTicket(ticket.id) } ?: return@launch
            _tickets.update { lista -> lista.filterNot { it.id == ticket.id } }
            onExito()
        }
    }

    fun limpiar() {
        _tickets.value = emptyList()
        _filtroEstado.value = null
        _nuevo.value = NuevoTicketUiState()
        _detalle.value = null
        _error.value = null
    }
}
