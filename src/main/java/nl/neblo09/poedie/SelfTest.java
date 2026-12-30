package nl.neblo09.poedie;

import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Alleen op de testserver (-Dpoedie.test). */
final class SelfTest {
    static void register() {
        if (System.getProperty("poedie.test") == null) return;
        java.util.function.Consumer<RegisterCommandsEvent> test = e -> e.getDispatcher().register(
                Commands.literal("poedietest").executes(c -> {
                    var server = c.getSource().getServer();
                    var level = server.overworld();
                    var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "zelftest");
                    var fake = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
                    new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), fake,
                            CommonListenerCookie.createInitial(profile, false));
                    fake.snapTo(0.5, -60, 0.5, 0F, 0F);
                    fake.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
                    Texts.load();
                    StringBuilder out = new StringBuilder();
                    for (String name : Horror.NAMES) {
                        try {
                            out.append(name).append('=').append(Horror.run(name, fake)).append(' ');
                            for (Ding d : level.getEntitiesOfClass(Ding.class, fake.getBoundingBox().inflate(90))) {
                                for (int i = 0; i < 1500 && !d.isRemoved(); i++) d.step(level, fake);
                                out.append("(weg=").append(d.isRemoved()).append(") ");
                                d.discard();
                            }
                        } catch (RuntimeException ex) {
                            com.mojang.logging.LogUtils.getLogger().error("zelftest", ex);
                            out.append(name).append("=FOUT ");
                        }
                    }
                    Horror.stop(server);
                    // twee spelers, het hele verhaal in een keer doorspoelen
                    var profile2 = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "zelftest2");
                    var second = new ServerPlayer(server, level, profile2, ClientInformation.createDefault());
                    new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), second,
                            CommonListenerCookie.createInitial(profile2, false));
                    second.snapTo(20.5, -60, 20.5, 0F, 0F);
                    Horror.start(fake);
                    for (int i = 0; i < 36 * 1200; i++) Horror.step(java.util.List.of(fake, second));
                    StringBuilder two = new StringBuilder();
                    for (Ding d : level.getEntitiesOfClass(Ding.class, fake.getBoundingBox().inflate(120))) {
                        two.append(d.targetName()).append("/skin=").append(d.victimName()).append(' ');
                    }
                    for (ServerPlayer p : java.util.List.of(fake, second)) {
                        int papers = 0;
                        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                            if (p.getInventory().getItem(i).is(net.minecraft.world.item.Items.PAPER)) papers++;
                        }
                        two.append(p.getGameProfile().name()).append(":papier=").append(papers).append(' ');
                    }
                    com.mojang.logging.LogUtils.getLogger().info("ZELFTEST2 {}", two);
                    Horror.stop(server);
                    com.mojang.logging.LogUtils.getLogger().info("ZELFTEST {}", out);
                    return 1;
                }));
        RegisterCommandsEvent.BUS.addListener(test);
    }
}
