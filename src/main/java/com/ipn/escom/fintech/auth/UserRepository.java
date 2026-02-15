package com.ipn.escom.fintech.auth;

import com.ipn.escom.fintech.common.model.User;

public interface UserRepository {
    User findByCurp(String curp);
    void save(User user);
}