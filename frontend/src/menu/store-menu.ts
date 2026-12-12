import { HttpErrorResponse } from '@angular/common/http';
import { afterNextRender, Component, computed, ElementRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, firstValueFrom, of, Subject, switchMap, tap } from 'rxjs';
import { type Cart, changeQuantity, orderItems, restoreCart } from '../cart';
import type { Product } from '../catalog/product';
import { ShopApi, type SearchFilters } from '../integration/shop-api';
import type { Receipt } from '../order/receipt';
import { type CheckoutAttempt, read, restoreAttempt, restoreLastOrder, write } from './browser-state';

const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'BRL', currencyDisplay: 'narrowSymbol' });

@Component({
  selector: 'rota-store',
  templateUrl: './store.html',
})
export class StoreMenu {
  private readonly api = inject(ShopApi);
  private readonly searches = new Subject<SearchFilters>();
  private readonly productsBySku = signal(new Map<string, Product>());
  private readonly drawer = viewChild<ElementRef<HTMLDialogElement>>('drawer');
  private readonly attempt = signal<CheckoutAttempt | null>(restoreAttempt());

  readonly cart = signal<Cart>(restoreCart(read('rota-cart')));
  readonly products = signal<Product[]>([]);
  readonly categories = signal<string[]>([]);
  readonly category = signal('');
  readonly query = signal('');
  readonly sort = signal('featured');
  readonly loading = signal(true);
  readonly catalogError = signal(false);
  readonly cartError = signal('');
  readonly placing = signal(false);
  readonly receipt = signal<Receipt | null>(null);
  readonly notice = signal('');
  readonly lastOrder = signal<string | null>(restoreLastOrder());
  readonly count = computed(() => Object.values(this.cart()).reduce((sum, qty) => sum + qty, 0));
  readonly cartRows = computed(() => Object.entries(this.cart()).map(([sku, quantity]) => ({
    sku, quantity, product: this.productsBySku().get(sku),
  })));
  readonly cartTotal = computed(() => this.cartRows().reduce(
    (sum, item) => sum + (item.product?.priceCents ?? 0) * item.quantity, 0,
  ));

  constructor() {
    this.searches.pipe(
      tap(() => { this.loading.set(true); this.catalogError.set(false); }),
      switchMap(filters => this.api.products(filters).pipe(
        catchError(() => { this.catalogError.set(true); return of([] as Product[]); }),
      )),
      takeUntilDestroyed(),
    ).subscribe(products => {
      this.products.set(products);
      this.remember(products);
      this.loading.set(false);
    });
    this.api.categories().pipe(catchError(() => of([]))).subscribe(values => this.categories.set(values));
    this.search();
    afterNextRender(() => {
      const src = '/assets/moments/storefront.js';
      void import(src).catch(() => {});
    });
  }

  format(cents: number) { return money.format(cents / 100); }
  quantity(sku: string) { return Object.hasOwn(this.cart(), sku) ? this.cart()[sku] : 0; }

  search() {
    this.searches.next({q: this.query().trim(), category: this.category(), sort: this.sort()});
  }

  chooseCategory(category: string) {
    this.category.set(category);
    this.search();
  }

  add(product: Product) {
    this.change(product.sku, 1);
    this.notice.set(`${product.name} · ${this.quantity(product.sku)} in your cart`);
  }

  change(sku: string, delta: number) {
    const initial = this.cart();
    const updated = changeQuantity(initial, sku, delta, this.productsBySku().get(sku)?.stock ?? 0);
    if (initial === updated) return;
    this.cart.set(updated);
    this.setAttempt(null);
    this.cartError.set('');
    write('rota-cart', updated);
  }

  openCart() {
    this.receipt.set(null);
    const dialog = this.drawer()?.nativeElement;
    if (dialog && !dialog.open) dialog.showModal();
  }

  closeCart() {
    if (!this.placing()) this.drawer()?.nativeElement.close();
  }

  keepOpenWhilePlacing(event: Event) {
    if (this.placing()) event.preventDefault();
  }

  async openReceipt() {
    const id = this.lastOrder();
    if (!id) return;
    this.openCart();
    this.placing.set(true);
    this.cartError.set('');
    try {
      this.receipt.set(await firstValueFrom(this.api.receipt(id)));
    } catch {
      this.cartError.set('Could not find your order.');
    } finally {
      this.placing.set(false);
    }
  }

  async checkout() {
    if (this.placing() || !this.count()) return;
    const items = orderItems(this.cart());
    const signature = JSON.stringify(items);
    const existing = this.attempt();
    const attempt = existing?.signature === signature ? existing : {signature, key: crypto.randomUUID()};
    this.setAttempt(attempt);
    this.placing.set(true);
    this.cartError.set('');
    try {
      const receipt = await firstValueFrom(
        this.api.place(items, attempt.key),
      );
      this.receipt.set(receipt);
      this.lastOrder.set(receipt.id);
      this.cart.set({});
      this.setAttempt(null);
      write('rota-last', receipt.id);
      write('rota-cart', {});
      this.search();
    } catch (error) {
      const detail = error instanceof HttpErrorResponse && error.status < 500 ? error.error?.detail : null;
      this.cartError.set(typeof detail === 'string' ? detail : 'Could not place the order. Please try again.');
      if (error instanceof HttpErrorResponse && error.status === 409) this.search();
    } finally {
      this.placing.set(false);
    }
  }

  private remember(products: Product[]) {
    this.productsBySku.update(current => {
      const updated = new Map(current);
      for (const product of products) updated.set(product.sku, product);
      return updated;
    });
  }

  private setAttempt(attempt: CheckoutAttempt | null) {
    this.attempt.set(attempt);
    write('rota-attempt', attempt);
  }
}
