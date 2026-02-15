package com.ipn.escom.fintech.common.model;

public class Account {

    private final String id;
    private final String ownerCurp;
    private long balanceInCents;//  trabaja en centavos para evitar problemas de punto flotante

    public Account(String id, String ownerCurp, long initialBalanceInCents) {
        this.id = id;
        this.ownerCurp = ownerCurp;
        this.balanceInCents = initialBalanceInCents;
    }

    public String getId() {
        return id;
    }

    public String getOwnerCurp() {
        return ownerCurp;
    }

    public synchronized long getBalanceInCents() {
        return balanceInCents;
    }

    public synchronized void deposit(long amountInCents) {
        if (amountInCents <= 0) {
            throw new IllegalArgumentException("El monto a depositar debe ser positivo");
        }
        balanceInCents += amountInCents;
    }

    public synchronized void withdraw(long amountInCents) {
        if (amountInCents <= 0) {
            throw new IllegalArgumentException("El monto a retirar debe ser positivo");
        }
        if (balanceInCents < amountInCents) {
            throw new IllegalStateException("Fondos insuficientes en la cuenta");
        }
        balanceInCents -= amountInCents;
    }
}
