import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Auth } from '../../../services/auth';
import { mensagemErro } from '../../../services/mensagem-erro';

import { CampoSenha } from '../../../components/campo-senha/campo-senha';

// Tela aberta pelo link do e-mail: define a nova senha
// usando o token que vem na URL.
@Component({
  selector: 'app-redefinir-senha',
  imports: [ReactiveFormsModule, RouterLink,CampoSenha],
  templateUrl: './redefinir-senha.html',
  styleUrl: '../auth.css',
})
export class RedefinirSenha {
  private auth = inject(Auth);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);

  formulario = this.fb.nonNullable.group({
    newPassword: ['', [Validators.required, Validators.minLength(8)]],
  });

  enviando = signal(false);
  erro = signal('');
  sucesso = signal('');

  redefinir(): void {
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    const token = this.route.snapshot.queryParamMap.get('token');
    if (!token) {
      this.erro.set('Link de redefinição sem token.');
      return;
    }

    this.enviando.set(true);
    this.erro.set('');
    this.sucesso.set('');

    this.auth
      .redefinirSenha(token, this.formulario.getRawValue().newPassword)
      .subscribe({
        next: () => {
          this.enviando.set(false);
          this.sucesso.set('Senha redefinida. Entre com a nova senha.');
          this.formulario.reset();
        },
        error: (erro) => {
          this.enviando.set(false);
          this.erro.set(mensagemErro(erro));
        },
      });
  }
}
