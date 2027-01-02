import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Auth } from '../../../services/auth';
import { mensagemErro } from '../../../services/mensagem-erro';

// Tela de recuperação: pede o e-mail e a API envia o link
// de redefinição, sem revelar se a conta existe.
@Component({
  selector: 'app-esqueci-senha',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './esqueci-senha.html',
  styleUrl: '../auth.css',
})
export class EsqueciSenha {
  private auth = inject(Auth);
  private fb = inject(FormBuilder);

  formulario = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
  });

  enviando = signal(false);
  erro = signal('');
  sucesso = signal('');

  enviar(): void {
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.erro.set('');
    this.sucesso.set('');

    this.auth.esqueciSenha(this.formulario.getRawValue().email).subscribe({
      next: () => {
        this.enviando.set(false);
        this.sucesso.set(
          'Se houver uma conta com esse e-mail, enviamos um link ' +
          'para redefinir a senha.');
      },
      error: (erro) => {
        this.enviando.set(false);
        this.erro.set(mensagemErro(erro));
      },
    });
  }
}
