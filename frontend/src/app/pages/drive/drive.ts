import { Component, inject } from '@angular/core';
import { Auth } from '../../services/auth';

// Página provisória do drive, só para provar login,
// sessão e logout. A listagem de arquivos entra na
// próxima etapa.
@Component({
  selector: 'app-drive',
  templateUrl: './drive.html',
  styleUrl: './drive.css',
})
export class Drive {
  auth = inject(Auth);
}
