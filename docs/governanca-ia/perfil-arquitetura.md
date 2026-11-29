# Perfil de arquitetura e convenções: Sous, 2026-11-28

Estado: CONFIRMADO pelo dono em 2026-11-28 (respostas às perguntas da skill `governanca-ia-leve`).
Medidas: `perfil_arquitetura.py` em 2026-11-28, antes do commit inicial. Este arquivo não é carregado no
contexto do agente: o que está confirmado aqui vira checagem automática (PR 3/3).

## 1. Tipo de projeto
App Android novo (template do Android Studio renomeado), 1 módulo (`:app`), 4 arquivos Kotlin de produção
e 2 testes de exemplo. Não há convenção medida: todas as regras abaixo são **de destino** e valem desde o
primeiro arquivo. Também há scripts shell e um módulo Magisk em `device/` (fora das regras Kotlin).

## 2. Declarado contra praticado
Nada declarado antes desta governança; nada a comparar.

## 3. Decisões por dimensão
| Dimensão | O que o código mostra | Sugestão (fonte e nível) | Decisão do dono | Vira checagem |
| --- | --- | --- | --- | --- |
| Estilo arquitetural | 1 módulo, sem camadas | Camadas UI/dados/domínio, UDF **[O]**; portas e adaptadores para integrações **[L]** | Multi-módulo: `:app` → `:feature:*` → `:core:domain`/`:core:ui`; integrações em `:gateway:*`, que só dependem de `:core:domain` | G1, K1–K3 |
| Onde cada tipo de classe mora | nada a medir | sufixo determina o pacote **[I]** | sem decisão | não |
| API pública e visibilidade | 1 declaração pública | modo de API explícita **[O]** | sem decisão | não |
| Injeção de dependência | nenhuma | construtor **[O]**, manual em projeto simples | Manual: construtor + container em `:app` | K5 |
| Concorrência e fluxo | nenhuma | coroutines e Flow **[O]** | Coroutines; estado de tela em `StateFlow`, numa classe simples criada pelo `AppContainer`, sem `ViewModel` (2026-11-29) | não |
| Tratamento de erro | 0 throw/catch/Result | um estilo por camada **[I]** | Gateways capturam na borda e devolvem tipo selado de `core.domain` | K6 |
| Padrões de design em uso | nenhum | não impor **[E]** | — | não |
| Convenções de nome | 1 teste snake_case (template) | ferramenta, não texto **[O]** | Notação húngara (2026-11-29), tabela em `docs/convencoes/notacao-hungara.md`; nomes de teste sem decisão | ainda não (regra Konsist possível; zona vermelha, liga o dono) |
| Toolkit de UI | template em Compose | — | Compose + Navigation 3 (2026-11-29); paisagem fixa; cada tela num `:feature:*`, com a chave do Navigation 3 na própria feature e o `entryProvider` em `:app`; medir no release, no tablet | não |
| Integrações externas | nenhuma | só o adaptador importa o SDK **[L]** | lista de SDKs confirmada em 2026-11-29 | K4 (desligada; ligar é editar `konsistTest/`, zona vermelha) |
| Logs | 1 import de `android.util.Log` (template) | — | Só `core.telemetry` loga; release sem Logcat | K7 |

## 4. Regras geradas
Código: `konsistTest/` (Konsist 0.18.1, JUnit 6), roda em `./gradlew check` e no hook de fim de tarefa
(~3 s com o build aquecido). Prova em 2026-11-29: arquivos sintéticos em `app/src/main` e módulos temporários
`:feature:a` e `:gateway:x`; cada regra ativa falhou com a mensagem abaixo e voltou a passar ao desfazer.

| # | Regra | Estado | Provada com violação sintética? | Mensagem de correção (resumo) |
| --- | --- | --- | --- | --- |
| G1 | Dependências entre módulos só para dentro (`project(...)` e `projects.*`) | ativa | sim (`:feature:a -> :gateway:x`); acessor `projects.*` não provado | contrato em `:core:domain`, `:app` liga |
| K1 | `feature.X` não importa `feature.Y` nem `gateway.*` | ativa | sim | contrato em core.domain, injetado |
| K2 | `core.domain` sem Android, AndroidX ou outro módulo do projeto | ativa | sim (`android.content.Context`) | interface em core.domain |
| K3 | `gateway.*` importa só `core.domain` (e a si mesmo) | ativa | sim (gateway importando feature) | mover o necessário para core.domain |
| K4 | Só `gateway.*` importa SDK externo, `AudioRecord`, audiofx, TTS | `@Disabled` (PROPOSTA) | não: ligar após confirmar a lista | envolver o SDK num gateway |
| K5 | Sem `@Inject` em propriedade; `*Container`/`*Locator` só em `:app` | ativa | sim (os dois casos) | construtor; container só em `:app` |
| K6 | Funções de interfaces `*Gateway` em core.domain retornam `Outcome`/`Outcome<…>`/`Flow<…>` | ativa | sim (`Boolean` acusado; `Flow` e `Outcome` aceitos) | capturar a exceção no gateway |
| K7 | Só `core.telemetry` importa `android.util.Log`/`androidx.tracing`; sem `print`/`println`/`System.out` | ativa | sim (import e `println`; em comentário e string não acusa) | usar o Logger do core.domain |

Nomes que o código futuro precisa seguir para as regras valerem: pacotes `br.com.andwele.sous.core.domain`,
`.core.ui`, `.core.telemetry`, `.feature.<nome>`, `.gateway.<nome>`; tipo selado `Outcome` (F1/F2).
Konsist 0.18.1 e Kotlin 2.4.21 desde o F1 (a 0.18 usa metadados do Kotlin 2.4).

## 5. Dívida registrada
Nenhuma: projeto novo. O template atual (`MainActivity` em `br.com.andwele.sous`) fica no pacote raiz de
`:app`, fora do escopo das regras de `feature`, `gateway` e `core`.

## 6. Perguntas em aberto
- Ligar K4 (lista confirmada): retirar o `@Disabled` em `konsistTest/`, que é zona vermelha.
- Compose foi escolhido sabendo que o projeto irmão mediu Compose 2,6× maior em APK e 20–70 % mais CPU numa
  TV mais rápida que este tablet.
- O risco do minSdk já aconteceu duas vezes: Compose 1.13 e material3 1.5 (BOM 2026.11.01) e Navigation 3 1.2
  exigem API 24. O projeto fica no BOM 2026.09.00 (Compose 1.12.1) e no Navigation 3 1.1.1. O merge de manifest
  do AGP barra qualquer dependência com minSdk acima de 23, e o Dependabot ignora as duas a partir dessas versões.
- Nomes de teste e onde mora cada tipo de classe: sem decisão, sem regra.
