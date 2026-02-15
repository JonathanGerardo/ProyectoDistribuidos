package com.ipn.escom.fintech.transaction;

import com.ipn.escom.fintech.common.model.Transaction;

public interface TransactionQueue {
    void publish(Transaction transaction) throws InterruptedException;
    Transaction take() throws InterruptedException;
}
