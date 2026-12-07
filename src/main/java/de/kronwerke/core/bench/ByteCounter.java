package de.kronwerke.core.bench;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Counts the bytes a player's connection writes to its socket. It sits first in the pipeline,
 * so it sees what leaves after compression and framing, and runs on the connection's own
 * thread: the server thread only reads the sum once a second.
 */
final class ByteCounter extends ChannelOutboundHandlerAdapter {
    static final String NAME = "kronwerke_bench_bytes";
    private final AtomicLong bytes = new AtomicLong();

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (msg instanceof ByteBuf buf) bytes.addAndGet(buf.readableBytes());
        super.write(ctx, msg, promise);
    }

    long take() {
        return bytes.getAndSet(0);
    }

    /** The counter on this channel, put there if it has none; null when the channel is gone. */
    static ByteCounter on(Channel channel) {
        if (channel == null || !channel.isOpen()) return null;
        if (channel.pipeline().get(NAME) instanceof ByteCounter c) return c;
        ByteCounter c = new ByteCounter();
        try {
            channel.pipeline().addFirst(NAME, c);
        } catch (IllegalArgumentException e) {
            // added at the same moment from elsewhere
            return channel.pipeline().get(NAME) instanceof ByteCounter other ? other : null;
        }
        return c;
    }

    static void remove(Channel channel) {
        if (channel == null) return;
        try {
            if (channel.pipeline().get(NAME) != null) channel.pipeline().remove(NAME);
        } catch (RuntimeException ignored) {
            // the channel closed in between
        }
    }
}
