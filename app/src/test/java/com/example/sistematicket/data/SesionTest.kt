package com.example.sistematicket.data

import android.content.Context
import android.content.SharedPreferences
import com.example.sistematicket.viewmodel.usuarioDePrueba
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

class SesionTest {

    private val preferencias = PreferenciasFalsas()
    private val contexto: Context = mock(Context::class.java)

    @Before
    fun preparar() {
        `when`(contexto.applicationContext).thenReturn(contexto)
        `when`(contexto.getSharedPreferences("sesion", Context.MODE_PRIVATE)).thenReturn(preferencias)
        Sesion.iniciar(contexto)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    @Test
    fun la_sesion_sigue_abierta_al_volver_a_abrir_la_app() {
        Sesion.abrir("token-guardado", usuarioDePrueba)

        // Al cerrar la app se pierde la memoria; al abrirla de nuevo se lee lo guardado
        Sesion.iniciar(contexto)

        assertEquals(usuarioDePrueba, Sesion.usuario)
        assertEquals(usuarioDePrueba, Sesion.usuarioActual.value)
        assertEquals("token-guardado", Sesion.token)
    }

    @Test
    fun cerrar_sesion_borra_lo_guardado_en_el_telefono() {
        Sesion.abrir("token-guardado", usuarioDePrueba)

        Sesion.cerrar()
        Sesion.iniciar(contexto)

        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
        assertTrue(preferencias.valores.isEmpty())
    }

    @Test
    fun sin_nada_guardado_no_hay_sesion() {
        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
    }

    @Test
    fun datos_guardados_incompletos_no_abren_sesion() {
        preferencias.edit().putString("token", "token-sin-usuario").apply()

        Sesion.iniciar(contexto)

        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
    }
}

/** SharedPreferences en memoria: en una prueba unitaria no existe el almacenamiento de Android. */
class PreferenciasFalsas : SharedPreferences {

    val valores = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = valores.toMutableMap()
    override fun getString(key: String?, defValue: String?) = valores[key] as String? ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) =
        valores[key] as MutableSet<String>? ?: defValues
    override fun getInt(key: String?, defValue: Int) = valores[key] as Int? ?: defValue
    override fun getLong(key: String?, defValue: Long) = valores[key] as Long? ?: defValue
    override fun getFloat(key: String?, defValue: Float) = valores[key] as Float? ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = valores[key] as Boolean? ?: defValue
    override fun contains(key: String?) = valores.containsKey(key)
    override fun edit(): SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val cambios = mutableMapOf<String, Any?>()
        private var limpiar = false

        private fun cambiar(clave: String, valor: Any?): SharedPreferences.Editor {
            cambios[clave] = valor
            return this
        }

        override fun putString(key: String, value: String?) = cambiar(key, value)
        override fun putStringSet(key: String, values: MutableSet<String>?) = cambiar(key, values)
        override fun putInt(key: String, value: Int) = cambiar(key, value)
        override fun putLong(key: String, value: Long) = cambiar(key, value)
        override fun putFloat(key: String, value: Float) = cambiar(key, value)
        override fun putBoolean(key: String, value: Boolean) = cambiar(key, value)
        override fun remove(key: String) = cambiar(key, null)
        override fun clear(): SharedPreferences.Editor {
            limpiar = true
            return this
        }
        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (limpiar) valores.clear()
            cambios.forEach { (clave, valor) -> if (valor == null) valores.remove(clave) else valores[clave] = valor }
        }
    }
}
