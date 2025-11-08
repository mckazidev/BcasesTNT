package dev.kazi.bcasestnt.manager;

import blib.com.mojang.serialization.Codec;
import blib.com.mojang.serialization.codecs.RecordCodecBuilder;

import org.by1337.blib.geom.Vec3d;

import java.util.List;

public class Config {

    private final List<Vec3d> positions;
    private final String title;
    private final int selectTimeSeconds;
    private final double heightPrize;

    public Config(List<Vec3d> positions, String title, int selectTimeSeconds, double heightPrize) {
        this.positions = positions;
        this.title = title;
        this.selectTimeSeconds = selectTimeSeconds;
        this.heightPrize = heightPrize;
    }

    public static Codec<Config> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                Vec3d.CODEC.listOf().fieldOf("positions").forGetter(Config::positions),
                Codec.STRING.fieldOf("title").forGetter(Config::title),
                Codec.INT.fieldOf("selectTime").forGetter(Config::selectTimeSeconds),
                Codec.DOUBLE.fieldOf("heightPrize").forGetter(Config::heightPrize)
        ).apply(instance, Config::new));
    }

    public List<Vec3d> positions() {
        return positions;
    }

    public String title() {
        return title;
    }

    public int selectTimeSeconds() {
        return selectTimeSeconds;
    }

    public double heightPrize() {
        return heightPrize;
    }
}
