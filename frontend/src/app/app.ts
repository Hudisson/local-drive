import { Component, OnInit, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { Auth } from './services/auth';

// Esqueleto do app: topo com navegação, conteúdo da rota
// no meio e rodapé. O topo muda conforme o login: visitante
// vê Entrar e Criar conta; usuário logado vê Meu drive e Sair.
@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit {
  auth = inject(Auth);
  private router = inject(Router);

  menuAberto = false;
  anoAtual = new Date().getFullYear();

  ngOnInit(): void {
    // Recupera a sessão ao abrir ou recarregar a página.
    this.auth.carregarUsuario().subscribe();
  }

  alternarMenu(): void {
    this.menuAberto = !this.menuAberto;
  }

  fecharMenu(): void {
    this.menuAberto = false;
  }

  sair(): void {
    this.fecharMenu();
    this.auth.sair().subscribe({
      next: () => this.router.navigate(['/']),
    });
  }
}
