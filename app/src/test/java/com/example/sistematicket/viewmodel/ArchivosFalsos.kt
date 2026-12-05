package com.example.sistematicket.viewmodel

import android.net.Uri
import com.example.sistematicket.archivos.AlmacenArchivos
import com.example.sistematicket.archivos.ArchivoManager
import com.example.sistematicket.data.TiposArchivo
import java.io.File
import java.io.IOException

/**
 * Reemplaza al [ArchivoManager] en las pruebas. [info] simula el archivo que el usuario eligió
 * y las copias se guardan en una carpeta temporal de la prueba.
 */
class ArchivosFalsos(private val carpeta: File) : AlmacenArchivos {

    var info = ArchivoManager.InfoArchivo("Informe final.pdf", 2048, TiposArchivo.PDF)
    var fallaAlCopiar = false
    val eliminados = mutableListOf<String>()

    override fun obtenerInfo(uri: Uri) = info

    override fun copiarAlAlmacenamientoInterno(uri: Uri, nombre: String): File {
        if (fallaAlCopiar) throw IOException("No se pudo leer el archivo seleccionado")
        return nuevoArchivo(nombre).apply { writeText("contenido de prueba") }
    }

    override fun nuevoArchivo(nombre: String) = File(carpeta, nombre)

    override fun eliminar(ruta: String): Boolean {
        eliminados += ruta
        return File(ruta).delete()
    }
}
