/*authApi.js*/

import { authClient, getAxiosMsg } from "./clients";

export async function login(curp, password) {
  try {
    const res = await authClient.post("/login", { curp, password });
    return res.data; // { jwt: "..." }
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}

export async function register(curp, nombre, password) {
  try {
    const res = await authClient.post("/register", { curp, nombre, password });
    return res.data; // { jwt: "..." }
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}
