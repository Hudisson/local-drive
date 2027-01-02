import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withFetch } from '@angular/common/http';
import { provideRouter } from '@angular/router';

import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    // Cliente HTTP do Angular. O CSRF funciona sozinho:
    // ele lê o cookie XSRF-TOKEN e manda o cabeçalho
    // X-XSRF-TOKEN nas requisições de escrita.
    provideHttpClient(withFetch()),
  ],
};
