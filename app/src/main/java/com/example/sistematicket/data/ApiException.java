package com.example.sistematicket.data;

public class ApiException extends Exception {

    private final int codigo;

    public ApiException(String mensaje, int codigo) {
        super(mensaje);
        this.codigo = codigo;
    }

    public int getCodigo() {
        return codigo;
    }
}
