# Auditoria de governança: Sous, 2026-11-29

Modo: **auditar** (skill `governanca-ia-leve`, fases 0 a 2). Só este relatório; nenhum arquivo de verificação mudou.
Base: `main` em `107d5bd` (F1–F5a mergeados) mais o PR #14 (F5b, esqueleto Navigation 3), medido numa cópia descartável.
Resultado: **Conforme com ressalvas.** As travas funcionam e o app roda no tablet. As ressalvas são decisões
que a interface vai exigir e ainda estão abertas.

## O que foi medido
| Checagem | Resultado |
| --- | --- |
| `perfil_arquitetura.py` | 14 arquivos de produção, 10 de teste, 4 módulos e `:konsistTest`. Nenhum arquivo acima de 100 linhas. |
| `verificar_mr.py --tudo --modo aviso` | 193 arquivos lidos: "Nada fora do comum", exit 0. |
| `gerar_settings.py --verificar` | De acordo com `zonas.txt`. Aviso conhecido: `**/*-baseline.xml` só tem regra Edit. |
| Scripts do repositório × skill | `verificar_mr.py` idêntico à versão da skill. |
| `./gradlew check -x lint` (F5b) | BUILD SUCCESSFUL. Inclui Konsist (G1, K1–K3, K5–K7) e `verifyReleaseDex`. |
| `hook.txt` | `:konsistTest:test --offline -q`, cerca de 3 s com o daemon aquecido. |

## Primeira execução no tablet (M10A, Android 6.0, 160 dpi)
O F5b foi instalado pelo USB.
- Debug: `event=activity_created restored=false` no `Sous/app`. A fonte Geist e o ponto volt renderizam.
- Benchmark (release com trace): nenhuma linha do processo do app no Logcat. Só aparecem as linhas do próprio
  framework da MediaTek (`ActivityThread`, `OpenGLRenderer`).

| Medida (abertura a frio, `am start -W` após `force-stop`, mediana de 5) | Debug | Benchmark |
| --- | --- | --- |
| TotalTime | 1110 ms | **647 ms** |
| PSS total (`dumpsys meminfo`) | 39 MB | **20 MB** |
| APK | 11,6 MB | 1,06 MB |

Achado: o aparelho está em **retrato** (800×1280; rotação 0, giro automático ligado). O Preview e as
referências (Sala, Echo Show) são paisagem, e o manifest não fixa orientação. Ver as decisões abaixo.

Não verificado aqui: `atrace` no benchmark e no release, e um crash forçado lido por `journal.sh`. O app ainda não
tem como provocar um crash de propósito.

## Ressalvas
1. **Histórico linear.** O dono desligou "Require linear history" (2026-11-29). O relatório de 2026-11-28
   ainda diz "squash, linear": o #15 atualiza a regra em `mr-em-serie.md`.
2. **Notação húngara sem checagem por máquina.** A regra N1 e o K4 ligado estão no patch
   `docs/governanca-ia/propostas/konsist-n1-k4.patch`, esperando o `git apply` do dono (`konsistTest/` é zona
   vermelha). A UI vai ser o primeiro bloco grande de Kotlin.
   - Até lá, o agente aplica o patch numa cópia descartável e roda `:konsistTest:test` em cada branch de UI
     antes de abrir o PR.
3. **K4 continua `@Disabled`.** A lista de SDKs foi confirmada, mas ligar a regra é editar `konsistTest/`.
4. **Testes de exemplo do template.** `ExampleUnitTest` e `ExampleInstrumentedTest` continuam no repositório.
   Apagá-los aciona o bloqueio de teste removido, então decide o dono, com o rótulo `teste:excecao`. A UI não
   mexe neles.
5. **Testes em JUnit 4 e JUnit 5 misturados.** JUnit 4 em `:app` e `:core:*`; JUnit 5 em `:konsistTest`.
   Não é erro, mas não existe decisão.

## Decisões que a UI exigia (respondidas pelo dono em 2026-11-29)
| Dimensão | Decisão | Vira checagem |
| --- | --- | --- |
| Orientação | Paisagem fixa (1280×800): `screenOrientation` no manifest | não |
| Estado da tela | Classe simples criada pelo `AppContainer`, sem `androidx.lifecycle.ViewModel` | não (K5 já barra container fora de `:app`) |
| Concorrência | Coroutines; estado observável em `StateFlow` | não |
| Módulos de feature | `:feature:home` desde a primeira tela; as chaves do Navigation 3 ficam em cada feature e só `:app` monta o `entryProvider` | G1 e K1 passam a valer em código real |
| Ruleset | "Require linear history" desligado: PRs empilhados entram com merge commit | não |

## Pendências humanas
- `git apply` do patch N1/K4.
- Seções 1 a 3 dos PRs #14 e #15.
- Decidir sobre os testes de exemplo do template.
