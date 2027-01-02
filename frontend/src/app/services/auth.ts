import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, map, of, switchMap, tap } from 'rxjs';

// Usuário logado, no formato que a API devolve.
export interface Usuario {
  id: number;
  name: string;
  email: string;
  role: string;
  status: string;
  quotaBytes: number;
  usedBytes: number;
}

// Serviço de autenticação: conversa com /api/auth e guarda
// quem está logado num signal, para o cabeçalho e as
// páginas reagirem sozinhos quando isso muda.
@Injectable({ providedIn: 'root' })
export class Auth {
  private http = inject(HttpClient);

  usuario = signal<Usuario | null>(null);

  // Busca o token CSRF e garante o cookie no navegador.
  // Precisa rodar antes de qualquer POST, PATCH ou DELETE.
  private csrf(): Observable<unknown> {
    return this.http.get('/api/auth/csrf');
  }

  cadastrar(name: string, email: string, password: string): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() => this.http.post('/api/auth/register', { name, email, password })),
    );
  }

  confirmarEmail(token: string): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() => this.http.post('/api/auth/confirm-email', { token })),
    );
  }

  reenviarConfirmacao(email: string): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() => this.http.post('/api/auth/resend-confirmation', { email })),
    );
  }

  entrar(email: string, password: string): Observable<Usuario> {
    return this.csrf().pipe(
      switchMap(() => this.http.post<Usuario>('/api/auth/login', { email, password })),
      tap((usuario) => this.usuario.set(usuario)),
    );
  }

  sair(): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() => this.http.post('/api/auth/logout', {})),
      tap(() => this.usuario.set(null)),
    );
  }

  esqueciSenha(email: string): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() => this.http.post('/api/auth/forgot-password', { email })),
    );
  }

  redefinirSenha(token: string, newPassword: string): Observable<unknown> {
    return this.csrf().pipe(
      switchMap(() =>
        this.http.post('/api/auth/reset-password', { token, newPassword })),
    );
  }

  // Pergunta à API quem está logado. Se não houver sessão,
  // devolve null em vez de erro, para a guarda de rota e o
  // cabeçalho tratarem como visitante.
  carregarUsuario(): Observable<Usuario | null> {
    return this.http.get<Usuario>('/api/auth/me').pipe(
      tap((usuario) => this.usuario.set(usuario)),
      catchError(() => {
        this.usuario.set(null);
        return of(null);
      }),
    );
  }

  estaLogado(): Observable<boolean> {
    if (this.usuario()) {
      return of(true);
    }
    return this.carregarUsuario().pipe(map((usuario) => usuario !== null));
  }
}
