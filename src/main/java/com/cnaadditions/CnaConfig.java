package com.cnaadditions;

import com.cnaadditions.radiation.RadiationParams;
import com.cnaadditions.reactor.physics.Params;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

/** Server config. Defaults match the design plan; values are read into a {@link Params} whenever the file changes. */
public final class CnaConfig {
    public static final ModConfigSpec SPEC;

    private static final DoubleValue LEAKAGE, DOPPLER, FUEL_LOAD_RATE;
    private static final DoubleValue LEGACY_K_FRESH, LEGACY_K_END, FUEL_RHO_RATE, FUEL_LIMITED_DELAY, PORT_SWAP_INTERVAL, REFUEL_EXCESS, DISCHARGE_BURNUP;
    private static final IntValue LEGACY_LIFE, NATURAL_LIFE, LEU2_LIFE, THORIUM_LIFE, BLANKET_LIFE, SPENT_COOLING, INTERMEDIATE_DECAY, LOW_DECAY;
    private static final DoubleValue THORIUM_K_FRESH, THORIUM_K_END, BLANKET_K_FRESH, BLANKET_K_END, BLANKET_HEAT, RACK_MELT;
    private static final BooleanValue RACK_MELTDOWN, GRAPHITE_FIRES;
    private static final DoubleValue BORON_PER_ITEM, BORON_MAX;
    private static final DoubleValue NATURAL_K_FRESH, NATURAL_K_END, LEU2_K_FRESH, LEU2_K_END;
    private static final DoubleValue GRAPHITE_WORTH, BORON_WORTH, SHUTDOWN_MARGIN, TIP_FRACTION, ORM_INSERTION;
    private static final DoubleValue RBMK_FLOW, MAGNOX_FLOW, TRIP_LOW_FLOW, TRIP_MAGNOX_OUTLET, TRIP_QUALITY, OVERPOWER_LIMIT, FAST_START_PERIOD, FUEL_DAMAGE;
    private static final DoubleValue EXPLOSION_POWER, EXPLOSION_ENERGY, BLAST_MAX, FALLOUT_HALF_LIFE, FALLOUT_MAX, HYDROGEN_IGNITION, RECOMBINER_RATE;
    private static final BooleanValue OVERRIDES_ALLOWED, EXPLOSION_DAMAGE, EXPLOSION_DEBRIS, EXPLOSION_FALLOUT;
    private static final IntValue CONTAINMENT_VOLUME, CONTAINMENT_THICKNESS, BLAST_PER_TICK, REFERENCE_CHANNELS;
    private static final DoubleValue GRAPHITE_STROKE, GRAPHITE_SCRAM, BORON_STROKE, BORON_SCRAM;
    private static final DoubleValue REG_MIN_PERIOD, REG_TAU;
    private static final DoubleValue DECAY_TIME_SCALE;
    private static final DoubleValue XENON_DOLLARS, IODINE_HALF_LIFE, XENON_HALF_LIFE, XENON_BURN, RESTART_EXCESS;
    private static final DoubleValue TRIP_POWER, TRIP_PERIOD, TRIP_FUEL_TEMP, TRIP_COOLING, TRIP_COOLANT, RESTART_DELAY;
    private static final DoubleValue MODERATED_SHARE, RBMK_HEAT, RBMK_LIFE, MAGNOX_HEAT, MAGNOX_LIFE, RATED_HEAT, WATER_HEAT, CO2_HEAT, VOID_DOLLARS, NOMINAL_VOID;
    private static final IntValue GRAPHITE_FACES;
    private static final DoubleValue CANDU_HEAT, CANDU_LIFE, CANDU_NAT_K_FRESH, CANDU_NAT_K_END, CANDU_TH_K_FRESH, CANDU_TH_K_END, CANDU_VOID,
            CANDU_FLOW, HEAVY_WATER_HEAT, TRIP_CANDU_QUALITY, CANDU_DRAINED, CALANDRIA_FULL, HEAVY_WATER_YIELD, TRIP_MODERATOR;
    private static final DoubleValue MOD_HEAT_SHARE, MOD_COLD, MOD_HOT, SETBACK_START, SETBACK_FULL, MOD_BOIL, MOD_CAPACITY, MOD_LOSS, MOD_LATENT,
            TRITIUM_PER_HEAT, TRITIUM_HALF_LIFE, TRU_THROUGHPUT, TRU_EFFICIENCY, TRU_RPM, TRU_STRESS, TRITIUM_CI_PER_MB, TRITIUM_FALLOUT;
    private static final DoubleValue PWR_HEAT, PWR_LIFE, LEU45_K_FRESH, LEU45_K_END, PWR_VOID, PWR_FLOW, PWR_WATER_HEAT, PRESSURISER_RATE, PRESSURE_LOSS,
            TRIP_PRESSURE, RELIEF_OPEN, BURST_PRESSURE, BURST_MAX, SG_BURST_RADIUS, PRESSURE_DAMAGE, STEAM_DAMAGE, OUTAGE_DECAY;
    private static final IntValue LEU45_LIFE, SG_RATE;
    private static final DoubleValue PEBBLE_NEON_HEAT, PEBBLE_HELIUM_HEAT, PEBBLE_LIFE, PEBBLE_FLOW, NEON_HEAT, HELIUM_HEAT, PEBBLE_LEU_K_FRESH, PEBBLE_LEU_K_END,
            PEBBLE_TH_K_FRESH, PEBBLE_TH_K_END, PEBBLE_DOPPLER, PEBBLE_PASSIVE, PEBBLE_RUNBACK, PEBBLE_PASSES, TRIP_PEBBLE_OUTLET;
    private static final IntValue PEBBLE_LEU_LIFE, PEBBLE_TH_LIFE;
    private static final DoubleValue MSR_HEAT, MSR_FLOW, MSR_TRIP_OUTLET, MSR_TRIP_INLET, MSR_VESSEL_LIMIT, MSR_BURN, MSR_MAX_CONC, MSR_SPARGED_XENON,
            MSR_BREEDING, MSR_PA_HALF_LIFE, MSR_DECAY_TANK, MSR_PROCESS_HOURS, MSR_BREED_TARGET, MSR_PROCESSOR_FLUORINE,
            MSR_PRECURSOR, MSR_SALT_COEFF, MSR_GRAPHITE_COEFF, MSR_PLUG_MELT, MSR_FILL_HELIUM, MSR_SPARGER_HELIUM;
    private static final IntValue MSR_DRAIN_TANK, CALUTRON_LITHIUM, CALUTRON_URANIUM;
    private static final IntValue CANDU_NAT_LIFE, CANDU_TH_LIFE, CANDU_BLANKET_LIFE;
    private static final BooleanValue RAD_ENABLED, RAD_MOBS;
    private static final ModConfigSpec.EnumValue<RadiationParams.Units> RAD_UNITS;
    private static final DoubleValue RAD_STRENGTH, RAD_ROD, RAD_HOT_FUEL, RAD_HALF_LIFE, RAD_MILD, RAD_SICK, RAD_SEVERE, RAD_LETHAL, RAD_SUIT;

    private static volatile Params params = Params.defaults();
    private static volatile RadiationParams radiation = RadiationParams.defaults();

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
        NATURAL_K_FRESH = b.comment("Infinite multiplication factor of a fresh natural uranium assembly in a graphite, CO2-cooled (Magnox) core. Light water or no moderator lowers it below critical.")
                .defineInRange("naturalUraniumKFresh", d.naturalKFresh, 0.5, 2.0);
        NATURAL_K_END = b.comment("Infinite multiplication factor of a natural uranium assembly at the end of its life, in a Magnox core.")
                .defineInRange("naturalUraniumKEnd", d.naturalKEnd, 0.5, 2.0);
        NATURAL_LIFE = b.comment("Life of a natural uranium assembly in ticks at 100% power, before the reactor type's life multiplier.")
                .defineInRange("naturalUraniumLifeTicks", d.naturalLifeTicks, 20, Integer.MAX_VALUE);
        LEU2_K_FRESH = b.comment("Infinite multiplication factor of a fresh LEU 2% assembly in a graphite, water-cooled (RBMK) core. CO2 raises it slightly; no moderator lowers it below critical.")
                .defineInRange("leu2KFresh", d.leu2KFresh, 0.5, 2.0);
        LEU2_K_END = b.comment("Infinite multiplication factor of an LEU 2% assembly at the end of its life, in an RBMK core.")
                .defineInRange("leu2KEnd", d.leu2KEnd, 0.5, 2.0);
        LEU2_LIFE = b.comment("Life of an LEU 2% assembly in ticks at 100% power, before the reactor type's life multiplier.")
                .defineInRange("leu2LifeTicks", d.leu2LifeTicks, 20, Integer.MAX_VALUE);
        THORIUM_K_FRESH = b.comment("Infinite multiplication factor of a fresh thorium + U-233 assembly in a graphite, CO2-cooled (Magnox) core. Light water lowers it slightly; no moderator lowers it below critical.")
                .defineInRange("thoriumKFresh", d.thoriumKFresh, 0.5, 2.0);
        THORIUM_K_END = b.comment("Infinite multiplication factor of a thorium + U-233 assembly at the end of its life. Breeding keeps it close to the fresh value.")
                .defineInRange("thoriumKEnd", d.thoriumKEnd, 0.5, 2.0);
        THORIUM_LIFE = b.comment("Life of a thorium + U-233 assembly in ticks at 100% power, before the reactor type's life multiplier.")
                .defineInRange("thoriumLifeTicks", d.thoriumLifeTicks, 20, Integer.MAX_VALUE);
        BLANKET_K_FRESH = b.comment("Infinite multiplication factor of a fresh thorium blanket. Lower costs the core more reactivity.")
                .defineInRange("blanketKFresh", d.blanketKFresh, 0.0, 1.0);
        BLANKET_K_END = b.comment("Infinite multiplication factor of a fully irradiated thorium blanket.")
                .defineInRange("blanketKEnd", d.blanketKEnd, 0.0, 1.0);
        BLANKET_LIFE = b.comment("Ticks at 100% power until a thorium blanket has bred all its U-233, before the reactor type's life multiplier.")
                .defineInRange("blanketLifeTicks", d.blanketLifeTicks, 20, Integer.MAX_VALUE);
        BLANKET_HEAT = b.comment("Heat a thorium blanket makes compared with a fuel assembly in the same place.")
                .defineInRange("blanketHeatShare", d.blanketHeatShare, 0.01, 1.0);
        REFUEL_EXCESS = b.comment("The reactor asks for fresh fuel when its automatically driven control rods hold less excess reactivity than this, in dollars.")
                .defineInRange("refuelExcessDollars", d.refuelExcessDollars, 0.0, 100.0);
        FUEL_LIMITED_DELAY = b.comment("Seconds the excess reactivity must stay that low before auto-swap ports replace the most burnt assembly.")
                .defineInRange("fuelLimitedDelay", d.fuelLimitedDelay, 1.0, 3600.0);
        DISCHARGE_BURNUP = b.comment("Burnup (share of life used) at which an auto-swap port replaces an assembly before it runs dry.")
                .defineInRange("dischargeBurnup", d.dischargeBurnup, 0.0, 1.0);
        PORT_SWAP_INTERVAL = b.comment("Seconds a refuelling port in auto-swap mode waits between two swaps.")
                .defineInRange("portSwapInterval", d.portSwapInterval, 0.05, 3600.0);
        b.pop();

        b.comment("Spent fuel.").push("spentFuel");
        SPENT_COOLING = b.comment("Ticks a fully burnt assembly must cool in a Spent Fuel Rack under water before it can be reprocessed. Less burnt ones take less, in proportion.")
                .defineInRange("coolingTicks", d.spentCoolingTicks, 20, Integer.MAX_VALUE);
        INTERMEDIATE_DECAY = b.comment("Ticks a Cladding Scrap Block takes to decay into a Low Level Waste Block in a Waste Cask.")
                .defineInRange("intermediateDecayTicks", d.intermediateDecayTicks, 20, Integer.MAX_VALUE);
        LOW_DECAY = b.comment("Ticks a Low Level Waste Block takes to decay into Dark Glass in a Waste Cask.")
                .defineInRange("lowDecayTicks", d.lowDecayTicks, 20, Integer.MAX_VALUE);
        RACK_MELTDOWN = b.comment("Whether a Spent Fuel Rack of hot fuel left out of water melts into corium. When false it just stops cooling.")
                .define("rackMeltdown", d.rackMeltdown);
        RACK_MELT = b.comment("Ticks one freshly discharged assembly's heat would take to melt a rack out of water if air carried none away. Lower melts sooner.")
                .defineInRange("rackMeltTicks", d.rackMeltTicks, 20.0, 1.0e9);
        b.pop();

        b.comment("Reactor types, recognised from the build. A core is graphite moderated when enough of its fuel channels touch graphite;",
                "its Coolant Ports' coolant then sets the type: water for RBMK-style, carbon dioxide for Magnox-style.",
                "A core whose horizontal channels touch Calandria Tanks of heavy water instead is CANDU-style (see the candu section).").push("reactorTypes");
        GRAPHITE_FACES = b.comment("Faces of a fuel channel that must touch graphite blocks for it to count as moderated.")
                .defineInRange("graphiteFacesPerChannel", d.graphiteFacesPerChannel, 1, 6);
        MODERATED_SHARE = b.comment("Share of the fuel channels that must be moderated for a graphite core.")
                .defineInRange("moderatedShare", d.moderatedShare, 0.01, 1.0);
        RBMK_HEAT = b.comment("Heat per fuel channel at 100% power in an RBMK-style core, relative to Create: New Age's rod heat.")
                .defineInRange("rbmkHeat", d.rbmkHeat, 0.01, 100.0);
        RBMK_LIFE = b.comment("Fuel life in an RBMK-style core, relative to the assembly's rated life.").defineInRange("rbmkFuelLife", d.rbmkLife, 0.01, 100.0);
        MAGNOX_HEAT = b.comment("Heat per fuel channel at 100% power in a Magnox-style core.").defineInRange("magnoxHeat", d.magnoxHeat, 0.01, 100.0);
        MAGNOX_LIFE = b.comment("Fuel life in a Magnox-style core.").defineInRange("magnoxFuelLife", d.magnoxLife, 0.01, 100.0);
        RATED_HEAT = b.comment("Rod heat at 100% power with full coolant flow, as a share of the meltdown heat (26000). Coolant-cooled cores only.")
                .defineInRange("coolantRatedHeat", d.coolantRatedHeat, 0.01, 0.9);
        WATER_HEAT = b.comment("Heat carried by 1 mB of water boiled to steam. Lower needs more coolant flow.")
                .defineInRange("waterHeatPerMb", d.waterHeatPerMb, 0.1, 100000.0);
        CO2_HEAT = b.comment("Heat carried by 1 mB of carbon dioxide.").defineInRange("co2HeatPerMb", d.co2HeatPerMb, 0.1, 100000.0);
        VOID_DOLLARS = b.comment("Reactivity of a fully voided RBMK-style core, in dollars. Positive: boiling and loss of coolant raise power.")
                .defineInRange("rbmkVoidDollars", d.rbmkVoidDollars, -100.0, 100.0);
        NOMINAL_VOID = b.comment("Steam void fraction of an RBMK-style core at 100% power.").defineInRange("rbmkNominalVoid", d.rbmkNominalVoid, 0.0, 1.0);
        b.pop();

        b.comment("CANDU-style cores: horizontal fuel channels through Calandria Tanks of heavy water, cooled by heavy water.").push("candu");
        CANDU_HEAT = b.comment("Heat per fuel channel at 100% power in a CANDU-style core, relative to Create: New Age's rod heat.")
                .defineInRange("canduHeat", d.canduHeat, 0.01, 100.0);
        CANDU_LIFE = b.comment("Fuel life in a CANDU-style core, relative to the bundle's rated life.").defineInRange("canduFuelLife", d.canduLife, 0.01, 100.0);
        CANDU_NAT_K_FRESH = b.comment("Infinite multiplication factor of a fresh natural uranium bundle in a CANDU-style core.")
                .defineInRange("naturalBundleKFresh", d.canduNaturalKFresh, 0.5, 2.0);
        CANDU_NAT_K_END = b.comment("... and at the end of its life.").defineInRange("naturalBundleKEnd", d.canduNaturalKEnd, 0.5, 2.0);
        CANDU_TH_K_FRESH = b.comment("Infinite multiplication factor of a fresh thorium + U-233 bundle in a CANDU-style core.")
                .defineInRange("thoriumBundleKFresh", d.canduThoriumKFresh, 0.5, 2.0);
        CANDU_TH_K_END = b.comment("... and at the end of its life.").defineInRange("thoriumBundleKEnd", d.canduThoriumKEnd, 0.5, 2.0);
        CANDU_NAT_LIFE = b.comment("Life of a natural uranium bundle in ticks at full power.")
                .defineInRange("naturalBundleLifeTicks", d.canduNaturalLifeTicks, 20, Integer.MAX_VALUE);
        CANDU_TH_LIFE = b.comment("Life of a thorium + U-233 bundle in ticks at full power.")
                .defineInRange("thoriumBundleLifeTicks", d.canduThoriumLifeTicks, 20, Integer.MAX_VALUE);
        CANDU_BLANKET_LIFE = b.comment("Ticks at full power until a thorium blanket bundle holds all the U-233 it will.")
                .defineInRange("blanketBundleLifeTicks", d.canduBlanketLifeTicks, 20, Integer.MAX_VALUE);
        CANDU_VOID = b.comment("Reactivity of a fully voided CANDU-style core, in dollars. Slightly positive: losing coolant raises power until the rods go in.")
                .defineInRange("canduVoidDollars", d.canduVoidDollars, -100.0, 100.0);
        CANDU_FLOW = b.comment("Heavy water circulation one CANDU-style channel needs at 100% power, mB per tick.")
                .defineInRange("canduCirculation", d.canduCirculation, 0.1, 1000.0);
        HEAVY_WATER_HEAT = b.comment("Heat carried by 1 mB of hot heavy water.").defineInRange("heavyWaterHeatPerMb", d.heavyWaterHeatPerMb, 0.1, 100000.0);
        TRIP_CANDU_QUALITY = b.comment("High outlet trip for CANDU-style cores: steam quality at the channel exit.")
                .defineInRange("tripCanduQuality", d.tripCanduQuality, 0.0, 1.0);
        CANDU_DRAINED = b.comment("A channel's k with its Calandria Tanks drained, relative to full. Draining the moderator shuts the core down.")
                .defineInRange("drainedModeratorFactor", d.canduDrainedFactor, 0.0, 1.0);
        TRIP_MODERATOR = b.comment("Trip a CANDU-style core when its calandria has lost this much reactivity (dollars). A reset waits until it is within half of it.")
                .defineInRange("tripModeratorDollars", d.tripModeratorDollars, 0.01, 1000.0);
        CALANDRIA_FULL = b.comment("Share of a Calandria Tank's 1000 mB from which it counts as full moderator.")
                .defineInRange("calandriaFullShare", d.calandriaFullShare, 0.01, 1.0);
        HEAVY_WATER_YIELD = b.comment("Heavy water an Electrolysis Cell keeps from each mB of water it splits.")
                .defineInRange("heavyWaterYield", d.heavyWaterYield, 0.0001, 1.0);
        b.comment("CANDU moderator heating. A share of the core's heat warms the calandria; hot tanks give hot heavy water to pipes for a",
                "Heat Exchanger or Emergency Radiator to cool. A hot moderator sets the target power back (never a trip).").push("moderator");
        MOD_HEAT_SHARE = b.comment("Share of a channel's heat that goes into the moderator.").defineInRange("heatShare", d.moderatorHeatShare, 0.0, 1.0);
        MOD_COLD = b.comment("Temperature of cold heavy water piped into a Calandria Tank, C.").defineInRange("coldTemp", d.moderatorColdTemp, 0.0, 100.0);
        MOD_HOT = b.comment("From this temperature Calandria Tanks give hot heavy water to pipes, C.").defineInRange("hotTemp", d.moderatorHotTemp, 0.0, 200.0);
        SETBACK_START = b.comment("Setback starts lowering the target power at this moderator temperature, C.").defineInRange("setbackStart", d.setbackStart, 0.0, 200.0);
        SETBACK_FULL = b.comment("Setback holds the target power at zero from this moderator temperature, C.").defineInRange("setbackFull", d.setbackFull, 0.0, 200.0);
        MOD_BOIL = b.comment("Moderator boiling point, C. Boiling loses heavy water and lets tritium out.").defineInRange("boilTemp", d.moderatorBoil, 0.0, 300.0);
        MOD_CAPACITY = b.comment("Heat to warm 1 mB of moderator by 1 C.").defineInRange("heatCapacity", d.moderatorHeatCapacity, 0.001, 1000.0);
        MOD_LOSS = b.comment("Heat a Calandria Tank loses by itself per tick per C above the cold temperature.").defineInRange("passiveLoss", d.moderatorPassiveLoss, 0.0, 1000.0);
        MOD_LATENT = b.comment("Heat to boil off 1 mB of moderator.").defineInRange("latentHeat", d.moderatorLatent, 0.01, 100000.0);
        b.pop();
        b.comment("Tritium in the CANDU moderator and the Tritium Removal Unit.").push("tritium");
        TRITIUM_PER_HEAT = b.comment("Tritium made in the moderator, curies per unit of heat it takes in.").defineInRange("curiesPerHeat", d.tritiumPerHeat, 0.0, 1.0);
        TRITIUM_HALF_LIFE = b.comment("Game hours for tritium to halve.").defineInRange("halfLifeHours", d.tritiumHalfLifeHours, 0.01, 1.0e6);
        TRU_THROUGHPUT = b.comment("Heavy water a Tritium Removal Unit processes at full speed, mB per tick.").defineInRange("removalThroughput", d.tritiumRemovalThroughput, 0.0, 1000.0);
        TRU_EFFICIENCY = b.comment("Share of the tritium in processed heavy water that a Tritium Removal Unit takes out.").defineInRange("removalEfficiency", d.tritiumRemovalEfficiency, 0.0, 1.0);
        TRU_RPM = b.comment("Speed at which a Tritium Removal Unit reaches its full throughput, RPM.").defineInRange("removalFullRpm", d.tritiumRemovalFullRpm, 1.0, 256.0);
        TRU_STRESS = b.comment("Stress impact of a Tritium Removal Unit, per RPM.").defineInRange("removalStress", d.tritiumRemovalStress, 0.0, 1024.0);
        TRITIUM_CI_PER_MB = b.comment("Curies of tritium in 1 mB of tritium gas.").defineInRange("curiesPerMb", d.tritiumCiPerMb, 0.001, 1.0e6);
        TRITIUM_FALLOUT = b.comment("Fallout when tritium escapes, peak mSv/s per curie.").defineInRange("falloutPerCurie", d.tritiumFalloutPerCi, 0.0, 1.0);
        b.pop();

        b.comment("PWR-style cores: a sealed Pressure Vessel around the fuel channels, a heated Pressuriser and water in the Coolant Ports.").push("pwr");
        PWR_HEAT = b.comment("Heat per fuel channel at 100% power in a PWR-style core, relative to Create: New Age's rod heat.")
                .defineInRange("pwrHeat", d.pwrHeat, 0.01, 100.0);
        PWR_LIFE = b.comment("Fuel life in a PWR-style core, relative to the assembly's rated life.")
                .defineInRange("pwrFuelLife", d.pwrLife, 0.01, 100.0);
        LEU45_K_FRESH = b.comment("Infinite multiplication factor of a fresh LEU 4.5% assembly in a PWR-style core.")
                .defineInRange("leu45KFresh", d.leu45KFresh, 0.5, 2.0);
        LEU45_K_END = b.comment("... and at the end of its life.")
                .defineInRange("leu45KEnd", d.leu45KEnd, 0.5, 2.0);
        PWR_VOID = b.comment("Reactivity of a fully voided PWR-style core, in dollars. Negative: boiling shuts it down.")
                .defineInRange("pwrVoidDollars", d.pwrVoidDollars, -100.0, 100.0);
        PWR_FLOW = b.comment("Water circulation one PWR-style channel needs at 100% power, mB per tick.")
                .defineInRange("pwrCirculation", d.pwrCirculation, 0.1, 1000.0);
        PWR_WATER_HEAT = b.comment("Heat carried by 1 mB of pressurised water.")
                .defineInRange("pressurisedWaterHeatPerMb", d.pwrHeatPerMb, 0.1, 100000.0);
        PRESSURISER_RATE = b.comment("Pressure one heated Pressuriser adds to a loop of up to 16 channels, bar per second. Superheated: twice this.")
                .defineInRange("pressuriserRate", d.pressuriserRate, 0.01, 100.0);
        BORON_PER_ITEM = b.comment("Dollars of reactivity one Boric Acid holds down in a 16-channel core's water (less in a bigger core).")
                .defineInRange("boronPerBoricAcid", d.boronPerItem, 0.1, 100.0);
        BORON_MAX = b.comment("Most reactivity soluble boron holds down, dollars. 0 turns boron dosing off.")
                .defineInRange("boronMaxDollars", d.boronMaxDollars, 0.0, 200.0);
        GRAPHITE_FIRES = b.comment("Air burns the graphite of a hot pebble bed whose gas circuit is broken open.").define("graphiteFires", d.graphiteFires);
        PRESSURE_LOSS = b.comment("Pressure a loop at nominal loses by itself, bar per second.")
                .defineInRange("pressureLoss", d.pressureLoss, 0.0, 100.0);
        TRIP_PRESSURE = b.comment("Trip a PWR-style core at power when its loop falls below this pressure, bar (nominal is 155).")
                .defineInRange("tripLowPressure", d.tripLowPressure, 1.0, 150.0);
        RELIEF_OPEN = b.comment("Pressure at which a vessel's Relief Valves open, bar.")
                .defineInRange("reliefValveOpens", d.reliefOpen, 156.0, 1000.0);
        BURST_PRESSURE = b.comment("Pressure at which the vessel bursts, bar.")
                .defineInRange("vesselBurstPressure", d.burstPressure, 160.0, 10000.0);
        BURST_MAX = b.comment("Largest blast radius of a burst vessel. Block damage follows the explosion setting in the accidents section.")
                .defineInRange("vesselBurstMaxRadius", d.burstMax, 0.0, 32.0);
        SG_BURST_RADIUS = b.comment("Blast radius of a burst Steam Generator.")
                .defineInRange("steamGeneratorBurstRadius", d.steamBurstRadius, 0.0, 32.0);
        PRESSURE_DAMAGE = b.comment("Damage every half second to anything alive inside a vessel at nominal pressure. A player has 20 health.")
                .defineInRange("pressureDamage", d.pressureDamage, 0.0, 1000.0);
        STEAM_DAMAGE = b.comment("Damage every half second in the steam from a Relief Valve or a leak.")
                .defineInRange("steamDamage", d.steamDamage, 0.0, 1000.0);
        OUTAGE_DECAY = b.comment("Decay heat, as a share of full power, a refuelling outage waits for before it opens the vessel.")
                .defineInRange("outageDecayHeat", d.outageDecayHeat, 0.001, 0.065);
        LEU45_LIFE = b.comment("Life of an LEU 4.5% assembly in ticks at 100% power.")
                .defineInRange("leu45LifeTicks", d.leu45LifeTicks, 20, Integer.MAX_VALUE);
        SG_RATE = b.comment("Pressurised water one Steam Generator cools, mB per tick (64 is eight channels at full power).")
                .defineInRange("steamGeneratorRate", d.steamGeneratorRate, 1, 8000);
        b.pop();

        b.comment("Pebble beds: columns of fuel channels between a Pebble Hopper and a Pebble Outlet, in graphite, cooled by neon or helium.").push("pebbleBed");
        PEBBLE_NEON_HEAT = b.comment("Heat per fuel channel at 100% power in a neon-cooled pebble bed, relative to Create: New Age's rod heat.")
                .defineInRange("neonHeat", d.pebbleNeonHeat, 0.01, 100.0);
        PEBBLE_HELIUM_HEAT = b.comment("... and in a helium-cooled one. Helium carries heat better, so it raises the power limit.")
                .defineInRange("heliumHeat", d.pebbleHeliumHeat, 0.01, 100.0);
        PEBBLE_LIFE = b.comment("Fuel life in a pebble bed, relative to the pebbles' rated life.")
                .defineInRange("pebbleFuelLife", d.pebbleLife, 0.01, 100.0);
        PEBBLE_FLOW = b.comment("Gas circulation one pebble-bed channel needs at 100% power, mB per tick (the same for neon and helium).")
                .defineInRange("pebbleCirculation", d.pebbleCirculation, 0.1, 1000.0);
        NEON_HEAT = b.comment("Heat carried by 1 mB of hot neon.").defineInRange("neonHeatPerMb", d.neonHeatPerMb, 0.1, 100000.0);
        HELIUM_HEAT = b.comment("Heat carried by 1 mB of hot helium.").defineInRange("heliumHeatPerMb", d.heliumHeatPerMb, 0.1, 100000.0);
        PEBBLE_LEU_K_FRESH = b.comment("Infinite multiplication factor of fresh LEU 12% fuel pebbles in a pebble bed.")
                .defineInRange("leu12PebbleKFresh", d.pebbleLeuKFresh, 0.5, 2.0);
        PEBBLE_LEU_K_END = b.comment("... and at the end of their life.").defineInRange("leu12PebbleKEnd", d.pebbleLeuKEnd, 0.5, 2.0);
        PEBBLE_TH_K_FRESH = b.comment("Infinite multiplication factor of fresh thorium + U-233 fuel pebbles in a pebble bed.")
                .defineInRange("thoriumPebbleKFresh", d.pebbleThoriumKFresh, 0.5, 2.0);
        PEBBLE_TH_K_END = b.comment("... and at the end of their life.").defineInRange("thoriumPebbleKEnd", d.pebbleThoriumKEnd, 0.5, 2.0);
        PEBBLE_LEU_LIFE = b.comment("Life of a channel's LEU 12% fuel pebbles in ticks at 100% power.")
                .defineInRange("leu12PebbleLifeTicks", d.pebbleLeuLifeTicks, 20, Integer.MAX_VALUE);
        PEBBLE_TH_LIFE = b.comment("Life of a channel's thorium + U-233 fuel pebbles in ticks at 100% power.")
                .defineInRange("thoriumPebbleLifeTicks", d.pebbleThoriumLifeTicks, 20, Integer.MAX_VALUE);
        PEBBLE_DOPPLER = b.comment("Strength of a pebble bed's fuel temperature feedback, as a multiple of dopplerPerHeat.")
                .defineInRange("dopplerGain", d.pebbleDopplerGain, 0.0, 100.0);
        PEBBLE_PASSIVE = b.comment("Heat a pebble-bed channel sheds by itself through its graphite, as a share of its rated heat at its rated fuel heat.",
                        "It must stay above the decay heat (6.5% just after shutdown, less at the fuel's rated heat) for a dry core never to melt.")
                .defineInRange("passiveLoss", d.pebblePassiveLoss, 0.0, 1.0);
        PEBBLE_RUNBACK = b.comment("Fastest power reduction, per second, as a pebble bed's power follows its falling gas flow down.")
                .defineInRange("runbackRate", d.pebbleRunbackRate, 0.01, 10.0);
        PEBBLE_PASSES = b.comment("Times a pebble passes through its column before it is spent; sets how often a Pebble Outlet takes one out.")
                .defineInRange("pebblePasses", d.pebblePasses, 1.0, 1000.0);
        TRIP_PEBBLE_OUTLET = b.comment("High gas outlet temperature trip for pebble beds, degrees C (750 at full power and flow).")
                .defineInRange("tripPebbleOutlet", d.tripPebbleOutlet, 751.0, 3000.0);
        b.pop();

        b.comment("Molten salt reactors: a Core Vessel of Sealed Graphite, fuel dissolved in FLiBe salt pumped round a loop through a",
                "Primary Heat Exchanger, a Freeze Plug over Drain Tanks. Temperatures in degrees C.").push("moltenSalt");
        MSR_HEAT = b.comment("Heat per channel (every 4 Sealed Graphite Blocks) at 100% power, relative to Create: New Age's rod heat.")
                .defineInRange("heat", d.msrHeat, 0.01, 100.0);
        MSR_FLOW = b.comment("High-Temperature Pump flow one channel needs at 100% power, mB per tick (a High-Temperature Pump moves |RPM| / 2).")
                .defineInRange("saltCirculation", d.msrCirculation, 0.1, 1000.0);
        MSR_TRIP_OUTLET = b.comment("High core outlet temperature trip (700 at full power and flow).").defineInRange("tripOutlet", d.msrTripOutlet, 701.0, 3000.0);
        MSR_TRIP_INLET = b.comment("Low core inlet temperature trip, against cold slugs (565 at full power; the salt freezes at 500).")
                .defineInRange("tripInlet", d.msrTripInlet, 0.0, 564.0);
        MSR_VESSEL_LIMIT = b.comment("Above this the Core Vessel fails and the fuel salt leaks.").defineInRange("vesselLimit", d.msrVesselLimit, 750.0, 5000.0);
        MSR_BURN = b.comment("Fissile units (one Uranium-233 Oxide each) a channel burns per hour at 100% power. A burner needs this much make-up.")
                .defineInRange("burnPerChannelHour", d.msrBurnPerChannelHour, 0.0, 100.0);
        MSR_BREEDING = b.comment("Protactinium a large core (7 or more inside) makes per unit of fissile burnt with no processing. Below 1 it burns",
                "more than it breeds; a Sparger and Salt Processing Units add up to 0.17.").defineInRange("breedingRatio", d.msrBreedingRatio, 0.0, 2.0);
        MSR_PA_HALF_LIFE = b.comment("Half-life of Pa-233 in hours (the real 27 days on a 60 times clock is about 11). Shorter fills the breeding pipeline sooner.")
                .defineInRange("protactiniumHalfLifeHours", d.msrPaHalfLifeHours, 0.01, 1000.0);
        MSR_DECAY_TANK = b.comment("Pa-233 one Protactinium Decay Tank holds, in units (one Uranium-233 Oxide each).")
                .defineInRange("decayTankCapacity", d.msrDecayTankCapacity, 1.0, 100000.0);
        MSR_PROCESS_HOURS = b.comment("Hours (time constant) one Salt Processing Unit at full speed takes to clean the salt.")
                .defineInRange("processingHours", d.msrProcessHours, 0.01, 1000.0);
        MSR_BREED_TARGET = b.comment("A Salt Processing Unit skims off fissile above this concentration (Uranium-233 Oxide per bucket).")
                .defineInRange("breedingTargetConcentration", d.msrBreedTarget, 0.5, 5.0);
        MSR_PROCESSOR_FLUORINE = b.comment("Fluorine, mB per hour, a Salt Processing Unit at full speed uses.")
                .defineInRange("processorFluorinePerHour", d.msrProcessorFluorinePerHour, 0.0, 100000.0);
        MSR_MAX_CONC = b.comment("Highest fissile concentration (Uranium-233 Oxide per bucket of salt) a Salt Feed Port tops the salt up to.",
                "The shutdown margin is judged at this concentration.").defineInRange("maxConcentration", d.msrMaxConcentration, 0.5, 5.0);
        MSR_SPARGED_XENON = b.comment("Xenon worth at full power while a Sparger sweeps it out, in dollars. Without one, the xenon section's worth applies.")
                .defineInRange("spargedXenonWorth", d.msrSpargedXenonDollars, 0.0, 3.5);
        MSR_PRECURSOR = b.comment("Delayed neutrons the flowing salt carries out of the core at full flow, in dollars: they come back when the pumps stop.")
                .defineInRange("precursorDrift", d.msrPrecursorDollars, 0.0, 5.0);
        MSR_SALT_COEFF = b.comment("Reactivity per degree of the core's salt, in dollars. Must be negative for a stable core.")
                .defineInRange("saltTemperatureCoefficient", d.msrSaltCoefficient, -1.0, 0.0);
        MSR_GRAPHITE_COEFF = b.comment("Reactivity per degree of the core's graphite, in dollars (slightly positive, as in the real MSRE).")
                .defineInRange("graphiteTemperatureCoefficient", d.msrGraphiteCoefficient, -1.0, 1.0);
        MSR_PLUG_MELT = b.comment("Seconds the Freeze Plug takes to melt once its fan stops.").defineInRange("plugMeltSeconds", d.msrPlugMeltSeconds, 1.0, 3600.0);
        MSR_FILL_HELIUM = b.comment("Helium, mB, to push one bucket of salt up from the Drain Tanks into the loop.")
                .defineInRange("fillHelium", d.msrFillHelium, 0.0, 1000.0);
        MSR_SPARGER_HELIUM = b.comment("Helium, mB, each Sparger uses per hour of running.").defineInRange("spargerHeliumPerHour", d.msrSpargerHeliumPerHour, 0.0, 100000.0);
        MSR_DRAIN_TANK = b.comment("Fuel salt one Drain Tank holds, mB. The tanks together must hold the whole inventory.")
                .defineInRange("drainTankCapacity", d.msrDrainTankCapacity, 1000, 1000000);
        CALUTRON_LITHIUM = b.comment("Ticks a Calutron takes for one Lithium-7.").defineInRange("calutronLithiumTicks", d.calutronLithiumTicks, 1, Integer.MAX_VALUE);
        CALUTRON_URANIUM = b.comment("Ticks a Calutron takes for one HEU 33% uranium tetrafluoride.").defineInRange("calutronUraniumTicks", d.calutronUraniumTicks, 1, Integer.MAX_VALUE);
        b.pop();

        b.comment("Control rods. Worth is reactivity of a fully inserted rod with four or more neighbouring fuel rods.").push("controlRods");
        GRAPHITE_WORTH = b.defineInRange("graphiteTippedWorth", d.graphiteWorth, 0.0, 1.0);
        BORON_WORTH = b.defineInRange("boronCarbideWorth", d.boronWorth, 0.0, 1.0);
        TIP_FRACTION = b.comment("Positive reactivity of a graphite displacer entering the core, as a fraction of the rod's worth (the RBMK positive scram).")
                .defineInRange("graphiteTipFraction", d.graphiteTipFraction, 0.0, 1.0);
        ORM_INSERTION = b.comment("Operational reactivity margin: graphite-tipped rods must hold at least the worth they would with every one at this",
                        "insertion (each tip past its displacer). Below it the ORM warning comes on, and an RBMK-style core's regulator stops withdrawing them.")
                .defineInRange("ormMinInsertion", d.ormMinInsertion, 0.0, 1.0);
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
        TRIP_COOLANT = b.comment("Coolant-cooled cores: trip when the Coolant Ports hold less than this share of cold coolant, or of room for hot coolant.")
                .defineInRange("lowCoolantLevel", d.tripCoolantLevel, 0.0, 1.0);
        RESTART_DELAY = b.comment("Seconds every condition must stay safe before an automatic restart.").defineInRange("restartDelay", d.restartDelay, 0.0, 3600.0);
        b.pop();

        b.comment("Xenon-135 poisoning. Fission makes iodine-135, which decays into xenon-135, a strong neutron absorber. At steady",
                "power the regulator holds it; after a trip or a power cut xenon peaks minutes later (the iodine pit) and can stop a",
                "restart until it decays. Real half-lives (6.6 h and 9.2 h) run 60 times faster by default.").push("xenon");
        XENON_DOLLARS = b.comment("Reactivity of the xenon in a core at steady 100% power, in dollars. After a full-power trip it peaks at about",
                "2.4 times this. 0 turns xenon off. The fuel's multiplication factors already include this much, so steady",
                "full-power operation does not depend on it.").defineInRange("fullPowerWorth", d.xenonDollars, 0.0, 3.5);
        IODINE_HALF_LIFE = b.comment("Half-life of iodine-135, in seconds.").defineInRange("iodineHalfLife", d.iodineHalfLife, 1.0, 1.0e6);
        XENON_HALF_LIFE = b.comment("Half-life of xenon-135, in seconds.").defineInRange("xenonHalfLife", d.xenonHalfLife, 1.0, 1.0e6);
        XENON_BURN = b.comment("Xenon burnt by the neutron flux at 100% power, relative to its own decay. Higher makes the peak after a trip higher.")
                .defineInRange("burnRatio", d.xenonBurnRatio, 0.0, 100.0);
        RESTART_EXCESS = b.comment("Excess reactivity, in dollars, a tripped core must keep with its rods out through the coming xenon peak",
                "before it restarts automatically.").defineInRange("restartExcess", d.restartExcessDollars, 0.0, 100.0);
        b.pop();

        RadiationParams r = RadiationParams.defaults();
        b.comment("Radiation. Dose rates are in mSv per second at one block from a source with nothing in between, and fall with",
                "the square of distance and by half for every half-value layer of blocks in the way (see the cnaadditions:radiation_shielding",
                "block data map). Doses are in mSv. Which items, blocks and fluids are radioactive is set by the cnaadditions:radioactivity data maps.")
                .push("radiation");
        RAD_ENABLED = b.comment("When false, radiation works as in Create: New Age: working reactor rods and corium poison anyone in sight",
                "who is not wearing its leather suit.").define("enabled", r.enabled);
        RAD_STRENGTH = b.comment("Multiplier on every radiation source.").defineInRange("strength", r.strength, 0.0, 100.0);
        RAD_ROD = b.comment("Dose rate of a fuel channel at 100% power, and of a lit reactor rod with no Reactor Controller.")
                .defineInRange("rodStrength", r.rodStrength, 0.0, 1.0e6);
        RAD_HOT_FUEL = b.comment("Dose rate of a freshly discharged, fully burnt fuel assembly. It falls as the assembly cools.")
                .defineInRange("hotFuelStrength", r.hotFuelStrength, 0.0, 1.0e6);
        RAD_HALF_LIFE = b.comment("Minutes for the dose a body carries to halve once it is away from radiation.")
                .defineInRange("doseHalfLifeMinutes", r.doseHalfLifeMinutes, 0.1, 10000.0);
        RAD_MILD = b.comment("Dose for mild radiation sickness (hunger).").defineInRange("mildDose", r.mildDose, 1.0, 1.0e9);
        RAD_SICK = b.comment("Dose for radiation sickness (weakness, mining fatigue).").defineInRange("sickDose", r.sickDose, 1.0, 1.0e9);
        RAD_SEVERE = b.comment("Dose for severe radiation sickness (slowness, slow damage).").defineInRange("severeDose", r.severeDose, 1.0, 1.0e9);
        RAD_LETHAL = b.comment("Dose for lethal radiation sickness (fast damage).").defineInRange("lethalDose", r.lethalDose, 1.0, 1.0e9);
        RAD_SUIT = b.comment("Share of the dose a full lead-lined hazmat suit stops. Each piece stops its part of it.")
                .defineInRange("suitProtection", r.suitProtection, 0.0, 1.0);
        RAD_MOBS = b.comment("Whether mobs and animals take a dose too. When false, only players do.").define("affectsMobs", r.affectsMobs);
        RAD_UNITS = b.comment("Units the Geiger Counter shows. SI: sieverts (mSv/s, mSv). SOVIET: roentgens, as on Soviet dosimeters (R/h, R),",
                "taking 1 R as 10 mSv. The settings above stay in mSv either way.").defineEnum("units", r.units);
        b.pop();

        b.comment("Coolant flow, operator overrides, explosions, containment and fallout.").push("accidents");
        RBMK_FLOW = b.comment("Coolant circulation one RBMK-style channel needs at 100% power, mB per tick.").defineInRange("rbmkCirculation", d.rbmkCirculation, 0.1, 1000.0);
        MAGNOX_FLOW = b.comment("Coolant circulation one Magnox-style channel needs at 100% power, mB per tick.").defineInRange("magnoxCirculation", d.magnoxCirculation, 0.1, 1000.0);
        TRIP_LOW_FLOW = b.comment("Low flow trip: measured flow below this share of the flow needed for 1 s.").defineInRange("tripLowFlow", d.tripLowFlow, 0.0, 1.0);
        TRIP_MAGNOX_OUTLET = b.comment("High outlet temperature trip for Magnox-style cores, degrees C.").defineInRange("tripMagnoxOutlet", d.tripMagnoxOutlet, 0.0, 3000.0);
        TRIP_QUALITY = b.comment("High outlet trip for RBMK-style cores: exit steam quality.").defineInRange("tripSteamQuality", d.tripSteamQuality, 0.0, 1.0);
        OVERRIDES_ALLOWED = b.comment("Whether Operator Override Panels work.").define("overridesAllowed", d.overridesAllowed);
        OVERPOWER_LIMIT = b.comment("Highest target power under the Overpower override.").defineInRange("overpowerLimit", d.overpowerLimit, 1.0, 3.0);
        FAST_START_PERIOD = b.comment("Shortest period the regulator uses under the Fast start override, s.").defineInRange("fastStartPeriod", d.fastStartPeriod, 1.0, 600.0);
        FUEL_DAMAGE = b.comment("Seconds at 150% power (longer when less far above 100%) before an assembly fails and contaminates the steam.")
                .defineInRange("fuelDamageLimit", d.fuelDamageLimit, 1.0, 1.0e7);
        EXPLOSION_POWER = b.comment("A water-cooled core explodes past this multiple of nominal power... (0 turns steam explosions off)")
                .defineInRange("explosionPower", d.explosionPower, 0.0, 1.0e6);
        EXPLOSION_ENERGY = b.comment("...with more than this many full-power seconds of energy within 5 s.").defineInRange("explosionEnergy", d.explosionEnergy, 0.0, 1.0e6);
        EXPLOSION_DAMAGE = b.comment("Whether explosions break blocks.").define("explosionDamage", d.explosionDamage);
        EXPLOSION_DEBRIS = b.comment("Whether explosions leave radioactive debris blocks.").define("explosionDebris", d.explosionDebris);
        EXPLOSION_FALLOUT = b.comment("Whether explosions outside containment spread fallout.").define("explosionFallout", d.explosionFallout);
        BLAST_MAX = b.comment("Largest blast radius of a reactor explosion.").defineInRange("blastMax", d.blastMax, 0.0, 64.0);
        REFERENCE_CHANNELS = b.comment("An explosion's size grows with the core: its energy is multiplied by fuelled channels / this.")
                .defineInRange("explosionReferenceChannels", d.explosionReferenceChannels, 1, 100000);
        BLAST_PER_TICK = b.comment("Blocks an explosion removes per tick. A big blast spreads over several ticks instead of stalling the server.")
                .defineInRange("blastBlocksPerTick", d.blastBlocksPerTick, 1, 100000);
        FALLOUT_MAX = b.comment("Highest fallout dose rate at the centre of a site, mSv/s.").defineInRange("falloutMax", d.falloutMax, 0.0, 1000.0);
        FALLOUT_HALF_LIFE = b.comment("Game days for fallout to halve.").defineInRange("falloutHalfLifeDays", d.falloutHalfLifeDays, 0.01, 10000.0);
        CONTAINMENT_VOLUME = b.comment("Largest interior a containment building may enclose, blocks.").defineInRange("containmentMaxVolume", d.containmentMaxVolume, 8, 100000);
        CONTAINMENT_THICKNESS = b.comment("Deepest a containment wall counts, blocks. Its rating is the ratings of its blocks added up to this depth.")
                .defineInRange("containmentMaxThickness", d.containmentMaxThickness, 1, 64);
        HYDROGEN_IGNITION = b.comment("Hydrogen share of the containment interior at which it can ignite.").defineInRange("hydrogenIgnition", d.hydrogenIgnition, 0.0, 1.0);
        RECOMBINER_RATE = b.comment("Hydrogen one Hydrogen Recombiner removes per tick, blocks of gas.").defineInRange("recombinerRate", d.recombinerRate, 0.0, 100.0);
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
        p.naturalKFresh = NATURAL_K_FRESH.get();
        p.naturalKEnd = Math.min(NATURAL_K_END.get(), p.naturalKFresh);
        p.naturalLifeTicks = NATURAL_LIFE.get();
        p.leu2KFresh = LEU2_K_FRESH.get();
        p.leu2KEnd = Math.min(LEU2_K_END.get(), p.leu2KFresh);
        p.leu2LifeTicks = LEU2_LIFE.get();
        p.thoriumKFresh = THORIUM_K_FRESH.get();
        p.thoriumKEnd = Math.min(THORIUM_K_END.get(), p.thoriumKFresh);
        p.thoriumLifeTicks = THORIUM_LIFE.get();
        p.blanketKFresh = BLANKET_K_FRESH.get();
        p.blanketKEnd = BLANKET_K_END.get();
        p.blanketLifeTicks = BLANKET_LIFE.get();
        p.blanketHeatShare = BLANKET_HEAT.get();
        p.spentCoolingTicks = SPENT_COOLING.get();
        p.rackMeltdown = RACK_MELTDOWN.get();
        p.intermediateDecayTicks = INTERMEDIATE_DECAY.get();
        p.lowDecayTicks = LOW_DECAY.get();
        p.rackMeltTicks = RACK_MELT.get();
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
        p.ormMinInsertion = ORM_INSERTION.get();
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
        p.xenonDollars = XENON_DOLLARS.get();
        p.iodineHalfLife = IODINE_HALF_LIFE.get();
        p.xenonHalfLife = XENON_HALF_LIFE.get();
        if (Math.abs(p.iodineHalfLife - p.xenonHalfLife) < 1e-3 * p.xenonHalfLife) p.xenonHalfLife *= 1.01; // the shut-down solution needs them apart
        p.xenonBurnRatio = XENON_BURN.get();
        p.restartExcessDollars = RESTART_EXCESS.get();
        p.tripCoolantLevel = TRIP_COOLANT.get();
        p.graphiteFacesPerChannel = GRAPHITE_FACES.get();
        p.moderatedShare = MODERATED_SHARE.get();
        p.rbmkHeat = RBMK_HEAT.get();
        p.rbmkLife = RBMK_LIFE.get();
        p.magnoxHeat = MAGNOX_HEAT.get();
        p.magnoxLife = MAGNOX_LIFE.get();
        p.coolantRatedHeat = RATED_HEAT.get();
        p.waterHeatPerMb = WATER_HEAT.get();
        p.co2HeatPerMb = CO2_HEAT.get();
        p.rbmkVoidDollars = VOID_DOLLARS.get();
        p.rbmkNominalVoid = NOMINAL_VOID.get();
        p.pwrHeat = PWR_HEAT.get();
        p.pwrLife = PWR_LIFE.get();
        p.leu45KFresh = LEU45_K_FRESH.get();
        p.leu45KEnd = LEU45_K_END.get();
        p.pwrVoidDollars = PWR_VOID.get();
        p.pwrCirculation = PWR_FLOW.get();
        p.pwrHeatPerMb = PWR_WATER_HEAT.get();
        p.boronPerItem = BORON_PER_ITEM.get();
        p.boronMaxDollars = BORON_MAX.get();
        p.graphiteFires = GRAPHITE_FIRES.get();
        p.pressuriserRate = PRESSURISER_RATE.get();
        p.pressureLoss = PRESSURE_LOSS.get();
        p.tripLowPressure = TRIP_PRESSURE.get();
        p.reliefOpen = RELIEF_OPEN.get();
        p.burstPressure = BURST_PRESSURE.get();
        p.burstMax = BURST_MAX.get();
        p.steamBurstRadius = SG_BURST_RADIUS.get();
        p.pressureDamage = PRESSURE_DAMAGE.get();
        p.steamDamage = STEAM_DAMAGE.get();
        p.outageDecayHeat = OUTAGE_DECAY.get();
        p.leu45LifeTicks = LEU45_LIFE.get();
        p.steamGeneratorRate = SG_RATE.get();
        p.leu45KEnd = Math.min(p.leu45KEnd, p.leu45KFresh);
        p.pebbleNeonHeat = PEBBLE_NEON_HEAT.get();
        p.pebbleHeliumHeat = PEBBLE_HELIUM_HEAT.get();
        p.pebbleLife = PEBBLE_LIFE.get();
        p.pebbleCirculation = PEBBLE_FLOW.get();
        p.neonHeatPerMb = NEON_HEAT.get();
        p.heliumHeatPerMb = HELIUM_HEAT.get();
        p.pebbleLeuKFresh = PEBBLE_LEU_K_FRESH.get();
        p.pebbleLeuKEnd = Math.min(PEBBLE_LEU_K_END.get(), p.pebbleLeuKFresh);
        p.pebbleThoriumKFresh = PEBBLE_TH_K_FRESH.get();
        p.pebbleThoriumKEnd = Math.min(PEBBLE_TH_K_END.get(), p.pebbleThoriumKFresh);
        p.pebbleLeuLifeTicks = PEBBLE_LEU_LIFE.get();
        p.pebbleThoriumLifeTicks = PEBBLE_TH_LIFE.get();
        p.pebbleDopplerGain = PEBBLE_DOPPLER.get();
        p.pebblePassiveLoss = PEBBLE_PASSIVE.get();
        p.pebbleRunbackRate = PEBBLE_RUNBACK.get();
        p.pebblePasses = PEBBLE_PASSES.get();
        p.tripPebbleOutlet = TRIP_PEBBLE_OUTLET.get();
        p.msrHeat = MSR_HEAT.get();
        p.msrCirculation = MSR_FLOW.get();
        p.msrTripOutlet = MSR_TRIP_OUTLET.get();
        p.msrTripInlet = MSR_TRIP_INLET.get();
        p.msrVesselLimit = MSR_VESSEL_LIMIT.get();
        p.msrBurnPerChannelHour = MSR_BURN.get();
        p.msrBreedingRatio = MSR_BREEDING.get();
        p.msrPaHalfLifeHours = MSR_PA_HALF_LIFE.get();
        p.msrDecayTankCapacity = MSR_DECAY_TANK.get();
        p.msrProcessHours = MSR_PROCESS_HOURS.get();
        p.msrBreedTarget = MSR_BREED_TARGET.get();
        p.msrProcessorFluorinePerHour = MSR_PROCESSOR_FLUORINE.get();
        p.msrMaxConcentration = MSR_MAX_CONC.get();
        p.msrSpargedXenonDollars = MSR_SPARGED_XENON.get();
        p.msrPrecursorDollars = MSR_PRECURSOR.get();
        p.msrSaltCoefficient = MSR_SALT_COEFF.get();
        p.msrGraphiteCoefficient = MSR_GRAPHITE_COEFF.get();
        p.msrPlugMeltSeconds = MSR_PLUG_MELT.get();
        p.msrFillHelium = MSR_FILL_HELIUM.get();
        p.msrSpargerHeliumPerHour = MSR_SPARGER_HELIUM.get();
        p.msrDrainTankCapacity = MSR_DRAIN_TANK.get();
        p.calutronLithiumTicks = CALUTRON_LITHIUM.get();
        p.calutronUraniumTicks = CALUTRON_URANIUM.get();
        p.burstPressure = Math.max(p.burstPressure, p.reliefOpen + 1);
        p.reliefClose = Math.min(p.reliefClose, p.reliefOpen - 1);
        p.canduHeat = CANDU_HEAT.get();
        p.canduLife = CANDU_LIFE.get();
        p.canduNaturalKFresh = CANDU_NAT_K_FRESH.get();
        p.canduNaturalKEnd = CANDU_NAT_K_END.get();
        p.canduThoriumKFresh = CANDU_TH_K_FRESH.get();
        p.canduThoriumKEnd = CANDU_TH_K_END.get();
        p.canduNaturalLifeTicks = CANDU_NAT_LIFE.get();
        p.canduThoriumLifeTicks = CANDU_TH_LIFE.get();
        p.canduBlanketLifeTicks = CANDU_BLANKET_LIFE.get();
        p.canduVoidDollars = CANDU_VOID.get();
        p.canduCirculation = CANDU_FLOW.get();
        p.heavyWaterHeatPerMb = HEAVY_WATER_HEAT.get();
        p.tripCanduQuality = TRIP_CANDU_QUALITY.get();
        p.canduDrainedFactor = CANDU_DRAINED.get();
        p.tripModeratorDollars = TRIP_MODERATOR.get();
        p.calandriaFullShare = CALANDRIA_FULL.get();
        p.heavyWaterYield = HEAVY_WATER_YIELD.get();
        p.moderatorHeatShare = MOD_HEAT_SHARE.get();
        p.moderatorColdTemp = MOD_COLD.get();
        p.moderatorHotTemp = MOD_HOT.get();
        p.setbackStart = SETBACK_START.get();
        p.setbackFull = Math.max(SETBACK_FULL.get(), p.setbackStart + 0.1);
        p.moderatorBoil = MOD_BOIL.get();
        p.moderatorHeatCapacity = MOD_CAPACITY.get();
        p.moderatorPassiveLoss = MOD_LOSS.get();
        p.moderatorLatent = MOD_LATENT.get();
        p.tritiumPerHeat = TRITIUM_PER_HEAT.get();
        p.tritiumHalfLifeHours = TRITIUM_HALF_LIFE.get();
        p.tritiumRemovalThroughput = TRU_THROUGHPUT.get();
        p.tritiumRemovalEfficiency = TRU_EFFICIENCY.get();
        p.tritiumRemovalFullRpm = TRU_RPM.get();
        p.tritiumRemovalStress = TRU_STRESS.get();
        p.tritiumCiPerMb = TRITIUM_CI_PER_MB.get();
        p.tritiumFalloutPerCi = TRITIUM_FALLOUT.get();
        p.rbmkCirculation = RBMK_FLOW.get();
        p.magnoxCirculation = MAGNOX_FLOW.get();
        p.tripLowFlow = TRIP_LOW_FLOW.get();
        p.tripMagnoxOutlet = TRIP_MAGNOX_OUTLET.get();
        p.tripSteamQuality = TRIP_QUALITY.get();
        p.overridesAllowed = OVERRIDES_ALLOWED.get();
        p.overpowerLimit = OVERPOWER_LIMIT.get();
        p.fastStartPeriod = FAST_START_PERIOD.get();
        p.fuelDamageLimit = FUEL_DAMAGE.get();
        p.explosionPower = EXPLOSION_POWER.get();
        p.explosionEnergy = EXPLOSION_ENERGY.get();
        p.explosionDamage = EXPLOSION_DAMAGE.get();
        p.explosionDebris = EXPLOSION_DEBRIS.get();
        p.explosionFallout = EXPLOSION_FALLOUT.get();
        p.blastMax = BLAST_MAX.get();
        p.blastBlocksPerTick = BLAST_PER_TICK.get();
        p.explosionReferenceChannels = REFERENCE_CHANNELS.get();
        p.falloutMax = FALLOUT_MAX.get();
        p.falloutHalfLifeDays = FALLOUT_HALF_LIFE.get();
        p.containmentMaxVolume = CONTAINMENT_VOLUME.get();
        p.containmentMaxThickness = CONTAINMENT_THICKNESS.get();
        p.hydrogenIgnition = HYDROGEN_IGNITION.get();
        p.recombinerRate = RECOMBINER_RATE.get();
        params = p;

        RadiationParams r = RadiationParams.defaults();
        r.enabled = RAD_ENABLED.get();
        r.strength = RAD_STRENGTH.get();
        r.rodStrength = RAD_ROD.get();
        r.hotFuelStrength = RAD_HOT_FUEL.get();
        r.doseHalfLifeMinutes = RAD_HALF_LIFE.get();
        r.mildDose = RAD_MILD.get();
        r.sickDose = Math.max(r.mildDose, RAD_SICK.get());
        r.severeDose = Math.max(r.sickDose, RAD_SEVERE.get());
        r.lethalDose = Math.max(r.severeDose, RAD_LETHAL.get());
        r.suitProtection = RAD_SUIT.get();
        r.affectsMobs = RAD_MOBS.get();
        r.units = RAD_UNITS.get();
        radiation = r;
    }

    /** Current radiation settings. Treat as read-only. */
    public static RadiationParams radiation() {
        return radiation;
    }

    /** Current reactor parameters. Treat as read-only. */
    public static Params params() {
        return params;
    }
}
