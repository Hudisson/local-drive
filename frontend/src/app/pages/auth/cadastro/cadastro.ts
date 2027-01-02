import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Auth } from '../../../services/auth';
import { mensagemErro } from '../../../services/mensagem-erro';

import { CampoSenha } from '../../../components/campo-senha/campo-senha';

// Tela de cadastro: cria a conta e avisa para confirmar
// o e-mail. A API responde de forma genérica, sem revelar
// se o e-mail já existe.
@Component({
  selector: 'app-cadastro',
  imports: [ReactiveFormsModule, RouterLink, CampoSenha],
  templateUrl: './cadastro.html',
  styleUrl: '../auth.css',
})
export class Cadastro {
  private auth = inject(Auth);
  private fb = inject(FormBuilder);

  formulario = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  enviando = signal(false);
  erro = signal('');
  sucesso = signal('');

  cadastrar(): void {
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.erro.set('');
    this.sucesso.set('');

    const { name, email, password } = this.formulario.getRawValue();
    this.auth.cadastrar(name, email, password).subscribe({
      next: () => {
        this.enviando.set(false);
        this.sucesso.set(
          'Conta criada. Enviamos um e-mail de confirmação; ' +
          'abra a mensagem e clique no link para ativar o acesso.');
        this.formulario.reset();
      },
      error: (erro) => {
        this.enviando.set(false);
        this.erro.set(mensagemErro(erro));
      },
    });
  }
}
