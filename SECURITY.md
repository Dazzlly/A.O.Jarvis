# Política de Segurança — A.O.Jarvis

A segurança e a privacidade do usuário são pilares centrais do **A.O.Jarvis** (`com.aistudio.openjarvis.vkmqrx`). Este documento detalha os controles técnicos implementados no aplicativo e o canal oficial para reporte responsável de vulnerabilidades.

---

## 1. Arquitetura de Segurança Implementada

### 1.1 Cofre Local de Credenciais (Android Keystore)
- Tokens sensíveis (GitHub PAT, API Keys de Claude, OpenAI, DeepSeek, Groq, tokens de Casa Inteligente, Webhooks, Meta WhatsApp Cloud API e segredo da Ponte LAN) são armazenados localmente via **`SecureTokenStore`** utilizando criptografia autenticada **AES-256-GCM** respaldada pelo **Android Keystore** (`EncryptedSharedPreferences` / MasterKey).
- Nenhuma chave de API ou credencial é hardcoded no código-fonte.
- Ao exportar dados pela função **Baixar Meus Dados (JSON)**, segredos como `apiKey` e `lanTriggerToken` são redigidos automaticamente (`[OMITIDA POR SEGURANÇA]`) para evitar exposição acidental.

### 1.2 Isolamento Zero-Trust no Cloud Firestore
- O banco em nuvem (quando o usuário opta por entrar com Google) utiliza regras estritas em `firestore.rules` garantindo que cada usuário autenticado (`request.auth.uid`) só pode ler, escrever e excluir documentos dentro da própria árvore `/users/{uid}/...`.
- Autenticação anônima não é utilizada; o login usa **Google Sign-In via Jetpack Credential Manager**.

### 1.3 Integridade de API & App Check
- As chamadas ao **Firebase AI Logic (Gemini)** contam com proteção **Firebase App Check** (Play Integrity em produção e Debug Provider em compilações de teste).
- Todas as integrações em nuvem operam sobre **HTTPS / TLS**.

### 1.4 Ponte Desktop / Rede Local (LAN Bridge v2)
- O servidor local em `LanControlServer` exige autenticação por token e assinatura **HMAC-SHA256** nos comandos enviados pela rede Wi-Fi doméstica, impedindo execuções não autorizadas por outros dispositivos da LAN.

### 1.5 Permissões de Menor Privilégio
- **Exportação de dados:** usa Android Storage Access Framework (`CreateDocument`) sem solicitar `READ_EXTERNAL_STORAGE` ou `WRITE_EXTERNAL_STORAGE`.
- **Mídia:** utiliza Android Photo Picker sem exigir permissões amplas de galeria.
- **Execução de código:** nenhum código executável externo (`.dex`, `.jar`, `.so`) é baixado dinamicamente (conformidade integral contra Dynamic Code Loading).

### 1.6 Assinatura Verificável de Builds e Repositório F-Droid
- Todos os APKs publicados em GitHub Releases e no repositório F-Droid passam por validação estrita de integridade SHA-256 (`apksigner verify --print-certs`) e verificação automática de hashes do índice F-Droid (`entry.jar`, `index-v2.json`).

---

## 2. Versões Suportadas

| Versão | Status de Suporte de Segurança |
|---|---|
| `1.10.x` (atual) | ✅ Suportada ativamente |
| `1.9.x` | ⚠️ Recomenda-se atualizar para a versão mais recente |
| `< 1.9.0` | ❌ Sem manutenção ativa |

---

## 3. Como Reportar uma Vulnerabilidade

Se você descobrir uma falha de segurança, vazamento de credencial, quebra de regra do Firestore ou vulnerabilidade de permissão:

1. **Não publique** detalhes exploráveis de falhas críticas em comentários públicos antes da correção.
2. Utilize o recurso **Report a vulnerability** (GitHub Security Advisories) em:  
   `https://github.com/Dazzlly/A.O.Jarvis/security/advisories/new`
3. Caso o advisory privado não esteja habilitado no fork/repositório, abra uma Issue marcada como `[SECURITY]` sem incluir tokens reais ou payloads sensíveis em:  
   `https://github.com/Dazzlly/A.O.Jarvis/issues`

Inclua, sempre que possível:
- Versão instalada (`versionName` e `versionCode`);
- Versão do Android e descrição clara do impacto;
- Passos mínimos para reproduzir o comportamento.

Nosso objetivo é acusar recebimento e disponibilizar correção com nota de release transparente no `CHANGELOG.md` o mais rápido possível.
