package dev.kazi.bcasestnt.animation;

import dev.by1337.bc.CaseBlock;

import dev.by1337.bc.annotations.AsyncOnly;
import dev.by1337.bc.annotations.SyncOnly;

import dev.by1337.bc.animation.AbstractAnimation;
import dev.by1337.bc.animation.AnimationContext;

import dev.by1337.bc.engine.MoveEngine;

import dev.by1337.bc.particle.ParticleUtil;

import dev.by1337.bc.prize.Prize;
import dev.by1337.bc.prize.PrizeSelector;

import dev.by1337.bc.task.AsyncTask;

import dev.by1337.bc.world.WorldEditor;

import dev.by1337.bc.yaml.CashedYamlContext;

import dev.by1337.virtualentity.api.entity.EquipmentSlot;
import dev.by1337.virtualentity.api.virtual.VirtualEntity;
import dev.by1337.virtualentity.api.virtual.decoration.VirtualArmorStand;
import dev.by1337.virtualentity.api.virtual.item.VirtualItem;

import dev.kazi.bcasestnt.manager.Config;

import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.by1337.blib.geom.Vec3d;
import org.by1337.blib.geom.Vec3i;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.Material;
import org.bukkit.Particle;

import org.bukkit.plugin.Plugin;

import org.bukkit.block.Block;

import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;

import org.bukkit.inventory.ItemStack;

import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import org.bukkit.metadata.FixedMetadataValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.concurrent.atomic.AtomicInteger;

public class TNT extends AbstractAnimation implements Listener {

    private final Config config;
    private final Prize winner;
    private final Map<Vec3i, Prize> blockPrizes = new HashMap<>();
    private final Map<Vec3i, VirtualArmorStand> tntStands = new HashMap<>();
    private final List<VirtualItem> prizeItems = new ArrayList<>();
    private volatile Vec3i clickedBlockPos;
    private volatile Vec3i explodedBlockPos;
    private volatile boolean titleShown = false;
    private WorldEditor worldEditor;
    private VirtualItem winnerPrizeItem;
    private AsyncTask lavaParticleTask;
    private AsyncTask blockOutlineTask;

    public TNT(CaseBlock caseBlock, AnimationContext context, Runnable onEndCallback,
               PrizeSelector prizeSelector, CashedYamlContext config, Player player) {
        super(caseBlock, context, onEndCallback, prizeSelector, config, player);
        this.config = config.get("settings", v -> v.decode(Config.codec()).getOrThrow().getFirst());
        this.winner = prizeSelector.getRandomPrize();
    }

    @Override
    @SyncOnly
    protected void onStart() {
        caseBlock.hideHologram();
        worldEditor = new WorldEditor(world);
        Plugin plugin = caseBlock.plugin();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    @AsyncOnly
    protected void animate() throws InterruptedException {
        sleepTicks(10);

        Vec3d standStartPos = center.add(0, 0.1, 0);

        List<Prize> prizes = new ArrayList<>();
        int winnerIndex = RANDOM.nextInt(config.positions().size());
        for (int i = 0; i < config.positions().size(); i++) {
            if (i == winnerIndex) {
                prizes.add(winner);
            } else {
                prizes.add(prizeSelector.getRandomPrize());
            }
        }

        AtomicInteger landedCount = new AtomicInteger(0);
        int totalStands = config.positions().size();

        for (int i = 0; i < config.positions().size(); i++) {
            Vec3d offset = config.positions().get(i);
            Vec3d targetPos = center.add(offset);
            Vec3i tntBlockPos = new Vec3i(
                    (int) Math.floor(targetPos.x),
                    (int) Math.floor(targetPos.y),
                    (int) Math.floor(targetPos.z)
            );
            Prize prize = prizes.get(i);
            blockPrizes.put(tntBlockPos, prize);

            VirtualArmorStand stand = VirtualArmorStand.create();
            stand.setNoBasePlate(true);
            stand.setSilent(true);
            stand.setMarker(true);
            stand.setSmall(false);
            stand.setInvisible(true);
            stand.setNoGravity(true);
            stand.setEquipment(EquipmentSlot.HEAD, new ItemStack(Material.TNT));
            stand.setPos(standStartPos);
            trackEntity(stand);
            tntStands.put(tntBlockPos, stand);

            Vec3d destPos = new Vec3d(tntBlockPos).add(0.5, 0.0, 0.5);

            playSound(
                    standStartPos,
                    Sound.BLOCK_PISTON_EXTEND,
                    0.6f,
                    1.0f
            );

            spawnParticle(
                    Particle.LAVA,
                    standStartPos.x,
                    standStartPos.y + 2.0,
                    standStartPos.z,
                    15,
                    0.4,
                    0.4,
                    0.4,
                    0.02
            );

            playSound(
                    standStartPos,
                    Sound.BLOCK_LAVA_POP,
                    0.7f,
                    1.2f
            );

            double distance = Math.sqrt(
                    Math.pow(destPos.x - standStartPos.x, 2) +
                            Math.pow(destPos.z - standStartPos.z, 2)
            );
            double height = (4.0 + distance * 0.3) * 0.6;
            double speed = 2.5;

            MoveEngine.goToParabola(stand, destPos, speed, height).onEnd(() -> {
                sync(() -> {
                    Block block = tntBlockPos.toBlock(world);
                    block.setType(Material.TNT, false);
                    removeEntity(stand);
                    tntStands.remove(tntBlockPos);
                    playSound(
                            destPos,
                            Sound.BLOCK_GRASS_PLACE,
                            0.8f,
                            1.2f
                    );
                    spawnParticle(
                            Particle.CLOUD,
                            destPos,
                            10,
                            0.4,
                            0.4,
                            0.4,
                            0.03
                    );
                    landedCount.incrementAndGet();
                }).start();
            }).start(this);

            sleepTicks(7);
        }

        while (landedCount.get() < totalStands) {
            sleepTicks(2);
        }

        sleepTicks(10);

        sendTitle("", config.title(), 10, 60, 10);
        titleShown = true;
        playSound(
                player.getLocation(),
                Sound.BLOCK_NOTE_BLOCK_PLING,
                1.0f,
                1.0f
        );

        long selectTimeMs = config.selectTimeSeconds() * 1000L;
        long startTime = System.currentTimeMillis();

        while (clickedBlockPos == null) {
            long elapsed = System.currentTimeMillis() - startTime;
            if (elapsed >= selectTimeMs) {
                List<Vec3i> availablePositions = new ArrayList<>(blockPrizes.keySet());
                if (!availablePositions.isEmpty()) {
                    Vec3i randomPos = availablePositions.get(RANDOM.nextInt(availablePositions.size()));
                    sync(() -> {
                        Block block = randomPos.toBlock(world);
                        if (block.getType() == Material.TNT) {
                            playSound(
                                    player.getLocation(),
                                    Sound.ENTITY_TNT_PRIMED,
                                    1.0f,
                                    1.0f
                            );
                            block.setType(Material.AIR, false);
                            Vec3d tntPos = new Vec3d(randomPos).add(0.5, 0.0, 0.5);
                            TNTPrimed primed = world.spawn(
                                    tntPos.toLocation(world),
                                    TNTPrimed.class
                            );
                            primed.setMetadata("BCASES_TNT",
                                    new FixedMetadataValue(caseBlock.plugin(), Bukkit.getConsoleSender()));
                            clickedBlockPos = randomPos;
                            update();
                        }
                    }).start();
                }
            }
            if (clickedBlockPos == null) {
                sleepTicks(5);
            }
        }

        Vec3d centralPos = new Vec3d(clickedBlockPos).add(0.5, 0.5, 0.5);

        playSound(
                centralPos,
                Sound.ENTITY_TNT_PRIMED,
                1.0f,
                1.0f
        );

        AtomicInteger lavaTickCount = new AtomicInteger(0);
        int maxTicks = 80;

        lavaParticleTask = new AsyncTask() {
            @Override
            public void run() {
                if (lavaTickCount.get() >= maxTicks) {
                    cancel();
                    return;
                }

                int currentTick = lavaTickCount.getAndIncrement();

                if (currentTick % 15 == 0) {
                    playSound(
                            centralPos,
                            Sound.BLOCK_NOTE_BLOCK_HAT,
                            0.4f,
                            1.5f + (float) currentTick / maxTicks
                    );
                }

                if (currentTick % 3 == 0) {
                    spawnParticle(
                            Particle.LAVA,
                            centralPos.x,
                            centralPos.y + 1.2,
                            centralPos.z,
                            1,
                            0.15,
                            0.15,
                            0.15,
                            0.01
                    );
                }

                if (currentTick % 5 == 0) {
                    spawnParticle(
                            Particle.DRIP_LAVA,
                            centralPos.x,
                            centralPos.y + 0.3,
                            centralPos.z,
                            1,
                            0.1,
                            0.1,
                            0.1,
                            0.01
                    );
                }
            }
        }.timer().delay(2);
        addTask(lavaParticleTask);

        while (explodedBlockPos == null) {
            sleepTicks(2);
        }

        if (lavaParticleTask != null) {
            lavaParticleTask.cancel();
        }

        Prize clickedPrize = blockPrizes.get(clickedBlockPos);
        Vec3d prizePos = new Vec3d(clickedBlockPos)
                .add(0.5, config.heightPrize(), 0.5);

        winnerPrizeItem = clickedPrize.createVirtualItem(prizePos);
        trackEntity(winnerPrizeItem);

        playSound(
                prizePos,
                Sound.ENTITY_PLAYER_LEVELUP,
                1.0f,
                1.5f
        );

        Vec3d blockPos = new Vec3d(clickedBlockPos).add(0.5, 0.0, 0.5);
        blockOutlineTask = new AsyncTask() {
            @Override
            public void run() {
                ParticleUtil.spawnBlockOutlining(blockPos, TNT.this, Particle.FLAME, 0.1);
            }
        }.timer().delay(6);
        addTask(blockOutlineTask);

        sleepTicks(60);

        for (Vec3i pos : blockPrizes.keySet()) {
            if (!pos.equals(clickedBlockPos)) {
                sync(() -> {
                    Block block = pos.toBlock(world);
                    if (block.getType() == Material.TNT) {
                        block.setType(Material.AIR, false);
                    }
                }).start();

                Vec3d tntPos = new Vec3d(pos).add(0.5, 0.5, 0.5);

                playSound(
                        tntPos,
                        Sound.ENTITY_GENERIC_EXPLODE,
                        1.0f,
                        1.0f
                );

                spawnParticle(
                        Particle.EXPLOSION_LARGE,
                        tntPos,
                        1,
                        0,
                        0,
                        0,
                        0
                );

                spawnParticle(
                        Particle.FLAME,
                        tntPos,
                        20,
                        0.5,
                        0.5,
                        0.5,
                        0.12
                );

                spawnParticle(
                        Particle.SMOKE_LARGE,
                        tntPos,
                        15,
                        0.5,
                        0.5,
                        0.5,
                        0.1
                );
            }
        }

        sleepTicks(5);

        sync(() -> {
            for (Map.Entry<Vec3i, Prize> entry : blockPrizes.entrySet()) {
                Vec3i pos = entry.getKey();
                if (!pos.equals(clickedBlockPos)) {
                    Prize prize = entry.getValue();
                    Vec3d otherPrizePos = new Vec3d(pos).add(0.5, config.heightPrize(), 0.5);
                    VirtualItem prizeItem = prize.createVirtualItem(otherPrizePos);
                    trackEntity(prizeItem);
                    prizeItems.add(prizeItem);

                    playSound(
                            otherPrizePos,
                            Sound.BLOCK_END_PORTAL_FRAME_FILL,
                            0.8f,
                            1.0f
                    );

                    spawnParticle(
                            Particle.EXPLOSION_NORMAL,
                            otherPrizePos,
                            8,
                            0.3,
                            0.3,
                            0.3,
                            0.1
                    );
                }
            }
        }).start();

        sleepTicks(40);

        if (blockOutlineTask != null) {
            blockOutlineTask.cancel();
        }

        sync(() -> {
            for (VirtualItem item : prizeItems) {
                removeEntity(item);
            }
            if (winnerPrizeItem != null) {
                removeEntity(winnerPrizeItem);
            }
        }).start();

        sleepTicks(30);
    }

    @Override
    @SyncOnly
    protected void onEnd() {
        if (lavaParticleTask != null) {
            lavaParticleTask.cancel();
        }
        if (blockOutlineTask != null) {
            blockOutlineTask.cancel();
        }
        sync(() -> {
            for (Vec3i pos : blockPrizes.keySet()) {
                Block block = pos.toBlock(world);
                if (block.getType() == Material.TNT) {
                    block.setType(Material.AIR, false);
                }
            }
            if (worldEditor != null) {
                worldEditor.close();
            }
            caseBlock.showBlock();
        }).start();
        Prize prize = clickedBlockPos != null && blockPrizes.containsKey(clickedBlockPos)
                ? blockPrizes.get(clickedBlockPos) : winner;
        blockPrizes.clear();
        tntStands.clear();
        prizeItems.clear();
        caseBlock.showHologram();
        caseBlock.givePrize(prize, player);
        HandlerList.unregisterAll(this);
    }

    @Override
    @SyncOnly
    protected void onClick(VirtualEntity entity, Player clicker) {
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Vec3i pos = new Vec3i(block);

        if (block.getType() == Material.TNT &&
                blockPrizes.containsKey(pos)) {
            event.setCancelled(true);
        }

        if (pos.equals(blockPos)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockIgnite(BlockIgniteEvent event) {
        if (event.getBlock().getType() != Material.TNT) {
            return;
        }
        Vec3i pos = new Vec3i(event.getBlock());
        if (!blockPrizes.containsKey(pos)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent event) {
        boolean isOurTnt = false;
        for (Block block : event.blockList()) {
            Vec3i pos = new Vec3i(block);
            if (blockPrizes.containsKey(pos)) {
                isOurTnt = true;
                break;
            }
        }
        if (isOurTnt) {
            event.setCancelled(true);
            event.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION ||
                event.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            if (event instanceof EntityDamageByEntityEvent) {
                EntityDamageByEntityEvent damageEvent =
                        (EntityDamageByEntityEvent) event;
                if (damageEvent.getDamager() instanceof TNTPrimed) {
                    TNTPrimed tnt = (TNTPrimed) damageEvent.getDamager();
                    if (tnt.hasMetadata("BCASES_TNT")) {
                        event.setCancelled(true);
                        return;
                    }
                }
            } else {
                Vec3d damagePos = new Vec3d(event.getEntity().getLocation());
                for (Vec3i pos : blockPrizes.keySet()) {
                    Vec3d tntPos = new Vec3d(pos).add(0.5, 0.5, 0.5);
                    double distance = damagePos.distance(tntPos);
                    if (distance <= 5.0) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (event.getEntity() instanceof TNTPrimed) {
            TNTPrimed tnt = (TNTPrimed) event.getEntity();
            if (!tnt.hasMetadata("BCASES_TNT")) {
                return;
            }

            event.setCancelled(true);
            event.blockList().clear();

            Vec3d explodePos = new Vec3d(tnt.getLocation());
            playSound(
                    explodePos,
                    Sound.ENTITY_GENERIC_EXPLODE,
                    1.0f,
                    1.0f
            );

            Vec3i pos = new Vec3i(tnt.getLocation().getBlock());
            explodedBlockPos = pos;

            if (lavaParticleTask != null) {
                lavaParticleTask.cancel();
            }

            Block block = pos.toBlock(world);
            if (block.getType() == Material.TNT) {
                block.setType(Material.AIR, false);
            }

            update();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteractBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.TNT) {
            return;
        }
        Vec3i pos = new Vec3i(block);
        if (blockPrizes.containsKey(pos)) {
            event.setCancelled(true);
        }
    }

    @Override
    @SyncOnly
    public void onInteract(PlayerInteractEvent event) {
        if (clickedBlockPos != null ||
                !event.getPlayer().equals(player)) {
            return;
        }

        if (!titleShown) {
            return;
        }

        if (event.getAction() != Action.LEFT_CLICK_BLOCK) {
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.TNT) {
            return;
        }

        Vec3i pos = new Vec3i(block);
        if (!blockPrizes.containsKey(pos)) {
            return;
        }

        event.setCancelled(true);

        sync(() -> {
            playSound(
                    player.getLocation(),
                    Sound.ENTITY_TNT_PRIMED,
                    1.0f,
                    1.0f
            );

            Block tntBlock = pos.toBlock(world);
            tntBlock.setType(Material.AIR, false);

            Vec3d tntPos = new Vec3d(pos).add(0.5, 0.0, 0.5);
            TNTPrimed primed = world.spawn(
                    tntPos.toLocation(world),
                    TNTPrimed.class
            );
            primed.setMetadata("BCASES_TNT",
                    new FixedMetadataValue(caseBlock.plugin(), Bukkit.getConsoleSender()));

            clickedBlockPos = pos;
            update();
        }).start();
    }
}