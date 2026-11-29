#!/usr/bin/env python3
"""Verificação leve do MR: dados sensíveis e tamanho acima do teto (bloqueiam); o resto só informa.

Uso:
  python3 scripts/governanca/verificar_mr.py                 # diff contra a base do MR
  python3 scripts/governanca/verificar_mr.py --base <ref>    # base explícita
  python3 scripts/governanca/verificar_mr.py --tudo          # todos os arquivos versionados (auditoria)
  python3 scripts/governanca/verificar_mr.py --modo aviso    # nunca falha (exit 3 se achar algo)
  python3 scripts/governanca/verificar_mr.py --saida resumo.md
  python3 scripts/governanca/verificar_mr.py --so-acionavel  # só o que o autor precisa corrigir (usado pelo hook)

Código de saída:
  0  nada a apontar
  1  dado sensível de alta confiança no diff, MR acima do teto de tamanho sem o rótulo `tamanho:excecao`,
     ou verificação removida (teste apagado, menos testes que antes, teste novo ignorado) sem o rótulo `teste:excecao`
  2  erro de uso (não achou a base do diff, não é repositório git)
  3  pontos de atenção para o revisor (no GitLab: allow_failure: { exit_codes: 3 })

O que olha
  - Dados sensíveis adicionados: chaves privadas, tokens de formato conhecido, URLs com senha,
    arquivos de chave/keystore/.env (alta confiança: falha) e atribuições do tipo
    senha = "...", logs de campo sensível (heurística: só avisa). Nunca imprime o valor.
  - Tamanho: linhas e arquivos de produção (sem testes, sem arquivos gerados, travas e dumps de API;
    renomeações puras não contam; remover um arquivo inteiro conta 1 linha). Acima do alvo avisa;
    acima do teto falha, a não ser que uma pessoa ponha o rótulo `tamanho:excecao` no MR.
  - Raio de impacto: zonas (config/governanca/zonas.txt), módulos tocados, API pública,
    dependências, supressões.
  - Verificação removida (bloqueia): arquivo de teste apagado (mover ou renomear não conta), menos testes
    no diff do que antes, marcador de ignorar (`@Ignore`, `@Disabled`, `skip`) a mais em teste que já existia.
    Uma pessoa libera com o rótulo `teste:excecao`; GOVERNANCA_TESTES=aviso desliga só este bloqueio.
  - Verificação enfraquecida (só informa): asserção perdida, teste ignorado em arquivo novo,
    baseline de lint ou detekt que cresceu, asserção que nunca falha.
  - Código sem dono ou de mentira (só informa): `TODO()` e "não implementado" novos, TODO ou FIXME sem ticket.
  - Erro escondido (só informa): `catch` vazio, `except: pass`, `printStackTrace()`, `runCatching` com o
    resultado ignorado, espera fixa (`Thread.sleep`, `delay(<número>)`).
    Cada aviso diz o que fazer. Só vale para linhas adicionadas; `governanca:ok` numa linha a dispensa.

Limites (variáveis de ambiente, com o padrão): ALVO_LINHAS=200, TETO_LINHAS=400, ALVO_ARQUIVOS=8,
TETO_ARQUIVOS=15, TETO_TOTAL=800 (produção mais testes). GOVERNANCA_TAMANHO=aviso desliga só o bloqueio
de tamanho (escolha da equipe; o padrão é bloquear).

Configuração opcional:
  config/governanca/zonas.txt            linhas "vermelha|amarela <glob> [negar|perguntar]"
  config/governanca/dados-sensiveis.txt  linhas "padrao <nome> <regex>", "campo <nome>", "ignorar <glob>"
Linha com o marcador `governanca:ok` (em comentário) é ignorada pela busca de dados sensíveis.
Só biblioteca padrão do Python 3.8+ e git.
"""
import argparse
import os
import re
import subprocess
import sys
from collections import OrderedDict

ZONAS = "config/governanca/zonas.txt"
CFG_SENSIVEIS = "config/governanca/dados-sensiveis.txt"
MARCADOR_OK = "governanca:ok"
ALVO_LINHAS = int(os.environ.get("ALVO_LINHAS", "200"))
TETO_LINHAS = int(os.environ.get("TETO_LINHAS", "400"))
ALVO_ARQUIVOS = int(os.environ.get("ALVO_ARQUIVOS", "8"))
TETO_ARQUIVOS = int(os.environ.get("TETO_ARQUIVOS", "15"))
TETO_TOTAL = int(os.environ.get("TETO_TOTAL", "800"))
ROTULO_EXCECAO = "tamanho:excecao"
ROTULO_TESTES = "teste:excecao"
TAMANHO_MAX = 2_000_000
# Arquivos que não entram na conta de tamanho: gerados, travas de dependência, baselines e dumps de API
# (o dump de API é tratado à parte, em "API pública mudou").
NAO_CONTA = re.compile(
    r"(?:^|/)(?:build|generated|\.gradle|__snapshots__|node_modules)/|"
    r"(?:\.lock|lockfile|package-lock\.json|verification-metadata\.xml|-baseline\.xml|\.api|\.min\.js|\.pb\.[a-z]+)$")

# ---------- git ----------


def git(*args, check=True):
    r = subprocess.run(["git", *args], capture_output=True)
    if check and r.returncode != 0:
        raise RuntimeError(r.stderr.decode("utf-8", "replace").strip() or "git falhou")
    return r.stdout.decode("utf-8", "replace")


def descobrir_base(explicita):
    if explicita:
        return explicita
    if os.environ.get("CI_MERGE_REQUEST_DIFF_BASE_SHA"):
        return os.environ["CI_MERGE_REQUEST_DIFF_BASE_SHA"]
    alvo = os.environ.get("CI_MERGE_REQUEST_TARGET_BRANCH_NAME") or os.environ.get("GITHUB_BASE_REF") or ""
    candidatos = []
    if alvo:
        candidatos += ["origin/" + alvo, alvo]
    ref = git("symbolic-ref", "--quiet", "--short", "refs/remotes/origin/HEAD", check=False).strip()
    if ref:
        candidatos.append(ref)
    candidatos += ["origin/main", "origin/master", "origin/develop", "main", "master", "develop"]
    for c in candidatos:
        r = subprocess.run(["git", "merge-base", "HEAD", c], capture_output=True, text=True)
        if r.returncode == 0 and r.stdout.strip():
            return r.stdout.strip()
    return None


def e_binario(dados):
    return b"\0" in dados[:8192]


def ler_texto(caminho):
    try:
        if os.path.getsize(caminho) > TAMANHO_MAX:
            return None
        with open(caminho, "rb") as f:
            dados = f.read()
    except OSError:
        return None
    if e_binario(dados):
        return None
    return dados.decode("utf-8", "replace")


def ler_diff(base):
    """caminho -> {status, add:[(n, texto)], rem:[(n, texto)]}; inclui arquivos ainda não rastreados."""
    arquivos = OrderedDict()
    for linha in git("diff", "--name-status", "--no-renames", base).splitlines():
        status, _, cam = linha.partition("\t")
        if cam:
            arquivos[cam] = {"status": status[:1], "add": [], "rem": []}
    saida = git("diff", "-U0", "--no-color", "--no-renames", base)
    antigo = novo = cam = None
    n_old = n_new = 0
    em_hunk = False
    for linha in saida.splitlines():
        if linha.startswith("diff --git"):
            em_hunk, antigo, novo, cam = False, None, None, None
        elif not em_hunk and linha.startswith("--- "):
            antigo = linha[6:] if linha.startswith("--- a/") else None
        elif not em_hunk and linha.startswith("+++ "):
            novo = linha[6:] if linha.startswith("+++ b/") else None
            cam = novo or antigo
        elif linha.startswith("@@"):
            em_hunk = True
            m = re.match(r"@@ -(\d+)(?:,\d+)? \+(\d+)", linha)
            if m:
                n_old, n_new = int(m.group(1)), int(m.group(2))
        elif em_hunk and cam in arquivos:
            if linha.startswith("+"):
                arquivos[cam]["add"].append((n_new, linha[1:]))
                n_new += 1
            elif linha.startswith("-"):
                arquivos[cam]["rem"].append((n_old, linha[1:]))
                n_old += 1
    for cam in git("ls-files", "--others", "--exclude-standard", "-z").split("\0"):
        if cam and cam not in arquivos and os.path.isfile(cam):
            texto = ler_texto(cam)
            if texto is not None:
                arquivos[cam] = {"status": "A", "add": list(enumerate(texto.splitlines(), 1)), "rem": []}
    return arquivos


def origens_de_renomeacao(base):
    """Nomes antigos de arquivos movidos ou renomeados (git -M): não são arquivos apagados."""
    antigos = set()
    partes = git("diff", "--name-status", "-M", "-z", base, check=False).split("\0")
    i = 0
    while i < len(partes):
        st = partes[i]
        i += 1
        if st[:1] in ("R", "C") and i + 1 < len(partes):
            if st[:1] == "R":
                antigos.add(partes[i])
            i += 2
        elif st:
            i += 1
    return antigos


def reaparece_em_outro(cam, info, arquivos):
    """Arquivo apagado cujo conteúdo (90% ou mais das linhas) aparece num arquivo adicionado: foi movido.
    Cobre o mover sem `git add`, que o git não mostra como renomeação."""
    antigas = [t.strip() for _, t in info["rem"] if t.strip()]
    if not antigas:
        return False
    for outro, o in arquivos.items():
        if outro == cam or o["status"] != "A":
            continue
        novas = [t.strip() for _, t in o["add"] if t.strip()]
        pool = list(novas)
        achadas = 0
        for t in antigas:
            if t in pool:
                pool.remove(t)
                achadas += 1
        if achadas >= 0.9 * len(antigas):
            return True
    return False


def ler_tudo():
    arquivos = OrderedDict()
    lista = git("ls-files", "-z").split("\0") + git("ls-files", "--others", "--exclude-standard", "-z").split("\0")
    for cam in lista:
        if not cam or not os.path.isfile(cam):
            continue
        texto = ler_texto(cam)
        arquivos[cam] = {"status": "A", "add": list(enumerate(texto.splitlines(), 1)) if texto else [], "rem": []}
    return arquivos


# ---------- glob e configuração ----------


def glob_para_regex(glob):
    """Sem '/', casa o nome em qualquer pasta (como .gitignore); com '/', parte da raiz."""
    g = glob.strip()
    ancorado = g.startswith("/")
    g = g.lstrip("/")
    if g.endswith("/"):
        g += "**"
    partes, i = [], 0
    while i < len(g):
        if g.startswith("**/", i):
            partes.append("(?:.*/)?")
            i += 3
        elif g.startswith("**", i):
            partes.append(".*")
            i += 2
        elif g[i] == "*":
            partes.append("[^/]*")
            i += 1
        elif g[i] == "?":
            partes.append("[^/]")
            i += 1
        else:
            partes.append(re.escape(g[i]))
            i += 1
    corpo = "".join(partes)
    if "/" not in g and not ancorado:
        return re.compile(r"(?:^|.*/)" + corpo + r"$")
    return re.compile(r"^" + corpo + r"$")


def carregar_zonas():
    zonas = []
    if os.path.exists(ZONAS):
        with open(ZONAS, encoding="utf-8") as f:
            for linha in f:
                p = linha.split("#", 1)[0].split()
                if len(p) >= 2 and p[0] in ("vermelha", "amarela"):
                    zonas.append((p[0], p[1], glob_para_regex(p[1])))
    return zonas


def carregar_cfg_sensiveis():
    padroes, campos, ignorar = [], set(), []
    if os.path.exists(CFG_SENSIVEIS):
        with open(CFG_SENSIVEIS, encoding="utf-8") as f:
            for linha in f:
                linha = linha.strip()
                if not linha or linha.startswith("#"):
                    continue
                p = linha.split(None, 2)
                if p[0] == "padrao" and len(p) == 3:
                    try:
                        padroes.append((p[1], re.compile(p[2])))
                    except re.error as erro:
                        print(f"aviso: padrão '{p[1]}' inválido em {CFG_SENSIVEIS}: {erro}", file=sys.stderr)
                elif p[0] == "campo" and len(p) >= 2:
                    campos.add(p[1].lower())
                elif p[0] == "ignorar" and len(p) >= 2:
                    ignorar.append(glob_para_regex(p[1]))
    return padroes, campos, ignorar


# ---------- dados sensíveis ----------

ALTA = [
    ("chave privada", re.compile(r"-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-----")),
    ("chave de acesso AWS", re.compile(r"\b(?:AKIA|ASIA)[0-9A-Z]{16}\b")),
    ("token do GitHub", re.compile(r"\bgh[pousr]_[A-Za-z0-9]{36,}\b")),
    ("token do GitLab", re.compile(r"\bglpat-[A-Za-z0-9_\-]{20,}\b")),
    ("chave de API do Google", re.compile(r"\bAIza[0-9A-Za-z_\-]{35}\b")),
    ("token do Slack", re.compile(r"\bxox[abprs]-[A-Za-z0-9\-]{10,}\b")),
    ("chave secreta de produção (sk/rk_live)", re.compile(r"\b[sr]k_live_[0-9A-Za-z]{20,}\b")),
    ("JWT", re.compile(r"\beyJ[A-Za-z0-9_\-]{10,}\.eyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\b")),
]
URL_CREDENCIAL = re.compile(r"[A-Za-z][A-Za-z0-9+.\-]*://[^\s/:@\"'<>${}]+:(?P<senha>[^\s/@\"'<>${}]{3,})@[^\s/\"']+")
ARQUIVO_SECRETO = re.compile(
    r"(?:^|/)(?:\.env(?:\.(?!example$|sample$|template$|dist$)[^/]*)?|[^/]+\.(?:jks|keystore|p12|pfx|ppk)|keystore\.properties)$")
ATRIBUICAO = re.compile(
    r"(?i)(?P<chave>[\w.\-]*(?:password|passwd|pwd|senha|secret|segredo|api[_\-]?key|apikey|access[_\-]?token|"
    r"auth[_\-]?token|private[_\-]?key|storepassword|keypassword)[\w.\-]*)[\"'`]?\s*(?:=>|=|:)\s*"
    r"(?P<aspas>[\"'`]?)(?P<valor>[^\s\"'`,;)\]}]{6,})")
EXT_CONFIG = (".properties", ".env", ".yml", ".yaml", ".toml", ".ini", ".cfg", ".conf", ".json", ".xml", ".txt")
FALSOS = {"changeme", "change-me", "example", "exemplo", "placeholder", "dummy", "senha", "password", "secret",
          "segredo", "token", "null", "none", "true", "false", "todo", "xxxxxx", "test", "teste", "sample",
          "yourpassword", "suasenha", "undefined", "empty", "vazio", "string", "boolean"}
REFERENCIA_CODIGO = re.compile(
    r"getenv|System\.|BuildConfig|process\.env|os\.environ|findProperty|providers\.|properties\[|"
    r"getProperty|\.get\(|env\(|secrets\.|Secret\(|stringResource|R\.string", re.I)
CHAMADA_LOG = re.compile(
    r"\b(?:Log\.[vdiwe]|Timber\.[vdiwe]|println|print|logger\.\w+|log\.\w+|LOGGER\.\w+|console\.\w+|logging\.\w+)\s*\(")
CAMPOS_LOG = {"password", "passwd", "senha", "secret", "segredo", "apikey", "authorization", "privatekey",
              "accesstoken", "refreshtoken", "authtoken"}
SEGUROS_LOG = {"masked", "mascarado", "mascarada", "hash", "hashed", "length", "size", "isempty", "isblank",
               "redacted", "count", "mask"}
IDENT = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
PARTES = re.compile(r"[A-Z]?[a-z]+|[A-Z]+(?![a-z])|[0-9]+")
STRING = re.compile(r"\"(?:[^\"\\]|\\.)*\"|'(?:[^'\\]|\\.)*'")
INTERPOLA = re.compile(r"\$\{([^}]*)\}|\$([A-Za-z_]\w*)|\{([A-Za-z_][\w.]*)\}")
USO_SEGURO = re.compile(r"\s*[?!]*\.\s*(?:length|size|isEmpty|isBlank|isNullOrEmpty|isNullOrBlank|count|hashCode)\b")


def valor_parece_segredo(valor, aspas, linha_resto, de_config):
    if not aspas and not de_config:
        return False  # em código, sem aspas é referência a variável
    if re.match(r"^[$<{%@\[]", valor):
        return False
    if REFERENCIA_CODIGO.search(linha_resto):
        return False
    if valor.lower() in FALSOS or re.match(r"(?i)^(your|seu|sua|minha|insira|put|insert|replace)[_\-]", valor):
        return False
    if re.fullmatch(r"[A-Z][A-Z0-9_]*", valor) and not re.search(r"\d", valor):
        return False  # nome de constante
    if re.fullmatch(r"(?i)[*x•._\-]+", valor):
        return False
    return True


def campo_sensivel_em_log(linha, campos_extra):
    m = CHAMADA_LOG.search(linha)
    if not m:
        return None
    resto = linha[m.end():]
    resto = STRING.sub(
        lambda s: " " + " ".join(a or b or c for a, b, c in INTERPOLA.findall(s.group(0))) + " ", resto)
    alvo = CAMPOS_LOG | campos_extra
    for m_id in IDENT.finditer(resto):
        ident = m_id.group(0)
        partes = [p.lower() for p in PARTES.findall(ident)]
        if SEGUROS_LOG.intersection(partes) or any(s in ident.lower() for s in SEGUROS_LOG):
            continue
        if USO_SEGURO.match(resto[m_id.end():m_id.end() + 40]):
            continue  # password.length, token.hashCode(): não expõe o valor
        pares = {a + b for a, b in zip(partes, partes[1:])}
        achado = alvo.intersection(set(partes) | pares | {ident.lower()})
        if achado:
            return sorted(achado)[0]
    return None


def buscar_sensiveis(arquivos, cfg):
    """Retorna (altos, avisos); cada item é (caminho, linha, descrição). Nunca inclui o valor."""
    padroes, campos, ignorar = cfg
    altos, avisos = [], []
    for cam, info in arquivos.items():
        if any(rx.match(cam) for rx in ignorar):
            continue
        if info["status"] != "D" and ARQUIVO_SECRETO.search(cam):
            altos.append((cam, 0, "arquivo de chave, keystore ou .env versionado"))
        de_config = cam.lower().endswith(EXT_CONFIG)
        for n, texto in info["add"]:
            if MARCADOR_OK in texto:
                continue
            achou = False
            for nome, rx in ALTA:
                m = rx.search(texto)
                if m and not m.group(0).endswith("EXAMPLE"):
                    altos.append((cam, n, nome))
                    achou = True
                    break
            if achou:
                continue
            m = URL_CREDENCIAL.search(texto)
            if m and m.group("senha").lower() not in FALSOS:
                altos.append((cam, n, "URL com usuário e senha"))
                continue
            for nome, rx in padroes:
                if rx.search(texto):
                    altos.append((cam, n, f"padrão do projeto: {nome}"))
                    achou = True
                    break
            if achou:
                continue
            m = ATRIBUICAO.search(texto)
            if m and valor_parece_segredo(m.group("valor"), m.group("aspas"), texto[m.start("aspas"):], de_config):
                avisos.append((cam, n, f"possível segredo em '{m.group('chave')}' (confira)"))
                continue
            campo = campo_sensivel_em_log(texto, campos)
            if campo:
                avisos.append((cam, n, f"log registra '{campo}'"))
    return altos, avisos


# ---------- raio de impacto ----------

MARCADORES_MODULO = {"build.gradle", "build.gradle.kts", "pom.xml", "package.json", "pyproject.toml", "go.mod",
                     "Cargo.toml"}
API_PUBLICA = re.compile(r"(?:^|/)api/[^/]+\.(?:api|abi)$|\.klib\.api$")
ARQ_DEPENDENCIA = re.compile(
    r"(?:^|/)(?:libs\.versions\.toml|[^/]*\.gradle(?:\.kts)?|gradle/verification-metadata\.xml|package\.json|"
    r"requirements[^/]*\.txt|pyproject\.toml|go\.mod|pom\.xml)$")
LINHA_DEPENDENCIA = re.compile(
    r"(?:implementation|api|compileOnly|runtimeOnly|testImplementation|androidTestImplementation|kapt|ksp|"
    r"classpath|platform)\s*\(|^\s*[A-Za-z0-9_.\-]+\s*=\s*\{?\s*(?:module|group|id)\s*=|maven\s*[({]|mavenLocal|"
    r"jcenter|\"dependencies\"|\"devDependencies\"|^\s*\"[@A-Za-z0-9_./\-]+\"\s*:\s*\"[~^0-9]")
SUPRESSAO = re.compile(
    r"@Suppress\(|@file:Suppress|@SuppressLint\(|@SuppressWarnings\(|noinspection|ktlint-disable|detekt:disable|"
    r"eslint-disable|#\s*noqa|#\s*type:\s*ignore|//\s*nolint")
ARQ_TESTE = re.compile(
    r"(?:^|/)(?:src/test/|src/androidTest/|src/testDebug/|test/|tests/|__tests__/)|(?:Test|Tests|Spec)\.(?:kt|java)$|"
    r"\.(?:test|spec)\.[jt]sx?$|(?:^|/)test_[^/]*\.py$")
ASSERCAO = re.compile(r"assert|verify\(|expect\(|should[A-Z]|shouldBe|check\(|require\(")
IGNORADO = re.compile(r"@Ignore|@Disabled|\.skip\(|\bxit\(|@pytest\.mark\.skip")
TESTE_DECL = re.compile(
    r"@Test\b|@ParameterizedTest\b|@RepeatedTest\b|@TestFactory\b|^\s*(?:async\s+)?def\s+test_|"
    r"^\s*(?:it|test)\s*\(\s*[\"'`]")

# Sinais em linhas adicionadas: verificação enfraquecida, código de mentira, erro escondido.
# Só informam (exit 3). São raros e de forma fixa, por isso dão poucos alarmes falsos.
# A linha com o marcador `governanca:ok` (num comentário) é ignorada.
EXT_CODIGO = (".kt", ".kts", ".java", ".py", ".ts", ".tsx", ".js", ".jsx", ".go", ".c", ".h", ".cpp", ".cc", ".swift")
EXT_JVM = (".kt", ".kts", ".java")
BASELINE = re.compile(r"(?:^|/)[^/]*baseline[^/]*\.xml$")
ENTRADA_BASELINE = re.compile(r"<ID>|<issue\b")
ASSERCAO_TRIVIAL = re.compile(
    r"\bassert(?:True)?\s*\(\s*true\s*[,)]|\bassertFalse\s*\(\s*false\s*[,)]|^\s*assert\s+True\b|"
    r"\bassertEquals\s*\(\s*([\w.\"']+)\s*,\s*\1\s*[,)]")
STUB_TODO = re.compile(r"(?<![\w.])TODO\s*\(")  # Kotlin: TODO("...") lança NotImplementedError
STUB_ERRO = re.compile(
    r"\bNotImplementedError\s*\(|\bthrow\s+(?:new\s+)?UnsupportedOperationException\s*\(\s*\"[^\"]*"
    r"(?:not (?:yet )?implemented|n[ãa]o implementad)", re.I)
PENDENCIA = re.compile(r"(?://|#|/\*|^\s*\*).*\b(?:TODO|FIXME|STOPSHIP)\b")
TICKET = re.compile(r"\b[A-Z][A-Z0-9]+-\d+\b|#\d+|https?://")
CATCH_VAZIO = re.compile(r"\bcatch\s*(?:\([^)]*\))?\s*\{\s*(?:/\*.*?\*/|//.*)?\s*\}")
CATCH_ABRE = re.compile(r"\bcatch\s*(?:\([^)]*\))?\s*\{\s*(?://.*|/\*.*\*/)?\s*$")
EXCEPT_PASS = re.compile(r"^\s*except\b[^:]*:\s*(?:pass|\.\.\.)\b")
EXCEPT_ABRE = re.compile(r"^\s*except\b[^:]*:\s*(?:#.*)?$")
PRINT_STACK = re.compile(r"\.printStackTrace\s*\(")
RUN_CATCHING = re.compile(r"^\s*runCatching\b")
RESULTADO_TRATADO = re.compile(r"\.(?:onFailure|getOrThrow|fold|recover|recoverCatching|exceptionOrNull|getOrElse|mapCatching)\b")
ESPERA_BLOQUEANTE = re.compile(r"\b(?:Thread\.sleep|SystemClock\.sleep|TimeUnit\.\w+\.sleep|time\.sleep)\s*\(")
ESPERA_DELAY = re.compile(r"(?<![\w.])delay\s*\(\s*\d")

S_VERIFICACAO = "Verificação enfraquecida?"
ACIONAVEL = ("Verificação enfraquecida?", "Código sem dono", "Erro escondido", "Tamanho do MR", "Supressões novas")
S_BLOQUEIO_TAMANHO = "Tamanho do MR: acima do teto, divida antes do merge"
S_BLOQUEIO_TESTES = "Verificação removida: restaure antes do merge"
S_STUB = "Código sem dono ou de mentira"
S_ERRO = "Erro escondido em vez de tratado"
# chave -> (seção, o que fazer). A mensagem diz a ação, não só o problema.
SINAIS = {
    "assercao_trivial": (S_VERIFICACAO, "asserção que nunca falha: troque por uma que prove o comportamento"),
    "stub_todo": (S_STUB, "`TODO()` lança erro quando executado: implemente, ou tire a chamada e diga no plano do MR o que falta"),
    "stub_erro": (S_STUB, "lança \"não implementado\": implemente, ou não inclua esse caminho no MR"),
    "pendencia": (S_STUB, "pendência sem número de ticket: ponha o ticket (ex.: `// TODO(ABC-123): ...`) ou resolva agora"),
    "catch_vazio": (S_ERRO, "`catch` vazio engole o erro: trate, propague ou registre; se ignorar é intencional, "
                            "diga o motivo num comentário e ponha `governanca:ok`"),
    "except_pass": (S_ERRO, "`except` que só faz `pass` engole o erro: trate, propague ou registre; se ignorar é "
                            "intencional, diga o motivo num comentário e ponha `governanca:ok`"),
    "print_stack": (S_ERRO, "`printStackTrace()` só imprime e segue: propague o erro ou use o logger do projeto"),
    "run_catching": (S_ERRO, "`runCatching` com o resultado ignorado: use `.onFailure { }`, `.getOrThrow()` ou `.fold()`"),
    "espera_fixa": (S_ERRO, "espera fixa: se espera um evento ou resultado, use callback, await ou Flow; "
                            "se é retry com intervalo, nomeie a constante e explique"),
}


def modulos(arquivos):
    dirs = {os.path.dirname(c) for c in git("ls-files", "-z").split("\0") if os.path.basename(c) in MARCADORES_MODULO}
    dirs |= {os.path.dirname(c) for c in arquivos if os.path.basename(c) in MARCADORES_MODULO}

    def de(cam):
        d = os.path.dirname(cam)
        while d:
            if d in dirs:
                return d
            d = os.path.dirname(d)
        return "(raiz)"

    return {cam: de(cam) for cam in arquivos}


def medir_tamanho(arquivos, base):
    """Conta o que um humano precisa ler. Retorna um dict com produção, testes e o que ficou de fora."""
    por_arquivo = {}
    nomes_antigos = set()
    if base:
        partes = git("diff", "--numstat", "-M", "-z", base, check=False).split("\0")
        i = 0
        while i < len(partes):
            p = partes[i]
            i += 1
            if not p:
                continue
            campos = p.split("\t", 2)
            if len(campos) < 3:
                continue
            add, rem, cam = campos
            if cam == "" and i + 1 < len(partes):  # renomeação: os dois nomes vêm nos próximos campos
                nomes_antigos.add(partes[i])
                cam = partes[i + 1]
                i += 2
            por_arquivo[cam] = 0 if add == "-" else int(add) + int(rem)
    for cam, info in arquivos.items():  # arquivos novos ainda não rastreados
        if cam not in nomes_antigos:
            por_arquivo.setdefault(cam, len(info["add"]) + len(info["rem"]))
    for cam in nomes_antigos:  # o nome antigo de uma renomeação não é um arquivo apagado
        por_arquivo.pop(cam, None)
    mods = modulos(arquivos)
    r = {"prod_linhas": 0, "prod_arquivos": 0, "teste_linhas": 0, "teste_arquivos": 0,
         "fora": 0, "por_modulo": {}}
    for cam, linhas in por_arquivo.items():
        info = arquivos.get(cam, {"status": "M"})
        if NAO_CONTA.search(cam):
            r["fora"] += 1
            continue
        if info["status"] == "D":
            linhas = 1  # apagar um arquivo inteiro se revisa de relance
        if linhas == 0:
            continue  # renomeação pura ou arquivo binário
        if ARQ_TESTE.search(cam):
            r["teste_linhas"] += linhas
            r["teste_arquivos"] += 1
        else:
            r["prod_linhas"] += linhas
            r["prod_arquivos"] += 1
            m = mods.get(cam, "(raiz)")
            r["por_modulo"][m] = r["por_modulo"].get(m, 0) + linhas
    r["total_linhas"] = r["prod_linhas"] + r["teste_linhas"]
    return r


def avaliar_tamanho(t):
    """Retorna (texto do resumo, passou_do_alvo, passou_do_teto)."""
    acima_alvo = t["prod_linhas"] > ALVO_LINHAS or t["prod_arquivos"] > ALVO_ARQUIVOS
    acima_teto = (t["prod_linhas"] > TETO_LINHAS or t["prod_arquivos"] > TETO_ARQUIVOS
                  or t["total_linhas"] > TETO_TOTAL)
    texto = (f"produção: {t['prod_linhas']} linha(s) em {t['prod_arquivos']} arquivo(s) "
             f"(alvo {ALVO_LINHAS} e {ALVO_ARQUIVOS}; teto {TETO_LINHAS} e {TETO_ARQUIVOS}); "
             f"testes: {t['teste_linhas']} linha(s) em {t['teste_arquivos']} arquivo(s) "
             f"(teto do total: {TETO_TOTAL}); {t['fora']} arquivo(s) gerado(s) ou de trava não contados")
    return texto, acima_alvo, acima_teto


def fora_de_comentario(texto, pos):
    """False se a posição está depois de `//` ou `/*`, numa linha de bloco de comentário ou dentro de aspas."""
    antes = texto[:pos]
    return ("//" not in antes and "/*" not in antes and not antes.lstrip().startswith("*")
            and antes.count('"') % 2 == 0)


def proxima_linha_de_codigo(add, i):
    """Texto da próxima linha adicionada, seguida e que não seja só comentário; None se não houver."""
    ant = add[i][0]
    for n, t in add[i + 1:]:
        if n != ant + 1:
            return None
        if not t.strip().startswith(("//", "/*", "*", "#")):
            return t.strip()
        ant = n
    return None


def sinais_de_codigo(cam, info):
    """Linhas adicionadas que enfraquecem a verificação, deixam código de mentira ou escondem erro.
    Retorna {chave de SINAIS: [números de linha]}. Só código; ignora a linha com `governanca:ok`."""
    achados = OrderedDict()
    baixo = cam.lower()
    if info["status"] == "D" or NAO_CONTA.search(cam) or not baixo.endswith(EXT_CODIGO):
        return achados
    teste = bool(ARQ_TESTE.search(cam))
    jvm = baixo.endswith(EXT_JVM)
    kotlin = baixo.endswith((".kt", ".kts"))
    python = baixo.endswith(".py")
    add = info["add"]

    def marca(chave, n):
        achados.setdefault(chave, []).append(n)

    for i, (n, t) in enumerate(add):
        if MARCADOR_OK in t:
            continue
        if ESPERA_BLOQUEANTE.search(t) and fora_de_comentario(t, ESPERA_BLOQUEANTE.search(t).start()):
            marca("espera_fixa", n)
        if teste:
            if ASSERCAO_TRIVIAL.search(t):
                marca("assercao_trivial", n)
            continue  # catch vazio, TODO e delay são comuns e legítimos em teste: só produção daqui em diante
        if ESPERA_DELAY.search(t) and fora_de_comentario(t, ESPERA_DELAY.search(t).start()):
            marca("espera_fixa", n)
        m = STUB_TODO.search(t)
        if kotlin and m and fora_de_comentario(t, m.start()):
            marca("stub_todo", n)
        m = STUB_ERRO.search(t)
        if jvm and m and fora_de_comentario(t, m.start()):
            marca("stub_erro", n)
        if PENDENCIA.search(t) and not TICKET.search(t):
            marca("pendencia", n)
        if jvm or baixo.endswith((".js", ".jsx", ".ts", ".tsx", ".swift", ".go", ".c", ".h", ".cpp", ".cc")):
            if CATCH_VAZIO.search(t):
                marca("catch_vazio", n)
            elif CATCH_ABRE.search(t) and (proxima_linha_de_codigo(add, i) or "").startswith("}"):
                marca("catch_vazio", n)
        if python:
            if EXCEPT_PASS.search(t):
                marca("except_pass", n)
            elif EXCEPT_ABRE.search(t) and (proxima_linha_de_codigo(add, i) or "") in ("pass", "..."):
                marca("except_pass", n)
        if PRINT_STACK.search(t):
            marca("print_stack", n)
        if kotlin and RUN_CATCHING.search(t):
            janela = " ".join(x for _, x in add[i:i + 41])
            if not RESULTADO_TRATADO.search(janela):
                marca("run_catching", n)
    return achados


def resumo_impacto(arquivos, zonas, base=None):
    secoes = OrderedDict()
    bloqueios = []
    mods = modulos(arquivos)
    usados = sorted({m for m in mods.values() if m != "(raiz)"})  # arquivos da raiz não contam como módulo
    t = medir_tamanho(arquivos, base)
    cabecalho = (f"{len(arquivos)} arquivo(s) no diff: {t['prod_linhas']} linha(s) de produção em "
                 f"{t['prod_arquivos']} arquivo(s), {t['teste_linhas']} de teste em {t['teste_arquivos']}; "
                 f"{len(usados)} módulo(s): {', '.join(usados) if usados else '-'}")

    def add(secao, texto):
        secoes.setdefault(secao, []).append(texto)

    rotulos = {x.strip() for x in os.environ.get("CI_MERGE_REQUEST_LABELS", "").split(",")}
    movidos = origens_de_renomeacao(base) if base else set()
    verificacao_removida = []  # (arquivo, mensagem): bloqueia, a não ser que uma pessoa libere
    testes_a_menos = 0
    for cam, info in arquivos.items():
        casadas = {z[0] for z in zonas if z[2].match(cam)}
        if "vermelha" in casadas:  # vermelha vale mais que amarela quando as duas casam
            add("Zona vermelha: decisão de pessoa", f"`{cam}` ({info['status']})")
        elif "amarela" in casadas:
            add("Zona amarela: plano e revisão atenta", f"`{cam}` ({info['status']})")

    if len(usados) > 1:
        add("Mais de um módulo", "tocados: " + ", ".join(usados) + " (confirme que o plano previa isso)")
    for cam, info in arquivos.items():
        if API_PUBLICA.search(cam):
            add("API pública mudou", f"`{cam}`: confira se a mudança de contrato é intencional")
        if info["status"] != "D" and ARQ_DEPENDENCIA.search(cam):
            deps = [t for _, t in info["add"] + info["rem"] if LINHA_DEPENDENCIA.search(t)]
            if deps:
                add("Dependências ou repositórios", f"`{cam}`: confira grupo, artefato, versão e repositório oficial")
        if info["status"] != "D":
            sup = [n for n, t in info["add"] if SUPRESSAO.search(t)]
            if sup:
                add("Supressões novas", f"`{cam}`: linha(s) {', '.join(map(str, sup[:5]))}")
        if ARQ_TESTE.search(cam):
            if info["status"] == "D":
                if cam not in movidos and not reaparece_em_outro(cam, info, arquivos) and not NAO_CONTA.search(cam):
                    verificacao_removida.append(f"`{cam}` foi apagado")
            else:
                testes_a_menos += (sum(bool(TESTE_DECL.search(t)) for _, t in info["rem"])
                                   - sum(bool(TESTE_DECL.search(t)) for _, t in info["add"]))
                perdeu = sum(bool(ASSERCAO.search(t)) for _, t in info["rem"]) - sum(bool(ASSERCAO.search(t)) for _, t in info["add"])
                if perdeu > 0:
                    add(S_VERIFICACAO, f"`{cam}` perde {perdeu} asserção(ões): foi afrouxado? Se o teste estava errado, explique no MR")
                ignorados = (sum(bool(IGNORADO.search(t)) for _, t in info["add"])
                             - sum(bool(IGNORADO.search(t)) for _, t in info["rem"]))
                if ignorados > 0 and info["status"] != "A":
                    verificacao_removida.append(f"`{cam}` ganhou {ignorados} marcador(es) de ignorar em teste que já existia")
                elif ignorados > 0:
                    add(S_VERIFICACAO, f"`{cam}` marca teste ou regra como ignorado: corrija em vez de desligar")
        if info["status"] != "D" and BASELINE.search(cam):
            cresceu = (sum(bool(ENTRADA_BASELINE.search(t)) for _, t in info["add"])
                       - sum(bool(ENTRADA_BASELINE.search(t)) for _, t in info["rem"]))
            if cresceu > 0:
                add(S_VERIFICACAO, f"`{cam}` ganhou {cresceu} entrada(s): a dívida aumentou. Corrija o aviso em vez de aceitá-lo")
        for chave, linhas in sinais_de_codigo(cam, info).items():
            secao, acao = SINAIS[chave]
            add(secao, f"`{cam}` linha(s) {', '.join(map(str, linhas[:5]))}: {acao}")
    if testes_a_menos > 0:
        verificacao_removida.append(f"o MR tem {testes_a_menos} teste(s) a menos do que antes (contando as mudanças de todos os arquivos de teste)")
    if verificacao_removida:
        itens = "; ".join(verificacao_removida[:8])
        acao = ("Corrija o código em vez de remover a verificação. Se o teste estava errado ou o código que ele cobria "
                "saiu do projeto, explique no MR e peça a uma pessoa o rótulo "
                f"`{ROTULO_TESTES}` (o agente não põe esse rótulo).")
        if ROTULO_TESTES in rotulos:
            add(S_VERIFICACAO + " (exceção concedida por uma pessoa)", itens + ". O revisor confirma o motivo.")
        elif os.environ.get("GOVERNANCA_TESTES", "bloqueio") == "bloqueio":
            bloqueios.append((S_BLOQUEIO_TESTES, f"{itens}. {acao}"))
        else:
            add(S_VERIFICACAO + " (modo aviso)", f"{itens}. {acao}")
    texto, acima_alvo, acima_teto = avaliar_tamanho(t)
    if acima_teto and ROTULO_EXCECAO in rotulos:
        add("Tamanho do MR: exceção concedida por uma pessoa", texto + ". O revisor confirma que o motivo é mecânico "
            "(renomeação, geração automática, remoção) e não uma mudança de comportamento grande.")
    elif acima_teto:
        onde = ", ".join(f"{m} ({n})" for m, n in sorted(t["por_modulo"].items(), key=lambda x: -x[1])[:5])
        msg = (texto + (f". Linhas por módulo: {onde}" if onde else "") +
               ". Divida em MRs menores (docs/governanca-ia/mr-em-serie.md). Se a divisão for impossível, "
               f"uma pessoa põe o rótulo `{ROTULO_EXCECAO}` e explica o motivo na descrição.")
        if os.environ.get("GOVERNANCA_TAMANHO", "bloqueio") == "bloqueio":
            bloqueios.append((S_BLOQUEIO_TAMANHO, msg))
        else:
            add("Tamanho do MR: acima do teto (modo aviso)", msg)
    elif acima_alvo:
        add("Tamanho do MR: acima do alvo", texto + ". Se o MR tem mais de um assunto, divida; "
            "senão, explique no MR por que cabe junto.")
    return cabecalho, secoes, bloqueios


# ---------- saída ----------


def montar_relatorio(titulo, cabecalho, secoes, altos, avisos, bloqueios=()):
    linhas = [f"## {titulo}", "", cabecalho or "", ""]
    grupos = OrderedDict()
    for titulo_b, texto_b in bloqueios:
        grupos.setdefault(titulo_b, []).append(texto_b)
    for titulo_b, itens_b in grupos.items():
        linhas.append(f"### {titulo_b}")
        linhas += [f"- {b}" for b in itens_b]
        linhas.append("")
    if altos:
        linhas.append("### Dados sensíveis: corrigir antes do merge")
        linhas += [f"- {c}{':' + str(n) if n else ''}: {d}" for c, n, d in altos]
        linhas.append("")
    if avisos:
        linhas.append("### Possíveis dados sensíveis: confira (use `governanca:ok` num comentário se for falso positivo)")
        linhas += [f"- {c}:{n}: {d}" for c, n, d in avisos[:15]]
        if len(avisos) > 15:
            linhas.append(f"- ... e mais {len(avisos) - 15}")
        linhas.append("")
    for nome, itens in secoes.items():
        linhas.append(f"### {nome}")
        linhas += [f"- {i}" for i in itens[:15]]
        if len(itens) > 15:
            linhas.append(f"- ... e mais {len(itens) - 15}")
        linhas.append("")
    if not altos and not avisos and not secoes and not bloqueios:
        linhas.append("Nada fora do comum.")
    return "\n".join(l for l in linhas).rstrip() + "\n"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base")
    ap.add_argument("--tudo", action="store_true")
    ap.add_argument("--modo", choices=["bloqueio", "aviso"], default=os.environ.get("GOVERNANCA_MODO", "bloqueio"))
    ap.add_argument("--saida")
    ap.add_argument("--so-acionavel", action="store_true",
                    help="mostra só o que o autor precisa corrigir (sem zonas, módulos, API e dependências)")
    a = ap.parse_args()

    try:
        git("rev-parse", "--is-inside-work-tree")
    except RuntimeError:
        print("verificar_mr: execute dentro de um repositório git.", file=sys.stderr)
        return 2

    cfg = carregar_cfg_sensiveis()
    secoes = {}
    bloqueios = []
    if a.tudo:
        arquivos = ler_tudo()
        altos, avisos = buscar_sensiveis(arquivos, cfg)
        rel = montar_relatorio("Varredura de dados sensíveis (todos os arquivos)",
                               f"{len(arquivos)} arquivo(s) lidos", {}, altos, avisos)
    else:
        base = descobrir_base(a.base)
        if not base:
            print("verificar_mr: não achei a base do diff; passe --base <sha|ref>.", file=sys.stderr)
            return 2
        try:
            arquivos = ler_diff(base)
        except RuntimeError as erro:
            print(f"verificar_mr: {erro}", file=sys.stderr)
            return 2
        altos, avisos = buscar_sensiveis(arquivos, cfg)
        cabecalho, secoes, bloqueios = resumo_impacto(arquivos, carregar_zonas(), base)
        if a.so_acionavel:
            secoes = OrderedDict((k, v) for k, v in secoes.items()
                                   if k.startswith(ACIONAVEL) and "exceção concedida" not in k)
        rel = montar_relatorio("Governança de IA: resumo do MR", f"Base `{base[:12]}`: {cabecalho}",
                               secoes, altos, avisos, bloqueios)
    sys.stdout.write(rel)
    if a.saida:
        with open(a.saida, "w", encoding="utf-8") as f:
            f.write(rel)
    if (altos or bloqueios) and a.modo == "bloqueio":
        return 1
    if altos or bloqueios or avisos or secoes:
        return 3
    return 0


if __name__ == "__main__":
    sys.exit(main())
