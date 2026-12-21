package ru.moonlightproject.dev.selene.paper;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import ru.moonlightproject.dev.selene.core.ConsoleStyle;

final class LimboHeuristics {
   private final YamlConfiguration settings;
   private final Logger logger;
   private final Map<UUID, LimboHeuristics.State> states = new ConcurrentHashMap<>();
   private final BooleanSupplier packetEvidence;

   LimboHeuristics(YamlConfiguration settings, Logger logger, BooleanSupplier packetEvidence) {
      this.settings = settings;
      this.logger = logger;
      this.packetEvidence = packetEvidence;
   }

   private boolean enabled() {
      return this.settings.getBoolean("limbo.heuristics.enabled", true);
   }

   private int threshold() {
      return this.settings.getInt("limbo.heuristics.blocked-move-threshold", 200);
   }

   private long windowMillis() {
      return this.settings.getInt("limbo.heuristics.window-seconds", 30) * 1000L;
   }

   private String action() {
      return this.settings.getString("limbo.heuristics.action", "FLAG").toUpperCase(Locale.ROOT);
   }

   void blockedMove(Player player) {
      if (this.enabled()) {
         LimboHeuristics.State s = this.states.computeIfAbsent(player.getUniqueId(), k -> new LimboHeuristics.State());
         long now = System.currentTimeMillis();
         s.blocked.addLast(now);
         long cutoff = now - this.windowMillis();

         while (!s.blocked.isEmpty() && s.blocked.peekFirst() < cutoff) {
            s.blocked.pollFirst();
         }

         if (s.blocked.size() >= this.threshold()) {
            this.flag(player, s);
         }
      }
   }

   void tickEnd(UUID uuid) {
      LimboHeuristics.State s = this.states.get(uuid);
      if (s != null) {
         s.tickEndSeen = true;
      }
   }

   void forget(UUID uuid) {
      this.states.remove(uuid);
   }

   private void flag(Player player, LimboHeuristics.State s) {
      if (!s.flagged) {
         s.flagged = true;
         String evidence = "blocked-moves="
            + s.blocked.size()
            + "/"
            + this.windowMillis() / 1000L
            + "s"
            + (this.packetEvidence.getAsBoolean() && !s.tickEndSeen ? " no-tick-end" : "")
            + " locale="
            + player.getLocale();
         this.logger.warning(ConsoleStyle.line("[!] heuristics » " + player.getName() + " looks like a bot (" + evidence + ")"));
         if ("KICK".equals(this.action())) {
            player.kick(Component.text("Disconnected"));
         }
      }
   }

   private static final class State {
      final Deque<Long> blocked = new ArrayDeque<>();
      volatile boolean tickEndSeen;
      boolean flagged;
   }
}
