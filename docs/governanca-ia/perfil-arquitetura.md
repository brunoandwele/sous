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
Código: `konsistTest/` (Konsist 0.17.3, JUnit 6), roda em `./gradlew check` e no hook de fim de tarefa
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
Atualização planejada: Konsist 0.18.x junto com a subida do Kotlin para 2.4 (a 0.18 usa metadados do
Kotlin 2.4, ilegíveis pelo compilador 2.2).

## 5. Dívida registrada
Nenhuma: projeto novo. O template atual (`MainActivity` em `br.com.andwele.sous`) fica no pacote raiz de
`:app`, fora do escopo das regras de `feature`, `gateway` e `core`.

## 6. Perguntas em aberto
- Lista de SDKs de K4 (Gemini, Spotify, OkHttp/Ktor, `AudioRecord`, `AcousticEchoCanceler`, `TextToSpeech`).
- Toolkit de UI (Views ou Compose): o projeto irmão mediu Compose 2,6× maior em APK e 20–70 % mais CPU numa
  TV mais rápida que este tablet. Decidir antes da primeira tela.
- Concorrência, nomes de teste e onde mora cada tipo de classe: sem decisão, sem regra.
