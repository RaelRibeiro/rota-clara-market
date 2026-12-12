export type CheckoutAttempt = { signature: string; key: string };

export function read(key: string): unknown {
  try { return JSON.parse(localStorage.getItem(key) ?? 'null'); }
  catch { return null; }
}

export function write(key: string, value: unknown) {
  try { localStorage.setItem(key, JSON.stringify(value)); }
  catch { return; }
}

export function restoreAttempt(): CheckoutAttempt | null {
  const item = read('rota-attempt') as CheckoutAttempt | null;
  return item && typeof item.signature === 'string' && typeof item.key === 'string' ? item : null;
}

export function restoreLastOrder() {
  const id = read('rota-last');
  return typeof id === 'string' && /^[a-f0-9-]{36}$/i.test(id) ? id : null;
}
