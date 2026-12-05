package com.aiplayer.team;

import com.aiplayer.config.AiPlayerConfig;
import com.aiplayer.entity.AiPlayer;
import com.aiplayer.entity.AiPlayerManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.Locale;
import java.util.Optional;

/**
 * 队伍色标：把同队的 AI 挂到原版计分板队伍上。
 * <p>
 * 原版玩家头顶名字的颜色由计分板队伍决定，所以这里不自己写渲染器，
 * 只维护队伍归属 —— 客户端（含其他玩家）看到的头顶名字会自动带上队伍颜色，
 * 同时 Tab 列表也会同步变色，联机时不需要额外发包。
 */
public final class TeamTagSync {
    /** 只管理自己创建的队伍，避免误删玩家手动建的计分板队伍 */
    private static final String PREFIX = "ai_t_";
    /** 队伍颜色池：跳过白色（默认色）和黑色（看不清） */
    private static final TeamColor[] COLORS = {
            TeamColor.RED, TeamColor.BLUE, TeamColor.GREEN, TeamColor.YELLOW,
            TeamColor.LIGHT_PURPLE, TeamColor.GOLD, TeamColor.AQUA,
            TeamColor.DARK_RED, TeamColor.DARK_BLUE, TeamColor.DARK_GREEN,
            TeamColor.DARK_PURPLE, TeamColor.DARK_AQUA
    };

    private TeamTagSync() {
    }

    /** 每 20 tick 调一次即可：队伍变化不是高频操作 */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        boolean enabled = AiPlayerConfig.get().teamColorTags;
        Scoreboard scoreboard = server.getScoreboard();
        for (AiPlayer ai : AiPlayerManager.get().all()) {
            if (ai.isRemoved()) {
                continue;
            }
            String player = ai.getScoreboardName();
            String team = ai.profile() == null ? null : ai.profile().team;
            PlayerTeam current = scoreboard.getPlayersTeam(player);
            if (enabled && team != null && !team.isBlank()) {
                PlayerTeam target = ensureTeam(scoreboard, team.trim());
                if (current != target) {
                    scoreboard.addPlayerToTeam(player, target);
                }
            } else if (current != null && current.getName().startsWith(PREFIX)) {
                // 关掉选项 / 清空队伍：把自己建的队伍归属摘掉，名字恢复默认白色
                scoreboard.removePlayerFromTeam(player, current);
            }
        }
    }

    private static PlayerTeam ensureTeam(Scoreboard scoreboard, String team) {
        String key = teamKey(team);
        PlayerTeam playerTeam = scoreboard.getPlayerTeam(key);
        if (playerTeam == null) {
            playerTeam = scoreboard.addPlayerTeam(key);
        }
        playerTeam.setDisplayName(Component.literal(team));
        TeamColor color = colorFor(team);
        if (playerTeam.getColor().orElse(null) != color) {
            playerTeam.setColor(Optional.of(color));
        }
        // 广播给所有客户端（Tab / 头顶名字颜色）
        scoreboard.onTeamChanged(playerTeam);
        return playerTeam;
    }

    /** 队伍名 -> 稳定的计分板队伍名（原版队伍名上限 16 字符） */
    private static String teamKey(String team) {
        String lower = team.toLowerCase(Locale.ROOT);
        String hash = Integer.toHexString(lower.hashCode());
        if (hash.length() > 4) {
            hash = hash.substring(hash.length() - 4);
        }
        int keep = 16 - PREFIX.length() - 1 - hash.length();
        String base = lower.replaceAll("[^a-z0-9_]", "_");
        if (base.length() > keep) {
            base = base.substring(0, Math.max(0, keep));
        }
        return PREFIX + base + "_" + hash;
    }

    /** 同一队名永远得到同一种颜色 */
    private static TeamColor colorFor(String team) {
        return COLORS[Math.floorMod(team.toLowerCase(Locale.ROOT).hashCode(), COLORS.length)];
    }
}
