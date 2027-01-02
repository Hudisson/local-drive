import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { Auth } from '../services/auth';

// Guarda de rota: só deixa entrar quem está logado.
// Visitante é mandado para a tela de login.
export const authGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  const router = inject(Router);

  return auth.estaLogado().pipe(
    map((logado) => (logado ? true : router.createUrlTree(['/login']))),
  );
};
