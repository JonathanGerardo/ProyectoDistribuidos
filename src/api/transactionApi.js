/*transactionApi.js*/

import { transactionClient, getAxiosMsg } from "./clients";

export async function deposit(accountId, amountPesos) {
  try {
    const res = await transactionClient.post("/transactions/deposit", {
      accountId,
      amountPesos: Number(amountPesos),
    });
    return res.data;
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}

export async function withdraw(accountId, amountPesos) {
  try {
    const res = await transactionClient.post("/transactions/withdraw", {
      accountId,
      amountPesos: Number(amountPesos),
    });
    return res.data;
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}

export async function transfer(fromAccountId, toAccountId, amountPesos) {
  try {
    const res = await transactionClient.post("/transactions/transfer", {
      fromAccountId,
      toAccountId,
      amountPesos: Number(amountPesos),
    });
    return res.data;
  } catch (err) {
    throw new Error(getAxiosMsg(err));
  }
}
