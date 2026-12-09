"""Niko Cognitive Engine: original, bounded local skill orchestration.
No model execution, arbitrary code, network, persistent journal or new dependency.
A single volatile, explicit approval binds a chain to its original input.
"""
import json
import secrets
import time
from threading import RLock
from native_worker import ACTIONS, LIMIT, skill_route, transform

MAX_STEPS = 6
TTL_SECONDS = 120

class CognitiveEngine:
    def __init__(self, clock=time.monotonic):
        self._clock = clock
        self._lock = RLock()
        self._pending = None

    def suggest(self, mission):
        payload = json.loads(skill_route(mission))
        return {"choices": payload["choices"], "exact": payload["exact"],
                "requires_confirmation": True, "mode": "lexical"}

    def prepare(self, actions, value):
        with self._lock:
            self._pending = None
            if (not isinstance(actions, list) or not 1 <= len(actions) <= MAX_STEPS
                    or any(not isinstance(a, str) or a not in ACTIONS for a in actions)):
                raise ValueError("1 à 6 identifiants de skills locaux autorisés requis")
            if not isinstance(value, str) or len(value) > LIMIT:
                raise ValueError("Entrée invalide ou trop longue")
            token = secrets.token_hex(16)
            chain = tuple(actions)
            self._pending = (token, self._clock() + TTL_SECONDS, chain, value)
            return {"token": token, "actions": list(chain), "expires_in": TTL_SECONDS,
                    "requires_confirmation": True, "mode": "local"}

    def cancel(self):
        with self._lock:
            self._pending = None
            return {"cancelled": True}

    def execute(self, token):
        with self._lock:
            if not isinstance(token, str) or len(token) != 32:
                raise ValueError("Confirmation invalide")
            pending = self._pending
            if pending is None:
                raise ValueError("Aucun plan actif")
            if self._clock() >= pending[1]:
                self._pending = None
                raise ValueError("Plan expiré")
            if token != pending[0]:
                raise ValueError("Confirmation invalide")
            self._pending = None  # single use, even on failure
            _, _, chain, value = pending
            results = []
            for action in chain:
                try:
                    value = transform(action, value)
                except (ValueError, TypeError, KeyError, OSError, UnicodeError, RecursionError):
                    results.append({"action": action, "ok": False})
                    return {"ok": False, "results": results, "output": None,
                            "error": "Étape refusée : vérifier le format de son entrée"}
                results.append({"action": action, "ok": True})
            return {"ok": True, "results": results, "output": value}
