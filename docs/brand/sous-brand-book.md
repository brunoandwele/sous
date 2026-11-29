# Brand book: Sous

Fonte: o launcher Sala (`tcl-55c6k`: `specs/06-launcher-spec.md`, `Palette.kt`, `Motion.kt`), adaptado de TV com
controle remoto para tablet de cozinha com toque e voz. Os tokens moram em `:core:ui`
(`br.com.andwele.sous.core.ui`): `Tokens.kt`, `Type.kt` e `Theme.kt`.

## Marca
- Nome: **Sous.**, em Geist 600, com o ponto em volt. Nenhum logo de terceiros.
- Tom: curto e direto, como um ajudante de cozinha ("Timer de 10 min", não "Seu timer foi criado com sucesso").

## Cor
Escuro é o padrão: o hub fica ligado o dia todo.

| Token | Escuro | Claro | Uso |
| --- | --- | --- | --- |
| `cBackground` | `#07080A` | `#F5F5F7` | fundo |
| `cSurface` | `#14171B` | `#FFFFFF` | cartões, pílulas |
| `cStage` | `#101317` | `#E8E8EC` | área do item em foco (passo atual, timer atual) |
| `cHairline` | branco 10 % | `#0B0C0E` 9 % | borda fina interna |
| `cInk` | `#FFFFFF` | `#0B0C0E` | texto |
| `cSecondary` | branco 64 % | `#0B0C0E` 62 % | texto secundário |
| `cAccent` / pressionado | `#CCFF00` / `#B9E600` | idem | estado e marca |
| `cOnAccent` | `#0B0C0E` | `#0B0C0E` | texto sobre volt |

- O volt marca **estado** (ouvindo, item ativo, timer correndo) e a marca. Nunca é texto sobre fundo claro
  (contraste abaixo de 3:1). O estado nunca depende só de cor: também tem escala, forma ou texto.
- O `ContrastTest` de `:core:ui` confere o WCAG de todos os pares acima nos dois temas.

## Tipografia
Geist (SIL OFL 1.1, `core/ui/GEIST-OFL.txt`), pesos 300/400/500/600. São TTFs estáticos porque o Android 6 não
lê fonte variável.

| Estilo | Peso | Tamanho | Uso |
| --- | --- | --- | --- |
| `cDisplay` | 300 | 72 sp, tracking −2 %, dígitos tabulares | relógio, timers |
| `cTitle` | 500 | 32 sp, tracking −1 % | nome da receita, passo |
| `cBody` | 400 | 20 sp | texto corrido |
| `cLabel` | 500 | 16 sp | botões, pílulas |

Os tamanhos são assumidos para leitura a 1–2 m num painel de 10" com 1280×800. Ajuste depois de medir no tablet.

**Origem dos arquivos:** `vercel/geist-font`, commit `ef2597cfc42f4797676df105517ccc0a1cfa6569`, `fonts/Geist/ttf/`.

| Arquivo | Origem | SHA-256 |
| --- | --- | --- |
| `geist_light.ttf` | `Geist-Light.ttf` | `b8beeb25715b1d479377c7a95c006e52904a85e4efc9d939cced341f5cfe608d` |
| `geist_regular.ttf` | `Geist-Regular.ttf` | `85a1c6b18a6b0a06dfe9fd4f6d6a5d4979f74ec861eaef4bc7868b5492b8a117` |
| `geist_medium.ttf` | `Geist-Medium.ttf` | `3a3b36f0d0b981f4857f7f00eeef4a5ee123605575d362ab31ee7c19e3d11f2f` |
| `geist_semibold.ttf` | `Geist-SemiBold.ttf` | `b9f52322d6d20a7ff1e7fe1310ff12ec851aebb83d24f8b4f1d4149298f489b2` |

Juntos, os quatro arquivos têm cerca de 500 KB. Cortá-los ao subconjunto latino é o próximo passo de tamanho, se o APK
pesar.

## Forma
- Cantos grandes (`CARD` = 28 dp), pílulas (`PILL`) e borda fina de 1 dp (`HAIRLINE_WIDTH`).
- Sem sombra e sem blur: a GPU do MT6580 não dá conta.
- Alvo de toque mínimo de 48 dp (`MIN_TARGET`), porque as mãos podem estar molhadas ou com farinha.

## Movimento
- Só translação, escala e alpha, para que a animação nunca provoque layout.
- `OUT` = `cubic-bezier(0.23, 1, 0.32, 1)` para tudo que entra, sai ou responde ao toque.
- `IN_OUT` = `(0.77, 0, 0.175, 1)` para o que atravessa a tela.
- Durações: entrar 240 ms, sair 160 ms, toque 100 ms com escala 0,97.
- Com "Remover animações" ligado (`animationsEnabled()` falso), a transição é pulada, não encurtada.
