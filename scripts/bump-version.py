#!/usr/bin/env python3
"""Bump de versão sincronizado do A.O.Jarvis (DECIDIDO 7 — Lucas, 2027-01-01).

A regra NÃO é a cada commit: o bump roda quando o Lucas fala para subir a
versão nova, depois da soma das modificações pedidas. Este script sincroniza
os 7 lugares de uma vez para a versão baixada ser rastreável e certa:

  1. app/build.gradle.kts            (versionName / versionCode + 1)
  2. CHANGELOG.md                    (nova seção no topo)
  3. AppReleaseHistory.kt            (nova entrada no topo)
  4. fastlane pt-BR changelogs/<code>.txt
  5. fastlane en-US changelogs/<code>.txt
  6. docs/index.html                 (badge/meta da versão)
  7. workflow de release             (texto de exemplo da tag, se existir)

Uso:
  python3 scripts/bump-version.py 1.15.0 --notes "Estável após teste da beta."
  python3 scripts/bump-version.py 1.16.0b --headline "..." --notes "..." --dry-run

Escolha do número (ordem e grau de importância das alterações):
  correção = patch (1.15.1) | função nova = minor (1.16.0) |
  mudança grande = major (2.0.0) | beta de teste = sufixo b (1.16.0b),
  estável sem b depois da confirmação do Lucas.

versionCode sempre cresce (+1) e a chave de assinatura não muda: o fluxo de
atualização (F-Droid/GitHub Releases) nunca quebra por causa do bump.
"""
import argparse
import re
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION_RE = re.compile(r"^\d+\.\d+\.\d+b?$")


def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")


def current_version() -> tuple[str, int]:
    gradle = read("app/build.gradle.kts")
    name = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    code = re.search(r"versionCode\s*=\s*(\d+)", gradle)
    if not name or not code:
        sys.exit("ERRO: versionName/versionCode não encontrados em app/build.gradle.kts")
    return name.group(1), int(code.group(1))


def plan(new_name: str, headline: str, notes: str) -> dict[Path, str]:
    """Retorna {arquivo: novo conteúdo} sem escrever nada."""
    old_name, old_code = current_version()
    new_code = old_code + 1
    beta = new_name.endswith("b")
    changes: dict[Path, str] = {}

    # 1. app/build.gradle.kts
    gradle = read("app/build.gradle.kts")
    gradle = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{new_name}"', gradle, count=1)
    gradle = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {new_code}", gradle, count=1)
    changes[ROOT / "app/build.gradle.kts"] = gradle

    # 2. CHANGELOG.md — nova seção logo após o cabeçalho (antes da 1ª seção ##)
    changelog = read("CHANGELOG.md")
    label = " (BETA de teste)" if beta else ""
    section = (
        f"## [{new_name}] - Build {new_code}{label}\n"
        f"### Alterado\n- {notes}\n\n---\n\n"
    )
    idx = changelog.find("\n## [")
    if idx == -1:
        sys.exit("ERRO: nenhuma seção '## [' encontrada no CHANGELOG.md")
    changes[ROOT / "CHANGELOG.md"] = changelog[: idx + 1] + section + changelog[idx + 1 :]

    # 3. AppReleaseHistory.kt — nova entrada no topo da lista
    history_rel = "app/src/main/java/com/example/core/AppReleaseHistory.kt"
    history = read(history_rel)
    marker = "val entries: List<AppReleaseEntry> = listOf(\n"
    if marker not in history:
        sys.exit(f"ERRO: marcador de lista não encontrado em {history_rel}")
    esc = lambda s: s.replace("\\", "\\\\").replace('"', '\\"')
    entry = (
        f"        AppReleaseEntry(\n"
        f'            versionName = "{new_name}",\n'
        f"            versionCode = {new_code},\n"
        f'            headline = "{esc(headline)}",\n'
        f"            changes = listOf(\n"
        f'                "{esc(notes)}"\n'
        f"            )\n"
        f"        ),\n"
    )
    changes[ROOT / history_rel] = history.replace(marker, marker + entry, 1)

    # 4/5. fastlane pt-BR e en-US
    prefix = "BETA (teste): " if beta else ""
    for locale in ("pt-BR", "en-US"):
        rel = f"fastlane/metadata/android/{locale}/changelogs/{new_code}.txt"
        changes[ROOT / rel] = f"{prefix}{notes}\n"

    # 6. docs/index.html — troca a versão exibida (badge/meta) pela nova
    index = read("docs/index.html")
    badge_old = f"v{old_name}" + (" (beta)" if old_name.endswith("b") else "")
    badge_new = f"v{new_name}" + (" (beta)" if beta else "")
    if badge_old in index:
        index = index.replace(badge_old, badge_new)
    else:
        index = index.replace(f"v{old_name}", f"v{new_name}")
    changes[ROOT / "docs/index.html"] = index

    # 7. workflow de release — texto de exemplo da tag (docs/ci e .github)
    for rel in ("docs/ci/release-fdroid.yml", ".github/workflows/release-fdroid.yml"):
        path = ROOT / rel
        if path.exists():
            text = path.read_text(encoding="utf-8")
            text = re.sub(r"ex: v\d+\.\d+\.\d+b?", f"ex: v{new_name}", text)
            changes[path] = text

    return changes


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version", help="nova versão, ex.: 1.15.0 (estável) ou 1.16.0b (beta)")
    ap.add_argument("--notes", required=True, help="notas da versão (uma ou mais frases)")
    ap.add_argument("--headline", default=None, help="título curto no histórico do app (padrão: as notas)")
    ap.add_argument("--dry-run", action="store_true", help="mostra o que mudaria, sem escrever")
    args = ap.parse_args()

    if not VERSION_RE.match(args.version):
        sys.exit(f"ERRO: versão inválida '{args.version}' (esperado X.Y.Z ou X.Y.Zb)")
    old_name, old_code = current_version()
    if args.version == old_name:
        sys.exit(f"ERRO: {args.version} já é a versão atual (build {old_code})")

    headline = args.headline or args.notes
    changes = plan(args.version, headline, args.notes)
    print(f"Bump: {old_name} (build {old_code}) -> {args.version} (build {old_code + 1})"
          f"{' [BETA]' if args.version.endswith('b') else ' [ESTÁVEL]'} — {date.today().isoformat()}")
    for path, content in changes.items():
        rel = path.relative_to(ROOT)
        state = "novo" if not path.exists() else (
            "sem mudança" if path.read_text(encoding="utf-8") == content else "atualiza")
        print(f"  {state:12s} {rel}")
    if args.dry_run:
        print("Dry-run: nada foi escrito.")
        return 0
    for path, content in changes.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
    print("Bump aplicado nos 7 lugares. Próximo passo: commit + tag "
          f"v{args.version} (a Action de bump faz isso sozinha, se disparada).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
