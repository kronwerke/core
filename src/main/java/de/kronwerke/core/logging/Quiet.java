package de.kronwerke.core.logging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.ParameterizedMessage;

import de.kronwerke.core.KronwerkeCore;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Keeps known, harmless warnings and errors of other mods out of a dedicated server's console
 * and log, so that an error standing there means something went wrong (asked by Samuel on
 * 03.12.2026).
 *
 * A rule is a piece of text; a line of WARN or above whose text (or whose exception's text)
 * holds it is dropped. "logger part | text" also asks for the logger's name. The rules are the
 * few below, each with its reason, and the lines of kronwerke/quiet.txt in the server's
 * folder (read again when the file changes, so a rule can be added without a restart; # starts
 * a comment). Nothing is dropped unseen: every rule counts what it kept quiet, and the counts
 * are written when the server stops.
 */
public final class Quiet extends AbstractFilter {
    private record Rule(String logger, String text, String why) {
    }

    /** Known and harmless; each with the reason it may be dropped. */
    private static final List<Rule> BUILT_IN = List.of(
            new Rule("ironslib", "Failed to handle Data response", "Iron's Lib asks a web address for its supporters' list at every start; the server works without the answer"));

    private static final Path FILE = FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("quiet.txt");
    private static final Map<String, AtomicLong> KEPT = new ConcurrentHashMap<>();
    private static volatile List<Rule> rules = BUILT_IN;
    private static volatile long fileTime = Long.MIN_VALUE, lookedAt;

    private Quiet() {
        super(Result.DENY, Result.NEUTRAL);
    }

    /** Puts the filter before everything that is logged. Once, on a dedicated server. */
    public static void install() {
        try {
            // log4j keeps a context per class loader, and which one the game's loggers live in is not ours to
            // know from a mod's class: the filter goes into every context there is, before each logger's own
            // level check and at the root every line passes
            Quiet filter = new Quiet();
            filter.start();
            java.util.Set<LoggerContext> all = new java.util.LinkedHashSet<>();
            if (LogManager.getFactory() instanceof org.apache.logging.log4j.core.impl.Log4jContextFactory f) all.addAll(f.getSelector().getLoggerContexts());
            if (LogManager.getContext(com.mojang.logging.LogUtils.class.getClassLoader(), false) instanceof LoggerContext c) all.add(c);
            for (LoggerContext ctx : all) {
                ctx.getConfiguration().addFilter(filter);
                ctx.getConfiguration().getRootLogger().addFilter(filter);
                ctx.updateLoggers();
            }
            read();
            KronwerkeCore.LOGGER.info("Quiet list: {} rules ({} of Core's own, the rest from {})", rules.size(), BUILT_IN.size(), FILE);
        } catch (RuntimeException | LinkageError e) {
            KronwerkeCore.LOGGER.warn("The quiet list could not be set up; every line is logged as before", e);
        }
    }

    /** What was kept quiet since the start, for the log at the end. */
    public static void report() {
        if (KEPT.isEmpty()) return;
        StringBuilder b = new StringBuilder();
        KEPT.forEach((rule, n) -> b.append("\n  ").append(n.get()).append(" x ").append(rule));
        KronwerkeCore.LOGGER.info("Kept quiet since the start (kronwerke/quiet.txt and Core's own list):{}", b);
    }

    private static void read() {
        lookedAt = System.currentTimeMillis();
        long t;
        try {
            t = Files.isRegularFile(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : 0;
        } catch (IOException e) {
            return;
        }
        if (t == fileTime) return;
        fileTime = t;
        List<Rule> all = new ArrayList<>(BUILT_IN);
        if (t != 0) {
            try {
                for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                    String l = line.strip();
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    int bar = l.indexOf('|');
                    String logger = bar < 0 ? "" : l.substring(0, bar).strip(), text = bar < 0 ? l : l.substring(bar + 1).strip();
                    if (!text.isEmpty()) all.add(new Rule(logger, text, "kronwerke/quiet.txt"));
                }
            } catch (IOException e) {
                return;
            }
        }
        rules = List.copyOf(all);
    }

    private static boolean quiet(Level level, String logger, String text, Throwable thrown) {
        if (level == null || !level.isMoreSpecificThan(Level.WARN)) return false;
        if (System.currentTimeMillis() - lookedAt > 10_000) read();
        String more = thrown == null ? null : String.valueOf(thrown);
        for (Rule r : rules) {
            if (!r.logger.isEmpty() && (logger == null || !logger.contains(r.logger))) continue;
            if ((text != null && text.contains(r.text)) || (more != null && more.contains(r.text))) {
                KEPT.computeIfAbsent(r.logger.isEmpty() ? r.text : r.logger + " | " + r.text, k -> new AtomicLong()).incrementAndGet();
                return true;
            }
        }
        return false;
    }

    @Override
    public Result filter(LogEvent event) {
        return quiet(event.getLevel(), event.getLoggerName(), event.getMessage() == null ? null : event.getMessage().getFormattedMessage(), event.getThrown()) ? Result.DENY : Result.NEUTRAL;
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Message msg, Throwable t) {
        return level != null && level.isMoreSpecificThan(Level.WARN) && quiet(level, logger.getName(), msg == null ? null : msg.getFormattedMessage(), t) ? Result.DENY : Result.NEUTRAL;
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Object msg, Throwable t) {
        return level != null && level.isMoreSpecificThan(Level.WARN) && quiet(level, logger.getName(), String.valueOf(msg), t) ? Result.DENY : Result.NEUTRAL;
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, String msg, Object... params) {
        if (level == null || !level.isMoreSpecificThan(Level.WARN)) return Result.NEUTRAL;
        String text = params == null || params.length == 0 ? msg : ParameterizedMessage.format(msg, params);
        Throwable t = params != null && params.length > 0 && params[params.length - 1] instanceof Throwable th ? th : null;
        return quiet(level, logger.getName(), text, t) ? Result.DENY : Result.NEUTRAL;
    }
}
