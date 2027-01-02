import { Component } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';

// Esqueleto do app: topo com navegação, conteúdo da rota
// no meio e rodapé. Nas telas pequenas, a navegação fica
// atrás do botão hambúrguer, em menu dropdown.
@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  // Controla o menu dropdown das telas pequenas.
  menuAberto = false;

  // Ano atual para o rodapé, sem precisar atualizar na mão.
  anoAtual = new Date().getFullYear();

  alternarMenu(): void {
    this.menuAberto = !this.menuAberto;
  }

  fecharMenu(): void {
    this.menuAberto = false;
  }
}
