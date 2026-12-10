"""Shared WebSocket connection tracking and delivery manager."""

from contextlib import suppress
from typing import Dict

from fastapi import WebSocket
from starlette.websockets import WebSocketState


class ConnectionManager:
    """Manages active WebSockets per username, supporting multiple concurrent sessions."""

    def __init__(self) -> None:
        self.connections: Dict[str, Dict[WebSocket, bool]] = {}

    async def connect(self, username: str, websocket: WebSocket, foreground: bool = True) -> None:
        await websocket.accept()
        user_sockets = self.connections.setdefault(username, {})
        user_sockets[websocket] = foreground

    def disconnect(self, username: str, websocket: WebSocket) -> None:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return
        user_sockets.pop(websocket, None)
        if not user_sockets:
            self.connections.pop(username, None)

    def is_online(self, username: str) -> bool:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return False
        return any(
            fg
            and ws.client_state == WebSocketState.CONNECTED
            and ws.application_state == WebSocketState.CONNECTED
            for ws, fg in list(user_sockets.items())
        )

    async def send_personal_json(self, username: str, payload: dict) -> bool:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return False
        delivered = False
        for websocket in list(user_sockets.keys()):
            try:
                await websocket.send_json(payload)
                delivered = True
            except Exception:
                self.disconnect(username, websocket)
        return delivered

    async def disconnect_all_for_user(self, username: str, reason: str = "Session revoked") -> None:
        user_sockets = self.connections.pop(username, None)
        if not user_sockets:
            return
        for websocket in list(user_sockets.keys()):
            with suppress(Exception):
                await websocket.close(code=1008, reason=reason)


manager = ConnectionManager()
