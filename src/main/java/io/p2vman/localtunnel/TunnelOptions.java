package io.p2vman.localtunnel;

public class TunnelOptions {
    private final int port;
    private final String host;
    private final String subdomain;
    private final String localHost;
    private final AccessControlProvider accessControlProvider;

    private TunnelOptions(Builder builder) {
        this.port = builder.port;
        this.host = builder.host;
        this.subdomain = builder.subdomain;
        this.localHost = builder.localHost;
        this.accessControlProvider = builder.accessControlProvider;
    }

    public int getPort() { return port; }
    public String getHost() { return host; }
    public String getSubdomain() { return subdomain; }
    public String getLocalHost() { return localHost; }
    public AccessControlProvider getAccessControlProvider() { return accessControlProvider; }

    public static class Builder {
        private int port;
        private String host = "https://localtunnel.me";
        private String subdomain;
        private String localHost = "localhost";
        private AccessControlProvider accessControlProvider;

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder subdomain(String subdomain) {
            this.subdomain = subdomain;
            return this;
        }

        public Builder localHost(String localHost) {
            this.localHost = localHost;
            return this;
        }

        public Builder accessControl(AccessControlProvider provider) {
            this.accessControlProvider = provider;
            return this;
        }

        public TunnelOptions build() {
            if (port <= 0) {
                throw new IllegalArgumentException("Port must be positive");
            }
            return new TunnelOptions(this);
        }
    }
}
