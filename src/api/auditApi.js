/*auditApi.js*/

import { auditClient, getAxiosMsg } from "./clients";

export async function getAuditTransactions() {
  try {
    const res = await auditClient.get("/audit/transactions");
    return res.data; // lista Transaction
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}

export async function getAuditStats() {
  try {
    const res = await auditClient.get("/audit/stats");
    return res.data; // [{timeLabel, transactionCount, totalAmountPesos}]
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}
