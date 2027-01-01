package dev.aurelium.auraskills.bukkit.user;

import dev.aurelium.auraskills.api.skill.Skill;
import dev.aurelium.auraskills.api.skill.Skills;
import dev.aurelium.auraskills.bukkit.AuraSkills;
import dev.aurelium.auraskills.common.skill.LoadedSkill;
import dev.aurelium.auraskills.common.skill.SkillManager;
import dev.aurelium.auraskills.common.user.UserState;
import dev.aurelium.auraskills.common.util.TestSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Model #54D regression, invalidation, and concurrency tests for cached power/skill-average snapshots
 * and O(1) SkillManager enabled-skill lookups.
 */
public class PowerLevelCacheTest {

    private static ServerMock server;
    private static AuraSkills plugin;

    @BeforeAll
    static void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(AuraSkills.class, TestSession.create());
        server.getScheduler().performOneTick();
    }

    @AfterAll
    static void unload() {
        MockBukkit.unmock();
    }

    private static int manualPower(BukkitUser user) {
        int sum = 0;
        for (Map.Entry<Skill, Integer> entry : user.getSkillLevelMap().entrySet()) {
            if (entry.getKey().isEnabled()) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    private static double manualAverage(BukkitUser user) {
        int sum = 0;
        int count = 0;
        for (Map.Entry<Skill, Integer> entry : user.getSkillLevelMap().entrySet()) {
            if (entry.getKey().isEnabled()) {
                sum += entry.getValue();
                count++;
            }
        }
        return sum / (double) count;
    }

    @Test
    void powerAndAverageMatchManualCalculationAcrossMutations() {
        PlayerMock player = server.addPlayer();
        BukkitUser user = new BukkitUser(player.getUniqueId(), player, plugin);
        user.setSkillLevel(Skills.FARMING, 1);
        user.setSkillLevel(Skills.MINING, 1);

        assertEquals(manualPower(user), user.getPowerLevel());
        assertEquals(manualAverage(user), user.getSkillAverage(), 1e-9);

        // Cached repeated reads remain exact
        assertEquals(manualPower(user), user.getPowerLevel());
        assertEquals(manualAverage(user), user.getSkillAverage(), 1e-9);

        // setSkillLevel invalidates cache immediately
        user.setSkillLevel(Skills.FARMING, 42);
        user.setSkillLevel(Skills.MINING, 17);
        assertEquals(manualPower(user), user.getPowerLevel());
        assertEquals(manualAverage(user), user.getSkillAverage(), 1e-9);

        // applyState invalidates cache immediately
        UserState saved = user.getState();
        user.setSkillLevel(Skills.FARMING, 1);
        user.setSkillLevel(Skills.MINING, 1);
        assertEquals(manualPower(user), user.getPowerLevel());

        user.applyState(saved);
        assertEquals(manualPower(user), user.getPowerLevel());
        assertEquals(manualAverage(user), user.getSkillAverage(), 1e-9);
    }

    @Test
    void skillEnabledEpochInvalidatesCachedPowerSnapshot() {
        PlayerMock player = server.addPlayer();
        BukkitUser user = new BukkitUser(player.getUniqueId(), player, plugin);
        user.setSkillLevel(Skills.FIGHTING, 25);

        int initialPower = user.getPowerLevel();
        assertEquals(manualPower(user), initialPower);

        int epochBefore = SkillManager.getSkillEnabledEpoch();
        LoadedSkill loaded = plugin.getSkillManager().getSkill(Skills.FIGHTING);
        // Re-register bumps SKILL_ENABLED_EPOCH
        plugin.getSkillManager().register(Skills.FIGHTING, loaded);
        assertTrue(SkillManager.getSkillEnabledEpoch() > epochBefore);
        assertEquals(manualPower(user), user.getPowerLevel());
        assertTrue(plugin.getSkillManager().isSkillEnabledFast(Skills.FIGHTING) == loaded.options().enabled());
    }

    @Test
    void concurrentReadsAndLevelUpdatesConvergeCleanly() throws Exception {
        PlayerMock player = server.addPlayer();
        BukkitUser user = new BukkitUser(player.getUniqueId(), player, plugin);
        user.setSkillLevel(Skills.FARMING, 1);
        user.setSkillLevel(Skills.FORAGING, 1);

        ExecutorService pool = Executors.newFixedThreadPool(4);
        AtomicBoolean stop = new AtomicBoolean(false);
        CountDownLatch started = new CountDownLatch(4);
        List<Future<?>> futures = new ArrayList<>();

        // 3 async placeholder reader threads
        for (int t = 0; t < 3; t++) {
            futures.add(pool.submit(() -> {
                started.countDown();
                while (!stop.get()) {
                    int p = user.getPowerLevel();
                    double avg = user.getSkillAverage();
                    assertTrue(p >= 0, "power must be non-negative");
                    assertFalse(Double.isNaN(avg), "average must not be NaN");
                }
            }));
        }
        // 1 mutator thread
        futures.add(pool.submit(() -> {
            started.countDown();
            for (int i = 1; i <= 5000; i++) {
                user.setSkillLevel(Skills.FARMING, (i % 50) + 1);
                user.setSkillLevel(Skills.FORAGING, ((i * 3) % 40) + 1);
            }
            stop.set(true);
        }));

        started.await();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdownNow();

        assertEquals(manualPower(user), user.getPowerLevel());
        assertEquals(manualAverage(user), user.getSkillAverage(), 1e-9);
    }
}
