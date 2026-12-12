import assert from 'node:assert/strict';
import { test } from 'node:test';
import { changeQuantity, orderItems, restoreCart } from '../src/cart.ts';

test('restores only valid integer quantities without inheriting object keys', () => {
  assert.deepEqual(restoreCart({ tent: 2, lantern: '3', bottle: 0, 'bad sku': 2 }), { tent: 2 });
  assert.deepEqual(changeQuantity({}, 'constructor', 1, 2), { constructor: 1 });
});

test('limits an addition by stock and lets a stale item be removed', () => {
  const cart = { tent: 2 };
  assert.equal(changeQuantity(cart, 'tent', 1, 2), cart);
  assert.deepEqual(changeQuantity(cart, 'tent', -1, 0), { tent: 1 });
  assert.deepEqual(changeQuantity({ tent: 1 }, 'tent', -1, 0), {});
});

test('produces a stable checkout body regardless of cart insertion order', () => {
  assert.deepEqual(orderItems({ tent: 2, bottle: 1 }), orderItems({ bottle: 1, tent: 2 }));
});
