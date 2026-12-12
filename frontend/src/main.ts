import { provideHttpClient } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { StoreMenu } from './menu/store-menu';

void bootstrapApplication(StoreMenu, { providers: [provideHttpClient()] });
