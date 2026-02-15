/* components/NavBar.js */
import React from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";

export default function NavBar() {
  const { auth, logout } = useAuth();
  const nav = useNavigate();  
  const adminCurp = (process.env.REACT_APP_ADMIN_CURP || "CURPADMIN000").toUpperCase();
  const isAdmin = (auth?.curp || "").toUpperCase() === adminCurp;

  return (
    <nav className="bg-white/80 backdrop-blur-md border-b border-gray-100 sticky top-0 z-50 px-6 py-4 flex justify-between items-center">
      <div className="flex items-center gap-8">
        {/* Logo que combina con el Login */}
        <div className="flex items-center gap-2">
          <div className="bg-purple-600 p-1.5 rounded-lg">
            <svg className="w-5 h-5 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M3 10h18M7 15h1m4 0h1m-7 4h12a3 3 0 003-3V8a3 3 0 00-3-3H6a3 3 0 00-3 3v8a3 3 0 003 3z" />
            </svg>
          </div>
          <b className="text-xl font-bold text-gray-800 tracking-tight">MoneyPay</b>
        </div>
        
        {/* Enlaces de Navegación  */}
        {auth?.token && (
          <div className="hidden md:flex gap-6 text-sm font-medium text-gray-500">
            <Link to="/dashboard" className="hover:text-purple-600 transition-colors">Usuario</Link>
            {isAdmin && (
              <Link to="/admin" className="hover:text-purple-600 transition-colors">Admin</Link>
            )}
          </div>
        )}
      </div>

      <div className="flex items-center gap-4">
        {auth?.token ? (
          <>
            <span className="hidden sm:inline text-xs font-mono bg-gray-100 px-3 py-1 rounded-full text-gray-600 border border-gray-200">
              {auth.curp} {/*  */}
            </span>
            <button
              onClick={() => {
                logout(); // 
                nav("/login"); // [cite: 56]
              }}
              className="bg-red-50 text-red-600 hover:bg-red-100 px-4 py-2 rounded-xl text-sm font-bold transition-all"
            >
              Cerrar sesión
            </button>
          </>
        ) : (
          <div className="flex gap-2">
            <Link to="/login" className="px-4 py-2 text-sm font-bold text-gray-600 hover:text-purple-600">
              Entrar
            </Link>
            <Link to="/register" className="bg-[#0a0a1a] text-white px-5 py-2 rounded-xl text-sm font-bold hover:bg-black transition-all">
              Registro
            </Link>
          </div>
        )}
      </div>
    </nav>
  );
}