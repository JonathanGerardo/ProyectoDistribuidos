/*money.js*/

export function formatMoneyMXN(value) {
  const num = Number(value ?? 0);
  return new Intl.NumberFormat("es-MX", {
    style: "currency",
    currency: "MXN",
    maximumFractionDigits: 2,
  }).format(num);
}
