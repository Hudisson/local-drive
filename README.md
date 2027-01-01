# Local Drive

> **Seu drive, na sua casa.**

O **Local Drive** é um sistema web multiusuário de armazenamento de arquivos, inspirado em serviços como Google Drive e Microsoft OneDrive, pensado inicialmente para rodar em uma rede local. Cada usuário tem sua própria área de arquivos, com pastas, upload, download, lixeira e quota de espaço, sem depender de um serviço externo de nuvem.

> [!WARNING]
> **Este projeto está em desenvolvimento ativo.** Ele ainda não está pronto para uso em produção e sua API pode mudar enquanto o desenvolvimento avança. O backend já possui autenticação, gerenciamento de pastas e arquivos, upload, download, quota, exclusão definitiva, link público de compartilhamento e upload e download de pastas em ZIP funcionando. Painel administrativo e o frontend Angular ainda estão em construção.

## Objetivo do projeto

O Local Drive nasceu como um projeto prático de estudo e portfólio, com foco em construir um sistema real de ponta a ponta: autenticação segura, banco de dados relacional, sessões, envio de e-mails, armazenamento físico de arquivos, regras de negócio, controle de quota e testes automatizados.

Os principais objetivos são:

- Oferecer um drive pessoal para uso em rede doméstica ou em uma pequena rede local.
- Separar os arquivos de cada usuário, com autenticação e autorização em todas as operações.
- Guardar os metadados no MySQL e o conteúdo físico dos arquivos fora do banco, com nomes opacos no disco.
- Controlar o espaço usado por cada usuário por meio de quota.
- Permitir compartilhar arquivos por link público somente de leitura, revogável a qualquer momento.
- Servir como base de aprendizado em Java, Spring Boot, Angular, MySQL, Redis e Docker.

## Estado atual do desenvolvimento

### Já implementado e testado

- Base do backend em Java 21 com Spring Boot.
- MySQL 8 como banco de dados principal.
- Redis para sessões de login.
- Mailpit para capturar e-mails em ambiente de desenvolvimento.
- Migrations versionadas com Flyway.
- Cadastro de usuário com confirmação de e-mail.
- Login e logout com sessão por cookie `HttpOnly`.
- Proteção CSRF para requisições que alteram dados.
- Recuperação de senha por token enviado por e-mail.
- Alteração de senha com o usuário logado.
- Respostas genéricas em cadastro e recuperação de senha, sem revelar se um e-mail já existe.
- Modelo de dados de arquivos e pastas na tabela `drive_items`.
- Criação de pastas e subpastas.
- Listagem da raiz e do conteúdo de uma pasta.
- Busca de itens pelo nome.
- Renomeação e movimentação de itens.
- Proteção contra mover uma pasta para dentro dela mesma ou de uma descendente.
- Proteção contra dois itens ativos com o mesmo nome na mesma pasta.
- Lixeira com exclusão lógica e restauração, incluindo os filhos excluídos junto com uma pasta.
- Restauração com sufixo `(restaurado)` quando o nome já está ocupado no destino.
- Upload de arquivos com gravação do conteúdo físico no disco, em fluxo, sem carregar o arquivo inteiro na memória.
- Nome repetido no upload ganha sufixo automático, por exemplo `relatorio (1).pdf`.
- Download de arquivos em fluxo, com o nome original no cabeçalho da resposta.
- Checksum SHA-256 calculado durante a gravação do arquivo.
- Controle de quota por usuário, com reserva de espaço antes do upload e proteção contra uploads simultâneos estourarem o limite.
- Consulta de uso da quota: total, espaço usado e espaço livre.
- Exclusão definitiva de itens da lixeira, apagando o conteúdo físico e liberando a quota.
- Compartilhamento de arquivos por link público somente de leitura, acessível sem login.
- No máximo um link ativo por arquivo, garantido por índice único no banco.
- Token aleatório de 32 bytes, com somente o hash SHA-256 gravado no banco e a URL completa exibida uma única vez, na criação.
- Geração de novo link revogando o anterior e revogação imediata do acesso.
- Contagem de downloads e registro do último acesso por link.
- Link suspenso enquanto o arquivo está na lixeira, voltando a funcionar ao restaurar.
- Download de pasta inteira compactada em ZIP, em fluxo, preservando a estrutura de subpastas e deixando itens da lixeira fora.
- Upload de pasta em ZIP com descompactação segura e recriação da estrutura de pastas e arquivos.
- Proteção contra Zip Slip e zip bomb, com limites de quantidade de itens, profundidade, tamanho por arquivo, tamanho total e taxa de compressão.
- Pastas existentes reaproveitadas no upload em ZIP e sufixo automático em arquivos com nome repetido.
- Testes automatizados das regras principais de autenticação, pastas, armazenamento, quota, upload, download, exclusão definitiva, link público e pastas em ZIP.
- Validação manual da API pelo Insomnia e do link público em aba anônima do navegador.

### Em desenvolvimento

- Frontend em Angular 21.
- Conteinerização completa da aplicação.

### Planejado para etapas futuras

- Upload de pastas e download de pasta em ZIP.
- Solicitação de aumento de quota.
- Painel administrativo.
- Bloqueio e desbloqueio de usuários com justificativa e auditoria.
- Exclusão da própria conta com retenção temporária.
- Rotinas automáticas de limpeza.
- Pré-visualização de arquivos.
- Upload em partes com retomada.
- Backup e restauração.
- Preparação opcional para uso fora da rede local, com HTTPS, domínio e SMTP real.

## Tecnologias

| Área | Tecnologia |
|---|---|
| Backend | Java 21 e Spring Boot 4.2.1 |
| API | Spring Web MVC |
| Persistência | Spring Data JPA e Hibernate |
| Banco de dados | MySQL 8 |
| Migrations | Flyway |
| Segurança | Spring Security, sessão por cookie e CSRF |
| Sessões | Spring Session com Redis |
| Cache e sessões | Redis 7 |
| E-mails em desenvolvimento | Mailpit |
| Frontend planejado | Angular 21 |
| Build | Maven Wrapper |
| Testes | JUnit 5 e Mockito |
| Containers | Docker e Docker Compose |

## Arquitetura

Neste momento do desenvolvimento, a API roda diretamente na máquina do desenvolvedor. O Redis roda em um container próprio do projeto, enquanto MySQL e Mailpit podem ser reaproveitados de containers já existentes na máquina.

```text
Cliente HTTP ou Insomnia
          |
          v
API Spring Boot local
          |
          +----> MySQL 8       usuários, tokens, pastas e metadados
          +----> Redis         sessões de login
          +----> Mailpit       e-mails de confirmação e recuperação
          +----> Disco local   conteúdo físico dos arquivos
```

Na etapa final, a intenção é conteinerizar também a API e o frontend, para que cada parte do sistema rode em seu próprio container e possa ser iniciada com Docker Compose.

### Organização do backend

O backend segue uma organização em camadas:

```text
backend/src/main/java/com/hudisson/localdrive/
├── config/       configurações da aplicação e da segurança
├── controller/   endpoints HTTP
├── dto/          objetos de entrada e saída da API
├── entity/       entidades JPA e enums
├── exception/    exceções e tratamento global de erros
├── mail/         envio de e-mails da conta
├── repository/   consultas ao banco com Spring Data JPA
├── security/     integração do usuário com o Spring Security
├── service/      regras de negócio
└── storage/      conteúdo físico dos arquivos no disco
```

A ideia é manter cada responsabilidade em seu lugar:

- O **controller** recebe a requisição HTTP, identifica o usuário logado e devolve a resposta.
- O **service** concentra as regras de negócio.
- O **repository** conversa com o banco de dados.
- A **entity** representa os dados persistidos.
- O **DTO** define exatamente o que entra e o que sai pela API, sem expor detalhes internos.
- O **storage** cuida somente do conteúdo físico no disco, separado dos metadados.

### Como o upload funciona

O envio de um arquivo acontece em três tempos:

1. **Preparação**, numa transação curta: o usuário é travado no banco, a quota é conferida, a pasta de destino é validada, um nome livre é escolhido e o item é criado com status `UPLOADING`, já com o tamanho reservado na quota.
2. **Gravação**, fora de transação: o conteúdo é gravado no disco em fluxo, com nome opaco, contando os bytes e calculando o checksum SHA-256. Transação de banco não fica aberta esperando o arquivo chegar.
3. **Finalização**, noutra transação curta: o item passa para `READY`, com o tamanho real e o checksum.

Se algo falhar no meio do caminho, o conteúdo parcial é apagado do disco e o item `UPLOADING` é removido, liberando a reserva de espaço.

### Como o link público funciona

Somente arquivos podem ser compartilhados, pastas não. Ao criar o link, o sistema gera um token aleatório de 32 bytes, grava somente o hash SHA-256 dele e mostra a URL completa uma única vez. Depois disso, nem o sistema consegue mostrar a URL de novo: se ela for perdida, o caminho é gerar um novo link, o que revoga o anterior.

Quem tem a URL baixa o arquivo sem precisar de conta. Revogar o link interrompe o acesso imediatamente, mas mantém o registro para auditoria. Se o arquivo for para a lixeira, o link fica suspenso e volta a funcionar quando o arquivo é restaurado.

### Como as pastas em ZIP funcionam

No download, a pasta é compactada em fluxo, direto para a resposta: o ZIP vai sendo montado e enviado ao mesmo tempo, sem arquivo temporário e sem carregar tudo na memória. A estrutura de subpastas é preservada, pastas vazias entram no ZIP e itens da lixeira ficam fora.

No upload, o ZIP passa por três tempos: inspeção dos caminhos e tamanhos, extração do conteúdo para o disco com chaves opacas e, só então, criação da árvore no banco com a quota conferida. Pasta que já existe no destino é reaproveitada e arquivo com nome repetido ganha sufixo automático.

## Modelo de arquivos e pastas

Arquivos e pastas são representados em uma única tabela, `drive_items`, diferenciados pelo campo `type`:

- `FOLDER`: pasta.
- `FILE`: arquivo.

A raiz de cada usuário é virtual: itens com `parent_id` nulo estão na raiz. Não existe uma linha especial representando a pasta raiz.

Principais campos da tabela:

| Campo | Descrição |
|---|---|
| `id` | Identificador único do item |
| `owner_id` | Usuário dono do item |
| `parent_id` | Pasta pai; nulo significa raiz |
| `type` | `FILE` ou `FOLDER` |
| `name` | Nome exibido ao usuário |
| `storage_key` | Nome opaco do arquivo físico no disco |
| `mime_type` | Tipo do conteúdo do arquivo |
| `size_bytes` | Tamanho do arquivo em bytes |
| `checksum_sha256` | Impressão digital do conteúdo |
| `status` | `READY`, `UPLOADING` ou `QUARANTINED` |
| `deleted_at` | Momento em que o item foi para a lixeira |
| `created_at` | Data de criação |
| `updated_at` | Data da última alteração |

Decisões importantes desse modelo:

- O nome original do arquivo não é usado como nome físico no disco. O conteúdo é guardado com uma chave opaca, para renomear ou mover um item não quebrar o arquivo armazenado.
- A árvore de pastas existe nos metadados, por meio de `parent_id`, e não como uma cópia da estrutura de diretórios no disco.
- Não pode existir dois itens ativos com o mesmo nome na mesma pasta, sejam arquivos ou pastas.
- A comparação de nomes ignora maiúsculas, minúsculas e acentos, por causa da collation definida no MySQL.
- Excluir um item significa movê-lo para a lixeira. A exclusão definitiva, que apaga o conteúdo e libera a quota, é uma operação separada, feita a partir da lixeira.
- Arquivos na lixeira continuam contando na quota, porque o conteúdo ainda existe no disco.
- Toda consulta de itens filtra pelo dono, para um usuário não acessar itens de outro apenas alterando o identificador na requisição.

## Segurança

Algumas decisões de segurança já fazem parte do projeto:

- Senhas armazenadas com hash, nunca em texto puro.
- Sessão de login guardada no Redis e identificada por cookie `HttpOnly`.
- Proteção CSRF em requisições que alteram dados.
- Tokens de confirmação de e-mail e recuperação de senha com uso único e prazo de validade.
- Apenas o hash dos tokens de conta é guardado no banco.
- Cadastro e recuperação de senha retornam mensagens genéricas, sem revelar se um e-mail está cadastrado.
- Redefinição de senha revoga as sessões ativas do usuário.
- DTOs de resposta não expõem campos internos, como a chave física do arquivo no disco.
- O token do link público nunca é gravado em texto puro: o banco guarda somente o hash SHA-256.
- Link revogado, expirado, arquivo na lixeira ou conta do dono inativa retornam o mesmo erro 404 genérico, sem revelar o motivo.
- Caminhos dentro de um ZIP enviado são validados segmento por segmento: caminho absoluto e `..` são recusados, barrando o Zip Slip.
- ZIP dentro de ZIP é guardado como arquivo comum, sem extração recursiva.
- A chave de armazenamento é validada para nunca apontar para fora da pasta de arquivos.
- Arquivos reais de configuração, como `.env` e `application.properties`, ficam fora do Git. Somente os arquivos de exemplo são versionados.

## Como executar em desenvolvimento

### Pré-requisitos

- Java 21.
- Docker e Docker Compose.
- MySQL 8 acessível em `localhost:3306`.
- Mailpit acessível em `localhost:1025`, com interface em `http://localhost:8025`.
- Git.

O Maven não precisa estar instalado separadamente, porque o projeto usa o Maven Wrapper.

### 1. Clone o repositório

```bash
git clone https://github.com/Hudisson/local-drive.git
cd local-drive
```

### 2. Prepare os arquivos de configuração

```bash
cp .env.example .env
cp backend/src/main/resources/application.example.properties \
   backend/src/main/resources/application.properties
```

Os arquivos `.env` e `application.properties` são locais e não devem ser enviados ao Git.

Configurações principais de desenvolvimento:

| Configuração | Valor padrão |
|---|---|
| Pasta dos arquivos enviados | `./data/storage` |
| Quota padrão por usuário | 5 GiB |
| Tamanho máximo por arquivo | 100 MiB |

### 3. Crie o banco de dados

Execute o script abaixo no MySQL, usando por exemplo o MySQL Workbench:

```text
docs/sql/01-criar-banco.sql
```

Ele cria o banco `local_drive` e o usuário usado pela aplicação em desenvolvimento.

### 4. Suba o Redis

```bash
docker compose --env-file .env -f docker/docker-compose.infra.yml up -d
docker compose --env-file .env -f docker/docker-compose.infra.yml ps
```

O container `local-drive-redis` deve aparecer como saudável, com a porta `6379` publicada somente para a máquina local.

### 5. Rode os testes

```bash
cd backend
./mvnw test
```

### 6. Inicie a API

```bash
./mvnw spring-boot:run
```

Ao subir, o Flyway aplica automaticamente as migrations pendentes. A API fica disponível em:

```text
http://localhost:8080
```

Para verificar se ela está no ar:

```bash
curl http://localhost:8080/api/system/ping
curl http://localhost:8080/actuator/health
```

## Testando a API

A API usa sessão por cookie e proteção CSRF. Por isso, o fluxo de teste precisa seguir esta ordem:

1. Obter o token CSRF.
2. Cadastrar o usuário.
3. Abrir o Mailpit em `http://localhost:8025` e copiar o token do e-mail de confirmação.
4. Confirmar o e-mail.
5. Fazer login.
6. Obter um novo token CSRF depois do login.
7. Usar esse token no cabeçalho `X-XSRF-TOKEN` nas requisições que alteram dados.

O Insomnia é uma boa ferramenta para esse fluxo, porque ele mantém os cookies da sessão na coleção. Também é possível testar com `curl`, desde que os cookies sejam guardados e reenviados.

### Endpoints de autenticação

| Método | Rota | Descrição |
|---|---|---|
| `GET` | `/api/auth/csrf` | Obtém o token CSRF |
| `POST` | `/api/auth/register` | Cadastra um usuário |
| `POST` | `/api/auth/confirm-email` | Confirma o e-mail |
| `POST` | `/api/auth/resend-confirmation` | Reenvia a confirmação |
| `POST` | `/api/auth/login` | Faz login |
| `POST` | `/api/auth/logout` | Encerra a sessão |
| `POST` | `/api/auth/forgot-password` | Solicita recuperação de senha |
| `POST` | `/api/auth/reset-password` | Redefine a senha |
| `GET` | `/api/auth/me` | Retorna o usuário logado |
| `POST` | `/api/auth/change-password` | Altera a senha |

### Endpoints de pastas e arquivos

| Método | Rota | Descrição |
|---|---|---|
| `GET` | `/api/drive/items` | Lista a raiz do usuário |
| `GET` | `/api/drive/items?parentId={id}` | Lista o conteúdo de uma pasta |
| `GET` | `/api/drive/items/search?q={texto}` | Busca itens pelo nome |
| `GET` | `/api/drive/trash` | Lista a lixeira |
| `POST` | `/api/drive/folders` | Cria uma pasta |
| `PATCH` | `/api/drive/items/{id}/rename` | Renomeia um item |
| `POST` | `/api/drive/items/{id}/move` | Move um item |
| `DELETE` | `/api/drive/items/{id}` | Move um item para a lixeira |
| `POST` | `/api/drive/items/{id}/restore` | Restaura um item da lixeira |
| `POST` | `/api/drive/files` | Envia um arquivo |
| `GET` | `/api/drive/items/{id}/download` | Baixa um arquivo |
| `DELETE` | `/api/drive/items/{id}/permanent` | Exclui definitivamente um item da lixeira |
| `GET` | `/api/drive/usage` | Mostra quota, espaço usado e espaço livre |
| `POST` | `/api/drive/items/{id}/share-link` | Cria o link público do arquivo |
| `GET` | `/api/drive/items/{id}/share-link` | Consulta o estado do link, sem revelar a URL |
| `POST` | `/api/drive/items/{id}/share-link/rotate` | Gera um novo link, revogando o anterior |
| `DELETE` | `/api/drive/items/{id}/share-link` | Revoga o link ativo |
| `GET` | `/api/public/share/{token}` | Metadados mínimos do arquivo compartilhado, sem login |
| `GET` | `/api/public/share/{token}/download` | Baixa o arquivo pelo link público, sem login |
| `GET` | `/api/drive/folders/{id}/download-zip` | Baixa a pasta compactada em ZIP |
| `POST` | `/api/drive/folders/upload-zip` | Envia uma pasta em ZIP e recria a estrutura |

Exemplo de criação de pasta na raiz:

```json
{
  "parentId": null,
  "name": "Documentos"
}
```

Exemplo de criação de subpasta:

```json
{
  "parentId": 1,
  "name": "Contratos"
}
```

O upload é feito como `multipart/form-data`, com dois campos:

| Campo | Tipo | Descrição |
|---|---|---|
| `file` | arquivo | O arquivo a ser enviado |
| `parentId` | texto, opcional | Id da pasta de destino; ausente significa enviar para a raiz |

Resposta de um upload concluído:

```json
{
  "id": 4,
  "parentId": 1,
  "type": "FILE",
  "name": "http_status_code.jpeg",
  "mimeType": "image/jpeg",
  "sizeBytes": 89013,
  "status": "READY",
  "deletedAt": null,
  "createdAt": "2026-12-31T17:40:57.467660Z",
  "updatedAt": "2026-12-31T17:40:57.501748856Z"
}
```

Resposta da consulta de uso da quota:

```json
{
  "quotaBytes": 5368709120,
  "usedBytes": 89013,
  "freeBytes": 5368620107
}
```

## Estrutura do repositório

```text
local-drive/
├── backend/
│   ├── pom.xml
│   ├── mvnw
│   └── src/
│       ├── main/
│       │   ├── java/com/hudisson/localdrive/
│       │   └── resources/
│       │       ├── application.example.properties
│       │       └── db/migration/
│       └── test/
│           └── java/com/hudisson/localdrive/
├── docker/
│   └── docker-compose.infra.yml
├── docs/
│   └── sql/
│       └── 01-criar-banco.sql
├── .env.example
├── .gitignore
└── README.md
```

O frontend Angular será adicionado em uma pasta `frontend/` nas próximas etapas.

## Fluxo de desenvolvimento

- Cada funcionalidade é desenvolvida em uma branch própria, nomeada pela funcionalidade, como `feat/pastas-e-arquivos` e `feat/upload-e-download`.
- Localmente, cada branch nova nasce da branch anterior.
- O commit é feito no final da funcionalidade, quando ela está funcionando e testada.
- A fusão para a `main` acontece no GitHub, por Pull Request.

## Roadmap

- [x] Base do backend com Spring Boot, MySQL, Redis e Mailpit.
- [x] Autenticação com confirmação de e-mail e recuperação de senha.
- [x] Modelo de dados de arquivos e pastas.
- [x] Pastas, subpastas, busca, renomeação e movimentação.
- [x] Lixeira e restauração.
- [x] Upload e download de arquivos.
- [x] Quota e reserva de espaço.
- [x] Exclusão definitiva.
- [x] Checksum SHA-256 dos arquivos.
- [x] Link público de leitura com revogação.
- [x] Upload e download de pastas em ZIP.
- [ ] Frontend Angular.
- [ ] Painel administrativo.
- [ ] Docker completo para backend, frontend e infraestrutura.
- [ ] Backup, restauração e rotinas automáticas.

## Limitações atuais

Como o projeto está em desenvolvimento, algumas limitações são esperadas neste momento:

- Ainda não há interface gráfica.
- Ainda não há painel administrativo.
- Ainda não é possível enviar pastas inteiras nem baixar uma pasta em ZIP.
- Ainda não há pré-visualização de arquivos nem upload em partes com retomada.
- A instalação ainda é voltada ao ambiente de desenvolvimento.
- Valores como quota padrão, tamanho máximo de arquivo e prazos de limpeza ainda podem mudar.
- O projeto ainda não passou por uma revisão completa de segurança para exposição na internet.

Não use esta versão para guardar arquivos importantes sem backup e não exponha a API diretamente na internet.

## Autor

Desenvolvido por **Hudisson Xavier**, estudante de Ciência da Computação, como projeto de estudo, aprendizado prático e portfólio.

- GitHub: [github.com/Hudisson](https://github.com/Hudisson)
- LinkedIn: [Hudisson Xavier](https://www.linkedin.com/in/hudisson-xavier)

## Licença

A licença do projeto ainda não foi definida.
