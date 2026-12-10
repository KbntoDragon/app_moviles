package com.example.sistematicket.data;

import androidx.annotation.Nullable;

import com.example.sistematicket.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class ApiCliente {

    public static final class ResultadoLogin {
        public final String token;
        public final Usuario usuario;

        public ResultadoLogin(String token, Usuario usuario) {
            this.token = token;
            this.usuario = usuario;
        }
    }

    private ApiCliente() {
    }

    public static Usuario registrar(String nombre, String correo, String contrasena) throws ApiException {
        try {
            JSONObject cuerpo = new JSONObject()
                    .put("nombre", nombre)
                    .put("correo", correo)
                    .put("contrasena", contrasena);
            JSONObject respuesta = new JSONObject(pedir("POST", "auth/registro", cuerpo));
            return leerUsuario(respuesta.getJSONObject("usuario"));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static ResultadoLogin iniciarSesion(String correo, String contrasena) throws ApiException {
        try {
            JSONObject cuerpo = new JSONObject()
                    .put("correo", correo)
                    .put("contrasena", contrasena);
            JSONObject respuesta = new JSONObject(pedir("POST", "auth/login", cuerpo));
            return new ResultadoLogin(
                    respuesta.getString("token"),
                    leerUsuario(respuesta.getJSONObject("usuario")));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static List<Ticket> listarTickets() throws ApiException {
        try {
            JSONArray lista = new JSONArray(pedir("GET", "tickets", null));
            List<Ticket> tickets = new ArrayList<>();
            for (int i = 0; i < lista.length(); i++) {
                tickets.add(leerTicket(lista.getJSONObject(i)));
            }
            return tickets;
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static Ticket crearTicket(String idCliente, String titulo, String descripcion, String categoria,
                                     String prioridad, long fechaCreacion) throws ApiException {
        try {
            JSONObject cuerpo = new JSONObject()
                    .put("idCliente", idCliente)
                    .put("titulo", titulo)
                    .put("descripcion", descripcion)
                    .put("categoria", categoria)
                    .put("prioridad", prioridad)
                    .put("fechaCreacion", fechaCreacion);
            return leerTicket(new JSONObject(pedir("POST", "tickets", cuerpo)));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static Ticket obtenerTicket(long id) throws ApiException {
        try {
            return leerTicket(new JSONObject(pedir("GET", "tickets/" + id, null)));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static Ticket cambiarEstado(long id, String estado) throws ApiException {
        try {
            JSONObject cuerpo = new JSONObject().put("estado", estado);
            return leerTicket(new JSONObject(pedir("PUT", "tickets/" + id + "/estado", cuerpo)));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static void eliminarTicket(long id) throws ApiException {
        pedir("DELETE", "tickets/" + id, null);
    }

    public static List<Documento> listarDocumentos(@Nullable Long ticketId) throws ApiException {
        String ruta = ticketId == null ? "documentos" : "documentos?ticketId=" + ticketId;
        try {
            JSONArray lista = new JSONArray(pedir("GET", ruta, null));
            List<Documento> documentos = new ArrayList<>();
            for (int i = 0; i < lista.length(); i++) {
                documentos.add(leerDocumento(lista.getJSONObject(i)));
            }
            return documentos;
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static Documento crearDocumento(@Nullable Long ticketId, String nombre, String categoria,
                                           String tipoMime, String ruta, long tamano) throws ApiException {
        try {
            JSONObject cuerpo = new JSONObject()
                    .put("ticketId", ticketId == null ? JSONObject.NULL : ticketId)
                    .put("nombre", nombre)
                    .put("categoria", categoria)
                    .put("tipoMime", tipoMime)
                    .put("ruta", ruta)
                    .put("tamano", tamano);
            return leerDocumento(new JSONObject(pedir("POST", "documentos", cuerpo)));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static Documento obtenerDocumento(long id) throws ApiException {
        try {
            return leerDocumento(new JSONObject(pedir("GET", "documentos/" + id, null)));
        } catch (JSONException e) {
            throw respuestaInvalida();
        }
    }

    public static void eliminarDocumento(long id) throws ApiException {
        pedir("DELETE", "documentos/" + id, null);
    }

    private static String pedir(String metodo, String ruta, @Nullable JSONObject cuerpo) throws ApiException {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) URI.create(BuildConfig.API_URL + ruta).toURL().openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(30000);
            conexion.setReadTimeout(90000);
            conexion.setRequestProperty("Accept", "application/json");

            String token = Sesion.INSTANCE.getToken();
            if (token != null) {
                conexion.setRequestProperty("Authorization", "Bearer " + token);
            }

            if (cuerpo != null) {
                conexion.setDoOutput(true);
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream salida = conexion.getOutputStream()) {
                    salida.write(cuerpo.toString().getBytes(StandardCharsets.UTF_8));
                }
            }

            int codigo = conexion.getResponseCode();
            String texto = leerTexto(codigo >= 400 ? conexion.getErrorStream() : conexion.getInputStream());
            if (codigo >= 400) {
                throw new ApiException(mensajeDeError(texto, codigo), codigo);
            }
            return texto;
        } catch (IOException e) {
            throw new ApiException("No se pudo conectar con el servidor", 0);
        } finally {
            if (conexion != null) {
                conexion.disconnect();
            }
        }
    }

    private static String leerTexto(@Nullable InputStream flujo) throws IOException {
        if (flujo == null) {
            return "";
        }
        try (InputStream entrada = flujo) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String mensajeDeError(String texto, int codigo) {
        try {
            return new JSONObject(texto).getString("error");
        } catch (JSONException e) {
            return "Error del servidor (" + codigo + ")";
        }
    }

    private static ApiException respuestaInvalida() {
        return new ApiException("Respuesta inválida del servidor", 0);
    }

    private static Usuario leerUsuario(JSONObject o) throws JSONException {
        return new Usuario(o.getLong("id"), o.getString("nombre"), o.getString("correo"));
    }

    private static Ticket leerTicket(JSONObject o) throws JSONException {
        return new Ticket(
                o.getLong("id"),
                o.getLong("usuarioId"),
                o.getString("titulo"),
                o.getString("descripcion"),
                o.getString("categoria"),
                o.getString("prioridad"),
                o.getString("estado"),
                o.getLong("fechaCreacion"),
                o.isNull("idCliente") ? null : o.getString("idCliente"));
    }

    private static Documento leerDocumento(JSONObject o) throws JSONException {
        Long ticketId = o.isNull("ticketId") ? null : o.getLong("ticketId");
        return new Documento(
                o.getLong("id"),
                o.getLong("usuarioId"),
                ticketId,
                o.getString("nombre"),
                o.getString("categoria"),
                o.getString("tipoMime"),
                o.getString("ruta"),
                o.getLong("tamano"),
                o.getLong("fechaCarga"));
    }
}
