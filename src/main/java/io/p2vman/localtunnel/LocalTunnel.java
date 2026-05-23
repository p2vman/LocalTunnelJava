package io.p2vman.localtunnel;

import com.google.gson.Gson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

public class LocalTunnel implements AutoCloseable {
    private static final Logger logger = LoggerFactory.getLogger(LocalTunnel.class);
    private static final Gson gson = new Gson();
    
    private final TunnelOptions options;
    private final HttpClient httpClient;
    private TunnelResponse response;
    private TunnelCluster cluster;

    public LocalTunnel(TunnelOptions options) {
        this.options = options;
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();
    }

    public CompletableFuture<String> open() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                this.response = fetchTunnelInfo();
                logger.info("Tunnel assigned: {}", response.url());

                String remoteHost = response.ip();
                if (remoteHost == null) {
                    remoteHost = URI.create(options.getHost()).getHost();
                }
                
                this.cluster = new TunnelCluster(options, response, remoteHost);
                this.cluster.open();
                
                return response.url();
            } catch (Exception e) {
                throw new RuntimeException("Failed to open tunnel", e);
            }
        });
    }

    private TunnelResponse fetchTunnelInfo() throws IOException, InterruptedException {
        String url = options.getHost();
        if (options.getSubdomain() != null) {
            url += "/" + options.getSubdomain();
        } else {
            url += "/?new";
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> httpResponse = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (httpResponse.statusCode() != 200) {
            throw new IOException("Unexpected status code: " + httpResponse.statusCode() + " body: " + httpResponse.body());
        }

        return gson.fromJson(httpResponse.body(), TunnelResponse.class);
    }

    public String getUrl() {
        return response != null ? response.url() : null;
    }

    @Override
    public void close() {
        if (cluster != null) {
            cluster.close();
        }
    }
}
