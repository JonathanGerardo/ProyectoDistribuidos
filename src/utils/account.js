/*account.js*/

export function accountIdFromCurp(curp) {
  const clean = (curp || "").trim().toUpperCase();
  return `ACC-${clean}`;
}
