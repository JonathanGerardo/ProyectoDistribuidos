package com.ipn.escom.fintech.common.model;

public class User {

    private final String curp;
    private final String nombre;
    private final String password;

    public User(String curp, String nombre, String password) {
        this.curp = curp;
        this.nombre = nombre;
        this.password = password;
    }

    public String getCurp() {
        return curp;
    }

    public String getNombre() {
        return nombre;
    }

    public String getPassword() {
        return password;
    }
}
