package com.example.sistematicket.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.sistematicket.archivos.AlmacenArchivos
import com.example.sistematicket.archivos.ArchivoManager
import com.example.sistematicket.archivos.GeneradorPdf
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Catalogo
import com.example.sistematicket.data.Documento
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.ServidorRemoto
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.data.Ticket
import com.example.sistematicket.data.TiposArchivo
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

data class CargaUiState(
    val uri: Uri? = null,
    val archivo: ArchivoManager.InfoArchivo? = null,
    val nombre: String = "",
    val categoria: String = Catalogo.TIPOS_DOCUMENTO.first(),
    val ticketId: Long? = null,
    val errorArchivo: String? = null,
    val errorNombre: String? = null,
    val subiendo: Boolean = false
)

enum class FiltroTipo(val etiqueta: String) { TODOS("Todos"), PDF("PDF"), WORD("Word") }

class DocumentoViewModel @JvmOverloads constructor(
    application: Application,
    private val archivos: AlmacenArchivos = ArchivoManager(application),
    private val servidor: Servidor = ServidorRemoto,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    private val _documentos = MutableStateFlow<List<Documento>>(emptyList())
    val documentos: StateFlow<List<Documento>> = _documentos.asStateFlow()

    private val _filtro = MutableStateFlow(FiltroTipo.TODOS)
    val filtro: StateFlow<FiltroTipo> = _filtro.asStateFlow()

    val documentosFiltrados: StateFlow<List<Documento>> =
        combine(_documentos, _filtro) { lista, filtro ->
            when (filtro) {
                FiltroTipo.TODOS -> lista
                FiltroTipo.PDF -> lista.filter { it.esPdf }
                FiltroTipo.WORD -> lista.filter { it.esWord }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _adjuntos = MutableStateFlow<List<Documento>>(emptyList())
    val adjuntos: StateFlow<List<Documento>> = _adjuntos.asStateFlow()

    private val _carga = MutableStateFlow(CargaUiState())
    val carga: StateFlow<CargaUiState> = _carga.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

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

    fun cargarDocumentos() {
        if (Sesion.usuario == null) return
        viewModelScope.launch {
            api { servidor.listarDocumentos(null) }?.let { _documentos.value = it }
        }
    }

    fun cargarAdjuntos(ticketId: Long) {
        viewModelScope.launch {
            api { servidor.listarDocumentos(ticketId) }?.let { _adjuntos.value = it }
        }
    }

    fun filtrar(filtro: FiltroTipo) {
        _filtro.value = filtro
    }

    suspend fun obtenerDocumento(id: Long): Documento? = api { servidor.obtenerDocumento(id) }

    fun seleccionarArchivo(uri: Uri) {
        viewModelScope.launch {
            val info = withContext(io) { archivos.obtenerInfo(uri) }
            val error = Validaciones.archivo(info.tipoMime, info.tamano)
            _carga.update {
                if (error != null) {
                    it.copy(uri = null, archivo = null, errorArchivo = error)
                } else {
                    it.copy(
                        uri = uri,
                        archivo = info,
                        nombre = info.nombre.substringBeforeLast('.').take(Validaciones.MAX_NOMBRE_DOCUMENTO),
                        errorArchivo = null,
                        errorNombre = null
                    )
                }
            }
        }
    }

    fun quitarArchivo() = _carga.update { it.copy(uri = null, archivo = null) }

    fun onNombre(valor: String) = _carga.update { it.copy(nombre = valor, errorNombre = null) }

    fun onCategoria(valor: String) = _carga.update { it.copy(categoria = valor) }

    fun onTicket(ticketId: Long?) = _carga.update { it.copy(ticketId = ticketId) }

    fun subirDocumento(onExito: () -> Unit) {
        val estado = _carga.value
        val uri = estado.uri
        val archivo = estado.archivo
        if (estado.subiendo) return

        val errorArchivo = if (uri == null || archivo == null) Validaciones.archivo(null, 0) else null
        val errorNombre = Validaciones.nombreDocumento(estado.nombre)
        if (uri == null || archivo == null || errorNombre != null) {
            _carga.update { it.copy(errorArchivo = errorArchivo, errorNombre = errorNombre) }
            return
        }
        if (Sesion.usuario == null) return

        _carga.update { it.copy(subiendo = true) }
        viewModelScope.launch {
            val extension = archivo.nombre.substringAfterLast('.', "")
            val nombreFinal = estado.nombre.trim() + if (extension.isNotEmpty()) ".$extension" else ""

            val copia = runCatching {
                withContext(io) { archivos.copiarAlAlmacenamientoInterno(uri, nombreFinal) }
            }.getOrNull()
            if (copia == null) {
                _carga.update { it.copy(subiendo = false, errorArchivo = "No se pudo guardar el archivo") }
                return@launch
            }

            val creado = api {
                servidor.crearDocumento(
                    estado.ticketId, nombreFinal, estado.categoria, archivo.tipoMime,
                    copia.absolutePath, copia.length()
                )
            }
            if (creado == null) {
                withContext(io) { archivos.eliminar(copia.absolutePath) }
                _carga.update { it.copy(subiendo = false) }
                return@launch
            }

            _carga.value = CargaUiState()
            cargarDocumentos()
            onExito()
        }
    }

    fun adjuntarATicket(uri: Uri, ticketId: Long, onResultado: (String) -> Unit) {
        if (Sesion.usuario == null) return
        viewModelScope.launch {
            val info = runCatching { withContext(io) { archivos.obtenerInfo(uri) } }.getOrNull()
            if (info == null) {
                onResultado("No se pudo leer el archivo")
                return@launch
            }
            Validaciones.archivo(info.tipoMime, info.tamano)?.let {
                onResultado(it)
                return@launch
            }

            val copia = runCatching {
                withContext(io) { archivos.copiarAlAlmacenamientoInterno(uri, info.nombre) }
            }.getOrNull()
            if (copia == null) {
                onResultado("No se pudo guardar el archivo")
                return@launch
            }

            val creado = api {
                servidor.crearDocumento(
                    ticketId, info.nombre, "Evidencia", info.tipoMime, copia.absolutePath, copia.length()
                )
            }
            if (creado == null) {
                withContext(io) { archivos.eliminar(copia.absolutePath) }
                return@launch
            }
            cargarAdjuntos(ticketId)
            onResultado("Documento adjuntado")
        }
    }

    fun exportarTicketPdf(ticket: Ticket, onResultado: (String) -> Unit) {
        val usuario = Sesion.usuario ?: return
        viewModelScope.launch {
            val nombre = "Ticket_${ticket.id}.pdf"
            val destino = withContext(io) { archivos.nuevoArchivo(nombre) }
            val generado = runCatching {
                withContext(io) { GeneradorPdf.generarTicket(ticket, usuario, destino) }
            }.isSuccess
            if (!generado) {
                onResultado("No se pudo generar el PDF")
                return@launch
            }

            val creado = api {
                servidor.crearDocumento(
                    ticket.id, nombre, "Informe", TiposArchivo.PDF, destino.absolutePath, destino.length()
                )
            }
            if (creado == null) {
                withContext(io) { archivos.eliminar(destino.absolutePath) }
                return@launch
            }
            cargarAdjuntos(ticket.id)
            onResultado("PDF generado y adjuntado al ticket")
        }
    }

    fun eliminarDocumento(documento: Documento, onExito: () -> Unit) {
        viewModelScope.launch {
            api { servidor.eliminarDocumento(documento.id) } ?: return@launch
            withContext(io) { archivos.eliminar(documento.ruta) }
            _documentos.update { lista -> lista.filterNot { it.id == documento.id } }
            _adjuntos.update { lista -> lista.filterNot { it.id == documento.id } }
            onExito()
        }
    }

    fun limpiar() {
        _documentos.value = emptyList()
        _adjuntos.value = emptyList()
        _filtro.value = FiltroTipo.TODOS
        _carga.value = CargaUiState()
        _error.value = null
    }
}
