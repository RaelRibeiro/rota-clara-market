import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import type { Product } from '../catalog/product';
import type { orderItems } from '../cart';
import type { Receipt } from '../order/receipt';

export interface SearchFilters {
  q: string;
  category: string;
  sort: string;
}

@Injectable({ providedIn: 'root' })
export class ShopApi {
  private readonly http = inject(HttpClient);

  products({q, category, sort}: SearchFilters) {
    return this.http.get<Product[]>('/api/products', { params: {q, category, sort} });
  }

  categories() {
    return this.http.get<string[]>('/api/categories');
  }

  receipt(id: string) {
    return this.http.get<Receipt>('/api/orders/' + id);
  }

  place(items: ReturnType<typeof orderItems>, key: string) {
    return this.http.post<Receipt>('/api/orders', {items}, {headers: {'Idempotency-Key': key}});
  }
}
