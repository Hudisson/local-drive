import { Routes } from '@angular/router';
import { authGuard } from './guards/auth-guard';
import { Cadastro } from './pages/auth/cadastro/cadastro';
import { ConfirmarEmail } from './pages/auth/confirmar-email/confirmar-email';
import { EsqueciSenha } from './pages/auth/esqueci-senha/esqueci-senha';
import { Login } from './pages/auth/login/login';
import { RedefinirSenha } from './pages/auth/redefinir-senha/redefinir-senha';
import { Drive } from './pages/drive/drive';
import { Home } from './pages/home/home';
import { Sobre } from './pages/sobre/sobre';

// Rotas do app. As de confirmação e redefinição usam os
// endereços que a API coloca nos e-mails.
export const routes: Routes = [
  { path: '', component: Home },
  { path: 'sobre', component: Sobre },
  { path: 'login', component: Login },
  { path: 'cadastro', component: Cadastro },
  { path: 'confirm-email', component: ConfirmarEmail },
  { path: 'esqueci-senha', component: EsqueciSenha },
  { path: 'reset-password', component: RedefinirSenha },
  { path: 'drive', component: Drive, canActivate: [authGuard] },
  { path: '**', redirectTo: '' },
];
