package com.ipn.escom.fintech.account;

import java.util.Collection;

import com.ipn.escom.fintech.common.model.Account;

public interface AccountRepository {

    Account findById(String accountId);
    void save(Account account);
    Collection<Account> findAll();

    Account depositAtomic(String accountId, long amountInCents);
    Account withdrawAtomic(String accountId, long amountInCents);
    void transferAtomic(String fromId, String toId, long amountInCents);
}
