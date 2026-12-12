import { HttpClient, HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import {
  afterNextRender, Component, computed, ElementRef, inject, signal, viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { bootstrapApplication } from '@angular/platform-browser';
import { catchError, firstValueFrom, of, Subject, switchMap, tap } from 'rxjs';
import { Cart, changeQuantity, orderItems, restoreCart } from './cart';

interface Product {
  sku: string;
  name: string;
  category: string;
  description: string;
  image: string;
  priceCents: number;
  stock: number;
}

interface Receipt {
  id: string;
  createdAt: string;
  items: { sku: string; name: string; priceCents: number; quantity: number }[];
  totalCents: number;
}

type Attempt = { signature: string; key: string };
const money = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

function read(key: string): unknown {
  try { return JSON.parse(localStorage.getItem(key) ?? 'null'); }
  catch { return null; }
}

function write(key: string, value: unknown) {
  try { localStorage.setItem(key, JSON.stringify(value)); }
  catch { /* The shop still works when storage is unavailable. */ }
}

@Component({
  selector: 'rota-store',
  templateUrl: './store.html',
})
class Store {
  private readonly http = inject(HttpClient);
  private readonly searches = new Subject<{ q: string; category: string; sort: string }>();
  private readonly productsBySku = signal(new Map<string, Product>());
  private readonly drawer = viewChild<ElementRef<HTMLDialogElement>>('drawer');
  private readonly attempt = signal<Attempt | null>(this.restoreAttempt());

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
  readonly lastOrder = signal<string | null>(this.restoreLastOrder());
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
      switchMap(({q, category, sort}) => this.http.get<Product[]>('/api/products', {params: {q, category, sort}}).pipe(
        catchError(() => { this.catalogError.set(true); return of([] as Product[]); }),
      )),
      takeUntilDestroyed(),
    ).subscribe(products => {
      this.products.set(products);
      this.remember(products);
      this.loading.set(false);
    });
    this.http.get<string[]>('/api/categories').pipe(catchError(() => of([]))).subscribe(values => this.categories.set(values));
    this.search();
    afterNextRender(() => {
      const src = '/assets/moments/storefront.js';
      void import(/* @vite-ignore */ src).catch(() => {});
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
    this.notice.set(`${product.name} · ${this.quantity(product.sku)} no carrinho`);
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
      this.receipt.set(await firstValueFrom(this.http.get<Receipt>(`/api/orders/${id}`)));
    } catch {
      this.cartError.set('Não foi possível consultar o pedido.');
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
        this.http.post<Receipt>('/api/orders', {items}, {headers: {'Idempotency-Key': attempt.key}}),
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
      this.cartError.set(typeof detail === 'string' ? detail : 'Não foi possível concluir o pedido. Tente de novo.');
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

  private setAttempt(attempt: Attempt | null) {
    this.attempt.set(attempt);
    write('rota-attempt', attempt);
  }

  private restoreAttempt(): Attempt | null {
    const item = read('rota-attempt') as Attempt | null;
    return item && typeof item.signature === 'string' && typeof item.key === 'string' ? item : null;
  }

  private restoreLastOrder() {
    const id = read('rota-last');
    return typeof id === 'string' && /^[a-f0-9-]{36}$/i.test(id) ? id : null;
  }
}

void bootstrapApplication(Store, { providers: [provideHttpClient()] });
