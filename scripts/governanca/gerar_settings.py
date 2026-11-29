#!/usr/bin/env python3
"""Gera ou atualiza .claude/settings.json a partir de config/governanca/zonas.txt.

Uso:
  python3 scripts/governanca/gerar_settings.py                  # cria ou mescla .claude/settings.json
  python3 scripts/governanca/gerar_settings.py --verificar      # só confere; sai com 1 se faltar algo
  python3 scripts/governanca/gerar_settings.py --zonas outro.txt --saida outro.json
  python3 scripts/governanca/gerar_settings.py --allow-write ~/.gradle --allow-write ~/.android

O que gera
  permissions.deny   Edit(...) para cada linha "vermelha ... negar" (e leitura de segredos)
  permissions.ask    Edit(...) para cada linha "vermelha ... perguntar" (opcional; por padrão não há `ask`)
                     e `git push` só com --ask-push. `ask` interrompe até no modo auto.
  hooks.Stop         Ao fim de cada tarefa roda scripts/governanca/hook_fim_da_tarefa.py, que devolve ao
                     agente o que o verificar_mr.py e as regras de arquitetura apontarem (desligue com --sem-hook).
  sandbox            Liga o sandbox do Bash e bloqueia a escrita nos caminhos "negar".
                     Sem isso, a regra Edit(...) só vale para a ferramenta Edit: um `sed -i` ou
                     `echo >> arquivo` no terminal do agente passaria por ela.

Mescla sem apagar: listas viram a união (o que já existia vem primeiro); uma chave simples que já
existe com outro valor é mantida e avisada. Só biblioteca padrão do Python 3.8+.

Limites que ficam à vista:
  - `perguntar` só vale para a ferramenta Edit e interrompe até no modo auto; prefira `negar` ou `amarela`.
    Escrita pelo Bash dentro do sandbox não pergunta.
  - O sandbox do Bash não existe no Windows nativo (use WSL2). Lá, só a regra Edit(...), a proteção
    de branch e a aprovação humana seguram.
  - Curingas de arquivo (como **/*-baseline.xml) viram regra Edit(...), mas não entram no
    sandbox.filesystem.denyWrite, que aqui recebe só arquivos e pastas.
"""
import argparse
import json
import os
import sys

PADRAO_SANDBOX = {
    "enabled": True,
    "allowUnsandboxedCommands": False,
    "failIfUnavailable": False,  # troque para true quando todos usarem macOS, Linux ou WSL2
}
LEITURA_NEGADA = ["Read(.env)", "Read(.env.*)", "Read(*.jks)", "Read(*.keystore)", "Read(keystore.properties)"]
PERGUNTAR_PUSH = ["Bash(git push *)"]  # só com --ask-push: ask interrompe até no modo auto
HOOK_COMANDO = "python3 \"$CLAUDE_PROJECT_DIR/scripts/governanca/hook_fim_da_tarefa.py\""
HOOK_TIMEOUT = 300
ESCRITA_PADRAO = ["~/.gradle", "~/.android"]


def ler_zonas(caminho):
    zonas = []
    if not os.path.isfile(caminho):
        return zonas
    with open(caminho, encoding="utf-8") as f:
        for n, linha in enumerate(f, 1):
            linha = linha.split("#", 1)[0].strip()
            if not linha:
                continue
            p = linha.split()
            if len(p) < 2 or p[0] not in ("vermelha", "amarela"):
                print(f"gerar_settings: linha {n} ignorada: {linha}", file=sys.stderr)
                continue
            acao = p[2] if len(p) > 2 else "negar"
            if p[0] == "vermelha" and acao not in ("negar", "perguntar"):
                print(f"gerar_settings: linha {n}: ação desconhecida '{acao}', usando negar", file=sys.stderr)
                acao = "negar"
            zonas.append((p[0], p[1], acao))
    return zonas


def regras_edit(glob):
    g = glob.strip()
    if g.startswith("/") or g.startswith("**/"):
        return [f"Edit({g})"]
    if "/" not in g:  # no zonas.txt, nome sem barra vale em qualquer pasta
        return [f"Edit(/{g})", f"Edit(**/{g})"]
    return [f"Edit(/{g})"]


def caminho_sandbox(glob):
    g = glob.strip().lstrip("/")
    if g.startswith("**/"):
        return None
    if g.endswith("/**"):
        g = g[:-3]
    if any(c in g for c in "*?["):
        return None
    return "./" + g


def uniao(existente, novos):
    saida = list(existente or [])
    for x in novos:
        if x not in saida:
            saida.append(x)
    return saida


def tem_hook(cfg):
    for grupo in (cfg.get("hooks") or {}).get("Stop", []):
        for h in grupo.get("hooks", []):
            if "hook_fim_da_tarefa" in str(h.get("command", "")):
                return True
    return False


def montar(zonas, atual, allow_write, ask_push=False, com_hook=True):
    cfg = json.loads(json.dumps(atual)) if atual else {}
    avisos, sem_sandbox = [], []
    cfg.setdefault("$schema", "https://json.schemastore.org/claude-code-settings.json")
    perm = cfg.setdefault("permissions", {})
    deny = list(LEITURA_NEGADA)
    ask = list(PERGUNTAR_PUSH) if ask_push else []
    deny_escrita = []
    for zona, glob, acao in zonas:
        if zona != "vermelha":
            continue
        if acao == "negar":
            deny += regras_edit(glob)
            c = caminho_sandbox(glob)
            if c:
                deny_escrita.append(c)
            else:
                sem_sandbox.append(glob)
        else:
            ask += regras_edit(glob)
    perm["deny"] = uniao(perm.get("deny"), deny)
    if ask or perm.get("ask"):
        perm["ask"] = uniao(perm.get("ask"), ask)

    sb = cfg.setdefault("sandbox", {})
    for k, v in PADRAO_SANDBOX.items():
        if k not in sb:
            sb[k] = v
        elif sb[k] != v:
            avisos.append(f"sandbox.{k} já é {sb[k]!r}; mantido (a skill sugere {v!r})")
    fs = sb.setdefault("filesystem", {})
    fs["allowWrite"] = uniao(fs.get("allowWrite"), allow_write)
    fs["denyWrite"] = uniao(fs.get("denyWrite"), deny_escrita)

    if com_hook and not tem_hook(cfg):
        hooks = cfg.setdefault("hooks", {})
        hooks.setdefault("Stop", []).append(
            {"hooks": [{"type": "command", "command": HOOK_COMANDO, "timeout": HOOK_TIMEOUT}]})
    if perm.get("defaultMode") == "bypassPermissions":
        avisos.append("permissions.defaultMode é bypassPermissions: aprovação automática total (N-13). Não alterado.")
    if any(str(x) in ("Bash", "Bash(*)") for x in perm.get("allow", [])):
        avisos.append("permissions.allow libera todo o Bash: isso anula a maior parte das travas. Não alterado.")
    return cfg, avisos, sem_sandbox


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--zonas", default="config/governanca/zonas.txt")
    ap.add_argument("--saida", default=".claude/settings.json")
    ap.add_argument("--allow-write", action="append", dest="allow_write",
                    help="pasta fora do projeto onde o build precisa escrever (repetível)")
    ap.add_argument("--ask-push", action="store_true", help="pede aprovação em git push (interrompe até no modo auto)")
    ap.add_argument("--sem-hook", action="store_true", help="não instala o hook de fim de tarefa")
    ap.add_argument("--verificar", action="store_true", help="não grava; sai com 1 se o arquivo estiver desatualizado")
    a = ap.parse_args()

    zonas = ler_zonas(a.zonas)
    if not zonas:
        print(f"gerar_settings: nenhuma zona em {a.zonas}.", file=sys.stderr)
        return 2
    atual = None
    if os.path.isfile(a.saida):
        try:
            with open(a.saida, encoding="utf-8") as f:
                atual = json.load(f)
        except ValueError as erro:
            print(f"gerar_settings: {a.saida} não é JSON válido ({erro}).", file=sys.stderr)
            return 2
    cfg, avisos, sem_sandbox = montar(zonas, atual, a.allow_write if a.allow_write is not None else ESCRITA_PADRAO,
                                   ask_push=a.ask_push, com_hook=not a.sem_hook)
    for av in avisos:
        print("aviso:", av, file=sys.stderr)
    if sem_sandbox:
        print("aviso: sem proteção no sandbox (só regra Edit): " + ", ".join(sem_sandbox), file=sys.stderr)

    if a.verificar:
        if atual == cfg:
            print("settings.json está de acordo com zonas.txt.")
            return 0
        print("settings.json está desatualizado em relação a zonas.txt. Rode sem --verificar.", file=sys.stderr)
        return 1
    os.makedirs(os.path.dirname(a.saida) or ".", exist_ok=True)
    with open(a.saida, "w", encoding="utf-8") as f:
        json.dump(cfg, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(f"gravado {a.saida}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
