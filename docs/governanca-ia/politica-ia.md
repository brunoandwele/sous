# Política de uso de IA

Revisada em 2026-11-29. Uma página, de propósito. Projeto pessoal e público: "a equipe" é o dono do
repositório, e "MR" vale como PR do GitHub.

## Ferramentas e contas aprovadas
- Claude Code (conta pessoal do dono), com `.claude/settings.json` deste repositório.
- GitHub CLI autenticado pelo dono. O agente não aprova, não põe rótulo de exceção e não faz merge.

## O que nunca entra em prompt, fixture ou exemplo
- Segredos: senhas, tokens, chaves, keystores.
- Dados pessoais ou regulados reais e dados ou logs de produção. Use dados sintéticos.

## Como trabalhamos
- Uma tarefa por sessão; sessão nova entre tarefas diferentes.
- Mudança que cruza módulos, mexe em API pública ou toca a zona amarela começa com um plano aprovado.
- Quem está aprendendo um módulo usa a IA para perguntar e entender, e escreve o código sozinho.
- O agente preenche a descrição inteira do MR. O dono lê a descrição e o diff, marca a caixa e assina em
  "Aprovação do dono" (decisão do dono em 2026-11-29; antes, o autor escrevia as seções 1 a 3 sem IA). MR sem
  a caixa marcada e assinada não entra. Quem não entendeu devolve para explicação ou divisão. Devolver é o
  combinado, não uma crítica: gerar custa pouco e revisar custa o mesmo de sempre, então quem gera não passa
  o custo de entender para quem revisa.
- MR pequeno: um assunto, alvo de 200 linhas e 8 arquivos de produção, teto de 400 e 15. Mudança grande vira
  uma série de MRs (`docs/governanca-ia/mr-em-serie.md`), cada um revisável numa leitura e reversível sozinho.
- Os rótulos `tamanho:excecao` e `teste:excecao` só são postos por uma pessoa, com o motivo na descrição:
  o primeiro para mudança mecânica (renomeação, código gerado, remoção); o segundo para teste que saiu porque
  o código que ele cobria saiu. "O teste atrapalhava" não é motivo: corrija o código ou o teste. Depois de pôr
  o rótulo, rode o pipeline de novo.
- O agente trabalha sem pedir permissão a cada passo. O que ele não pode editar está bloqueado (zona vermelha);
  o resto ele faz, a checagem de fim de tarefa e o CI conferem, e a revisão humana decide.
- O Claude revisor (`revisor-mr`, somente leitura) roda por MR antes da revisão humana e não a substitui.
- Corrigiu o agente duas vezes pelo mesmo motivo? Se dá para decidir por máquina, vira regra automática com
  mensagem que diz o que fazer, não mais uma linha no AGENTS.md. Quem decide é a equipe.
- As regras de arquitetura vêm do perfil confirmado (`docs/governanca-ia/perfil-arquitetura.md`): descrevem o que
  o código faz ou o que a equipe decidiu. Mudar uma regra é decisão de pessoa.
- Revisão trimestral do AGENTS.md: para cada linha, a pergunta é "por que isto não é uma checagem automática?".

## Medição
- Métricas de repositório (retrabalho, escapes, tempo de revisão), nunca percepção e nunca por pessoa.
