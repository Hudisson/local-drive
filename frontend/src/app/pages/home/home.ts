import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

// Página inicial pública: apresenta o Local Drive e leva
// para login e cadastro. Não chama a API.
@Component({
  selector: 'app-home',
  imports: [RouterLink],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {}
