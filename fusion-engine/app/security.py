"""OIDC bearer-token validation against Keycloak (server-side permission checks)."""
from __future__ import annotations

from functools import lru_cache

import jwt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from .config import settings

bearer = HTTPBearer(auto_error=False)


@lru_cache(maxsize=1)
def _jwks() -> jwt.PyJWKClient:
    return jwt.PyJWKClient(settings.oidc_jwks_url, cache_keys=True, lifespan=600)


class Principal:
    def __init__(self, username: str, roles: set[str]):
        self.username = username
        self.roles = roles


def current_user(creds: HTTPAuthorizationCredentials | None = Depends(bearer)) -> Principal:
    if settings.auth_disabled:
        return Principal("test-user", {"ADMIN", "RELIABILITY_ENGINEER", "OPERATOR", "PLANT_MANAGER"})
    if creds is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Missing bearer token",
                            headers={"WWW-Authenticate": "Bearer"})
    try:
        key = _jwks().get_signing_key_from_jwt(creds.credentials).key
        claims = jwt.decode(creds.credentials, key, algorithms=["RS256"], issuer=settings.oidc_issuer,
                            audience=settings.oidc_audience, options={"require": ["exp", "iss"]})
    except Exception as err:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid token",
                            headers={"WWW-Authenticate": "Bearer"}) from err
    roles = set(claims.get("realm_access", {}).get("roles", []))
    return Principal(claims.get("preferred_username", claims.get("sub", "?")), roles)


def require(*roles: str):
    def dep(p: Principal = Depends(current_user)) -> Principal:
        if not p.roles.intersection(roles):
            raise HTTPException(status.HTTP_403_FORBIDDEN, "Insufficient role")
        return p
    return dep
