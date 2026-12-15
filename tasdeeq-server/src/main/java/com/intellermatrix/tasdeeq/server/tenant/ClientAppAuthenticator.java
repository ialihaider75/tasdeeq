package com.intellermatrix.tasdeeq.server.tenant;

/**
 * Resolves a {@code /v1/**} bearer token to the client app that owns it. The only way another
 * module reaches into {@code tenant} (root-package API, per CLAUDE.md's module boundary rule).
 */
public interface ClientAppAuthenticator {

    ResolvedClientApp authenticate(String bearerToken);
}
