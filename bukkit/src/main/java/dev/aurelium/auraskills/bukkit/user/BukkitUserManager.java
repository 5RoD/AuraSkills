package dev.aurelium.auraskills.bukkit.user;

import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.common.ref.PlayerRef;
import dev.aurelium.auraskills.common.user.User;
import dev.aurelium.auraskills.common.user.UserManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.aurelium.auraskills.bukkit.ref.BukkitPlayerRef.unwrap;
import static dev.aurelium.auraskills.bukkit.ref.BukkitPlayerRef.wrap;

public class BukkitUserManager extends UserManager {

    private final AuraSkills plugin;
    private volatile List<User> cachedOnlineUsers = List.of();
    private volatile long cachedOnlineUsersVersion = -1L;
    private volatile int cachedOnlinePlayerCount = -1;

    public BukkitUserManager(AuraSkills plugin) {
        super(plugin);
        this.plugin = plugin;
    }

    @NotNull
    public User getUser(Player player) {
        User user = playerDataMap.get(player.getUniqueId());
        if (user != null) {
            return user;
        } else {
            return createNewUser(player.getUniqueId(), wrap(player));
        }
    }

    @Override
    public User instantiateUser(UUID uuid, PlayerRef ref) {
        return new BukkitUser(uuid, ref != null ? unwrap(ref) : null, plugin);
    }

    @Override
    public List<User> getOnlineUsers() {
        var onlinePlayers = Bukkit.getOnlinePlayers();
        int playerCount = onlinePlayers.size();
        if (playerCount == 0) {
            return List.of();
        }
        long ver = this.onlineUsersVersion;
        if (ver == this.cachedOnlineUsersVersion && playerCount == this.cachedOnlinePlayerCount) {
            return this.cachedOnlineUsers;
        }
        List<User> online = new ArrayList<>(playerCount);
        for (Player player : onlinePlayers) {
            User user = playerDataMap.get(player.getUniqueId());
            if (user != null) {
                online.add(user);
            }
        }
        List<User> snapshot = java.util.Collections.unmodifiableList(online);
        this.cachedOnlineUsers = snapshot;
        this.cachedOnlinePlayerCount = playerCount;
        this.cachedOnlineUsersVersion = ver;
        return snapshot;
    }

}
