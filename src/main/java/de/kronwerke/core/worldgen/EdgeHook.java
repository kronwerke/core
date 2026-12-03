package de.kronwerke.core.worldgen;

/**
 * Carried by every class the edge of the world is built into (mixin/Edge*Mixin). A class
 * without it was not changed, and the edge would be a picture without anything behind it:
 * WorldEdge says so loudly when a server starts.
 */
public interface EdgeHook {
}
