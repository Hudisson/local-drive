import { Component, forwardRef, signal } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';

// Campo de senha com botão de mostrar e ocultar, o olho
// que abre e fecha. Para o formulário, ele funciona como
// um input comum: basta usar formControlName nele.
@Component({
  selector: 'app-campo-senha',
  templateUrl: './campo-senha.html',
  styleUrl: './campo-senha.css',
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => CampoSenha),
      multi: true,
    },
  ],
})
export class CampoSenha implements ControlValueAccessor {
  mostrar = signal(false);
  valor = '';
  desabilitado = false;

  private aoMudar: (valor: string) => void = () => {};
  private aoTocar: () => void = () => {};

  alternar(): void {
    this.mostrar.update((atual) => !atual);
  }

  digitar(evento: Event): void {
    this.valor = (evento.target as HTMLInputElement).value;
    this.aoMudar(this.valor);
  }

  writeValue(valor: string): void {
    this.valor = valor ?? '';
  }

  registerOnChange(fn: (valor: string) => void): void {
    this.aoMudar = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.aoTocar = fn;
  }

  setDisabledState(desabilitado: boolean): void {
    this.desabilitado = desabilitado;
  }

  tocar(): void {
    this.aoTocar();
  }
}
