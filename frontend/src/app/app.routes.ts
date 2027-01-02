import { Routes } from '@angular/router';
import { Home } from './pages/home/home';
import { Sobre } from './pages/sobre/sobre';

// Rotas públicas desta etapa. Login e cadastro entram na
// branch feat/frontend-auth; até lá, qualquer endereço
// desconhecido volta para a home.
export const routes: Routes = [
  { path: '', component: Home },
  { path: 'sobre', component: Sobre },
  { path: '**', redirectTo: '' },
];
