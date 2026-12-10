package com.example.sistematicket.viewmodel

import android.app.Application
import android.net.Uri
import com.example.sistematicket.archivos.ArchivoManager
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.data.TiposArchivo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentoViewModelTest {

    @get:Rule
    val reglaMain = ReglaDispatcherPrincipal()

    @get:Rule
    val carpeta = TemporaryFolder()

    private val servidor = ServidorFalso()

    // Uri y Application son clases de Android: en una prueba unitaria se usan objetos simulados (mock).
    private val uri: Uri = mock(Uri::class.java)
    private lateinit var archivos: ArchivosFalsos
    private lateinit var viewModel: DocumentoViewModel

    @Before
    fun preparar() {
        Sesion.abrir("token-de-prueba", usuarioDePrueba)
        archivos = ArchivosFalsos(carpeta.root)
        viewModel = DocumentoViewModel(mock(Application::class.java), archivos, servidor, reglaMain.dispatcher)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    // ---------- Elegir archivo ----------

    @Test
    fun elegir_un_archivo_que_no_es_pdf_ni_word_muestra_error() = runTest {
        archivos.info = ArchivoManager.InfoArchivo("foto.png", 1024, "image/png")

        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()

        val estado = viewModel.carga.value
        assertEquals("Solo se permiten archivos PDF o Word (.doc, .docx)", estado.errorArchivo)
        assertNull(estado.uri)
        assertNull(estado.archivo)
    }

    @Test
    fun elegir_un_archivo_de_mas_de_10_mb_muestra_error() = runTest {
        archivos.info = ArchivoManager.InfoArchivo("grande.pdf", TiposArchivo.TAMANO_MAXIMO + 1, TiposArchivo.PDF)

        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()

        assertEquals("El archivo supera el máximo de 10 MB", viewModel.carga.value.errorArchivo)
        assertNull(viewModel.carga.value.uri)
    }

    @Test
    fun elegir_un_pdf_valido_propone_su_nombre_sin_la_extension() = runTest {
        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()

        val estado = viewModel.carga.value
        assertSame(uri, estado.uri)
        assertEquals(archivos.info, estado.archivo)
        assertEquals("Informe final", estado.nombre)
        assertNull(estado.errorArchivo)
    }

    // ---------- Subir documento ----------

    @Test
    fun subir_sin_archivo_ni_nombre_muestra_errores_y_no_llama_al_servidor() = runTest {
        var exito = false

        viewModel.subirDocumento { exito = true }
        advanceUntilIdle()

        val estado = viewModel.carga.value
        assertEquals("Selecciona un archivo PDF o Word", estado.errorArchivo)
        assertEquals("Ingresa un nombre para el documento", estado.errorNombre)
        assertTrue(servidor.llamadas.isEmpty())
        assertFalse(exito)
    }

    @Test
    fun subir_documento_correcto_lo_registra_y_recarga_la_lista() = runTest {
        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()
        viewModel.onNombre("Informe de avance")
        viewModel.onCategoria("Informe")
        viewModel.onTicket(5)
        var exito = false

        viewModel.subirDocumento { exito = true }
        assertTrue(viewModel.carga.value.subiendo)
        advanceUntilIdle()

        assertTrue(exito)
        assertEquals(listOf("crearDocumento Informe de avance.pdf", "listarDocumentos null"), servidor.llamadas)
        assertEquals(CargaUiState(), viewModel.carga.value)
        val subido = viewModel.documentos.value.single()
        assertEquals("Informe de avance.pdf", subido.nombre)
        assertEquals("Informe", subido.categoria)
        assertEquals(5L, subido.ticketId)
        assertTrue("La copia local debe existir", File(subido.ruta).exists())
    }

    @Test
    fun si_el_servidor_falla_al_subir_se_borra_la_copia_local() = runTest {
        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()
        servidor.falla = ApiException("Error del servidor (500)", 500)
        var exito = false

        viewModel.subirDocumento { exito = true }
        advanceUntilIdle()

        assertFalse(exito)
        assertEquals("Error del servidor (500)", viewModel.error.value)
        assertFalse(viewModel.carga.value.subiendo)
        assertSame("El archivo elegido se mantiene para reintentar", uri, viewModel.carga.value.uri)
        val copia = File(archivos.eliminados.single())
        assertFalse(copia.exists())
    }

    @Test
    fun si_no_se_puede_copiar_el_archivo_muestra_error_y_no_llama_al_servidor() = runTest {
        viewModel.seleccionarArchivo(uri)
        advanceUntilIdle()
        archivos.fallaAlCopiar = true

        viewModel.subirDocumento {}
        advanceUntilIdle()

        assertEquals("No se pudo guardar el archivo", viewModel.carga.value.errorArchivo)
        assertFalse(viewModel.carga.value.subiendo)
        assertTrue(servidor.llamadas.isEmpty())
    }

    // ---------- Lista, filtros y eliminar ----------

    @Test
    fun sin_sesion_no_se_piden_los_documentos() = runTest {
        Sesion.cerrar()

        viewModel.cargarDocumentos()
        advanceUntilIdle()

        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun filtrar_por_tipo_muestra_solo_pdf_o_solo_word() = runTest {
        servidor.documentos += listOf(
            documentoDePrueba(1, "a.pdf", TiposArchivo.PDF),
            documentoDePrueba(2, "b.docx", TiposArchivo.DOCX),
            documentoDePrueba(3, "c.doc", TiposArchivo.DOC)
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.documentosFiltrados.collect {} }
        viewModel.cargarDocumentos()
        advanceUntilIdle()

        viewModel.filtrar(FiltroTipo.PDF)
        advanceUntilIdle()
        assertEquals(listOf(1L), viewModel.documentosFiltrados.value.map { it.id })

        viewModel.filtrar(FiltroTipo.WORD)
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L), viewModel.documentosFiltrados.value.map { it.id })

        viewModel.filtrar(FiltroTipo.TODOS)
        advanceUntilIdle()
        assertEquals(3, viewModel.documentosFiltrados.value.size)
    }

    @Test
    fun eliminar_documento_lo_quita_de_las_listas_y_borra_el_archivo() = runTest {
        val archivo = carpeta.newFile("evidencia.pdf")
        val documento = documentoDePrueba(1, "evidencia.pdf", ticketId = 5, ruta = archivo.absolutePath)
        servidor.documentos += documento
        viewModel.cargarDocumentos()
        viewModel.cargarAdjuntos(5)
        advanceUntilIdle()
        var eliminado = false

        viewModel.eliminarDocumento(documento) { eliminado = true }
        advanceUntilIdle()

        assertTrue(eliminado)
        assertTrue(viewModel.documentos.value.isEmpty())
        assertTrue(viewModel.adjuntos.value.isEmpty())
        assertEquals(listOf(archivo.absolutePath), archivos.eliminados)
        assertFalse(archivo.exists())
    }

    @Test
    fun si_el_servidor_no_elimina_el_documento_se_conserva_el_archivo() = runTest {
        val archivo = carpeta.newFile("evidencia.pdf")
        val documento = documentoDePrueba(1, "evidencia.pdf", ruta = archivo.absolutePath)
        servidor.documentos += documento
        viewModel.cargarDocumentos()
        advanceUntilIdle()
        servidor.falla = ApiException("Documento no encontrado", 404)
        var eliminado = false

        viewModel.eliminarDocumento(documento) { eliminado = true }
        advanceUntilIdle()

        assertFalse(eliminado)
        assertEquals("Documento no encontrado", viewModel.error.value)
        assertEquals(1, viewModel.documentos.value.size)
        assertTrue(archivo.exists())
    }

    @Test
    fun si_la_sesion_expiro_se_cierra_la_sesion() = runTest {
        servidor.falla = ApiException("La sesión expiró, vuelve a iniciar sesión", 401)

        viewModel.cargarDocumentos()
        advanceUntilIdle()

        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
        assertEquals("La sesión expiró, vuelve a iniciar sesión", viewModel.error.value)
    }

    // ---------- Adjuntar a un ticket ----------

    @Test
    fun adjuntar_un_archivo_invalido_avisa_sin_llamar_al_servidor() = runTest {
        archivos.info = ArchivoManager.InfoArchivo("foto.jpg", 1024, "image/jpeg")
        var mensaje: String? = null

        viewModel.adjuntarATicket(uri, ticketId = 5) { mensaje = it }
        advanceUntilIdle()

        assertEquals("Solo se permiten archivos PDF o Word (.doc, .docx)", mensaje)
        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun adjuntar_un_pdf_lo_agrega_al_ticket_como_evidencia() = runTest {
        var mensaje: String? = null

        viewModel.adjuntarATicket(uri, ticketId = 5) { mensaje = it }
        advanceUntilIdle()

        assertEquals("Documento adjuntado", mensaje)
        val adjunto = viewModel.adjuntos.value.single()
        assertEquals("Informe final.pdf", adjunto.nombre)
        assertEquals("Evidencia", adjunto.categoria)
        assertEquals(5L, adjunto.ticketId)
    }
}
