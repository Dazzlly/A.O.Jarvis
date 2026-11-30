#!/usr/bin/env python3
"""
A.O.Jarvis Desktop/Notebook Bridge SDK & CLI (Protocol v2)

Cliente oficial multiplataforma (Windows / Linux / macOS) escrito apenas com a
biblioteca padrão do Python 3 (zero dependências externas via pip) para conectar,
autenticar com HMAC-SHA256, sincronizar dados e trocar comandos unilateralmente
com o A.O.Jarvis Android na rede local Wi-Fi/LAN.

Exemplos:
  # Parear e ouvir eventos + comandos unilaterais vindos do celular (SSE):
  python3 jarvis_desktop_client.py --host 192.168.1.50 --port 8765 --token SEU_TOKEN listen

  # Enviar comando unilateral do PC para o celular executar/falar:
  python3 jarvis_desktop_client.py --host 192.168.1.50 --port 8765 --token SEU_TOKEN send "Ligar a lanterna"

  # Fazer o celular falar uma mensagem diretamente (TTS):
  python3 jarvis_desktop_client.py --host 192.168.1.50 --port 8765 --token SEU_TOKEN speak "Build concluído no notebook"

  # Puxar memórias, sessões e mensagens recentes do celular:
  python3 jarvis_desktop_client.py --host 192.168.1.50 --port 8765 --token SEU_TOKEN pull-sync

  # Enviar uma memória do PC para o celular:
  python3 jarvis_desktop_client.py --host 192.168.1.50 --port 8765 --token SEU_TOKEN push-memory "servidor_dev" "IP 192.168.1.10 porta 3000"
"""

import argparse
import hashlib
import hmac
import http.client
import json
import os
import platform
import socket
import sys
import time
import urllib.error
import urllib.request
from typing import Any, Callable, Dict, Optional


class JarvisPhoneBridge:
    """Cliente seguro (HMAC-SHA256 + Session Token + SSE) para o A.O.Jarvis Android."""

    def __init__(
        self,
        host: str,
        port: int = 8765,
        pairing_token: str = "",
        device_id: Optional[str] = None,
        device_name: Optional[str] = None,
        timeout: int = 12,
    ) -> None:
        self.host = host.strip()
        self.port = int(port)
        self.pairing_token = pairing_token.strip()
        hostname = socket.gethostname() or "jarvis-desktop"
        self.device_id = device_id or f"desktop-{hostname.lower()}-{platform.system().lower()}"
        self.device_name = device_name or f"{hostname} ({platform.system()})"
        self.timeout = timeout
        self.session_token: Optional[str] = None

    @property
    def base_url(self) -> str:
        return f"http://{self.host}:{self.port}"

    def _request_json(
        self,
        method: str,
        path: str,
        payload: Optional[Dict[str, Any]] = None,
        require_auth: bool = True,
    ) -> Dict[str, Any]:
        url = f"{self.base_url}{path}"
        headers = {"Accept": "application/json"}
        if require_auth:
            if self.session_token:
                headers["Authorization"] = f"Bearer {self.session_token}"
            elif self.pairing_token:
                headers["X-Jarvis-Token"] = self.pairing_token
            else:
                raise RuntimeError("Configure pairing_token ou execute pair() primeiro.")

        body = None
        if payload is not None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json; charset=utf-8"

        req = urllib.request.Request(url, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                raw = resp.read().decode("utf-8")
                return json.loads(raw) if raw else {}
        except urllib.error.HTTPError as err:
            detail = err.read().decode("utf-8", errors="replace")
            raise RuntimeError(f"HTTP {err.code} em {method} {path}: {detail}") from err

    def health(self) -> Dict[str, Any]:
        return self._request_json("GET", "/health", require_auth=False)

    def pair(self, callback_url: Optional[str] = None) -> Dict[str, Any]:
        """Autentica via desafio-resposta HMAC-SHA256 e obtém um session_token exclusivo."""
        if not self.pairing_token:
            raise RuntimeError("pairing_token é obrigatório para parear.")
        challenge = self._request_json("POST", "/v1/pair/challenge", payload={}, require_auth=False)
        challenge_id = challenge["challenge_id"]
        nonce = challenge["nonce"]
        ts = int(time.time())
        canonical = f"{challenge_id}:{nonce}:{self.device_id}:{ts}".encode("utf-8")
        signature = hmac.new(
            self.pairing_token.encode("utf-8"),
            canonical,
            hashlib.sha256,
        ).hexdigest()

        verify_payload: Dict[str, Any] = {
            "challenge_id": challenge_id,
            "device_id": self.device_id,
            "device_name": self.device_name,
            "timestamp": ts,
            "signature": signature,
        }
        if callback_url:
            verify_payload["callback_url"] = callback_url

        result = self._request_json("POST", "/v1/pair/verify", payload=verify_payload, require_auth=False)
        self.session_token = result["session_token"]
        return result

    def status(self) -> Dict[str, Any]:
        return self._request_json("GET", "/v1/status")

    def dispatch_command(
        self,
        action: str = "prompt",
        prompt: str = "",
        speak: bool = True,
        engine: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Envia comando unilateral do Desktop/Notebook para o celular Android."""
        payload: Dict[str, Any] = {"action": action, "speak": speak}
        if prompt:
            payload["prompt"] = prompt
        if engine:
            payload["engine"] = engine
        return self._request_json("POST", "/v1/commands/dispatch", payload=payload)

    def pull_sync(self, since_ms: int = 0) -> Dict[str, Any]:
        return self._request_json("GET", f"/v1/sync/pull?since={int(since_ms)}")

    def push_sync(
        self,
        memories: Optional[list] = None,
        commands: Optional[list] = None,
        notes: Optional[list] = None,
    ) -> Dict[str, Any]:
        payload: Dict[str, Any] = {}
        if memories:
            payload["memories"] = memories
        if commands:
            payload["commands"] = commands
        if notes:
            payload["notes"] = notes
        return self._request_json("POST", "/v1/sync/push", payload=payload)

    def pull_outbox(self) -> Dict[str, Any]:
        return self._request_json("GET", f"/v1/commands/outbox?device_id={self.device_id}")

    def ack_command(self, command_id: str) -> Dict[str, Any]:
        return self._request_json("POST", "/v1/commands/ack", payload={"command_id": command_id})

    def listen_events(
        self,
        on_event: Callable[[str, Dict[str, Any]], None],
        auto_ack_commands: bool = True,
        reconnect_delay: float = 3.0,
    ) -> None:
        """
        Mantém conexão SSE persistente (/v1/events) com reconexão automática para receber
        comandos unilaterais vindos do celular e eventos de sincronização em tempo real.
        """
        while True:
            conn: Optional[http.client.HTTPConnection] = None
            try:
                if not self.session_token and self.pairing_token:
                    self.pair()
                conn = http.client.HTTPConnection(self.host, self.port, timeout=30)
                headers = {"Accept": "text/event-stream"}
                if self.session_token:
                    headers["Authorization"] = f"Bearer {self.session_token}"
                else:
                    headers["X-Jarvis-Token"] = self.pairing_token

                conn.request("GET", "/v1/events", headers=headers)
                resp = conn.getresponse()
                if resp.status == 401 and self.pairing_token:
                    self.session_token = None
                    self.pair()
                    continue
                if resp.status != 200:
                    raise RuntimeError(f"SSE HTTP {resp.status}: {resp.read().decode('utf-8', 'replace')}")

                event_type = "message"
                data_lines = []
                while True:
                    raw_line = resp.readline()
                    if not raw_line:
                        break
                    line = raw_line.decode("utf-8", errors="replace").rstrip("\r\n")
                    if line.startswith(":"):
                        continue  # heartbeat
                    if line == "":
                        if data_lines:
                            raw_data = "\n".join(data_lines)
                            try:
                                parsed = json.loads(raw_data)
                            except json.JSONDecodeError:
                                parsed = {"raw": raw_data}
                            on_event(event_type, parsed)
                            if auto_ack_commands and event_type == "desktop_command" and "id" in parsed:
                                try:
                                    self.ack_command(parsed["id"])
                                except Exception:
                                    pass
                        event_type = "message"
                        data_lines = []
                    elif line.startswith("event:"):
                        event_type = line[6:].strip()
                    elif line.startswith("data:"):
                        data_lines.append(line[5:].strip())
            except KeyboardInterrupt:
                print("\nEncerrado pelo usuário.")
                return
            except Exception as exc:
                print(f"[A.O.Jarvis Bridge] Reconectando em {reconnect_delay}s ({exc})...", file=sys.stderr)
                time.sleep(reconnect_delay)
            finally:
                if conn is not None:
                    try:
                        conn.close()
                    except Exception:
                        pass


def main() -> int:
    parser = argparse.ArgumentParser(description="Cliente Desktop/Notebook para A.O.Jarvis Android (Bridge v2)")
    parser.add_argument("--host", required=True, help="IP Wi-Fi do celular Android (ex: 192.168.1.50)")
    parser.add_argument("--port", type=int, default=8765, help="Porta TCP configurada no app (padrão: 8765)")
    parser.add_argument("--token", default=os.environ.get("JARVIS_LAN_TOKEN", ""), help="Token LAN exibido na aba Motores")
    parser.add_argument("--device-name", default=None, help="Nome amigável deste PC/Notebook")

    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("pair", help="Realiza pareamento HMAC-SHA256 e verifica status")
    sub.add_parser("listen", help="Ouve comandos unilaterais e eventos do celular em tempo real (SSE)")
    p_send = sub.add_parser("send", help="Envia um prompt/comando para o celular executar")
    p_send.add_argument("prompt", help="Texto do comando")
    p_send.add_argument("--silent", action="store_true", help="Não falar resposta via TTS no celular")
    p_speak = sub.add_parser("speak", help="Faz o celular falar uma mensagem via TTS")
    p_speak.add_argument("text", help="Mensagem para falar no celular")
    p_pull = sub.add_parser("pull-sync", help="Puxa memórias, sessões e mensagens do celular")
    p_pull.add_argument("--since", type=int, default=0, help="Timestamp epoch em ms")
    p_mem = sub.add_parser("push-memory", help="Envia uma memória do PC para o celular")
    p_mem.add_argument("key", help="Chave/título da memória")
    p_mem.add_argument("content", help="Conteúdo da memória")
    p_mem.add_argument("--category", default="Desktop", help="Categoria da memória")

    args = parser.parse_args()
    bridge = JarvisPhoneBridge(
        host=args.host,
        port=args.port,
        pairing_token=args.token,
        device_name=args.device_name,
    )

    if args.cmd == "pair":
        paired = bridge.pair()
        print(json.dumps({"paired": paired, "status": bridge.status()}, indent=2, ensure_ascii=False))
    elif args.cmd == "listen":
        paired = bridge.pair()
        print(f"Pareado como '{paired['device_name']}' ({paired['device_id']}). Aguardando eventos SSE...")
        bridge.listen_events(
            on_event=lambda ev, data: print(f"[{time.strftime('%H:%M:%S')}] {ev}: {json.dumps(data, ensure_ascii=False)}")
        )
    elif args.cmd == "send":
        bridge.pair()
        res = bridge.dispatch_command(action="prompt", prompt=args.prompt, speak=not args.silent)
        print(json.dumps(res, indent=2, ensure_ascii=False))
    elif args.cmd == "speak":
        bridge.pair()
        res = bridge.dispatch_command(action="speak", prompt=args.text, speak=True)
        print(json.dumps(res, indent=2, ensure_ascii=False))
    elif args.cmd == "pull-sync":
        bridge.pair()
        res = bridge.pull_sync(since_ms=args.since)
        print(json.dumps(res, indent=2, ensure_ascii=False))
    elif args.cmd == "push-memory":
        bridge.pair()
        res = bridge.push_sync(memories=[{"key": args.key, "content": args.content, "category": args.category}])
        print(json.dumps(res, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
