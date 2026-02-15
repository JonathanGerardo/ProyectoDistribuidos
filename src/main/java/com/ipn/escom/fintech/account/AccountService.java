package com.ipn.escom.fintech.account;

import java.util.Collection;

import com.ipn.escom.fintech.common.model.Account;

public class AccountService {

    private final AccountRepository repository;
    
    public AccountService(AccountRepository repository) {
        this.repository = repository;
    }

    public Account getAccount(String accountId) {
        Account account = repository.findById(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Cuenta no encontrada: " + accountId);
        }
        return account;
    }

    public Collection<Account> getAllAccounts() {
        return repository.findAll();
    }

    public long getBalanceInCents(String accountId) {
        return getAccount(accountId).getBalanceInCents();
    }

    public Account deposit(String accountId, long amountInCents) {
        if (amountInCents <= 0) {
            throw new IllegalArgumentException("El monto a depositar debe ser positivo");
        }
        return repository.depositAtomic(accountId, amountInCents);
    }

    public Account withdraw(String accountId, long amountInCents) {
        if (amountInCents <= 0) {
            throw new IllegalArgumentException("El monto a retirar debe ser positivo");
        }
        return repository.withdrawAtomic(accountId, amountInCents);
    }

    public void transfer(String fromAccountId, String toAccountId, long amountInCents) {
        if (amountInCents <= 0) {
            throw new IllegalArgumentException("El monto de la transferencia debe ser positivo");
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException("La cuenta origen y destino deben ser diferentes");
        }

        repository.transferAtomic(fromAccountId, toAccountId, amountInCents);
    }
}