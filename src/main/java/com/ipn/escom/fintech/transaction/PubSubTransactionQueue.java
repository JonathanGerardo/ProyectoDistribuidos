package com.ipn.escom.fintech.transaction;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import com.ipn.escom.fintech.common.model.Transaction;

public class PubSubTransactionQueue implements TransactionQueue {

    private final BlockingQueue<Transaction> queue = new LinkedBlockingQueue<>();

    @Override
    public void publish(Transaction transaction) throws InterruptedException {
        if (transaction == null) {
            throw new IllegalArgumentException("La transacción no puede ser null");
        }
        queue.put(transaction);
    }

    @Override
    public Transaction take() throws InterruptedException {
        return queue.take();
    }
}
