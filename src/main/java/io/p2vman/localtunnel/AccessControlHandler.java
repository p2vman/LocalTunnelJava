package io.p2vman.localtunnel;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;

public class AccessControlHandler extends ChannelInboundHandlerAdapter {
    private static final Logger logger = LoggerFactory.getLogger(AccessControlHandler.class);
    private final AccessControlProvider provider;
    private boolean decided = false;

    public AccessControlHandler(AccessControlProvider provider) {
        this.provider = provider;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (decided || !(msg instanceof ByteBuf buf)) {
            ctx.fireChannelRead(msg);
            return;
        }

        String data = buf.toString(StandardCharsets.US_ASCII);
        String clientIp = extractForwardedFor(data);

        if (clientIp != null) {
            decided = true;
            provider.checkAccess(clientIp).thenAccept(allowed -> {
                ctx.executor().execute(() -> {
                    if (allowed) {
                        ctx.pipeline().remove(this);
                        ctx.fireChannelRead(msg);
                    } else {
                        logger.warn("Access denied for IP: {}", clientIp);
                        ctx.close();
                        io.netty.util.ReferenceCountUtil.release(msg);
                    }
                });
            }).exceptionally(ex -> {
                logger.error("Error during access check", ex);
                ctx.close();
                io.netty.util.ReferenceCountUtil.release(msg);
                return null;
            });
        } else {
            decided = true;
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(msg);
        }
    }

    private String extractForwardedFor(String data) {
        int index = data.toLowerCase().indexOf("x-forwarded-for:");
        if (index == -1) return null;
        
        int start = index + "x-forwarded-for:".length();
        int end = data.indexOf("\r\n", start);
        if (end == -1) end = data.length();
        
        String value = data.substring(start, end).trim();
        if (value.contains(",")) {
            value = value.split(",")[0].trim();
        }
        return value;
    }
}
