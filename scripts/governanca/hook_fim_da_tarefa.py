#!/usr/bin/env python3
"""Hook `Stop` do Claude Code: ao fim da tarefa, devolve ao agente o que o CI apontaria.

Roda scripts/governanca/verificar_mr.py --so-acionavel (tamanho, dado sensível, verificação removida,
erro escondido, código de mentira) e, se existir, os comandos de config/governanca/hook.txt (por exemplo
as regras de arquitetura). Se algo falhar, o agente recebe o texto e corrige na própria tarefa, antes de
abrir o MR. Se estiver tudo certo, não diz nada.

Regras de segurança do próprio hook
  - Falha aberta: qualquer erro do hook (git ausente, script ausente, JSON estranho, tempo esgotado)
    deixa o agente terminar. O hook nunca prende a sessão.
  - Sem laço: se o agente já está continuando por causa deste hook (`stop_hook_active`) e o resultado é o
    mesmo da rodada anterior, o hook deixa terminar. Isso cobre o caso "corrigir não é possível, explico no MR".
    O Claude Code ainda limita a 8 continuações seguidas.
  - Só informa o agente. Não apaga, não reverte e não põe rótulo de exceção.

Configuração opcional: config/governanca/hook.txt, uma linha por comando, `#` comenta. Exemplo:
  ./gradlew :konsistTest:test --offline -q
Cada comando tem o tempo limite de GOVERNANCA_HOOK_TIMEOUT segundos (padrão 240). Comando que falha com
código diferente de 0 entra no retorno com o fim da saída.

Desligar: GOVERNANCA_HOOK=off no ambiente, ou `gerar_settings.py --sem-hook`.
Só biblioteca padrão do Python 3.8+.
"""
import hashlib
import json
import os
import subprocess
import sys
import tempfile

LIMITE_TEXTO = 6000
HOOK_TXT = "config/governanca/hook.txt"


def executar(args, tempo, shell=False):
    r = subprocess.run(args, capture_output=True, text=True, timeout=tempo, shell=shell,
                       encoding="utf-8", errors="replace")
    return r.returncode, (r.stdout or "") + (r.stderr or "")


def impressao_digital():
    """Resumo do estado do repositório: muda quando o agente altera algo."""
    h = hashlib.sha1()
    for args in (["git", "rev-parse", "HEAD"], ["git", "status", "--porcelain"], ["git", "diff", "HEAD"]):
        try:
            h.update(executar(args, 30)[1].encode("utf-8", "replace"))
        except Exception:
            pass
    try:
        novos = executar(["git", "ls-files", "--others", "--exclude-standard", "-z"], 30)[1].split("\0")
        for cam in novos:
            if cam and os.path.isfile(cam) and os.path.getsize(cam) < 2_000_000:
                with open(cam, "rb") as f:
                    h.update(cam.encode() + f.read())
    except Exception:
        pass
    return h.hexdigest()


def ler_comandos():
    if not os.path.isfile(HOOK_TXT):
        return []
    with open(HOOK_TXT, encoding="utf-8") as f:
        return [l.split("#", 1)[0].strip() for l in f if l.split("#", 1)[0].strip()]


def cauda(texto, linhas=40):
    partes = texto.strip().splitlines()
    return "\n".join(partes[-linhas:])


def verificar():
    """Retorna a lista de blocos de texto a mostrar ao agente (vazia se estiver tudo certo)."""
    blocos = []
    script = os.path.join("scripts", "governanca", "verificar_mr.py")
    if os.path.isfile(script):
        try:
            codigo, saida = executar([sys.executable, "-I", script, "--so-acionavel"], 120)
            if codigo in (1, 3):
                blocos.append(saida.strip())
        except Exception:
            pass
    tempo = int(os.environ.get("GOVERNANCA_HOOK_TIMEOUT", "240"))
    for cmd in ler_comandos():
        try:
            codigo, saida = executar(cmd, tempo, shell=True)
        except subprocess.TimeoutExpired:
            continue  # lento demais para o hook: o CI roda de qualquer jeito
        except Exception:
            continue
        if codigo != 0:
            blocos.append(f"### `{cmd}` falhou (código {codigo})\n{cauda(saida)}")
    return blocos


def arquivo_de_estado(sessao):
    nome = "governanca-hook-" + "".join(c for c in sessao if c.isalnum() or c in "-_")[:60] + ".json"
    return os.path.join(tempfile.gettempdir(), nome)


def main():
    if os.environ.get("GOVERNANCA_HOOK", "").lower() in ("off", "0", "false"):
        return 0
    try:
        entrada = json.load(sys.stdin)
    except Exception:
        entrada = {}
    try:
        raiz = os.environ.get("CLAUDE_PROJECT_DIR") or entrada.get("cwd") or os.getcwd()
        os.chdir(raiz)
        if executar(["git", "rev-parse", "--is-inside-work-tree"], 30)[0] != 0:
            return 0
        blocos = verificar()
        if not blocos:
            return 0
        texto = "\n\n".join(blocos)
        marca = hashlib.sha1((impressao_digital() + texto).encode("utf-8", "replace")).hexdigest()
        estado = arquivo_de_estado(str(entrada.get("session_id", "sem-sessao")))
        anterior = None
        try:
            with open(estado, encoding="utf-8") as f:
                anterior = json.load(f).get("marca")
        except Exception:
            pass
        if entrada.get("stop_hook_active") and (anterior is None or anterior == marca):
            return 0  # já avisei sobre isto e nada mudou (ou não sei): deixo terminar
        try:
            with open(estado, "w", encoding="utf-8") as f:
                json.dump({"marca": marca}, f)
        except Exception:
            if entrada.get("stop_hook_active"):
                return 0  # sem como lembrar da rodada anterior: não arrisco um laço
        if len(texto) > LIMITE_TEXTO:
            texto = texto[:LIMITE_TEXTO] + "\n... (cortado; rode `python3 scripts/governanca/verificar_mr.py` para ver tudo)"
        mensagem = ("A checagem de fim de tarefa (a mesma do CI) apontou o que segue. Corrija agora. Se algum ponto "
                    "estiver certo como está, explique em uma frase na descrição do MR e siga; não crie rótulo de exceção "
                    "nem afrouxe regra, teste ou limite.\n\n" + texto)
        print(json.dumps({"hookSpecificOutput": {"hookEventName": "Stop", "additionalContext": mensagem}},
                         ensure_ascii=False))
        return 0
    except Exception:
        return 0  # falha aberta


if __name__ == "__main__":
    sys.exit(main())
