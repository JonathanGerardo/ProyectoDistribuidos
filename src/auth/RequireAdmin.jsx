/*RequireAdmin.jsx*/

import React from "react";
import { Navigate } from "react-router-dom";
import { useAuth } from "./AuthContext";

export default function RequireAdmin({ children }) {
  const { auth } = useAuth();
  const adminCurp = process.env.REACT_APP_ADMIN_CURP || "CURPADMIN000";
  const isAdmin = (auth?.curp || "").toUpperCase() === adminCurp.toUpperCase();

  if (!auth?.token) return <Navigate to="/login" replace />;
  if (!isAdmin) return <Navigate to="/dashboard" replace />;

  return children;
}
