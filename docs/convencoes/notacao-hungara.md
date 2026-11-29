# Notação húngara: prefixo de tipo nos nomes

Decisão do dono em 2026-11-29. Vale para todo Kotlin novo de produção e de teste. O prefixo diz o tipo do
valor, em minúsculas, seguido do nome em camelCase: `sTitle`, `iRetryCount`, `blIsListening`.

## Onde se aplica
Propriedades (inclusive `val`/`var` do construtor primário), variáveis locais e parâmetros de função e de lambda
com nome explícito.

## Tabela
| Tipo | Prefixo | Exemplo | Origem |
| --- | --- | --- | --- |
| `String` | `s` | `sApiKeyAlias` | dono |
| `Int` | `i` | `iRetryCount` | dono |
| `Float` | `f` | `fVolume` | dono |
| `Byte` | `b` | `bHeader` | dono |
| `Boolean` | `bl` | `blIsListening` | dono |
| `ByteArray` | `ba` | `baPcmFrame` | dono |
| `IntArray` | `ia` | `iaSampleRates` | dono |
| `Array<String>` | `sa` | `saLocales` | dono |
| `BooleanArray` | `bla` | `blaChannelsMuted` | dono |
| instância de classe comum (inclusive tipo selado e `object`) | `c` | `cLogger`, `cOutcome` | dono |
| valor de `enum` | `en` | `enState` | dono |
| exceção (`Throwable` e subclasses) | `e` | `eCause` | dono |
| instância de `data class` / `data object` | `t` | `tTurn` | dono |
| `Long` | `l` | `lStartedAtMs` | assumido |
| `Double` | `d` | `dLatitude` | assumido |
| `Short` | `sh` | `shPcmSample` | assumido |
| `Char` | `ch` | `chSeparator` | assumido |
| `ShortArray`, `LongArray`, `FloatArray`, `DoubleArray`, `CharArray` | `sha`, `la`, `fa`, `da`, `cha` | `shaPcmBuffer` | assumido |
| `List`/`MutableList` | `ls` | `lsTurns` | assumido |
| `Set`/`MutableSet` | `st` | `stPermissions` | assumido |
| `Map`/`MutableMap` | `mp` | `mpHeaders` | assumido |
| `Flow`, `StateFlow`, `SharedFlow` | `fl` | `flUiState` | assumido |
| função/lambda (`() -> Unit` etc.) | `fn` | `fnOnWakeWord` | assumido |
| `Job`, `CoroutineScope`, `Context` e outros tipos de biblioteca | `c` | `cScope` | assumido |

- Tipo anulável usa o mesmo prefixo do tipo não anulável: `sTitle: String?`.
- Instância de `value class` é um tipo próprio, não o que ela envolve: `c` (`cTurnId: TurnId`). Assumido.

## Onde NÃO se aplica
- Nomes de classe, interface, função, pacote e parâmetro de tipo genérico (`T`).
- Constantes (`const val` e `val` de topo imutáveis): `UPPER_SNAKE_CASE`, sem prefixo.
- Nomes que a plataforma ou a ferramenta exigem: o parâmetro `modifier` de `@Composable` (convenção e lint do
  Compose), chaves `CompositionLocal` (`LocalSousColors`, convenção do Compose), parâmetros de `override`
  (mantêm o nome do supertipo), `it` e `_`.
- Campos serializados: a propriedade segue a tabela e o nome externo vai em `@SerialName`.

## Quem checa
Por enquanto, a revisão do PR e o agente (via `AGENTS.md`). A regra Konsist N1 está pronta em
`docs/governanca-ia/propostas/konsist-n1-k4.patch` (com a K4 ligada); como `konsistTest/` é zona vermelha, quem a
aplica é o dono: `git apply docs/governanca-ia/propostas/konsist-n1-k4.patch`. Ela confere o prefixo pelo tipo
declarado; com tipo inferido, só exige um prefixo da tabela.
