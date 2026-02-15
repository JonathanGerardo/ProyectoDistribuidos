import React, { useEffect, useMemo, useState, useCallback } from "react";
import { useAuth } from "../auth/AuthContext";
import { accountIdFromCurp } from "../utils/account";
import { formatMoneyMXN } from "../utils/money";
import { getAccount } from "../api/accountApi";
import { deposit, withdraw, transfer } from "../api/transactionApi";
import { getAuditTransactions } from "../api/auditApi";
import Modal from "../components/Modal";

export default function Dashboard() {
  const { auth } = useAuth();
  const curp = auth?.curp || "";
  const myAccountId = useMemo(() => accountIdFromCurp(curp), [curp]);

  // Estados de datos
  const [balance, setBalance] = useState(null);
  const [log, setLog] = useState([]);
  const [msg, setMsg] = useState(null);
  const [loading, setLoading] = useState({ bal: false, log: false, action: false });

  // Estados de UI (Modales y Formulario)
  const [activeModal, setActiveModal] = useState(null);
  const [formData, setFormData] = useState({ amount: "", toCurp: "" });

  const refreshBalance = useCallback(async () => {
    setMsg(null);
    setLoading(prev => ({ ...prev, bal: true }));
    try {
      const acc = await getAccount(myAccountId);
      const b = acc?.balancePesos ??
        (typeof acc?.balanceInCents === "number" ? acc.balanceInCents / 100 : null);
      setBalance(b);
    } catch (e) {
      setMsg(e.message);
    } finally {
      setLoading(prev => ({ ...prev, bal: false }));
    }
  }, [myAccountId]);

  const refreshLog = useCallback(async () => {
    setLoading(prev => ({ ...prev, log: true }));
    try {
      const all = await getAuditTransactions();
      const mine = (all || []).filter(t =>
        t?.fromAccountId === myAccountId || t?.toAccountId === myAccountId
      );
      mine.sort((a, b) => (b?.timestampMillis || 0) - (a?.timestampMillis || 0));
      setLog(mine);
    } catch (e) {
      setMsg(e.message);
    } finally {
      setLoading(prev => ({ ...prev, log: false }));
    }
  }, [myAccountId]);

  useEffect(() => {
    refreshBalance();
    refreshLog();
  }, [refreshBalance, refreshLog]);

  // --- Lógica de Transacciones ---

  const handleAction = async (type) => {
    setMsg(null);
    setLoading(prev => ({ ...prev, action: true }));
    try {
      if (type === 'deposit') await deposit(myAccountId, formData.amount);
      if (type === 'withdraw') await withdraw(myAccountId, formData.amount);
      if (type === 'transfer') {
        const toId = accountIdFromCurp(formData.toCurp);
        await transfer(myAccountId, toId, formData.amount);
      }

      setMsg("Operación enviada con éxito.");
      setActiveModal(null);
      setFormData({ amount: "", toCurp: "" });
      setTimeout(() => { refreshBalance(); refreshLog(); }, 1200);
    } catch (err) {
      setMsg(err.message);
    } finally {
      setLoading(prev => ({ ...prev, action: false }));
    }
  };

  const inputStyle = "w-full bg-gray-100 border-none rounded-xl p-4 mt-2 focus:ring-2 focus:ring-purple-500 outline-none transition-all";
  const btnStyle = "w-full bg-[#0a0a1a] text-white font-bold py-4 rounded-xl mt-6 hover:bg-black transition-all disabled:opacity-50";

  return (
    <div className="min-h-screen bg-slate-50 p-6 md:p-12">
      <div className="max-w-5xl mx-auto space-y-8">

        {/* Alerta de Mensajes */}
        {msg && (
          <div className="bg-blue-50 border border-blue-100 text-blue-600 p-4 rounded-2xl flex justify-between animate-in slide-in-from-top duration-300">
            <span>{msg}</span>
            <button onClick={() => setMsg(null)}>✕</button>
          </div>
        )}

        {/* Resumen de Cuenta */}
        <div className="grid md:grid-cols-3 gap-6">
          <div className="md:col-span-2 bg-white rounded-3xl shadow-xl p-8 relative overflow-hidden">
            <div className="absolute top-0 right-0 -mt-4 -mr-4 bg-purple-100 w-32 h-32 rounded-full blur-3xl opacity-50"></div>
            <p className="text-sm font-bold text-gray-400 uppercase tracking-widest mb-1">Saldo Disponible</p>
            <h2 className="text-5xl font-black text-gray-900 mb-4">
              {balance == null ? "—" : formatMoneyMXN(balance)}
            </h2>
            <div className="flex gap-4 text-xs font-mono text-gray-400">
              <span>ID: {myAccountId}</span>
              <span>CURP: {curp}</span>
            </div>
          </div>

          <button
            onClick={refreshBalance}
            className="bg-white rounded-3xl shadow-lg p-6 flex flex-col items-center justify-center border-2 border-transparent hover:border-purple-500 transition-all group"
          >
            <div className="bg-purple-50 p-3 rounded-2xl mb-2 group-hover:rotate-180 transition-transform duration-500">
              <svg className="w-6 h-6 text-purple-600" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15" /></svg>
            </div>
            <span className="font-bold text-gray-700">Actualizar</span>
          </button>
        </div>

        {/* Acciones Rápidas */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <ActionButton label="Depositar" color="bg-purple-600" onClick={() => setActiveModal('deposit')} icon="M12 4v16m8-8H4" />
          <ActionButton label="Retirar" color="bg-gray-800" onClick={() => setActiveModal('withdraw')} icon="M20 12H4" />
          <ActionButton label="Transferir" color="bg-[#0a0a1a]" onClick={() => setActiveModal('transfer')} icon="M8 7h12m0 0l-4-4m4 4l-4 4m0 6H4m0 0l4 4m-4-4l4-4" />
        </div>

        {/* Reemplazo para la sección de Bitácora en Dashboard.jsx */}
        <div className="bg-white rounded-3xl shadow-xl overflow-hidden">
          <div className="p-8 flex justify-between items-center border-b border-gray-50">
            <h3 className="text-xl font-bold text-gray-800">Historial de Transacciones</h3>
            <button onClick={refreshLog} className="text-purple-600 font-bold text-sm hover:underline">
              {/* CAMBIO: Usamos loading.log en lugar de loadingLog */}
              {loading.log ? "Cargando..." : "Ver todo"}
            </button>
          </div>

          <div className="p-4 space-y-4">
            {log.map((t) => (
              <div key={t.id} className="flex items-center justify-between p-4 hover:bg-gray-50 rounded-2xl transition-colors border border-gray-50">
                <div className="flex items-center gap-4">
                  {/* Icono dinámico según tipo */}
                  <div className={`p-3 rounded-full ${t.type === 'DEPOSIT' || (t.type === 'TRANSFER' && t.toAccountId === myAccountId) ? 'bg-green-100 text-green-600' : 'bg-red-100 text-red-600'}`}>
                    <svg className="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                      {t.type === 'DEPOSIT' || (t.type === 'TRANSFER' && t.toAccountId === myAccountId) ? (
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M19 14l-7 7m0 0l-7-7m7 7V3" />
                      ) : (
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M5 10l7-7m0 0l7 7m-7-7v18" />
                      )}
                    </svg>
                  </div>
                  <div>
                    <p className="font-bold text-gray-800">
                      {t.type === 'DEPOSIT' ? 'Depósito desde cuenta' : t.type === 'TRANSFER' ? (t.toAccountId === myAccountId ? `Transferencia de ${t.fromAccountId || t.toAccountId}` : `Transferencia a ${t.toAccountId}`) : 'Retiro de efectivo'}
                    </p>
                    <p className="text-xs text-gray-400">
                      {t.timestampMillis ? new Date(t.timestampMillis).toLocaleString() : "—"}
                    </p>
                  </div>
                </div>
                <div className="text-right">
                  <p className={`font-black ${t.type === 'DEPOSIT' || (t.type === 'TRANSFER' && t.toAccountId === myAccountId) ? 'text-green-500' : 'text-red-500'}`}>
                    {t.type === 'DEPOSIT' || (t.type === 'TRANSFER' && t.toAccountId === myAccountId) ? '+' : '-'}{formatMoneyMXN((t.amountInCents || 0) / 100)}
                  </p>
                  <span className="text-[10px] bg-gray-100 px-2 py-1 rounded-md text-gray-500 font-bold uppercase">
                    Completada
                  </span>
                </div>
              </div>
            ))}

            {log.length === 0 && (
              <p className="text-center py-10 text-gray-400">Sin transacciones recientes.</p>
            )}
          </div>
        </div>
      </div>

      {/* --- MODALES --- */}
      <Modal isOpen={!!activeModal} onClose={() => setActiveModal(null)} title={activeModal === 'deposit' ? 'Depositar fondos' : activeModal === 'withdraw' ? 'Retirar fondos' : 'Transferir a tercero'}>
        <form onSubmit={(e) => { e.preventDefault(); handleAction(activeModal); }}>
          {activeModal === 'transfer' && (
            <div className="mb-4">
              <label className="text-xs font-bold text-gray-400 uppercase ml-1">CURP Destino</label>
              <input className={inputStyle} placeholder="ABCD123456..." value={formData.toCurp} onChange={e => setFormData({ ...formData, toCurp: e.target.value.toUpperCase() })} />
            </div>
          )}
          <label className="text-xs font-bold text-gray-400 uppercase ml-1">Monto (Pesos)</label>
          <input type="number" className={inputStyle} placeholder="0.00" value={formData.amount} onChange={(e) => { const next = e.target.value; if (next.includes("-")) return; setFormData({ ...formData, amount: next }); }} />
          <button disabled={loading.action} className={btnStyle}>
            {loading.action ? "Procesando..." : "Confirmar Operación"}
          </button>
        </form>
      </Modal>
    </div>
  );
}

function ActionButton({ label, color, onClick, icon }) {
  return (
    <button onClick={onClick} className={`${color} p-6 rounded-3xl shadow-lg flex flex-col items-center justify-center gap-3 text-white hover:scale-[1.02] transition-all group h-40`}>
      <div className="bg-white/20 p-3 rounded-2xl group-hover:bg-white/30 transition-colors">
        <svg className="w-8 h-8" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d={icon} /></svg>
      </div>
      <span className="font-bold tracking-tight text-lg">{label}</span>
    </button>
  );
}
