/*clients.js*/

import axios from "axios";
import { loadAuth } from "../auth/storage";

function makeClient(baseURL) {
  const client = axios.create({
    baseURL,
    timeout: 15000,
    headers: { "Content-Type": "application/json" },
  });

  client.interceptors.request.use((config) => {
    const auth = loadAuth();
    if (auth?.token) {
      config.headers.Authorization = `Bearer ${auth.token}`;
    }
    return config;
  });

  return client;
}

export const authClient = axios.create({
  baseURL: process.env.REACT_APP_AUTH_BASE,
  timeout: 15000,
  headers: { "Content-Type": "application/json" },
});

export const auditClient = makeClient(process.env.REACT_APP_AUDIT_BASE);
export const accountClient = makeClient(process.env.REACT_APP_ACCOUNT_BASE);
export const transactionClient = makeClient(process.env.REACT_APP_TRANSACTION_BASE);

export function getAxiosMsg(err) {
  const data = err?.response?.data;
  if (typeof data === "string" && data.trim()) return data;
  if (data?.message) return data.message;
  if (err?.message) return err.message;
  return "Error de red / servidor";
}
