/*accountApi.js*/

import { accountClient, getAxiosMsg } from "./clients";

export async function getAccount(accountId) {
  try {
    const res = await accountClient.get(`/accounts/${encodeURIComponent(accountId)}`);
    return res.data;
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}

export async function getAllAccounts() {
  try {
    const res = await accountClient.get("/accounts/all");
    return res.data; // lista
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}
