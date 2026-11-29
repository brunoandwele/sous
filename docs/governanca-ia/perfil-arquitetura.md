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
| Concorrência e fluxo | nenhuma | coroutines e Flow **[O]** | sem decisão | não |
| Tratamento de erro | 0 throw/catch/Result | um estilo por camada **[I]** | Gateways capturam na borda e devolvem tipo selado de `core.domain` | K6 |
| Padrões de design em uso | nenhum | não impor **[E]** | — | não |
| Convenções de nome e de teste | 1 teste snake_case (template) | ferramenta, não texto **[O]** | sem decisão | não |
| Integrações externas | nenhuma | só o adaptador importa o SDK **[L]** | lista de SDKs PROPOSTA | K4 (desligada até confirmar) |
| Logs | 1 import de `android.util.Log` (template) | — | Só `core.telemetry` loga; release sem Logcat | K7 |

## 4. Regras geradas
Preenchida no PR 3/3, com a prova de cada regra (violação sintética que falha com a mensagem).

| # | Regra | Ferramenta | Estado | Provada com violação sintética? |
| --- | --- | --- | --- | --- |
| G1 | Dependências `project(...)` só no sentido permitido | Konsist (lê `build.gradle.kts`) | PR 3/3 | — |
| K1 | `feature.X` não importa `feature.Y` nem `gateway.*` | Konsist | PR 3/3 | — |
| K2 | `core.domain` sem `android.*`, `androidx.*`, `feature.*`, `gateway.*` | Konsist | PR 3/3 | — |
| K3 | `gateway.*` não importa `feature.*`, `core.ui` nem `app` | Konsist | PR 3/3 | — |
| K4 | Só `gateway.*` importa SDK externo, `AudioRecord`, `TextToSpeech` | Konsist | desligada (PROPOSTA) | — |
| K5 | Sem `@Inject` em campo; `*Container`/`*Locator` só em `:app` | Konsist | PR 3/3 | — |
| K6 | Interfaces `*Gateway` de `core.domain` retornam `Outcome<…>` ou `Flow<…>` | Konsist | PR 3/3 | — |
| K7 | Só `core.telemetry` importa `android.util.Log`/`androidx.tracing`; sem `println` | Konsist | PR 3/3 | — |

## 5. Dívida registrada
Nenhuma: projeto novo. O template atual (`MainActivity` em `br.com.andwele.sous`) fica no pacote raiz de
`:app`, fora do escopo das regras de `feature`, `gateway` e `core`.

## 6. Perguntas em aberto
- Lista de SDKs de K4 (Gemini, Spotify, OkHttp/Ktor, `AudioRecord`, `AcousticEchoCanceler`, `TextToSpeech`).
- Toolkit de UI (Views ou Compose): o projeto irmão mediu Compose 2,6× maior em APK e 20–70 % mais CPU numa
  TV mais rápida que este tablet. Decidir antes da primeira tela.
- Concorrência, nomes de teste e onde mora cada tipo de classe: sem decisão, sem regra.
