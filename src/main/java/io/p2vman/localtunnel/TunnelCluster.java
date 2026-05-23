package io.p2vman.localtunnel;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class TunnelCluster implements AutoCloseable {
    private static final Logger logger = LoggerFactory.getLogger(TunnelCluster.class);

    private final TunnelOptions options;
    private final TunnelResponse response;
    private final String remoteHost;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    
    private final EventLoopGroup group;
    private final Class<? extends SocketChannel> channelClass;

    public TunnelCluster(TunnelOptions options, TunnelResponse response, String remoteHost) {
        this.options = options;
        this.response = response;
        this.remoteHost = remoteHost;

        if (Epoll.isAvailable()) {
            this.group = new EpollEventLoopGroup();
            this.channelClass = EpollSocketChannel.class;
            logger.info("Using Epoll transport");
        } else {
            this.group = new NioEventLoopGroup();
            this.channelClass = NioSocketChannel.class;
            logger.info("Using NIO transport");
        }
    }

    public void open() {
        int count = Math.max(1, response.maxConnCount());
        logger.info("Opening {} tunnel connections", count);
        for (int i = 0; i < count; i++) {
            spawnConnection();
        }
    }

    private void spawnConnection() {
        if (closed.get()) return;

        Bootstrap remoteBootstrap = new Bootstrap()
                .group(group)
                .channel(channelClass)
                .option(ChannelOption.SO_KEEPALIVE, true)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        if (options.getAccessControlProvider() != null) {
                            ch.pipeline().addLast(new AccessControlHandler(options.getAccessControlProvider()));
                        }
                        ch.pipeline().addLast(new RemoteHandler());
                    }
                });

        remoteBootstrap.connect(remoteHost, response.port()).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                if (!closed.get()) {
                    logger.error("Failed to connect to remote {}:{}: {}", remoteHost, response.port(), future.cause().getMessage());
                    future.channel().eventLoop().schedule(TunnelCluster.this::spawnConnection, 1, TimeUnit.SECONDS);
                }
            } else {
                logger.debug("Remote connection established: {}", future.channel());
            }
        });
    }

    private class RemoteHandler extends ChannelInboundHandlerAdapter {
        private Channel localChannel;

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            final Channel remoteChannel = ctx.channel();
            
            Bootstrap localBootstrap = new Bootstrap()
                    .group(remoteChannel.eventLoop())
                    .channel(channelClass)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline().addLast(new LocalHandler(remoteChannel));
                        }
                    });

            localBootstrap.connect(options.getLocalHost(), options.getPort()).addListener((ChannelFutureListener) future -> {
                if (future.isSuccess()) {
                    localChannel = future.channel();
                    logger.debug("Local connection established for {}", remoteChannel);
                } else {
                    logger.error("Failed to connect to local server {}:{}: {}", options.getLocalHost(), options.getPort(), future.cause().getMessage());
                    remoteChannel.close();
                }
            });
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (localChannel != null && localChannel.isActive()) {
                localChannel.writeAndFlush(msg);
            } else {
                io.netty.util.ReferenceCountUtil.release(msg);
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            logger.debug("Remote connection closed: {}", ctx.channel());
            if (localChannel != null) {
                localChannel.close();
            }
            if (!closed.get()) {
                spawnConnection();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            logger.error("RemoteHandler exception on {}", ctx.channel(), cause);
            ctx.close();
        }
    }

    private static class LocalHandler extends ChannelInboundHandlerAdapter {
        private final Channel remoteChannel;

        public LocalHandler(Channel remoteChannel) {
            this.remoteChannel = remoteChannel;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            remoteChannel.writeAndFlush(msg);
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            logger.debug("Local connection closed: {}", ctx.channel());
            remoteChannel.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            logger.error("LocalHandler exception on {}", ctx.channel(), cause);
            ctx.close();
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            logger.info("Closing tunnel cluster...");
            group.shutdownGracefully();
        }
    }
}
