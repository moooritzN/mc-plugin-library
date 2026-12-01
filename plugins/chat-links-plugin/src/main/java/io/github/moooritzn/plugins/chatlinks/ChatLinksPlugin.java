package io.github.moooritzn.plugins.chatlinks;

import com.mojang.brigadier.Command;
import io.github.moooritzn.mclib.plugin.BasePlugin;
import io.github.moooritzn.mclib.text.Text;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Macht Links in Chat-Nachrichten automatisch anklickbar – Spieler schreiben sie einfach in den Chat, ohne Befehl
 * und ohne {@code https://} davor (siehe {@link LinkFormatter}).
 */
public final class ChatLinksPlugin extends BasePlugin implements Listener {

    /** Links in eigenen Nachrichten werden nur mit dieser Berechtigung anklickbar (Standard: alle). */
    static final String USE_PERMISSION = "chatlinks.use";
    /** Berechtigung für {@code /chatlinks reload}. */
    static final String ADMIN_PERMISSION = "chatlinks.admin";

    /** Wird beim Reload ersetzt; der Chat-Thread liest ihn asynchron. */
    private volatile LinkFormatter formatter;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reload();
        registerListeners(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(Commands.literal("chatlinks")
                        .requires(source -> source.getSender().hasPermission(ADMIN_PERMISSION))
                        .then(Commands.literal("reload").executes(context -> {
                            reload();
                            context.getSource().getSender()
                                    .sendMessage(Text.mm("<green>Konfiguration von ChatLinks neu geladen."));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .build(), "Lädt die Konfiguration von ChatLinks neu", List.of()));
    }

    /** Lädt die config.yml neu und baut den Link-Erkenner neu auf. */
    void reload() {
        reloadConfig();
        FileConfiguration config = getConfig();
        List<String> endings = new ArrayList<>();
        for (String ending : config.getStringList("Domain-Endungen")) {
            String normalized = ending.strip().toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
            if (LinkFormatter.isValidDomainEnding(normalized)) {
                endings.add(normalized);
            } else {
                getSLF4JLogger().warn("Ungültige Domain-Endung in der config.yml ignoriert: '{}'", ending);
            }
        }
        formatter = new LinkFormatter(endings,
                config.getString("Link-Format", "<aqua><underlined><link></underlined></aqua>"),
                config.getString("Hover-Text", ""));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void onChat(AsyncChatEvent event) {
        if (!event.getPlayer().hasPermission(USE_PERMISSION)) {
            return;
        }
        event.message(formatter.apply(event.message()));
    }
}
