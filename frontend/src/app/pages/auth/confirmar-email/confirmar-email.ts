import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Auth } from '../../../services/auth';
import { mensagemErro } from '../../../services/mensagem-erro';

// Tela aberta pelo link do e-mail: confirma a conta
// usando o token que vem na URL.
@Component({
  selector: 'app-confirmar-email',
  imports: [RouterLink],
  templateUrl: './confirmar-email.html',
  styleUrl: '../auth.css',
})
export class ConfirmarEmail implements OnInit {
  private auth = inject(Auth);
  private route = inject(ActivatedRoute);

  estado = signal<'confirmando' | 'ok' | 'erro'>('confirmando');
  erro = signal('');

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (!token) {
      this.estado.set('erro');
      this.erro.set('Link de confirmação sem token.');
      return;
    }

    this.auth.confirmarEmail(token).subscribe({
      next: () => this.estado.set('ok'),
      error: (erro) => {
        this.estado.set('erro');
        this.erro.set(mensagemErro(erro));
      },
    });
  }
}
