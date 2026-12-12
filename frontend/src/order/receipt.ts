export interface Receipt {
  id: string;
  createdAt: string;
  items: { sku: string; name: string; priceCents: number; quantity: number }[];
  totalCents: number;
}
