import React, { useEffect, useMemo, useState, useCallback } from "react";
import { useAuth } from "../auth/AuthContext";
import { getAllAccounts} from "../api/accountApi";
import { getAuditTransactions } from "../api/auditApi";
import { formatMoneyMXN } from "../utils/money";
import { accountIdFromCurp } from "../utils/account";
import {
  LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer
} from "recharts";

export default function AdminDashboard() {
  const { auth } = useAuth();
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(false);
  const [msg, setMsg] = useState(null);
  const [chartData, setChartData] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [selectedAccountId, setSelectedAccountId] = useState("");
  const [userQuery, setUserQuery] = useState("");

  // --- Lógica de Carga de Datos (Optimizada con useCallback) ---

  const refreshAll = useCallback(async () => {
    setLoading(true);
    setMsg(null);
    try {
      // 1. Cargar Cuentas
      const data = await getAllAccounts();
      setAccounts(data || []);

      // 2. Cargar y procesar datos de la gráfica
      const txs = await getAuditTransactions();
      const list = (txs || []).slice().sort(
        (a, b) => (b?.timestampMillis || 0) - (a?.timestampMillis || 0)
      );
      setTransactions(list);
      const grouped = {};
      (list || []).forEach((t) => {
        const time = t.timestampMillis;
        const dateStr = time
          ? new Date(time).toLocaleDateString()
          : "N/A";
        const sortKey = time ? new Date(time).setHours(0, 0, 0, 0) : Number.MAX_SAFE_INTEGER;
        const amount =
          typeof t.amountPesos === "number"
            ? t.amountPesos
            : typeof t.amountInCents === "number"
              ? t.amountInCents / 100
              : 0;
        if (!grouped[dateStr]) grouped[dateStr] = { date: dateStr, count: 0, amount: 0, sortKey };
        grouped[dateStr].count += 1;
        grouped[dateStr].amount += amount;
      });
      const finalChart = Object.values(grouped).sort((a, b) => a.sortKey - b.sortKey);
      setChartData(finalChart);
      
    } catch (e) {
      setMsg(`Error cargando datos: ${e.message}`);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshAll();
  }, [refreshAll]);

  const normalizeAccountId = (value) => {
    if (value == null) return "";
    if (typeof value === "object") {
      if (value.id != null) return String(value.id);
      if (value.accountId != null) return String(value.accountId);
    }
    return String(value);
  };

  const accountMap = useMemo(() => {
    const map = new Map();
    accounts.forEach((acc) => {
      const curp = acc.ownerCurp || acc.curp;
      const key = normalizeAccountId(acc.id).toLowerCase();
      if (key) map.set(key, curp);
      if (curp) {
        const derived = accountIdFromCurp(curp).toLowerCase();
        map.set(derived, curp);
      }
    });
    return map;
  }, [accounts]);

  const formatAccount = (accountValue) => {
    const accountId = normalizeAccountId(accountValue);
    if (!accountId) return "-";
    const curp = accountMap.get(accountId.toLowerCase());
    return curp ? `${curp} (${accountId})` : accountId;
  };

  const formatType = (type) => {
    if (!type) return "N/A";
    const key = String(type).toUpperCase();
    if (key === "DEPOSIT") return "Depósito";
    if (key === "WITHDRAW" || key === "WITHDRAWAL") return "Retiro";
    if (key === "TRANSFER") return "Transferencia";
    return type;
  };

  const totalBalance = useMemo(() => {
    return accounts.reduce((sum, acc) => {
      const bal = acc.balancePesos ?? (typeof acc.balanceInCents === "number" ? acc.balanceInCents / 100 : 0);
      const value = Number(bal);
      return Number.isFinite(value) ? sum + value : sum;
    }, 0);
  }, [accounts]);

  const filteredAccounts = useMemo(() => {
    const q = userQuery.trim().toLowerCase();
    if (!q) return accounts;
    return accounts.filter((acc) => {
      const curpRaw = acc.ownerCurp || acc.curp || "";
      const curp = String(curpRaw).toLowerCase();
      const accountId = curpRaw ? accountIdFromCurp(curpRaw).toLowerCase() : "";
      const id = String(acc.id || acc.accountId || "").toLowerCase();
      return curp.includes(q) || accountId.includes(q) || id.includes(q);
    });
  }, [accounts, userQuery]);

  const searchTargetAccountId = useMemo(() => {
    const q = userQuery.trim().toLowerCase();
    if (!q || filteredAccounts.length === 0) return "";
    const candidates = filteredAccounts.map((acc) => {
      const curpRaw = acc.ownerCurp || acc.curp || "";
      const curp = String(curpRaw).toLowerCase();
      const accountId = curpRaw ? accountIdFromCurp(curpRaw) : acc.id ?? acc.accountId;
      const accountIdLower = String(accountId || "").toLowerCase();
      const idLower = String(acc.id || acc.accountId || "").toLowerCase();
      return { curp, accountId, accountIdLower, idLower };
    });
    const exact = candidates.find((c) =>
      (c.curp && c.curp === q) ||
      (c.accountIdLower && c.accountIdLower === q) ||
      (c.idLower && c.idLower === q)
    );
    if (exact?.accountId) return exact.accountId;
    return candidates[0]?.accountId || "";
  }, [filteredAccounts, userQuery]);

  const filteredTransactions = useMemo(() => {
    const targetId = selectedAccountId || searchTargetAccountId;
    const hasQuery = userQuery.trim().length > 0;
    if (!targetId) return hasQuery ? [] : transactions;
    const target = normalizeAccountId(targetId).toLowerCase();
    return transactions.filter((t) => {
      const candidates = [t.fromAccountId, t.toAccountId, t.accountId, t.fromAccount, t.toAccount];
      return candidates.some(
        (value) => normalizeAccountId(value).toLowerCase() === target
      );
    });
  }, [transactions, selectedAccountId, searchTargetAccountId, userQuery]);


  return (
    <div className="min-h-screen bg-slate-50 p-6 md:p-12">
      <div className="max-w-6xl mx-auto space-y-8">
        
        {/* Header con Refresco */}
        <div className="flex flex-col md:flex-row justify-between items-center gap-4">
          <div>
            <h1 className="text-3xl font-bold text-gray-800 tracking-tight">Panel de Administrador</h1>
            <p className="text-gray-500">
              Administrador: <span className="font-mono font-bold text-purple-600 uppercase">{auth?.curp}</span>
            </p>
          </div>
          <button 
            onClick={refreshAll} 
            disabled={loading}
            className="w-full md:w-auto px-6 py-3 bg-[#0a0a1a] text-white font-bold rounded-xl shadow-lg hover:bg-black transition-all flex items-center justify-center gap-2 disabled:opacity-50"
          >
            <svg className={`w-5 h-5 ${loading ? 'animate-spin' : ''}`} fill="none" viewBox="0 0 24 24" stroke="currentColor">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15" />
            </svg>
            {loading ? "Sincronizando..." : "Actualizar Panel"}
          </button>
        </div>

        {msg && (
          <div className="bg-red-50 border border-red-100 text-red-600 p-4 rounded-2xl text-sm animate-pulse">
            {msg}
          </div>
        )}

        <div className="bg-white rounded-3xl shadow-xl p-6 md:p-8">
          <h2 className="text-xl font-bold text-gray-800 mb-2">Total general del sistema</h2>
          <p className="text-4xl font-black text-gray-900">{formatMoneyMXN(totalBalance)}</p>
        </div>

        {/* Resumen Visual (Gráfica) */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="bg-white rounded-3xl shadow-xl p-6 md:p-8">
             <h2 className="text-xl font-bold text-gray-800 mb-6 flex items-center gap-2">
              <svg className="w-6 h-6 text-purple-500" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M13 7h8m0 0v8m0-8l-8 8-4-4-6 6" />
              </svg>
               Flujo de Transacciones Diarias
             </h2>
             <div style={{ width: '100%' }}>
               <ResponsiveContainer width="100%" aspect={2}>
                  <LineChart data={chartData}>
                   <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" vertical={false} />
                   <XAxis dataKey="date" tick={{fill: '#9ca3af', fontSize: 11}} axisLine={false} tickLine={false} />
                   <YAxis tick={{fill: '#9ca3af', fontSize: 11}} axisLine={false} tickLine={false} />
                   <Tooltip cursor={{fill: '#f8fafc'}} contentStyle={{borderRadius: '16px', border: 'none', boxShadow: '0 10px 15px -3px rgba(0,0,0,0.1)'}} />
                   <Line type="monotone" dataKey="count" name="Operaciones" stroke="#7c3aed" strokeWidth={2} dot={false} />
                 </LineChart>
               </ResponsiveContainer>
             </div>
          </div>

          <div className="bg-white rounded-3xl shadow-xl p-6 md:p-8">
             <h2 className="text-xl font-bold text-gray-800 mb-6 flex items-center gap-2">
              <svg className="w-6 h-6 text-emerald-500" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M13 7h8m0 0v8m0-8l-8 8-4-4-6 6" />
              </svg>
               Monto de Transacciones Diarias
             </h2>
             <div style={{ width: '100%' }}>
               <ResponsiveContainer width="100%" aspect={2}>
                 <LineChart data={chartData}>
                   <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" vertical={false} />
                   <XAxis dataKey="date" tick={{fill: '#9ca3af', fontSize: 11}} axisLine={false} tickLine={false} />
                   <YAxis tick={{fill: '#9ca3af', fontSize: 11}} axisLine={false} tickLine={false} />
                   <Tooltip
                     cursor={{fill: '#f8fafc'}}
                     contentStyle={{borderRadius: '16px', border: 'none', boxShadow: '0 10px 15px -3px rgba(0,0,0,0.1)'}}
                     formatter={(value) => formatMoneyMXN(value)}
                   />
                   <Line type="monotone" dataKey="amount" name="Monto (MXN)" stroke="#10b981" strokeWidth={2} dot={false} />
                 </LineChart>
               </ResponsiveContainer>
             </div>
          </div>
        </div>

        {/* Listado de Cuentas */}
        <div className="bg-white rounded-3xl shadow-xl overflow-hidden">
          <div className="p-6 md:p-8 border-b border-gray-50">
            <h2 className="text-xl font-bold text-gray-800">Cuentas del Sistema</h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left">
              <thead>
                <tr className="bg-gray-50/50 text-gray-400 text-[10px] uppercase tracking-widest font-black">
                  <th className="px-8 py-4">Cuenta ID</th>
                  <th className="px-8 py-4">CURP Titular</th>
                  <th className="px-8 py-4 text-right">Saldo</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-50">
                {accounts.map((acc) => {
                  const accountId = acc.id ?? acc.accountId ?? accountIdFromCurp(acc.ownerCurp || acc.curp);
                  const bal = acc.balancePesos ?? (acc.balanceInCents ? acc.balanceInCents / 100 : 0);
                  return (
                    <tr key={accountId} className="hover:bg-gray-50/50 transition-colors">
                      <td className="px-8 py-5 font-mono text-xs text-gray-400 italic">{accountId}</td>
                      <td className="px-8 py-5 font-bold text-gray-700">{acc.ownerCurp || acc.curp}</td>
                      <td className="px-8 py-5 text-right font-black text-gray-900">
                        {formatMoneyMXN(bal)} {/* [cite: 154] */}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>

        <div className="bg-white rounded-3xl shadow-xl overflow-hidden">
          <div className="p-6 md:p-8 border-b border-gray-50">
            <h2 className="text-xl font-bold text-gray-800">Historial de Transacciones por Usuario</h2>
            <div className="mt-4 grid gap-3 md:grid-cols-2">
              <div>
                <label className="text-xs font-bold text-gray-400 uppercase ml-1">Buscar usuario</label>
                <div className="relative">
                  <input
                    className="w-full bg-gray-100 border-none rounded-xl p-3 mt-2 pr-10 uppercase focus:ring-2 focus:ring-purple-500 outline-none transition-all"
                    placeholder="CURP o cuenta..."
                    value={userQuery}
                    onChange={(e) => setUserQuery(e.target.value.toUpperCase())}
                  />
                  {userQuery && (
                    <button
                      type="button"
                      aria-label="Limpiar búsqueda"
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600"
                      onClick={() => setUserQuery("")}
                    >
                      x
                    </button>
                  )}
                </div>
              </div>
              <div>
                <label className="text-xs font-bold text-gray-400 uppercase ml-1">Seleccionar usuario</label>
                <select
                  className="w-full bg-gray-100 border-none rounded-xl p-3 mt-2 focus:ring-2 focus:ring-purple-500 outline-none transition-all"
                  value={selectedAccountId}
                  onChange={(e) => setSelectedAccountId(e.target.value)}
                >
                  <option value="">Todos los usuarios</option>
                  {filteredAccounts.map((acc) => {
                    const curp = acc.ownerCurp || acc.curp;
                    const accountId = curp ? accountIdFromCurp(curp) : acc.id;
                    const label = curp ? `${curp}` : acc.id;
                    return (
                      <option key={acc.id} value={accountId}>
                        {label}
                      </option>
                    );
                  })}
                  {filteredAccounts.length === 0 && <option value="" disabled>Sin resultados</option>}
                </select>
              </div>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left">
              <thead>
                <tr className="bg-gray-50/50 text-gray-400 text-[10px] uppercase tracking-widest font-black">
                  <th className="px-8 py-4">Fecha/Hora</th>
                  <th className="px-8 py-4">Tipo</th>
                  <th className="px-8 py-4">Usuario Origen</th>
                  <th className="px-8 py-4">Usuario Destino</th>
                  <th className="px-8 py-4 text-right">Monto</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-50">
                {filteredTransactions.map((t) => {
                  const amount =
                    typeof t.amountPesos === "number"
                      ? t.amountPesos
                      : typeof t.amountInCents === "number"
                        ? t.amountInCents / 100
                        : 0;
                  return (
                    <tr key={t.id || `${t.type}-${t.timestampMillis}-${t.fromAccountId}-${t.toAccountId}`} className="hover:bg-gray-50/50 transition-colors">
                      <td className="px-8 py-5 text-xs text-gray-500">
                        {t.timestampMillis ? new Date(t.timestampMillis).toLocaleString() : "N/A"}
                      </td>
                      <td className="px-8 py-5 font-bold text-gray-700">{formatType(t.type)}</td>
                      <td className="px-8 py-5 font-mono text-xs text-gray-400">{formatAccount(t.fromAccountId || t.fromAccount || t.accountId)}</td>
                      <td className="px-8 py-5 font-mono text-xs text-gray-400">{formatAccount(t.toAccountId || t.toAccount || t.accountId)}</td>
                      <td className="px-8 py-5 text-right font-black text-gray-900">
                        {formatMoneyMXN(amount)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        {filteredTransactions.length === 0 && (
          <div className="p-6 text-center text-gray-400">Sin transacciones.</div>
        )}
      </div>
      </div>
    </div>
  );
}