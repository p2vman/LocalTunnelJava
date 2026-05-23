package io.p2vman.localtunnel;

import java.util.concurrent.CompletableFuture;

public interface AccessControlProvider {
    CompletableFuture<Boolean> checkAccess(String clientIp);
}
