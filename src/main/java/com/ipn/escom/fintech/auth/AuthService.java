package com.ipn.escom.fintech.auth;

import com.ipn.escom.fintech.common.model.User;

public class AuthService {

    private final UserRepository userRepository;
    private final JwtGenerator jwtGenerator;

    public AuthService(UserRepository userRepository, JwtGenerator jwtGenerator) {
        this.userRepository = userRepository;
        this.jwtGenerator = jwtGenerator;
    }

    public String login(String curp, String passwordPlano) throws AuthException {
        User user = userRepository.findByCurp(curp);
        if (user == null) {
            throw new AuthException("Usuario no encontrado");
        }

        // Aquí podrías usar hash de contraseña, por ahora simple comparación
        if (!user.getPassword().equals(passwordPlano)) {
            throw new AuthException("Contraseña incorrecta");
        }

        // Generar JWT con la info mínima necesaria
        return jwtGenerator.generateToken(user);
    }

    public String register(String curp, String nombre, String password) throws AuthException {
        // 1. Validar campos vacíos (Requisito estricto)
        if (curp == null || curp.trim().isEmpty() ||
            nombre == null || nombre.trim().isEmpty() ||
            password == null || password.trim().isEmpty()) {
            throw new AuthException("Todos los campos (CURP, nombre, password) son obligatorios.");
        }

        // 2. Verificar si ya existe
        if (userRepository.findByCurp(curp) != null) {
            throw new AuthException("El usuario con CURP " + curp + " ya existe.");
        }

        // 3. Crear y guardar usuario
        User newUser = new User(curp, nombre, password);
        userRepository.save(newUser);

        // 4. Generar y devolver Token inmediatamente
        return jwtGenerator.generateToken(newUser);
    }
}
