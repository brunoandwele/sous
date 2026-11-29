#!/usr/bin/env python3
"""Linha de base de métricas a partir do histórico Git (PRE-01, GOV-03). Janela padrão de 30 dias, como no guia do Business Case. Nunca agrupar por pessoa.

Uso:
  python3 scripts/governanca/metricas_baseline.py [--branch main] [--semanas 12]
      [--janela-dias 30] [--saida docs/governanca-ia/metricas-baseline]
      [--plataforma gitlab|github]

Cada commit de primeiro pai na branch principal conta como uma integração (MR com merge
commit ou squash). As métricas do Git são aproximações: tempo de revisão e escapes
vêm da plataforma de MR e do registro do QA. Com --plataforma, o script tenta ler o
tempo da abertura ao merge pelo CLI autenticado (glab ou gh) e segue sem ele se falhar.
"""
import argparse
import datetime as dt
import json
import re
import statistics
import subprocess
import sys

CORRECAO = re.compile(r"\b(fix|fixes|fixed|bug|hotfix|corrig\w*|corre[çc][aã]o|conserta\w*)\b|^revert", re.I)


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def branch_padrao():
    try:
        ref = git("symbolic-ref", "--quiet", "--short", "refs/remotes/origin/HEAD").strip()
        return ref.split("/", 1)[1]
    except subprocess.CalledProcessError:
        for nome in ("main", "master", "develop"):
            if subprocess.run(["git", "rev-parse", "--verify", "--quiet", nome],
                              capture_output=True).returncode == 0:
                return nome
    sys.exit("Não encontrei a branch principal; use --branch.")


def integracoes(branch, desde):
    saida = git("log", "--first-parent", f"--since={desde.isoformat()}",
                "--format=%H%x09%ct%x09%P%x09%s", branch)
    itens = []
    for linha in saida.splitlines():
        sha, ts, pais, assunto = (linha.split("\t", 3) + [""])[:4]
        pais = pais.split()
        base = pais[0] if pais else "4b825dc642cb6eb9a060e54bf8d69288fbee4904"  # árvore vazia
        arquivos, linhas = set(), 0
        for l in git("diff", "--numstat", base, sha).splitlines():
            add, rem, caminho = l.split("\t", 2)
            arquivos.add(caminho)
            if add != "-":
                linhas += int(add) + int(rem)
        itens.append({"sha": sha[:10], "data": int(ts), "assunto": assunto,
                      "merge": len(pais) > 1, "correcao": bool(CORRECAO.search(assunto)),
                      "revert": assunto.lower().startswith("revert"),
                      "arquivos": arquivos, "linhas": linhas})
    return sorted(itens, key=lambda i: i["data"])


def tempos_plataforma(plataforma, desde):
    try:
        if plataforma == "gitlab":
            dados = json.loads(subprocess.run(
                ["glab", "api", f"projects/:id/merge_requests?state=merged&per_page=100"
                 f"&updated_after={desde.isoformat()}T00:00:00Z"],
                capture_output=True, text=True, check=True).stdout)
            pares = [(m["created_at"], m["merged_at"]) for m in dados if m.get("merged_at")]
        else:
            dados = json.loads(subprocess.run(
                ["gh", "api", "repos/{owner}/{repo}/pulls?state=closed&per_page=100"],
                capture_output=True, text=True, check=True).stdout)
            pares = [(p["created_at"], p["merged_at"]) for p in dados if p.get("merged_at")]
        horas = []
        for criado, mesclado in pares:
            a = dt.datetime.fromisoformat(criado.replace("Z", "+00:00"))
            b = dt.datetime.fromisoformat(mesclado.replace("Z", "+00:00"))
            if b.date() >= desde:
                horas.append((b - a).total_seconds() / 3600)
        return horas, None
    except Exception as erro:  # CLI ausente, sem login ou API diferente
        return None, f"{type(erro).__name__}: {erro}"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--branch")
    ap.add_argument("--semanas", type=int, default=12)
    ap.add_argument("--janela-dias", type=int, default=30)
    ap.add_argument("--saida", default="docs/governanca-ia/metricas-baseline")
    ap.add_argument("--plataforma", choices=["gitlab", "github"])
    a = ap.parse_args()

    branch = a.branch or branch_padrao()
    hoje = dt.date.today()
    desde = hoje - dt.timedelta(weeks=a.semanas)
    janela = a.janela_dias * 86400
    itens = integracoes(branch, desde)

    com_correcao, retocadas = 0, 0
    for i, it in enumerate(itens):
        if it["correcao"]:
            continue
        depois = [j for j in itens[i + 1:] if j["data"] - it["data"] <= janela]
        if any(j["arquivos"] & it["arquivos"] for j in depois):
            retocadas += 1
        if any(j["correcao"] and j["arquivos"] & it["arquivos"] for j in depois):
            com_correcao += 1
    funcionais = sum(1 for it in itens if not it["correcao"])
    tamanhos = [it["linhas"] for it in itens]
    r = {
        "gerado_em": hoje.isoformat(), "branch": branch, "periodo_inicio": desde.isoformat(),
        "semanas": a.semanas, "janela_dias": a.janela_dias,
        "integracoes": len(itens), "integracoes_por_semana": round(len(itens) / a.semanas, 2),
        "integracoes_de_correcao": len(itens) - funcionais,
        "reverts": sum(1 for it in itens if it["revert"]),
        "pct_com_correcao_na_janela": round(100 * com_correcao / funcionais, 1) if funcionais else None,
        "pct_arquivos_retocados_na_janela": round(100 * retocadas / funcionais, 1) if funcionais else None,
        "linhas_por_integracao_mediana": statistics.median(tamanhos) if tamanhos else None,
        "pct_integracoes_acima_200_linhas": round(100 * sum(t > 200 for t in tamanhos) / len(tamanhos), 1) if tamanhos else None,
        "pct_integracoes_acima_400_linhas": round(100 * sum(t > 400 for t in tamanhos) / len(tamanhos), 1) if tamanhos else None,
    }
    if a.plataforma:
        horas, erro = tempos_plataforma(a.plataforma, desde)
        if horas:
            horas.sort()
            r["horas_abertura_ate_merge_mediana"] = round(statistics.median(horas), 1)
            r["horas_abertura_ate_merge_p75"] = round(horas[int(0.75 * (len(horas) - 1))], 1)
            r["mrs_lidos_da_plataforma"] = len(horas)
        else:
            r["erro_plataforma"] = erro or "nenhum MR mesclado no período"

    with open(a.saida + ".json", "w", encoding="utf-8") as f:
        json.dump(r, f, ensure_ascii=False, indent=2)
    nomes = {
        "integracoes": "Integrações na branch principal",
        "integracoes_por_semana": "Integrações por semana (vazão)",
        "integracoes_de_correcao": "Integrações de correção (assunto com fix/bug/correção/revert)",
        "reverts": "Reverts",
        "pct_com_correcao_na_janela": f"% de integrações seguidas de correção nos mesmos arquivos em {a.janela_dias} dias (proxy de escape/retrabalho)",
        "pct_arquivos_retocados_na_janela": f"% de integrações cujos arquivos mudaram de novo em {a.janela_dias} dias (churn)",
        "linhas_por_integracao_mediana": "Linhas alteradas por integração (mediana)",
        "pct_integracoes_acima_200_linhas": "% de integrações com mais de 200 linhas (alvo de tamanho)",
        "pct_integracoes_acima_400_linhas": "% de integrações com mais de 400 linhas (teto de tamanho)",
        "horas_abertura_ate_merge_mediana": "Horas da abertura ao merge (mediana)",
        "horas_abertura_ate_merge_p75": "Horas da abertura ao merge (p75)",
        "mrs_lidos_da_plataforma": "MRs lidos da plataforma",
        "erro_plataforma": "Leitura da plataforma falhou",
    }
    with open(a.saida + ".md", "w", encoding="utf-8") as f:
        f.write(f"# Linha de base de métricas\n\nBranch `{branch}`, de {desde.isoformat()} a "
                f"{hoje.isoformat()} ({a.semanas} semanas). Gerado por "
                "`scripts/governanca/metricas_baseline.py`.\n\n| Métrica | Valor |\n| --- | --- |\n")
        for chave, nome in nomes.items():
            if chave in r:
                f.write(f"| {nome} | {r[chave]} |\n")
        f.write("\nAs métricas do Git são aproximações. Tempo de revisão (primeiro pedido de revisão até a "
                "aprovação) e escapes classificados pelo QA vêm da plataforma de MR e do registro de "
                "defeitos; registre-os aqui com a mesma janela.\n")
    print(json.dumps(r, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
