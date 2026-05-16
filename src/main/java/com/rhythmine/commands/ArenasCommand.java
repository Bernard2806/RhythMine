package com.rhythmine.commands;

import com.rhythmine.arenas.gui.ArenaSelectorMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class ArenasCommand implements CommandExecutor {
    private final ArenaSelectorMenu menu;

    public ArenasCommand(ArenaSelectorMenu menu) {
        this.menu = menu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        menu.open(p);
        return true;
    }
}
