package io.p2vman.localtunnel;

import com.google.gson.annotations.SerializedName;

public record TunnelResponse(
    String id,
    String ip,
    int port,
    String url,
    @SerializedName("cached_url") String cachedUrl,
    @SerializedName("max_conn_count") int maxConnCount
) {}
