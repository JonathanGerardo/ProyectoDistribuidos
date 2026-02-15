package com.ipn.escom.fintech.common.model;

public class Transaction {

    public enum Type {
        DEPOSIT,
        WITHDRAW,
        TRANSFER
    }

    private final String id;
    private final Type type;
    private final String fromAccountId;   // puede ser null (DEPOSIT)
    private final String toAccountId;     // puede ser null (WITHDRAW)
    private final long amountInCents;
    private final long timestampMillis;

    public Transaction(String id,
                       Type type,
                       String fromAccountId,
                       String toAccountId,
                       long amountInCents,
                       long timestampMillis) {
        this.id = id;
        this.type = type;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountInCents = amountInCents;
        this.timestampMillis = timestampMillis;
    }

    public String getId() {
        return id;
    }

    public Type getType() {
        return type;
    }

    public String getFromAccountId() {
        return fromAccountId;
    }

    public String getToAccountId() {
        return toAccountId;
    }

    public long getAmountInCents() {
        return amountInCents;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }
}
