// Extrai a mensagem amigável do erro que a API devolve,
// no formato { code, message }. Sem isso, mostra um texto
// genérico em vez de quebrar a tela.
export function mensagemErro(erro: unknown): string {
  const corpo = (erro as { error?: { message?: string } })?.error;
  return corpo?.message ?? 'Algo deu errado. Tente de novo.';
}
