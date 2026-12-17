package com.cnaadditions;

import com.cnaadditions.reactor.physics.Params;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;

/** Server config. Defaults match the design plan; values are read into a {@link Params} whenever the file changes. */
public final class CnaConfig {
    public static final ModConfigSpec SPEC;

    private static final DoubleValue K_INFINITY, LEAKAGE, DOPPLER, FUEL_LOAD_RATE;
    private static final DoubleValue GRAPHITE_WORTH, BORON_WORTH, SHUTDOWN_MARGIN, TIP_FRACTION, ORM_FRACTION;
    private static final DoubleValue GRAPHITE_STROKE, GRAPHITE_SCRAM, BORON_STROKE, BORON_SCRAM;
    private static final DoubleValue REG_MIN_PERIOD, REG_TAU;
    private static final DoubleValue DECAY_TIME_SCALE;
    private static final DoubleValue TRIP_POWER, TRIP_PERIOD, TRIP_FUEL_TEMP, TRIP_COOLING, RESTART_DELAY;

    private static volatile Params params = Params.defaults();

    static {
        Params d = Params.defaults();
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Reactor core. Applies to reactors with a Reactor Controller; reactors without one keep Create: New Age's behaviour.")
                .push("core");
        K_INFINITY = b.comment("Infinite multiplication factor of legacy CNA fuel. Higher means more excess reactivity to hold down with control rods.")
                .defineInRange("kInfinity", d.kInfinity, 1.0, 2.0);
        LEAKAGE = b.comment("Neutron leakage size in fuel rods: k_eff = kInfinity * N / (N + leakageRods). Higher makes small cores harder to bring critical.")
                .defineInRange("leakageRods", d.leakageRods, 0.0, 100.0);
        DOPPLER = b.comment("Doppler (fuel temperature) reactivity per unit of rod heat. Must be negative for a stable core.")
                .defineInRange("dopplerPerHeat", d.dopplerPerHeat, -1.0e-3, 0.0);
        FUEL_LOAD_RATE = b.comment("Fuel rods per second that can enter or leave the core's reactivity balance as rods are refuelled or run dry.")
                .defineInRange("fuelLoadRate", d.fuelLoadRate, 0.01, 100.0);
        DECAY_TIME_SCALE = b.comment("Multiplier on decay heat time constants. 1 = minutes of decay heat after shutdown; lower makes it die away faster.")
                .defineInRange("decayHeatTimeScale", 1.0, 0.01, 100.0);
        b.pop();

        b.comment("Control rods. Worth is reactivity of a fully inserted rod with four or more neighbouring fuel rods.").push("controlRods");
        GRAPHITE_WORTH = b.defineInRange("graphiteTippedWorth", d.graphiteWorth, 0.0, 1.0);
        BORON_WORTH = b.defineInRange("boronCarbideWorth", d.boronWorth, 0.0, 1.0);
        TIP_FRACTION = b.comment("Positive reactivity of a graphite displacer entering the core, as a fraction of the rod's worth (the RBMK positive scram).")
                .defineInRange("graphiteTipFraction", d.graphiteTipFraction, 0.0, 1.0);
        ORM_FRACTION = b.comment("Operational reactivity margin warning: inserted graphite-tipped rod worth below this share of their number.")
                .defineInRange("ormMinFraction", d.ormMinFraction, 0.0, 1.0);
        SHUTDOWN_MARGIN = b.comment("The controller only takes a reactor over if all rods fully in leave it at least this subcritical (with every rod fuelled).")
                .defineInRange("minShutdownMargin", d.minShutdownMargin, 0.0, 1.0);
        GRAPHITE_STROKE = b.comment("Seconds for a full stroke while regulating.").defineInRange("graphiteTippedStroke", d.graphiteStroke, 0.1, 600.0);
        GRAPHITE_SCRAM = b.comment("Seconds for a full SCRAM drop.").defineInRange("graphiteTippedScramStroke", d.graphiteScramStroke, 0.1, 600.0);
        BORON_STROKE = b.defineInRange("boronCarbideStroke", d.boronStroke, 0.1, 600.0);
        BORON_SCRAM = b.defineInRange("boronCarbideScramStroke", d.boronScramStroke, 0.1, 600.0);
        b.pop();

        b.push("regulator");
        REG_MIN_PERIOD = b.comment("Shortest power period, in seconds, the regulator raises power with. Shorter starts up faster but nearer the period trip.")
                .defineInRange("minPeriod", d.regulatorMinPeriod, 5.0, 600.0);
        REG_TAU = b.comment("Regulator time constant in seconds.").defineInRange("timeConstant", d.regulatorTau, 1.0, 600.0);
        b.pop();

        b.comment("Reactor protection system: automatic SCRAM limits.").push("protection");
        TRIP_POWER = b.comment("Trip above this fraction of nominal power.").defineInRange("highPower", d.tripPower, 0.1, 100.0);
        TRIP_PERIOD = b.comment("Trip when power rises with a period shorter than this many seconds.").defineInRange("shortPeriod", d.tripPeriod, 0.1, 600.0);
        TRIP_FUEL_TEMP = b.comment("Trip when the hottest rod passes this share of the meltdown heat.").defineInRange("highFuelTemperature", d.tripFuelTemp, 0.05, 1.0);
        TRIP_COOLING = b.comment("Trip when less than this share of the heat made is carried away for several seconds (low coolant flow).")
                .defineInRange("lowCooling", d.tripCooling, 0.0, 1.0);
        RESTART_DELAY = b.comment("Seconds every condition must stay safe before an automatic restart.").defineInRange("restartDelay", d.restartDelay, 0.0, 3600.0);
        b.pop();

        SPEC = b.build();
    }

    private CnaConfig() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(ModConfigEvent.Loading.class, e -> reload(e));
        modBus.addListener(ModConfigEvent.Reloading.class, e -> reload(e));
    }

    private static void reload(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        Params p = Params.defaults();
        p.kInfinity = K_INFINITY.get();
        p.leakageRods = LEAKAGE.get();
        p.dopplerPerHeat = DOPPLER.get();
        p.fuelLoadRate = FUEL_LOAD_RATE.get();
        double scale = DECAY_TIME_SCALE.get();
        for (int i = 0; i < p.decayTaus.length; i++) p.decayTaus[i] *= scale;
        p.graphiteWorth = GRAPHITE_WORTH.get();
        p.boronWorth = BORON_WORTH.get();
        p.graphiteTipFraction = TIP_FRACTION.get();
        p.ormMinFraction = ORM_FRACTION.get();
        p.minShutdownMargin = SHUTDOWN_MARGIN.get();
        p.graphiteStroke = GRAPHITE_STROKE.get();
        p.graphiteScramStroke = GRAPHITE_SCRAM.get();
        p.boronStroke = BORON_STROKE.get();
        p.boronScramStroke = BORON_SCRAM.get();
        p.regulatorMinPeriod = REG_MIN_PERIOD.get();
        p.regulatorTau = REG_TAU.get();
        p.tripPower = TRIP_POWER.get();
        p.tripPeriod = TRIP_PERIOD.get();
        p.tripFuelTemp = TRIP_FUEL_TEMP.get();
        p.tripCooling = TRIP_COOLING.get();
        p.restartDelay = RESTART_DELAY.get();
        params = p;
    }

    /** Current reactor parameters. Treat as read-only. */
    public static Params params() {
        return params;
    }
}
