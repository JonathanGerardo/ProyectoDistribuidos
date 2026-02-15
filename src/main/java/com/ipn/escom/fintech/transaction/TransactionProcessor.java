package com.ipn.escom.fintech.transaction;

import com.ipn.escom.fintech.account.AccountService;
import com.ipn.escom.fintech.common.model.Transaction;

public class TransactionProcessor implements Runnable {

    private final TransactionQueue incomingQueue;
    private final TransactionQueue confirmedQueue;
    private final AccountService accountService;

    private Thread workerThread;
    private volatile boolean running = false;

    public TransactionProcessor(TransactionQueue incomingQueue,
                                TransactionQueue confirmedQueue,
                                AccountService accountService) {
        this.incomingQueue = incomingQueue;
        this.confirmedQueue = confirmedQueue;
        this.accountService = accountService;
    }

    //Inicia el hilo que procesa transacciones.
    public void start() {
        if (running) {
            return;
        }
        running = true;
        workerThread = new Thread(this, "TransactionProcessor");
        workerThread.start();
    }

    //Detiene el hilo.
    public void stop() {
        running = false;
        if (workerThread != null) {
            workerThread.interrupt();
        }
    }

    @Override
    public void run() {
        while (running) {
            try {
                // Bloquea hasta que llegue una transacción
                Transaction tx = incomingQueue.take();
                processTransaction(tx);
                // Una vez aplicada, se publica como "confirmada"
                confirmedQueue.publish(tx);
            } catch (InterruptedException e) {
                if (!running) {
                    break; // salida limpia
                }
            } catch (Exception e) {
                System.err.println("Error al procesar transacción: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private void processTransaction(Transaction tx) {
        switch (tx.getType()) {
            case DEPOSIT -> accountService.deposit(
                    tx.getToAccountId(),
                    tx.getAmountInCents()
            );
            case WITHDRAW -> accountService.withdraw(
                    tx.getFromAccountId(),
                    tx.getAmountInCents()
            );
            case TRANSFER -> accountService.transfer(
                    tx.getFromAccountId(),
                    tx.getToAccountId(),
                    tx.getAmountInCents()
            );
            default -> throw new IllegalArgumentException(
                    "Tipo de transacción no soportado: " + tx.getType()
            );
        }
    }
}
