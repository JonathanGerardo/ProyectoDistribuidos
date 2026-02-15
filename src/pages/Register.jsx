import React, { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { register } from "../api/authApi";
import { useAuth } from "../auth/AuthContext";
import { getCurpFromToken } from "../utils/jwt";

export default function Register() {
  const [curp, setCurp] = useState("");
  const [nombre, setNombre] = useState("");
  const [password, setPassword] = useState("");
  const [password2, setPassword2] = useState("");
  const [msg, setMsg] = useState(null);
  const [loading, setLoading] = useState(false);

  const { setAuth } = useAuth();
  const nav = useNavigate();

  async function onSubmit(e) {
    e.preventDefault();
    setMsg(null);

    const c = curp.trim().toUpperCase();
    const n = nombre.trim();
    const p1 = password.trim();
    const p2 = password2.trim();

    if (!c || !n || !p1 || !p2) {
      setMsg("CURP, nombre y contraseñas son obligatorios.");
      return;
    }
    if (p1 !== p2) {
      setMsg("Las contraseñas no coinciden.");
      return;
    }

    setLoading(true);
    try {
      const data = await register(c, n, p1);
      const token = data?.jwt;
      const tokenCurp = getCurpFromToken(token) || c;

      setAuth({ token, curp: tokenCurp });
      nav("/dashboard");
    } catch (err) {
      setMsg(err.message);
    } finally {
      setLoading(false);
    }
  }

  const inputStyle = "w-full bg-gray-100 border-none rounded-xl p-3 mt-1 focus:ring-2 focus:ring-purple-500 outline-none transition-all";
  const labelStyle = "text-sm font-semibold text-gray-700 block mt-4 ml-1";

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-4 py-12">
      {/* Header idéntico al Login */}
      <div className="text-center mb-8">
        <div className="bg-purple-600 w-12 h-12 rounded-xl flex items-center justify-center mx-auto mb-4">
          <svg className="w-6 h-6 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 4v16m8-8H4" />
          </svg>
        </div>
        <h1 className="text-3xl font-bold text-gray-800">MoneyPay</h1>
        <p className="text-gray-500 text-sm">Crea tu monedero electrónico</p>
      </div>

      <div className="w-full max-w-md bg-white rounded-3xl shadow-xl p-8">
        <h2 className="text-xl font-bold text-gray-800">Crear cuenta</h2>
        <p className="text-gray-400 text-sm mb-2">Regístrate para comenzar a usar MoneyPay</p>

        {msg && <div className="bg-red-50 text-red-500 p-3 rounded-xl text-sm mb-4">{msg}</div>}

        <form onSubmit={onSubmit}>
          <label className={labelStyle}>Nombre Completo</label>
          <input 
            className={inputStyle} 
            placeholder="Juan Pérez López"
            value={nombre}
            onChange={(e) => setNombre(e.target.value)}
          />

          <label className={labelStyle}>CURP</label>
          <input 
            className={inputStyle} 
            placeholder="ABC123456HDFRNN01"
            value={curp}
            onChange={(e) => setCurp(e.target.value)}
          />

          <label className={labelStyle}>Contraseña</label>
          <input 
            type="password" 
            className={inputStyle} 
            placeholder="••••••••"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />

          <label className={labelStyle}>Confirmar Contraseña</label>
          <input 
            type="password" 
            className={inputStyle} 
            placeholder="••••••••"
            value={password2}
            onChange={(e) => setPassword2(e.target.value)}
          />

          <button 
            disabled={loading}
            className="w-full bg-[#0a0a1a] text-white font-bold py-4 rounded-xl mt-8 hover:bg-black transition-colors disabled:opacity-50"
          >
            {loading ? "Creando..." : "Crear Cuenta"}
          </button>
        </form>

        <div className="text-center mt-6 text-sm text-gray-500">
          ¿Ya tienes cuenta? <Link to="/login" className="text-purple-600 font-bold hover:underline">Login</Link>
        </div>
      </div>
    </div>
  );
}
