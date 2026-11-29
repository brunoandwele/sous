# AGENTS.md

<!-- Mantido pelo dono. Revisado em 2026-11-28 (revisar a cada trimestre). Máximo ~40 linhas.
     Só o que o agente não descobre lendo o código. Itens com PROPOSTA aguardam confirmação. -->

## Comandos
- Build e testes (JDK 17): `./gradlew assembleDebug testDebugUnitTest`
- Antes de concluir uma tarefa, rode e mostre o resultado: `./gradlew check -x lint` (inclui as regras
  de arquitetura de `konsistTest/`)
- Antes de abrir o PR: `python3 scripts/governanca/verificar_mr.py` (tamanho, zonas, teste removido,
  erro escondido, dado sensível). A mesma checagem roda ao fim de cada tarefa e no CI.

## Onde você pode mexer
- **Livre:** código e testes do módulo da tarefa, testes novos, documentação do módulo.
- **Combine antes** (plano de 3 linhas): API pública de módulo, mais de um módulo, dependência nova, build,
  dado persistido e a zona amarela de `config/governanca/zonas.txt` (inclui `device/scripts` e o módulo Magisk).
- **Não edite** (peça ao dono): a zona vermelha de `config/governanca/zonas.txt`.
- Nunca leia nem copie `device/backup/`: dumps com IMEI e calibração do tablet.

## Tamanho do PR
- Um PR, um assunto. Alvo: até 200 linhas e 8 arquivos de produção; o CI barra acima de 400 e 15.
- Plano acima do alvo, ou que mistura refatoração com comportamento? Pare e proponha a série
  (`docs/governanca-ia/mr-em-serie.md`) antes de escrever código.
- Os rótulos `tamanho:excecao` e `teste:excecao` são decisão do dono. Nunca os ponha; nunca faça merge.

## Regras do projeto que o código não deixa óbvias
- Alvo real: tablet Android 6 (API 23), Cortex-A7 1,3 GHz, 2 GB, só `armeabi-v7a`. Leia `device/README.md`
  antes de escolher biblioteca, codec ou recurso de mídia (WebView 106, sem apps oficiais de mídia).
- Nenhum segredo dentro do APK (o repositório é público): a chave do Gemini entra no aparelho e fica no
  Android Keystore; Spotify usa OAuth PKCE, sem client secret.
- Módulos: só `:app` liga as peças; `:feature:*` não depende de outra feature nem de `:gateway:*`;
  gateways dependem só de `:core:domain` e devolvem resultado selado em vez de lançar exceção.
- DI por construtor, com um container escrito à mão em `:app`. Sem framework de DI.
- Nunca registre áudio, transcrição, prompt, resposta do Gemini, token ou e-mail em log.
- Desempenho se mede no build de release, no tablet; o debug engana.

## Ao mexer em código
- Nomes em notação húngara (`sTitle`, `iCount`, `blIsReady`, `cLogger`, `tTurn`): leia a tabela em
  `docs/convencoes/notacao-hungara.md` antes de escrever Kotlin. UI em Compose + Navigation 3.
- Siga os padrões que o módulo já usa. Padrão, biblioteca ou abstração nova entra no plano antes do código.
- Corrigiu um bug sem teste? Escreva antes um teste que reproduz o bug.
- Se um teste ou checagem parecer errado, pare e explique. Não os afrouxe, apague nem ignore para passar.
- Ao terminar, liste os arquivos alterados e o motivo de cada um.
