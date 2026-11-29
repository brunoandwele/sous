# MR em série: como dividir uma mudança grande

Vale para o agente e para as pessoas. Objetivo: cada MR cabe numa leitura, tem um assunto, e quem revisa
(pessoa ou Claude revisor) consegue dizer o que ele muda e o que pode quebrar.

## Quando dividir
Divida **antes de escrever código** se o plano:
- passa de 200 linhas ou 8 arquivos de produção (o alvo; o teto, que o CI barra, é 400 e 15);
- mistura refatoração, renomeação ou limpeza com mudança de comportamento;
- toca mais de um módulo com assuntos diferentes;
- ou se o job `governanca` do PR já acusou o teto. Nesse caso, não adianta apertar o MR: refaça o plano.

## O plano da série (o agente escreve e para; uma pessoa aprova)
| # | Título | Entrega | Módulos e arquivos | Linhas (estimativa) | Depende de | Como reverter |
| --- | --- | --- | --- | --- | --- | --- |

Plano de série é zona amarela: sem aprovação de uma pessoa, nenhum código.

## Como cortar (nesta ordem de preferência)
1. **Preparação primeiro.** Refatorar, mover, renomear, extrair interface: um MR só disso, sem mudar
   comportamento, com os testes que já existem passando.
2. **Contrato com um uso.** Uma API ou interface nova entra junto com pelo menos um uso real. Sozinha,
   o revisor não vê para que serve.
3. **Fatias verticais.** Cada MR entrega um fluxo pequeno e testável de ponta a ponta. Corte por camada
   só se cada camada compilar e passar testes sozinha.
4. **Testes no MR do código que testam.** Testes de código que já existia (cobertura que faltava) vão
   num MR anterior, à parte.
5. **Mecânico em MR próprio.** Renomeação ou movimentação em massa, código gerado, remoção de código
   morto: revisão de relance, e é o caso do rótulo `tamanho:excecao` se passar do teto.
6. **Dependência ou build em MR próprio.** Mudança de versão, plugin ou módulo, sem lógica de negócio.
7. **Limpeza no fim.** Remover o caminho antigo e a feature flag só depois que o novo está em uso.

## Regras de cada MR da série
- Compila, passa os testes e pode ser revertido sozinho.
- **Neutro para o usuário até a última parte.** O QA roda depois do merge: as partes intermediárias não
  mudam o comportamento visível (código sem uso, atrás de flag, ou refatoração pura). Se isso não for
  possível, a divisão não serve: junte as partes que dependem uma da outra.
- Título com `[N/M]`; a seção "Série" da descrição preenchida, com links para os outros.
- No máximo 6 MRs. Mais que isso é feature grande demais: a divisão passa a ser de produto, e decide uma pessoa.

## Ramos e ordem de merge (GitHub)
- **Empilhado:** o PR 1 aponta para `main`; o PR *n* aponta para o ramo do PR *n−1*. Faça o merge de baixo
  para cima com **"Create a merge commit"**, nunca squash: o merge commit leva para a `main` os mesmos commits
  do ramo, então o PR seguinte, que o GitHub reaponta para `main` quando o ramo de baixo é apagado, não tem
  conflito nem precisa de rebase.
  Com squash, a `main` recebe um commit novo com o mesmo conteúdo, e o PR seguinte conflita onde mexe nas
  mesmas linhas do de baixo (aconteceu em todos os PRs da fundação, #6 a #10).
- **Isolado:** PR que nasce da `main` e não tem ninguém em cima. Squash, quando os commits do ramo não
  merecem ficar no histórico; senão, merge commit.
- **Sequencial:** abra o MR *n+1* só depois do merge do *n*. Mais lento, sem retrabalho de rebase.
- Padrão: até 6 MRs abertos ao mesmo tempo, cada um dentro do próprio teto (400 linhas e 15 arquivos), ou
  seja, no máximo cerca de 2400 linhas em revisão. O resto espera. Mudou um MR de baixo depois da revisão?
  Rebase dos de cima (`git rebase --update-refs --onto`), rodando os testes de cada um.

## Para quem revisa
- Revise na ordem, um MR por vez. Cada um deve ser entendido com a própria descrição e o diff.
- Não conseguiu entender uma parte? Devolva para divisão ou explicação, não aprove "por confiança".
- O Claude revisor (somente leitura, `revisor-mr`) roda por MR, antes da revisão humana, e não a substitui.
