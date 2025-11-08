package dev.kazi.bcasestnt;

import dev.by1337.bc.addon.AbstractAddon;
import dev.by1337.bc.animation.AnimationRegistry;

import org.by1337.blib.util.SpacedNameKey;

import dev.kazi.bcasestnt.animation.TNT;

import java.io.File;

public class Bootstrap extends AbstractAddon {

    @Override
    protected void onEnable() {
        AnimationRegistry.INSTANCE.register("kazi:tnt", TNT::new);
        saveResourceToFile("tnt.yml", new File(getPlugin().getDataFolder(), "animations/kazi/tnt.yml"));
    }

    @Override
    protected void onDisable() {
        AnimationRegistry.INSTANCE.unregister(new SpacedNameKey("kazi:tnt"));
    }
}