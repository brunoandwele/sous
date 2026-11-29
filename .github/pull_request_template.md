<!--
Descrição do PR. O agente preenche tudo, inclusive as seções 1 a 3. O dono lê a descrição e o diff,
marca a caixa e assina em "Aprovação do dono": é isso que mostra que entendeu e aprovou a mudança.
Título: uma linha, no imperativo, dizendo o que o MR faz ("Valida o tamanho do lote antes de enviar").
Série de MRs? Título com [N/M] no começo e preencha "Série".
-->

## 1. O que muda e por quê
<!-- 2 a 4 frases. O problema, a decisão e o que NÃO muda. Link da tarefa ou do defeito. -->

## 2. O que pode quebrar
<!-- O que mais depende disto (chamadores, módulos, fluxos de campo) e como você conferiu. -->

## 3. Como foi testado
<!-- Testes automatizados que cobrem a mudança (nome ou caminho). Roteiro curto para o QA manual, se houver fluxo de usuário. -->

## Onde o revisor começa
<!-- Os 2 ou 3 arquivos que carregam a decisão. O resto é consequência. -->
1. `<arquivo>`:
2. `<arquivo>`:

## Série (preencher só se for parte de uma)
- Parte **N de M**. Esta parte entrega: ... Não entrega: ...
- Depende de: #<PR anterior> · Seguintes: #<PR>, #<PR>
- Merge de baixo para cima. Sozinha, esta parte deixa o produto funcionando? sim / não (explique)
- Como reverter só esta parte:

## Tamanho
<!-- O job `governanca` mostra as linhas. Acima de 200 linhas ou 8 arquivos de produção: por que cabe num MR só?
     Acima do teto (400 / 15) só com o rótulo `tamanho:excecao`, posto por uma pessoa, e o motivo aqui:
     renomeação ou movimentação mecânica, código gerado, remoção. Nunca "é difícil dividir". -->

## Autor
- [ ] Um assunto só: refatoração e mudança de comportamento estão em MRs separados
- [ ] Cada comportamento novo ou corrigido tem teste (ou explico acima por que não)
- [ ] Li o resumo do job `governanca`; cada ponto de atenção está explicado acima
- [ ] Compila e passa os testes sozinho; dá para reverter sem levar outro MR junto
- Feito com IA: sim / em parte / não. Ferramenta e modelo:

## Aprovação do dono
<!-- Só o dono marca e assina. O agente deixa a caixa vazia e o campo em branco. -->
- [ ] Li esta descrição e o diff inteiro, verifiquei a mudança e aprovo este PR
- Assinado: <!-- usuário do GitHub e data, ex.: fulano, 2026-11-29 -->

## Revisor
- [ ] Entendi a mudança só com esta descrição e o diff. Se não: devolvo para explicação ou divisão
- [ ] Um assunto só, e o tamanho cabe numa leitura (cerca de 60 minutos no máximo)
- [ ] O teste prova o comportamento novo; nenhum teste afrouxado, apagado ou ignorado
- [ ] Nada fora do diff depende disto sem estar tratado; nada que já existia foi duplicado
- [ ] Zona amarela, API pública e dependência nova confirmadas (grupo, artefato, repositório oficial)
