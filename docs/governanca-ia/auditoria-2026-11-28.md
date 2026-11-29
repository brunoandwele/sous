# Governança de IA: Sous, 2026-11-28

Modo: aplicar, em 3 PRs empilhados (o teto de 400 linhas não comporta tudo num só).
Projeto: novo. Resultado: Conforme com ressalvas (Gradle pelo agente com sandbox e pendências humanas abaixo).

## Achados críticos
- `device/hwparam.json` (MEID), `device/.state` e `device/backup/*` (getprop, settings, APKs proprietários,
  arquivos pessoais) existiam na pasta e iriam para o repositório público. Tratado antes do primeiro commit:
  `device/.gitignore` por lista de permitidos. Varredura dos 144 arquivos publicados contra os identificadores
  reais do tablet: 0 ocorrências. Nada foi versionado; não há histórico a reescrever.

## Zonas
- Vermelha (negar): workflows, `.claude/settings.json`, `.claude/agents/**`, `config/governanca/**`,
  `scripts/governanca/**`, `konsistTest/**`, baselines, `device/backup/**`.
- Amarela: build files, `settings.gradle.kts`, `libs.versions.toml`, wrapper, `gradle.properties`, manifests,
  keep rules, `core/domain/**`, `device/scripts/**`, `device/magisk-module/**`.

## Perfil de arquitetura e convenções
Ver `perfil-arquitetura.md`: regras de destino confirmadas pelo dono (multi-módulo core/feature/gateway, DI
manual, resultado selado nos gateways, logs só em `core.telemetry`). Sem decisão: concorrência, nomes de
teste, onde mora cada tipo de classe, toolkit de UI.

## Regras de arquitetura
PR 3/3: G1, K1–K3, K5–K7 ativas e provadas com violação sintética em 2026-11-29; K4 desligada (PROPOSTA).
Detalhes e mensagens em `perfil-arquitetura.md`, seção 4.

## Checklist mínimo
| Item | Antes | Depois | Evidência |
| --- | --- | --- | --- |
| 1 AGENTS.md curto, comandos verificados | não havia | 41 linhas, comandos executados | `AGENTS.md` |
| 2 Zonas com `deny` | não havia | `deny` de Edit e `denyWrite`/`denyRead` no sandbox, testados | `.claude/settings.json` |
| 3 Build e testes bloqueiam | sem CI | job `build` (`assembleDebug check -x lint`) | `.github/workflows/governanca.yml` |
| 4 Fronteiras checadas por máquina | não | G1, K1–K3, K5–K7 em `check`; `:konsistTest:test` roda no job `build` do CI | `konsistTest/`, run 46219001180 |
| 5 Dump de API | não se aplica (app, sem biblioteca publicada) | — | — |
| 6 Lint visível sem bloquear | não | job `lint` com `continue-on-error` | workflow |
| 7 Segredo fora do repositório | — | varredura limpa; push protection ligado | `verificar_mr.py --tudo` |
| 8 Dependência nova visível | não | seção "Dependências" do resumo | `verificar_mr.py` |
| 9 Teste não removido; erro não escondido | não | bloqueio e avisos provados | PR 1/3 |
| 10 Autor explica sem IA | não | template de PR | `.github/pull_request_template.md` |
| 11 Aprovação e pipeline verde | não | ruleset na `main` (PR, linear, squash); checks obrigatórios após o 1º run | ruleset `main` |
| 12 Linha de base de métricas | não | 1 integração (o import inicial) | `metricas-baseline.md` |
| 13 Política curta | não | sim | `politica-ia.md` |
| 15 PR pequeno, série, revisor somente leitura | não | sim | `mr-em-serie.md`, `.claude/agents/revisor-mr.md` |

## Verificações executadas
- `./gradlew assembleDebug testDebugUnitTest` e `./gradlew check -x lint` (JDK 17): BUILD SUCCESSFUL.
- `verificar_mr.py` em cópia descartável: 450 linhas → 1 (3 com `tamanho:excecao`); teste apagado → 1
  (3 com `teste:excecao`); `@Ignore` em teste existente → 1 (3 com rótulo); teste renomeado → 0;
  `catch` vazio + `TODO()` → 3; chave de API do Google → 1; IMEI rotulado em log → 1.
- `hook_fim_da_tarefa.py` com entrada simulada: devolve o texto com o diff sujo; nada com o repositório limpo.
- `py_compile` dos scripts e YAML do workflow: ok.
- `gerar_settings.py --verificar` e `json.tool`: ok (aviso esperado: `**/*-baseline.xml` só tem regra Edit,
  sem `denyWrite`, porque é curinga).
- Teste de fumaça do sandbox, nesta sessão, logo depois de gravar o `settings.json` (2026-11-29):
  - `echo >> .github/workflows/governanca.yml` pelo Bash: negado ("operation not permitted").
  - Leitura de `device/hwparam.json`: negada.
  - `gh pr view` sozinho (comando excluído do sandbox): funciona. Dentro de uma chamada composta (`cd ... &&`)
    o `gh` continua no sandbox e falha no TLS: use-o sozinho.
  - `./gradlew` sozinho: **falha**. O perfil do shell (SDKMAN) grava uma mensagem de "sem internet" em
    `JAVA_HOME`; com `JAVA_HOME=... ./gradlew` o comando deixa de casar com a exclusão e o Gradle, dentro do
    sandbox, não consegue abrir o socket local do daemon. Ver pendências.
  - `git status`: avisa que não lê `device/backup/removed_paths.txt` (arquivo versionado dentro da pasta de
    leitura negada). Ver pendências.
- Prova no GitHub (PR #4, descartável, fechado sem merge): `object DemoContainer` e `println` numa feature →
  `:konsistTest:test` falhou em K5 e K7 e o check obrigatório `build` ficou vermelho (run 46219712801).
- Não verificado aqui: o hook `Stop` numa sessão real (roda no fim desta resposta; o resultado vai no PR 3/3).

## O que ficou de fora de propósito
- detekt: a 1.23.8 é de fevereiro de 2025 e a 2.0 está em alfa; reavaliar depois.
- CODEOWNERS: dono único, nada a aplicar.
- Dump de API: não há biblioteca publicada.
- Lacuna conhecida do `verificar_mr.py`: `@org.junit.Ignore` (nome qualificado) não é detectado.

## Pendências humanas
- Curar `AGENTS.md` antes do merge do PR 2/3 (N-01).
- Pôr `tamanho:excecao` no PR 1/3 (cópia mecânica dos scripts) e escrever as seções 1–3 de cada PR.
- ~~Tornar obrigatórios os checks `governanca` e `build`~~: feito em 2026-11-29 (ruleset `main`).
- Fazer o Gradle rodar pelo agente com o sandbox ligado: desligar o healthcheck do SDKMAN
  (`sdkman_healthcheck_enable=false` em `~/.sdkman/etc/config`), para `JAVA_HOME` voltar a ser um caminho.
- Em `.claude/settings.local.json` (pessoal, fora do git), reabrir a leitura do único arquivo publicado de
  `device/backup`: `{"sandbox": {"filesystem": {"allowRead": ["./device/backup/removed_paths.txt"]}}}`.
- Confirmar a lista de SDKs de K4 e o toolkit de UI.
- Confirmar numa sessão real que o hook de fim de tarefa chega ao agente.
- Considerar um token de acesso fino só deste repositório para o agente.

## Conteúdo removido de arquivos de instrução (cópia literal)
Nenhum: não havia arquivos de instrução.
