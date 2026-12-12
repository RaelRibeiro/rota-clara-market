export type Cart = Readonly<Record<string, number>>;

export function restoreCart(raw: unknown): Cart {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return {};
  return Object.fromEntries(Object.entries(raw).filter(([sku, quantity]) =>
    /^[a-z0-9-]{1,40}$/.test(sku) && Number.isInteger(quantity) && quantity >= 1 && quantity <= 10,
  ));
}

export function changeQuantity(cart: Cart, sku: string, delta: number, stock: number): Cart {
  const current = Object.hasOwn(cart, sku) ? cart[sku] : 0;
  const next = current + delta;
  if (delta > 0 && next > Math.min(10, stock)) return cart;
  const updated = { ...cart };
  if (next <= 0) delete updated[sku];
  else updated[sku] = next;
  return updated;
}

export function orderItems(cart: Cart) {
  return Object.keys(cart).sort().map(sku => ({ sku, quantity: cart[sku] }));
}
