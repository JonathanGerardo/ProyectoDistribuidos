/*AuthContext.js*/

import React, { createContext, useContext, useMemo, useState } from "react";
import { loadAuth, saveAuth, clearAuth } from "./storage";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [auth, setAuth] = useState(() => loadAuth());

  const value = useMemo(() => {
    return {
      auth,
      isLoggedIn: !!auth?.token,
      setAuth: (next) => {
        setAuth(next);
        saveAuth(next);
      },
      logout: () => {
        setAuth(null);
        clearAuth();
      },
    };
  }, [auth]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
