import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Auth } from '../../../services/auth';
import { mensagemErro } from '../../../services/mensagem-erro';

import { CampoSenha } from '../../../components/campo-senha/campo-senha';

// Tela de login: entra com e-mail e senha e vai para o drive.
@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink, CampoSenha],
  templateUrl: './login.html',
  styleUrl: '../auth.css',
})
export class Login {
  private auth = inject(Auth);
  private router = inject(Router);
  private fb = inject(FormBuilder);

  formulario = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  enviando = signal(false);
  erro = signal('');

  entrar(): void {
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.erro.set('');

    const { email, password } = this.formulario.getRawValue();
    this.auth.entrar(email, password).subscribe({
      next: () => this.router.navigate(['/drive']),
      error: (erro) => {
        this.enviando.set(false);
        this.erro.set(mensagemErro(erro));
      },
    });
  }
}
