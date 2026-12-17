package com.cnaadditions;

import com.cnaadditions.reactor.physics.Params;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

/** Server config. Defaults match the design plan; values are read into a {@link Params} whenever the file changes. */
public final class CnaConfig {
    public static final ModConfigSpec SPEC;

    private static final DoubleValue LEAKAGE, DOPPLER, FUEL_LOAD_RATE;
    private static final DoubleValue LEGACY_K_FRESH, LEGACY_K_END, FUEL_RHO_RATE, FUEL_LIMITED_DELAY, PORT_SWAP_INTERVAL, REFUEL_EXCESS, DISCHARGE_BURNUP;
    private static final IntValue LEGACY_LIFE;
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
        LEAKAGE = b.comment("Neutron leakage size in fuel rods: k_eff = (sum of the assemblies' kInfinity) / (N + leakageRods). Higher makes small cores harder to bring critical.")
                .defineInRange("leakageRods", d.leakageRods, 0.0, 100.0);
        DOPPLER = b.comment("Doppler (fuel temperature) reactivity per unit of rod heat. Must be negative for a stable core.")
                .defineInRange("dopplerPerHeat", d.dopplerPerHeat, -1.0e-3, 0.0);
        FUEL_LOAD_RATE = b.comment("Fuel rods per second that can enter or leave the core's reactivity balance as rods are refuelled or run dry.")
                .defineInRange("fuelLoadRate", d.fuelLoadRate, 0.01, 100.0);
        FUEL_RHO_RATE = b.comment("Fastest rise of fuel reactivity, in dollars per second, as fresh assemblies are loaded into a running core.")
                .defineInRange("fuelReactivityRate", d.fuelReactivityRate, 0.001, 100.0);
        DECAY_TIME_SCALE = b.comment("Multiplier on decay heat time constants. 1 = minutes of decay heat after shutdown; lower makes it die away faster.")
                .defineInRange("decayHeatTimeScale", 1.0, 0.01, 100.0);
        b.pop();

        b.comment("Fuel assemblies and refuelling ports.").push("fuel");
        LEGACY_K_FRESH = b.comment("Infinite multiplication factor of a fresh legacy fuel assembly.")
                .defineInRange("legacyKFresh", d.legacyKFresh, 1.0, 2.0);
        LEGACY_K_END = b.comment("Infinite multiplication factor of a legacy assembly at the end of its life. Falls linearly with burnup.")
                .defineInRange("legacyKEnd", d.legacyKEnd, 0.5, 2.0);
        LEGACY_LIFE = b.comment("Life of a legacy assembly in ticks at 100% power. The default is one full CNA reactor rod (12 Nuclear Fuel).")
                .defineInRange("legacyLifeTicks", d.legacyLifeTicks, 20, Integer.MAX_VALUE);
        REFUEL_EXCESS = b.comment("The reactor asks for fresh fuel when its automatically driven control rods hold less excess reactivity than this, in dollars.")
                .defineInRange("refuelExcessDollars", d.refuelExcessDollars, 0.0, 100.0);
        FUEL_LIMITED_DELAY = b.comment("Seconds the excess reactivity must stay that low before auto-swap ports replace the most burnt assembly.")
                .defineInRange("fuelLimitedDelay", d.fuelLimitedDelay, 1.0, 3600.0);
        DISCHARGE_BURNUP = b.comment("Burnup (share of life used) at which an auto-swap port replaces an assembly before it runs dry.")
                .defineInRange("dischargeBurnup", d.dischargeBurnup, 0.0, 1.0);
        PORT_SWAP_INTERVAL = b.comment("Seconds a refuelling port in auto-swap mode waits between two swaps.")
                .defineInRange("portSwapInterval", d.portSwapInterval, 0.05, 3600.0);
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
        p.legacyKFresh = LEGACY_K_FRESH.get();
        p.legacyKEnd = Math.min(LEGACY_K_END.get(), p.legacyKFresh);
        p.legacyLifeTicks = LEGACY_LIFE.get();
        p.fuelReactivityRate = FUEL_RHO_RATE.get();
        p.fuelLimitedDelay = FUEL_LIMITED_DELAY.get();
        p.refuelExcessDollars = REFUEL_EXCESS.get();
        p.dischargeBurnup = DISCHARGE_BURNUP.get();
        p.portSwapInterval = PORT_SWAP_INTERVAL.get();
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
