package io.p2vman.localtunnel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Scanner;

public class LT {
    private static final Logger logger = LoggerFactory.getLogger(LT.class);

    public static void main(String[] args) {
        int port = 8080;
        String subdomain = null;
        String host = "https://localtunnel.me";

        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--port") || args[i].equals("-p")) {
                port = Integer.parseInt(args[++i]);
            } else if (args[i].equals("--subdomain") || args[i].equals("-s")) {
                subdomain = args[++i];
            } else if (args[i].equals("--host") || args[i].equals("-h")) {
                host = args[++i];
            }
        }

        TunnelOptions options = new TunnelOptions.Builder()
                .port(port)
                .subdomain(subdomain)
                .host(host)
                .build();

        try (LocalTunnel tunnel = new LocalTunnel(options)) {
            String url = tunnel.open().join();
            logger.info("Your URL is: " + url);

            logger.info("Press Enter to stop the tunnel...");
            new Scanner(System.in).nextLine();
        } catch (Exception e) {
            logger.error("Error running localtunnel", e);
        }
    }
}
