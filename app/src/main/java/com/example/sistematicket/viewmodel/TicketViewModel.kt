package com.example.sistematicket.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.ServidorRemoto
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.data.Ticket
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

class TicketViewModel(
    private val servidor: Servidor = ServidorRemoto,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _tickets = MutableStateFlow<List<Ticket>>(emptyList())
    val tickets: StateFlow<List<Ticket>> = _tickets.asStateFlow()

    private val _filtroEstado = MutableStateFlow<String?>(null)
    val filtroEstado: StateFlow<String?> = _filtroEstado.asStateFlow()

    val ticketsFiltrados: StateFlow<List<Ticket>> =
        combine(_tickets, _filtroEstado) { lista, filtro ->
            if (filtro == null) lista else lista.filter { it.estado == filtro }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _nuevo = MutableStateFlow(NuevoTicketUiState())
    val nuevo: StateFlow<NuevoTicketUiState> = _nuevo.asStateFlow()

    private val _detalle = MutableStateFlow<Ticket?>(null)
    val detalle: StateFlow<Ticket?> = _detalle.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private suspend fun <T> api(llamada: () -> T): T? =
        try {
            withContext(io) { llamada() }
        } catch (e: ApiException) {
            _error.value = e.message
            null
        }

    fun errorMostrado() {
        _error.value = null
    }

    fun cargarTickets() {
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

        _nuevo.update { it.copy(guardando = true) }
        viewModelScope.launch {
            val creado = api {
                servidor.crearTicket(
                    estado.titulo.trim(), estado.descripcion.trim(), estado.categoria, estado.prioridad
                )
            }
            if (creado == null) {
                _nuevo.update { it.copy(guardando = false) }
                return@launch
            }
            _nuevo.value = NuevoTicketUiState()
            cargarTickets()
            onExito()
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
                cargarTickets()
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
