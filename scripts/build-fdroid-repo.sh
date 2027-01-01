#!/usr/bin/env bash
# Gerar repositório estático F-Droid válido e íntegro (pacote novo
# com.dazzlly.aojarvis e pacote antigo com.aistudio.openjarvis.vkmqrx
# convivendo no mesmo canal).
#
# Extraído do passo "Gerar repositório estático F-Droid" de
# docs/ci/release-fdroid.yml (2027-01-01): o bloco run: inline passava
# de 21000 caracteres e o GitHub Actions recusava o workflow
# ("expression exceeds 21000 characters", linha 745). O comportamento
# é o mesmo; as entradas vêm por variáveis de ambiente do passo:
# FDROID_KEYSTORE_BASE64, FDROID_KEYSTORE_PASS, FDROID_KEY_PASS,
# APK_FILE, LEGACY_APK_FILE (opcional), APP_VERSION_NAME,
# APP_VERSION_CODE, PURGE_OLD_APKS,
# GH_TOKEN, APK_SHA1, APK_SHA256.
set -euo pipefail
unset LD_PRELOAD SEMMLE_PRELOAD_libtrace CODEQL_EXTRACTOR_JAVA_WIP_DATABASE CODEQL_TRACER_LOG || true
sudo apt-get update -qq
sudo apt-get install -y -qq fdroidserver apksigner aapt python3

export ANDROID_HOME="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

REPO_OWNER="${GITHUB_REPOSITORY%%/*}"
REPO_OWNER_LOWER=$(echo "$REPO_OWNER" | tr '[:upper:]' '[:lower:]')
REPO_NAME="${GITHUB_REPOSITORY##*/}"

RAW_REPO_URL="https://raw.githubusercontent.com/${GITHUB_REPOSITORY}/gh-pages/fdroid/repo"
PAGES_REPO_URL="https://${REPO_OWNER_LOWER}.github.io/${REPO_NAME}/fdroid/repo"

# Extração robusta: só a PRIMEIRA atribuição literal
# (applicationId = "pacote"), ignorando a sobrescrita condicional
# do modo legado (-PlegacyExport=true) que vem depois. Sem isso o
# pipeline esperava o pacote antigo e rejeitava o APK novo
# (quebra da 1.15.3b, 2027-01-01).
APP_ID=$(grep -E '^[[:space:]]*applicationId[[:space:]]*=[[:space:]]*"' "$GITHUB_WORKSPACE/app/build.gradle.kts" | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/')
# Pacote antigo: histórico preservado no repo e APK legado
# (exportar backup) publicado quando for gerado — os dois
# pacotes convivem no mesmo canal F-Droid.
LEGACY_APP_ID="com.aistudio.openjarvis.vkmqrx"
if [ -z "$APP_ID" ]; then
  echo "Erro fatal: applicationId não encontrado em app/build.gradle.kts"
  exit 1
fi
if [ "$APP_ID" != "com.dazzlly.aojarvis" ]; then
  echo "Erro fatal: applicationId atual inesperado: $APP_ID"
  exit 1
fi

rm -rf "$GITHUB_WORKSPACE/fdroid-site"
mkdir -p "$GITHUB_WORKSPACE/fdroid-site/fdroid/repo" "$GITHUB_WORKSPACE/fdroid-site/fdroid/metadata"
cd "$GITHUB_WORKSPACE/fdroid-site/fdroid"

# Clona branch gh-pages anterior apenas para preservar histórico limpo de APKs compatíveis
mkdir -p existing-apks
if [ "$PURGE_OLD_APKS" != "true" ] && git ls-remote --exit-code --heads "https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" gh-pages >/dev/null 2>&1; then
  git clone --depth 1 --branch gh-pages "https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" existing-pages
  if [ -d existing-pages/fdroid/repo ]; then
    cp -n existing-pages/fdroid/repo/*.apk existing-apks/ 2>/dev/null || true
  fi
  rm -rf existing-pages
fi

# Sanitização em Python, aceitando os DOIS pacotes no mesmo canal:
# - Pacote atual (com.dazzlly.aojarvis) e pacote antigo
#   (com.aistudio.openjarvis.vkmqrx) convivem: o histórico do
#   antigo é preservado e o APK legado de exportação é publicado
#   quando gerado, sem um apagar o outro.
# - Dentro de cada pacote: remove APK assinado com certificado
#   diferente do de referência daquele pacote (evita erro de
#   instalação/upgrade) e deduplica versionCode repetido.
# - Usa nome content-addressed com SHA-256 curto (elimina "IOException: Hash not matching" por cache de CDN)
LEGACY_APK_PATH=""
if [ -n "${LEGACY_APK_FILE:-}" ] && [ -f "$GITHUB_WORKSPACE/$LEGACY_APK_FILE" ]; then
  LEGACY_APK_PATH="$GITHUB_WORKSPACE/$LEGACY_APK_FILE"
fi
python3 - "$GITHUB_WORKSPACE/$APK_FILE" "$APP_ID" "$LEGACY_APP_ID" "$APP_VERSION_NAME" "$APP_VERSION_CODE" "$LEGACY_APK_PATH" <<'PYEOF'
import glob, hashlib, os, re, shutil, subprocess, sys

current_apk, expected_app_id, legacy_app_id, current_vname, current_vcode_str, legacy_apk = sys.argv[1:7]
current_vcode = int(current_vcode_str)
allowed_app_ids = {expected_app_id, legacy_app_id}
expected_label = "A.O.Jarvis"

def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()

def inspect_apk(path):
    badging = subprocess.check_output(["aapt", "dump", "badging", path], text=True, stderr=subprocess.STDOUT)
    pkg_m = re.search(r"package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']*)'", badging)
    if not pkg_m:
        return None
    label_m = re.search(r"application-label(?:-[^:]+)?:'([^']+)'", badging)
    label = label_m.group(1) if label_m else ""
    certs = subprocess.check_output(["apksigner", "verify", "--print-certs", path], text=True, stderr=subprocess.STDOUT)
    cert_m = re.search(r"certificate SHA-256 digest:\s*([0-9a-fA-F]+)", certs)
    cert_sha = cert_m.group(1).lower() if cert_m else ""
    return {
        "pkg": pkg_m.group(1),
        "vc": int(pkg_m.group(2)),
        "vn": pkg_m.group(3),
        "label": label,
        "cert": cert_sha,
        "sha256": sha256_file(path),
    }

cur = inspect_apk(current_apk)
if not cur or cur["pkg"] != expected_app_id:
    raise SystemExit(f"Erro fatal: APK atual inválido ou applicationId divergente: {cur}")
print(f"[APK ATUAL] pkg={cur['pkg']} label={cur['label']} v={cur['vn']} (vc={cur['vc']}) cert={cur['cert'][:12]}... sha={cur['sha256'][:12]}")

# APK legado desta execucao (ultima versao do pacote antigo, com
# exportar backup): publicado no mesmo canal, sem apagar o novo.
# versionCode precisa ser maior que qualquer um ja publicado do
# pacote antigo (10039+ via -PlegacyExport=true).
currents = [cur]
if legacy_apk:
    leg = inspect_apk(legacy_apk)
    if not leg or leg["pkg"] != legacy_app_id:
        raise SystemExit(f"Erro fatal: APK legado invalido ou applicationId divergente: {leg}")
    if leg["vc"] < 10039:
        raise SystemExit(f"Erro fatal: APK legado com versionCode {leg['vc']} < 10039; nao atualizaria o app antigo instalado")
    print(f"[APK LEGADO] pkg={leg['pkg']} label={leg['label']} v={leg['vn']} (vc={leg['vc']}) cert={leg['cert'][:12]}... sha={leg['sha256'][:12]}")
    currents.append(leg)
current_vc_by_pkg = {c["pkg"]: c["vc"] for c in currents}

# Certificado de referência POR PACOTE: o antigo e o novo têm
# chaves diferentes e isso é esperado — só descarta quem diverge
# dentro do próprio pacote. Para o pacote sem APK atual (o
# antigo, numa publicação normal), o primeiro APK válido do
# histórico define a referência.
cert_by_pkg = {c["pkg"]: c["cert"] for c in currents}
kept_by_pkg_vc = {}
for old_path in sorted(glob.glob("existing-apks/*.apk")):
    fname = os.path.basename(old_path)
    try:
        info = inspect_apk(old_path)
    except Exception as e:
        print(f"[DESCARTADO - APK corrompido] {fname}: {e}")
        continue
    if not info:
        print(f"[DESCARTADO - badging inválido] {fname}")
        continue
    if info["pkg"] not in allowed_app_ids:
        print(f"[DESCARTADO - package diferente] {fname} ({info['pkg']})")
        continue
    if info["pkg"] == expected_app_id and "openjarvis" in fname.lower():
        print(f"[DESCARTADO - nome antigo no arquivo do pacote novo] {fname}")
        continue
    if info["pkg"] == expected_app_id and info["label"] != expected_label:
        print(f"[DESCARTADO - rótulo/ícone legado '{info['label']}'] {fname}")
        continue
    ref_cert = cert_by_pkg.setdefault(info["pkg"], info["cert"])
    if not info["cert"] or info["cert"] != ref_cert:
        print(f"[DESCARTADO - assinatura incompatível no pacote {info['pkg']}] {fname} ({info['cert'][:12]} != {ref_cert[:12]})")
        continue
    if info["vc"] <= 0:
        print(f"[DESCARTADO - versionCode inválido] {fname} (vc={info['vc']})")
        continue
    if info["pkg"] in current_vc_by_pkg and info["vc"] >= current_vc_by_pkg[info["pkg"]]:
        print(f"[DESCARTADO - substituído pela versão atual vc={current_vc_by_pkg[info['pkg']]}] {fname} (vc={info['vc']})")
        continue
    key = (info["pkg"], info["vc"])
    if key in kept_by_pkg_vc:
        print(f"[DESCARTADO - versionCode duplicado {info['pkg']} vc={info['vc']}] {fname}")
        continue
    kept_by_pkg_vc[key] = (old_path, info)

def out_name_for(info):
    safe_vn = re.sub(r"[^0-9A-Za-z._-]", "", info["vn"]) or str(info["vc"])
    prefix = "A.O.Jarvis-legacy" if info["pkg"] == legacy_app_id else "A.O.Jarvis"
    return f"{prefix}-{safe_vn}-vc{info['vc']}-{info['sha256'][:8]}.apk"

for key in sorted(kept_by_pkg_vc.keys()):
    src_path, info = kept_by_pkg_vc[key]
    out_name = out_name_for(info)
    shutil.copy2(src_path, os.path.join("repo", out_name))
    print(f"[MANTIDO NO HISTÓRICO] {out_name} (pkg={info['pkg']} vc={info['vc']})")

for info, src in [(cur, current_apk)] + ([(currents[1], legacy_apk)] if len(currents) > 1 else []):
    out_name = out_name_for(info)
    shutil.copy2(src, os.path.join("repo", out_name))
    print(f"[PUBLICADO ATUAL] {out_name} (pkg={info['pkg']} vc={info['vc']})")
PYEOF

rm -rf existing-apks

# Ícone oficial final (Tron Data Disc 512x512) no repositório e nos metadados Fastlane
OFFICIAL_ICON="$GITHUB_WORKSPACE/app/src/main/res/drawable/tron_data_disc_transparent.png"
if [ ! -f "$OFFICIAL_ICON" ]; then
  OFFICIAL_ICON="$GITHUB_WORKSPACE/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
fi
cp "$OFFICIAL_ICON" repo-icon.png

mkdir -p "metadata/${APP_ID}/pt-BR/images" "metadata/${APP_ID}/en-US/images"
if [ -d "$GITHUB_WORKSPACE/fastlane/metadata/android" ]; then
  cp -r "$GITHUB_WORKSPACE/fastlane/metadata/android/"* "metadata/${APP_ID}/"
fi
cp "$OFFICIAL_ICON" "metadata/${APP_ID}/pt-BR/images/icon.png"
cp "$OFFICIAL_ICON" "metadata/${APP_ID}/en-US/images/icon.png"

# Metadados explícitos do app para garantir nome oficial, versão sugerida atual e zero vestígios antigos
cat > "metadata/${APP_ID}.yml" <<EOF
Categories:
  - System
  - Internet
License: MIT
AuthorName: A.O.Jarvis
Name: A.O.Jarvis
SourceCode: https://github.com/${GITHUB_REPOSITORY}
IssueTracker: https://github.com/${GITHUB_REPOSITORY}/issues
Changelog: https://github.com/${GITHUB_REPOSITORY}/blob/main/CHANGELOG.md
AutoUpdateMode: None
UpdateCheckMode: None
CurrentVersion: "${APP_VERSION_NAME}"
CurrentVersionCode: ${APP_VERSION_CODE}
EOF

# Pacote antigo no mesmo canal: se houver APK legado no repo
# (histórico preservado ou última versão de exportação), gera os
# metadados dele também, sem CurrentVersion fixo — o F-Droid
# sugere o maior versionCode publicado daquele pacote.
if ls repo/A.O.Jarvis-legacy-*.apk >/dev/null 2>&1; then
  mkdir -p "metadata/${LEGACY_APP_ID}/pt-BR/images" "metadata/${LEGACY_APP_ID}/en-US/images"
  cp "$OFFICIAL_ICON" "metadata/${LEGACY_APP_ID}/pt-BR/images/icon.png"
  cp "$OFFICIAL_ICON" "metadata/${LEGACY_APP_ID}/en-US/images/icon.png"
  cat > "metadata/${LEGACY_APP_ID}.yml" <<EOF
Categories:
  - System
  - Internet
License: MIT
AuthorName: A.O.Jarvis
Name: A.O.Jarvis (antigo)
SourceCode: https://github.com/${GITHUB_REPOSITORY}
IssueTracker: https://github.com/${GITHUB_REPOSITORY}/issues
Changelog: https://github.com/${GITHUB_REPOSITORY}/blob/main/CHANGELOG.md
AutoUpdateMode: None
UpdateCheckMode: None
EOF
  echo "[LEGADO] metadados de ${LEGACY_APP_ID} gerados (APK legado presente no repo)"
fi

# Prepara o keystore PKCS12 estável do índice F-Droid:
# 1) Secrets FDROID_KEYSTORE_BASE64 + FDROID_KEYSTORE_PASS (permanente)
# 2) Cache persistente do GitHub Actions (.fdroid-repo-keystore/keystore.p12)
# 3) Gera uma única vez e grava no cache para manter o mesmo fingerprint SHA-256
KEYSTORE_SOURCE="generated"
if [ -n "$FDROID_KEYSTORE_BASE64" ] && [ -n "$FDROID_KEYSTORE_PASS" ]; then
  printf '%s' "$FDROID_KEYSTORE_BASE64" | tr -d '\n\r ' | base64 -d > keystore.p12
  KS_PASS="$FDROID_KEYSTORE_PASS"
  KEY_PASS="${FDROID_KEY_PASS:-$FDROID_KEYSTORE_PASS}"
  KEY_ALIAS=$(keytool -list -keystore keystore.p12 -storepass "$KS_PASS" 2>/dev/null | awk -F',' '/PrivateKeyEntry/ {print $1; exit}' || true)
  KEY_ALIAS="${KEY_ALIAS:-aojarvis-fdroid}"
  KEYSTORE_SOURCE="secret"
else
  KS_PASS="aojarvis_fdroid_stable_pass"
  KEY_PASS="aojarvis_fdroid_stable_pass"
  KEY_ALIAS="aojarvis-fdroid"
  mkdir -p "$GITHUB_WORKSPACE/.fdroid-repo-keystore"
  if [ -f "$GITHUB_WORKSPACE/.fdroid-repo-keystore/keystore.p12" ]; then
    cp "$GITHUB_WORKSPACE/.fdroid-repo-keystore/keystore.p12" keystore.p12
    KEY_ALIAS=$(keytool -list -keystore keystore.p12 -storepass "$KS_PASS" 2>/dev/null | awk -F',' '/PrivateKeyEntry/ {print $1; exit}' || echo "aojarvis-fdroid")
    KEYSTORE_SOURCE="actions-cache"
  else
    keytool -genkeypair -noprompt \
      -keystore keystore.p12 \
      -storetype PKCS12 \
      -storepass "$KS_PASS" \
      -alias "$KEY_ALIAS" \
      -keypass "$KEY_PASS" \
      -keyalg RSA \
      -keysize 2048 \
      -validity 10000 \
      -dname "CN=A.O.Jarvis F-Droid Repo,O=A.O.Jarvis,C=BR"
    cp keystore.p12 "$GITHUB_WORKSPACE/.fdroid-repo-keystore/keystore.p12"
    KEYSTORE_SOURCE="generated-and-cached"
  fi
fi
chmod 600 keystore.p12

# Extrai o SHA-256 fingerprint do certificado do repositório F-Droid (sem SIGPIPE em set -o pipefail)
FINGERPRINT=$(keytool -list -v -keystore keystore.p12 -storepass "$KS_PASS" -alias "$KEY_ALIAS" 2>/dev/null \
  | awk '/SHA256:/ {sub(/.*SHA256:[[:space:]]*/, ""); gsub(/:/, ""); print toupper($0); exit}')

# Configuração limpa sem mirrors quebrados (evita 404 / Hash not matching)
cat > config.yml <<EOF
repo_url: "${RAW_REPO_URL}"
repo_name: "A.O.Jarvis"
repo_description: "Repositório F-Droid oficial do aplicativo A.O.Jarvis Android (${GITHUB_REPOSITORY})."
repo_icon: "repo-icon.png"
keystore: "keystore.p12"
keystorepass: "${KS_PASS}"
repo_keyalias: "${KEY_ALIAS}"
keypass: "${KEY_PASS}"
repo_maxage: 0
archive_older: 0
EOF
chmod 600 config.yml

# Remove ícones em cache antigos antes de gerar o índice limpo
rm -rf repo/icons repo/icons-*

fdroid update --clean --create-metadata --use-date-from-apk

# Validação estrita de integridade: impede publicar índice vazio, duplicado ou com SHA-256 divergente
if [ ! -s repo/index-v1.jar ] && [ ! -s repo/entry.jar ]; then
  echo "Erro fatal: nenhum índice F-Droid (index-v1.jar ou entry.jar) foi gerado!"
  ls -la repo/
  exit 1
fi

python3 - "$APP_ID" "$APP_VERSION_CODE" <<'PYEOF'
import hashlib, json, os, sys, zipfile

app_id = sys.argv[1]
expected_vc = int(sys.argv[2])

def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()

found_vcs = []

if os.path.exists("repo/index-v2.json"):
    with open("repo/index-v2.json", "r", encoding="utf-8") as f:
        idx2 = json.load(f)
    pkg = idx2.get("packages", {}).get(app_id)
    if not pkg:
        raise SystemExit(f"Erro fatal: {app_id} ausente em repo/index-v2.json")
    versions = pkg.get("versions", {})
    if not versions:
        raise SystemExit("Erro fatal: nenhuma versão encontrada em repo/index-v2.json")
    for vid, vdata in versions.items():
        file_info = vdata["file"]
        rel_name = file_info["name"].lstrip("/")
        disk_path = os.path.join("repo", rel_name)
        if not os.path.isfile(disk_path):
            raise SystemExit(f"Erro fatal: APK listado no índice não existe em disco: {disk_path}")
        actual_sha = sha256_file(disk_path)
        if actual_sha != file_info["sha256"]:
            raise SystemExit(f"Erro fatal: SHA-256 divergente para {rel_name}: {actual_sha} != {file_info['sha256']}")
        vc = int(vdata["manifest"]["versionCode"])
        vn = vdata["manifest"].get("versionName", "")
        found_vcs.append((vc, vn, rel_name, actual_sha))
        print(f"[INDEX-V2 OK] v{vn} (vc={vc}) -> {rel_name} sha256={actual_sha[:16]}...")

    if os.path.exists("repo/entry.jar"):
        with zipfile.ZipFile("repo/entry.jar", "r") as zf:
            entry = json.loads(zf.read("entry.json").decode("utf-8"))
        idx_meta = entry.get("index", {})
        actual_idx_sha = sha256_file("repo/index-v2.json")
        if idx_meta.get("sha256") != actual_idx_sha:
            raise SystemExit(f"Erro fatal: entry.jar aponta para SHA-256 divergente de index-v2.json!")
        print(f"[ENTRY.JAR OK] index-v2.json sha256={actual_idx_sha[:16]}...")

elif os.path.exists("repo/index-v1.jar"):
    with zipfile.ZipFile("repo/index-v1.jar", "r") as zf:
        idx1 = json.loads(zf.read("index-v1.json").decode("utf-8"))
    pkgs = idx1.get("packages", {}).get(app_id, [])
    if not pkgs:
        raise SystemExit(f"Erro fatal: {app_id} ausente em index-v1.json")
    for item in pkgs:
        rel_name = item["apkName"]
        disk_path = os.path.join("repo", rel_name)
        if not os.path.isfile(disk_path):
            raise SystemExit(f"Erro fatal: APK listado no index-v1 não existe: {disk_path}")
        actual_sha = sha256_file(disk_path)
        if actual_sha != item["hash"]:
            raise SystemExit(f"Erro fatal: SHA-256 divergente para {rel_name}")
        vc = int(item["versionCode"])
        vn = item.get("versionName", "")
        found_vcs.append((vc, vn, rel_name, actual_sha))
        print(f"[INDEX-V1 OK] v{vn} (vc={vc}) -> {rel_name} sha256={actual_sha[:16]}...")

vc_list = [x[0] for x in found_vcs]
if len(vc_list) != len(set(vc_list)):
    raise SystemExit(f"Erro fatal: versionCodes duplicados detectados no índice: {vc_list}")
if expected_vc not in vc_list:
    raise SystemExit(f"Erro fatal: versionCode atual ({expected_vc}) não está no índice gerado: {vc_list}")

print(f"[INTEGRIDADE F-DROID VALIDADA] {len(found_vcs)} versão(ões) íntegra(s): {sorted(vc_list)}")
PYEOF

echo "Arquivos gerados em fdroid/repo:"
ls -lh repo/

# Remove arquivos secretos e temporários antes do deploy para gh-pages
rm -f keystore.p12 config.yml repo-icon.png
touch "$GITHUB_WORKSPACE/fdroid-site/.nojekyll"

# Copia o portal oficial do GitHub Pages (docs/) para a raiz do gh-pages sem sobrescrever fdroid/repo
if [ ! -f "$GITHUB_WORKSPACE/docs/index.html" ]; then
  echo "Erro fatal: docs/index.html não encontrado para publicação no GitHub Pages!"
  exit 1
fi
cp -R "$GITHUB_WORKSPACE/docs/." "$GITHUB_WORKSPACE/fdroid-site/"
if [ ! -s "$GITHUB_WORKSPACE/fdroid-site/index.html" ] || [ ! -s "$GITHUB_WORKSPACE/fdroid-site/styles.css" ]; then
  echo "Erro fatal: portal oficial (index.html / styles.css) não foi copiado corretamente para fdroid-site/!"
  exit 1
fi
echo "[GITHUB PAGES OK] Portal oficial copiado de docs/ para fdroid-site/index.html"

# Página auxiliar F-Droid + metadados JSON (incluindo notas da versão) consumidos pelo portal oficial
FDROID_RAW_LINK="fdroidrepos://raw.githubusercontent.com/${GITHUB_REPOSITORY}/gh-pages/fdroid/repo?fingerprint=${FINGERPRINT}"
FDROID_PAGES_LINK="fdroidrepos://${REPO_OWNER_LOWER}.github.io/${REPO_NAME}/fdroid/repo?fingerprint=${FINGERPRINT}"

python3 - "$GITHUB_WORKSPACE" "$APP_VERSION_NAME" "$APP_VERSION_CODE" "$RAW_REPO_URL" "$PAGES_REPO_URL" "$FDROID_RAW_LINK" "$FDROID_PAGES_LINK" "$FINGERPRINT" <<'PYFDROIDMETA'
import html, json, os, sys

ws, vname, vcode, raw_url, pages_url, raw_link, pages_link, fp = sys.argv[1:9]
notes_path = os.path.join(ws, "release-notes-meta.json")
notes_meta = {}
if os.path.isfile(notes_path):
    with open(notes_path, "r", encoding="utf-8") as f:
        notes_meta = json.load(f)

whats_new_pt = notes_meta.get("whatsNewPtBr", f"Atualização A.O.Jarvis v{vname} (build {vcode}).")
whats_new_en = notes_meta.get("whatsNewEnUs", "")

meta = {
    "versionName": vname,
    "versionCode": int(vcode),
    "rawRepoUrl": raw_url,
    "pagesRepoUrl": pages_url,
    "fdroidRawLink": raw_link,
    "fdroidPagesLink": pages_link,
    "fingerprint": fp,
    "whatsNewPtBr": whats_new_pt,
    "whatsNewEnUs": whats_new_en,
}
out_meta = os.path.join(ws, "fdroid-site", "fdroid-meta.json")
with open(out_meta, "w", encoding="utf-8") as f:
    json.dump(meta, f, ensure_ascii=False, indent=2)

fdroid_html = f"""<!DOCTYPE html>
<html lang="pt-BR">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>A.O.Jarvis — Repositório F-Droid</title>
  <style>
    body {{ font-family: system-ui, sans-serif; background: #02050B; color: #ECFCFF; padding: 32px; max-width: 760px; margin: auto; line-height: 1.55; }}
    a.btn {{ display: inline-block; background: #00F0FF; color: #001C24; font-weight: 700; padding: 12px 20px; border-radius: 10px; text-decoration: none; margin: 8px 8px 0 0; }}
    code, pre {{ display: block; background: #060E1A; border: 1px solid #0B3F52; color: #8BF9FF; padding: 12px 14px; border-radius: 8px; word-break: break-word; white-space: pre-wrap; margin: 8px 0; }}
    .notes {{ background: #071324; border: 1px solid #134E6F; border-radius: 12px; padding: 16px; margin: 18px 0; }}
  </style>
</head>
<body>
  <p><a href="./index.html" style="color:#00F0FF;">← Voltar para a Documentação Oficial do A.O.Jarvis</a></p>
  <h1>A.O.Jarvis — Repositório F-Droid</h1>
  <p>Versão atual publicada: <strong>v{html.escape(vname)} (build {html.escape(str(vcode))})</strong></p>
  <div class="notes">
    <h3 style="margin-top:0;color:#00FFB2;">O que mudou nesta versão (v{html.escape(vname)})</h3>
    <pre>{html.escape(whats_new_pt)}</pre>
  </div>
  <h3>URL Recomendada — GitHub Raw (sempre atualizada)</h3>
  <code>{html.escape(raw_url)}</code>
  <a class="btn" href="{html.escape(raw_link)}">Abrir no F-Droid (Raw)</a>
  <h3>Opção Alternativa — GitHub Pages</h3>
  <code>{html.escape(pages_url)}</code>
  <a class="btn" href="{html.escape(pages_link)}">Abrir no F-Droid (Pages)</a>
  <h3>Fingerprint SHA-256</h3>
  <code>{html.escape(fp)}</code>
</body>
</html>
"""
with open(os.path.join(ws, "fdroid-site", "fdroid.html"), "w", encoding="utf-8") as f:
    f.write(fdroid_html)
PYFDROIDMETA

{
  echo "## Repositório F-Droid Publicado — A.O.Jarvis v${APP_VERSION_NAME} (build ${APP_VERSION_CODE})"
  echo "- **URL Oficial (GitHub Raw):** \`${RAW_REPO_URL}\`"
  echo "- **URL GitHub Pages:** \`${PAGES_REPO_URL}\`"
  echo "- **Fingerprint SHA-256 do Repositório:** \`${FINGERPRINT}\`"
  echo "- **SHA-1 da Assinatura do APK (Firebase Console -> com.aistudio.openjarvis.vkmqrx):** \`${APK_SHA1}\`"
  echo "- **SHA-256 da Assinatura do APK:** \`${APK_SHA256}\`"
  echo "- **Origem da chave F-Droid:** \`${KEYSTORE_SOURCE}\`"
  if [ "$KEYSTORE_SOURCE" != "secret" ]; then
    echo "> **Dica:** A chave do repositório foi persistida no cache do GitHub Actions. Para garantia permanente mesmo após 7 dias sem commits, configure os secrets \`FDROID_KEYSTORE_BASE64\` e \`FDROID_KEYSTORE_PASS\`."
  fi
} >> "$GITHUB_STEP_SUMMARY"

