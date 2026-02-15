import React, { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { login } from "../api/authApi";
import { useAuth } from "../auth/AuthContext";
import { getCurpFromToken } from "../utils/jwt";

export default function Login() {
  const [curp, setCurp] = useState("");
  const [password, setPassword] = useState("");
  const [msg, setMsg] = useState(null);
  const [loading, setLoading] = useState(false);

  const { setAuth } = useAuth();
  const nav = useNavigate();
  const adminCurp = (process.env.REACT_APP_ADMIN_CURP || "CURPADMIN000").toUpperCase();

  async function onSubmit(e) {
    e.preventDefault();
    setMsg(null);

    const c = curp.trim().toUpperCase();
    const p = password.trim();

    if (!c || !p) {
      setMsg("CURP y contraseña son obligatorios.");
      return;
    }

    setLoading(true);
    try {
      const data = await login(c, p);
      const token = data?.jwt;
      const tokenCurp = getCurpFromToken(token) || c;

      setAuth({ token, curp: tokenCurp });

      if (tokenCurp.toUpperCase() === adminCurp) nav("/admin");
      else nav("/dashboard");
    } catch (err) {
      setMsg(err.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-4">
      {/* Header con Logo */}
      <div className="text-center mb-8">
        <div className="bg-purple-600 w-12 h-12 rounded-xl flex items-center justify-center mx-auto mb-4 shadow-lg">
          <svg className="w-6 h-6 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M3 10h18M7 15h1m4 0h1m-7 4h12a3 3 0 003-3V8a3 3 0 00-3-3H6a3 3 0 00-3 3v8a3 3 0 003 3z" />
          </svg>
        </div>
        <h1 className="text-3xl font-bold text-gray-800 tracking-tight">MoneyPay</h1>
        <p className="text-gray-500 text-sm">Sistema de Monedero Electrónico</p>
      </div>

      <div className="w-full max-w-md bg-white rounded-3xl shadow-xl p-8">
        <h2 className="text-xl font-bold text-gray-800">Bienvenido de nuevo</h2>
        <p className="text-gray-400 text-sm mb-6">Ingresa tus credenciales para acceder</p>

        {msg && <div className="bg-red-50 text-red-500 p-3 rounded-xl text-sm mb-4">{msg}</div>}

        <form onSubmit={onSubmit} className="space-y-4">
          <div>
            <label className="text-sm font-semibold text-gray-700 block ml-1">CURP</label>
            <input 
              className="w-full bg-gray-100 border-none rounded-xl p-3 mt-1 focus:ring-2 focus:ring-purple-500 outline-none transition-all" 
              placeholder="ABC123456HDFRNN01"
              value={curp}
              onChange={(e) => setCurp(e.target.value)}
            />
          </div>

          <div>
            <label className="text-sm font-semibold text-gray-700 block ml-1">Contraseña</label>
            <input 
              type="password"
              className="w-full bg-gray-100 border-none rounded-xl p-3 mt-1 focus:ring-2 focus:ring-purple-500 outline-none transition-all" 
              placeholder="••••••••"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>

          <button 
            disabled={loading}
            className="w-full bg-[#0a0a1a] text-white font-bold py-4 rounded-xl mt-2 hover:bg-black transition-colors disabled:opacity-50"
          >
            {loading ? "Entrando..." : "Iniciar Sesión"}
          </button>
        </form>

        <div className="text-center mt-6 text-sm text-gray-500">
          ¿No tienes cuenta? <Link to="/register" className="text-purple-600 font-bold hover:underline">Registrarse</Link>
        </div>
      </div>
    </div>
  );
}
