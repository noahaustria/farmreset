package de.recqu.farmreset;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

public final class ResetCommand implements CommandExecutor {

    private final FarmResetPlugin plugin;

    public ResetCommand(FarmResetPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        // Nur OPs (Konsole gilt als OP)
        if (!sender.isOp()) {
            sender.sendMessage(plugin.msg("no-permission", "<red>Dazu hast du keine Berechtigung."));
            return true;
        }
        if (!plugin.isResetAllowed()) {
            sender.sendMessage(plugin.msg("reset-unavailable", "<red>Reset nicht m\u00f6glich. Siehe Konsole."));
            return true;
        }
        if (plugin.isResetting()) {
            sender.sendMessage(plugin.msg("reset-running", "<red>Die Farmwelt wird bereits zur\u00fcckgesetzt."));
            return true;
        }
        // Nachricht VOR dem Start senden (der Sender kann dabei gekickt werden)
        sender.sendMessage(plugin.msg("reset-started", "<green>Die Farmwelt wird jetzt zur\u00fcckgesetzt ..."));
        plugin.startReset();
        return true;
    }
}
