package com.cnaadditions.reactor.physics;

/**
 * Every tunable number of the reactor model. {@link #defaults()} matches the design plan; the server config builds
 * its own copy each tick so changes apply without a restart.
 */
public final class Params {
    // --- Kinetics (one delayed-neutron group). Legacy CNA fuel is thorium-based, so it breeds U-233: small beta.
    /** Delayed neutron fraction of the fuel. */
    public double beta = 0.0026;
    /** Precursor decay constant, 1/s. */
    public double lambda = 0.08;
    /** Prompt neutron generation time, s (graphite-moderated cores are around 1 ms). */
    public double generationTime = 1.0e-3;
    /** Power never falls below this while fuel is present: stands in for the neutron source that real start-ups use. */
    public double sourcePower = 1.0e-5;

    // --- Core reactivity.
    /** Infinite multiplication factor of a fresh legacy fuel assembly. */
    public double legacyKFresh = 1.11;
    /** Infinite multiplication factor of a legacy assembly at the end of its life (falls linearly with burnup). */
    public double legacyKEnd = 1.03;
    /** Life of a legacy assembly in ticks at full power: one full CNA rod (12 Nuclear Fuel). */
    public int legacyLifeTicks = 345_600;
    /**
     * Natural uranium in a graphite core with CO2 (Magnox): little excess reactivity, so a core needs many channels to
     * go critical and stay there as the fuel burns, as real Magnox cores were large.
     */
    public double naturalKFresh = 1.08, naturalKEnd = 1.02;
    /** Life of a natural uranium assembly in ticks at full power. */
    public int naturalLifeTicks = 345_600;
    /** Natural uranium's multiplication factor relative to a graphite-CO2 core: in graphite with light water (RBMK), and with no moderator. */
    public double naturalLightWaterFactor = 0.9, naturalUnmoderatedFactor = 0.33;
    /** LEU 2% in a graphite core with light water (RBMK), fresh and at the end of its life. */
    public double leu2KFresh = 1.12, leu2KEnd = 1.03;
    /** Life of an LEU 2% assembly in ticks at full power: more U-235 to burn than natural uranium. */
    public int leu2LifeTicks = 518_400;
    /** LEU 2%'s multiplication factor relative to an RBMK core: with CO2 (Magnox), and with no moderator. */
    public double leu2MagnoxFactor = 1.035, leu2UnmoderatedFactor = 0.5;
    /** LEU 2% in a PWR: light water alone moderates it poorly, so it only just runs. */
    public double leu2PwrFactor = 0.96;
    /** LEU 4.5% in a PWR core, fresh and at the end of its life. An outage swaps part of the core, so the average stays in between. */
    public double leu45KFresh = 1.16, leu45KEnd = 0.96;
    /** Life of an LEU 4.5% assembly in ticks at full power: 12 hours. */
    public int leu45LifeTicks = 864_000;
    /** LEU 4.5%'s multiplication factor relative to a PWR core: in graphite or heavy water, and with no moderator. */
    public double leu45GraphiteFactor = 1.03, leu45UnmoderatedFactor = 0.6;
    /**
     * Thorium + U-233 in a graphite-CO2 core, fresh and at the end of its life: breeding replaces most of the U-233
     * burnt, so reactivity falls far less than uranium fuel's.
     */
    public double thoriumKFresh = 1.10, thoriumKEnd = 1.05;
    /** Life of a thorium + U-233 assembly in ticks at full power. */
    public int thoriumLifeTicks = 518_400;
    /** Thorium fuel's multiplication factor relative to a graphite-CO2 core: with light water (RBMK), and with no moderator. */
    public double thoriumLightWaterFactor = 0.98, thoriumUnmoderatedFactor = 0.6;
    /**
     * CANDU bundles in a heavy-water core, fresh and at the end of their life. Heavy water wastes so few neutrons that
     * natural uranium starts well above Magnox's and is burnt down to just critical: on-power refuelling keeps the
     * core's average in between. Thorium + U-233 bundles keep more of their reactivity, as breeding replaces the U-233.
     */
    public double canduNaturalKFresh = 1.12, canduNaturalKEnd = 1.00, canduThoriumKFresh = 1.12, canduThoriumKEnd = 1.06;
    /**
     * Life of a CANDU bundle (two fuel rods) at full power: half an assembly's rods, yet more energy per rod than a
     * Magnox assembly gets, as real CANDU fuel reaches higher burnup. The blanket bundle's is its time to full irradiation.
     */
    public int canduNaturalLifeTicks = 259_200, canduThoriumLifeTicks = 388_800, canduBlanketLifeTicks = 259_200;
    /**
     * A CANDU bundle somewhere its moderator does not reach (a graphite core, or none): it is built for heavy water and
     * fissions poorly anywhere else. Its k is multiplied by this.
     */
    public double bundleOutOfPlaceFactor = 0.33;
    /** A thorium blanket, fresh and fully irradiated: below 1, so it costs the core reactivity, less as U-233 builds up. */
    public double blanketKFresh = 0.75, blanketKEnd = 0.90;
    /** Ticks at full power until a blanket holds all the U-233 it will. */
    public int blanketLifeTicks = 345_600;
    /** Heat a blanket makes compared with a fuel channel in the same flux. */
    public double blanketHeatShare = 0.3;
    /** A blanket taken out with less than this share of its irradiation holds too little U-233 to reprocess. */
    public double blanketMinIrradiation = 0.9;

    // --- Spent fuel.
    /** Ticks a fully burnt assembly must spend under water in a Spent Fuel Rack before it can be reprocessed. */
    public int spentCoolingTicks = 72_000;
    /** Ticks a Waste Cask takes over Intermediate waste (4 h) and over Low waste (2 h). */
    public int intermediateDecayTicks = 288_000, lowDecayTicks = 144_000;
    /** Whether a hot rack out of water melts down. When false it only stops cooling. */
    public boolean rackMeltdown = true;
    /**
     * A rack out of water, per tick: each freshly discharged assembly adds 1 / {@code rackMeltTicks} of the way to
     * melting, and air carries away 1 / {@code rackAirTicks} of the stored heat. So half of one fresh assembly's decay
     * heat can be held by air for ever; a full rack of eight melts in about two minutes.
     */
    public double rackMeltTicks = 18_000, rackAirTicks = 36_000;
    /** Time constant of a rack's heat under water, ticks. */
    public double rackWaterTicks = 100;

    /** Leakage size: k_eff = sum(kInf) / (N + leakageRods). Small cores leak more neutrons and need more rods. */
    public double leakageRods = 0.5;
    /** Fuel rods per second that can enter or leave the core's reactivity balance. */
    public double fuelLoadRate = 0.2;
    /** Fastest rise of fuel reactivity as assemblies are loaded, in dollars per second (a fuelling machine's pace). */
    public double fuelReactivityRate = 0.1;
    /**
     * Fastest fall of fuel reactivity as a thorium blanket is loaded, in dollars per second: a little slower than
     * {@link #regulatorRampDollars}, so the automatic rods keep up and power holds.
     */
    public double absorberLoadRate = 0.04;
    /** The core asks for fresh fuel when the automatic rods hold less excess reactivity than this, in dollars. */
    public double refuelExcessDollars = 0.5;
    /** Seconds the excess reactivity must stay below {@link #refuelExcessDollars} before the core asks for fuel. */
    public double fuelLimitedDelay = 30;
    /**
     * Burnup at which an auto-swap port replaces an assembly before it runs out: a channel that runs dry drops out of
     * the core at once, a swap before then only adds reactivity, which the rods can absorb.
     */
    public double dischargeBurnup = 0.98;
    /** Seconds a refuelling port waits between two assembly swaps, so each swap's reactivity settles first. */
    public double portSwapInterval = 10;
    /** Doppler coefficient per unit of CNA rod heat. Always negative. */
    public double dopplerPerHeat = -4.0e-7;
    /** Smoothing time of the fuel temperature that feeds the Doppler term, s. */
    public double fuelTempTau = 2.0;

    // --- Reactor types and coolant.
    /** CNA rod heat at which a rod melts down (before CNA's overheating multiplier). */
    public double rodMeltdownHeat = 26_000;
    /** A channel counts as moderated when this many of its faces touch graphite. */
    public int graphiteFacesPerChannel = 2;
    /** Share of the channels that must be moderated for the core to be graphite moderated. */
    public double moderatedShare = 0.5;
    /** Heat per channel at 100% power, relative to CNA's rod heat, and fuel life relative to the assembly's. */
    public double rbmkHeat = 1.5, rbmkLife = 1.0, magnoxHeat = 0.6, magnoxLife = 2.0;
    /** Steady heat of a coolant-cooled rod at 100% power with full coolant flow, as a share of the meltdown heat. */
    public double coolantRatedHeat = 0.3;
    /** Heat carried by one mB of coolant: one RBMK channel at 100% boils 1 mB/t, one Magnox channel heats 2 mB/t of CO2. */
    public double waterHeatPerMb = 45, co2HeatPerMb = 9;
    /** Reactivity of a fully voided RBMK core, in dollars (real RBMKs before 1986: about +4 to +5 dollars). */
    public double rbmkVoidDollars = 5.0;
    /** Mean steam void fraction of an RBMK core at 100% thermal power; it grows as the square root of power. */
    public double rbmkNominalVoid = 0.3;
    /** Time constant of the void fraction following power and coolant, s. */
    public double voidTau = 1.0;

    // --- Coolant flow, measured as the mB per tick that actually reach the Coolant Ports.
    /** Circulation one channel needs at 100% power, mB/t: RBMK water (1 boils, the rest returns), Magnox CO2. */
    public double rbmkCirculation = 7, magnoxCirculation = 2;
    /** Most flow the core takes, as a multiple of its nominal circulation; more backs up in the ports. */
    public double maxFlowMultiple = 2;
    /** RBMK inlet water is this share of the boiling heat below boiling point (fixed inlet subcooling). */
    public double inletSubcooling = 0.05;
    /** Steam to water density at RBMK pressure, for the void along a boiling channel. */
    public double steamDensityRatio = 0.05;
    /** Seconds over which the flow at the ports is averaged for the trip and readouts. */
    public double flowAverageSeconds = 2;
    /** Time constant of the flow through the core following the flow at the ports (pump coastdown and inertia), s. */
    public double flowCoastdown = 8;
    /** Temperatures in degrees C: RBMK boiling, Magnox gas in and out at full flow, and fuel melting (the meltdown heat). */
    public double rbmkSaturation = 284, magnoxInlet = 250, magnoxOutlet = 400, meltingTemp = 3000;
    /** Steam quality past which an RBMK channel's fuel starts to dry out, and how much worse its film then gets at quality 1. */
    public double dryoutQuality = 0.4, dryoutFilmGain = 4;
    // --- CANDU-style (heavy water moderator in the calandria, pressurised heavy water coolant in the channels).
    /** Heat per channel at 100% power, relative to CNA's rod heat, and fuel life relative to the bundle's. */
    public double canduHeat = 1.0, canduLife = 1.0;
    /** Share of a Calandria Tank's heavy water from which it counts as full moderator. */
    public double calandriaFullShare = 0.95;
    /**
     * A channel with its calandria drained: its fuel's k is multiplied by this (rising in line with the moderator level
     * to 1 when full). Draining the moderator shuts a CANDU down, as the first CANDUs were shut down by dumping it.
     */
    /** Trip when the calandria has lost this much reactivity, in dollars; a reset waits until it is within half of it. */
    public double tripModeratorDollars = 1.0;
    public double canduDrainedFactor = 0.3;
    /** Reactivity of a fully voided CANDU core, in dollars: positive, but far less than an RBMK's (the moderator stays). */
    public double canduVoidDollars = 1.5;
    /** Heavy water coolant: inlet and outlet at full power and flow, and boiling point at channel pressure, degrees C. */
    public double canduInlet = 265, canduOutlet = 310, canduSaturation = 318;
    /** Heat to boil heavy water at channel pressure, in degrees of the coolant's own temperature rise. */
    public double canduLatent = 200;
    /** Steam to water density in a CANDU channel (higher pressure than an RBMK's, so denser steam). */
    public double canduSteamDensityRatio = 0.1;
    /** Circulation one CANDU channel needs at 100% power, mB/t. All of it leaves heated, as hot heavy water. */
    public double canduCirculation = 4;
    /** Heat carried by one mB of hot heavy water: one channel at 100% heats {@link #canduCirculation} mB/t. */
    public double heavyWaterHeatPerMb = 7.5;
    // --- CANDU moderator: heating, setback and tritium.
    /** Share of a channel's heat that ends up in the moderator around it (neutrons slowing down, gamma rays). */
    public double moderatorHeatShare = 0.05;
    /**
     * Moderator temperatures, degrees C: cold heavy water piped in; from {@code moderatorHotTemp} the tanks give hot
     * heavy water to pipes; setback starts at {@code setbackStart} and holds the target at zero from {@code setbackFull};
     * heavy water boils at {@code moderatorBoil} (the calandria is near atmospheric pressure).
     */
    public double moderatorColdTemp = 35, moderatorHotTemp = 60, setbackStart = 75, setbackFull = 90, moderatorBoil = 101.4;
    /** Heat to warm 1 mB of moderator by 1 degree. With the defaults, 1 mB cooled from 60 to 35 C carries the heat of 1 mB of hot heavy water. */
    public double moderatorHeatCapacity = 0.3;
    /** Heat a Calandria Tank loses by itself, per tick per degree above the cold temperature (the vault around the calandria). */
    public double moderatorPassiveLoss = 0.005;
    /** Heat to boil off 1 mB of moderator. */
    public double moderatorLatent = 150;
    /** Tritium made in the moderator, curies per unit of heat it takes in (neutron capture in deuterium follows the flux). */
    public double tritiumPerHeat = 9.25e-4;
    /** Game hours for tritium to halve (60 times faster than its real 12.3 years would be far too slow; this is a game scale). */
    public double tritiumHalfLifeHours = 20;
    /** Heavy water a Tritium Removal Unit processes at full speed, mB/t, taking out {@link #tritiumRemovalEfficiency} of its tritium. */
    public double tritiumRemovalThroughput = 0.25, tritiumRemovalEfficiency = 0.9;
    /** Speed at which a Tritium Removal Unit works at its full throughput (slower is proportionally less), RPM. */
    public double tritiumRemovalFullRpm = 128;
    /** Stress impact of a Tritium Removal Unit, per RPM. */
    public double tritiumRemovalStress = 4;
    /** Curies of tritium in 1 mB of tritium gas. */
    public double tritiumCiPerMb = 10;
    /** Fallout from tritium escaping (a broken Calandria Tank, boiling moderator): peak mSv/s per curie, over 1 chunk around. */
    public double tritiumFalloutPerCi = 1e-3;

    /** Target power multiplier for a moderator at this temperature: 1 below setback, falling to 0 at full setback. */
    public double setback(double moderatorTemp) {
        if (moderatorTemp <= setbackStart) return 1;
        if (moderatorTemp >= setbackFull) return 0;
        return (setbackFull - moderatorTemp) / (setbackFull - setbackStart);
    }
    // --- PWR-style (pressurised light water in a sealed vessel, as both moderator and coolant).
    /** Heat per channel at 100% power, relative to CNA's rod heat, and fuel life relative to the assembly's. */
    public double pwrHeat = 2.0, pwrLife = 1.0;
    /** Reactivity of a fully voided PWR core, in dollars: strongly negative, as the lost water was the moderator. */
    public double pwrVoidDollars = -8;
    /** Coolant in and out at full power, flow and pressure, degrees C, and how far below boiling it comes in off pressure. */
    public double pwrInlet = 290, pwrOutlet = 325, pwrSubcooling = 15;
    /** Heat to boil the coolant, in degrees of its own temperature rise, and steam to water density. */
    public double pwrLatent = 180, pwrSteamDensityRatio = 0.15;
    /** Circulation one PWR channel needs at 100% power, mB/t, and the heat each mB of it carries. */
    public double pwrCirculation = 8, pwrHeatPerMb = 7.5;
    /** Loop pressure, bar: held by the Pressuriser, needed to start, and below which a core at power trips. */
    public double nominalPressure = 155, startPressure = 145, tripLowPressure = 130;
    /** Relief Valves open and close, and the vessel bursts, at these pressures, bar. */
    public double reliefOpen = 170, reliefClose = 160, burstPressure = 190;
    /** Bar per second: one heated Pressuriser (twice that superheated), leakage at nominal, the spray, one Relief Valve. */
    public double pressuriserRate = 0.5, pressureLoss = 0.1, sprayRate = 2, reliefRate = 3;
    /** Bar per second for heat stuck in the loop, per full power of it; and for letting the pressure off in an outage. */
    public double pressureSurge = 8, depressuriseRate = 1;
    /** Time constant of the pressure escaping through a hole, s. */
    public double blowdownTau = 3;
    /** Water one open Relief Valve lets out of the loop, mB/t. */
    public double reliefWater = 10;
    /** Decay heat, share of full power, an outage waits for before opening the vessel. */
    public double outageDecayHeat = 0.03;
    /** Seconds with no fuel moved after which an open core stops waiting for its empty channels. */
    public double outageFillDelay = 60;
    /** Damage per half second inside the vessel at nominal pressure (a player has 20 health). */
    public double pressureDamage = 20;
    /** Damage per half second in a steam plume. */
    public double steamDamage = 5;
    /** Blast radius of a burst vessel: 1 + this x the square root of its channels, at nominal pressure, and its cap. */
    public double burstPerRootChannel = 0.9, burstMax = 8;
    // --- Steam Generators (the clean secondary loop).
    /** Pressurised water one Steam Generator cools, mB/t. */
    public int steamGeneratorRate = 64;
    /** Secondary side pressures, bar: steam tank just full, Relief Valves open and close, and burst; and the burst's radius. */
    public double steamNominal = 60, steamReliefOpen = 70, steamReliefClose = 62, steamBurst = 90, steamBurstRadius = 3;
    /** Steam one Relief Valve lets out of a Steam Generator, mB/t. */
    public int steamReliefFlow = 40;

    // --- Pebble-bed cores (graphite fuel pebbles flowing down columns of channels, cooled by neon or helium).
    /**
     * Heat per channel at 100% power, relative to CNA's rod heat: with neon, and with helium, which carries heat far
     * better and so raises the power limit. Fuel life relative to the pebbles' rated life.
     */
    public double pebbleNeonHeat = 1.25, pebbleHeliumHeat = 2.0, pebbleLife = 1.0;
    /** Gas circulation one channel needs at 100% power, mB/t: the same for both gases, as helium carries more heat per mB. */
    public double pebbleCirculation = 6;
    /** Heat carried by 1 mB of hot neon and of hot helium: one channel at 100% heats {@link #pebbleCirculation} mB/t of it. */
    public double neonHeatPerMb = 6.25, heliumHeatPerMb = 10;
    /** Gas in and out at full power and flow, degrees C (as China's HTR-PM: 250 C in, 750 C out). */
    public double pebbleInlet = 250, pebbleOutlet = 750;
    /** High outlet temperature trip for pebble beds, degrees C. Losing flow sets the power back long before this. */
    public double tripPebbleOutlet = 950;
    /**
     * Fuel pebbles in a pebble-bed core, fresh and at the end of their life. Pebbles of every burnup are mixed in the
     * core as they circulate, so its reactivity stays near the middle: real pebble beds run with little excess.
     */
    public double pebbleLeuKFresh = 1.16, pebbleLeuKEnd = 0.98, pebbleThoriumKFresh = 1.12, pebbleThoriumKEnd = 1.04;
    /** Life of a channel's load of fuel pebbles in ticks at 100% power: LEU 12% (14.4 h) and thorium + U-233 (18 h). */
    public int pebbleLeuLifeTicks = 1_036_800, pebbleThoriumLifeTicks = 1_296_000;
    /**
     * Doppler coefficient of a pebble bed, as a multiple of {@link #dopplerPerHeat}. Each pebble holds thousands of
     * coated particles whose fuel heats in milliseconds, so a pebble bed's temperature feedback is strong.
     */
    public double pebbleDopplerGain = 3;
    /**
     * Heat a pebble-bed channel sheds by itself, share of its rated heat at its rated fuel heat: conduction and radiation
     * through the graphite to the vessel. More than any graphite core, so decay heat never melts the fuel.
     */
    public double pebblePassiveLoss = 0.05;
    /**
     * Fastest power reduction when a pebble bed's gas flow falls, 1/s: the power follows the flow down (a runback), so
     * losing the circulators never needs a trip.
     */
    public double pebbleRunbackRate = 0.25;
    /** Times a pebble passes through its column before it is spent: sets how often the Pebble Outlet takes one out. */
    public double pebblePasses = 10;
    /** Seconds between two pebbles falling into the empty channels of a column as it fills. */
    public double pebbleFillSeconds = 2;

    // --- Molten salt reactor (fuel dissolved in FLiBe salt, pumped round a Core Vessel of Sealed Graphite).
    /** Heat per channel (every 4 Sealed Graphite Blocks) at 100% power, relative to CNA's rod heat: the most of any type. */
    public double msrHeat = 2.5;
    /** Sealed Graphite Blocks that count as one channel, and the fuel salt each block holds in its channels, mB. */
    public int msrGraphitePerChannel = 4, msrSaltPerGraphite = 250;
    /** Fuel salt each loop block holds, mB: High-Temperature Pipe, High-Temperature Pump, Primary Heat Exchanger, other loop parts (ports, plug, sparger, feed). */
    public int msrSaltPerPipe = 100, msrSaltPerPump = 250, msrSaltPerExchanger = 500, msrSaltPerPart = 100;
    /** Fuel salt one Drain Tank holds, mB. The tanks together must hold the whole inventory. */
    public int msrDrainTankCapacity = 8000;
    /** Pump flow one channel needs at 100% power, mB/t: a High-Temperature Pump moves |RPM| / 2 mB/t, as a Create pump does. */
    public double msrCirculation = 2;
    /** Coolant salt one channel heats at 100% power, mB/t, and the heat each mB carries (2 x 37.5 = 2.5 x CNA's 30). */
    public double msrCoolantCirculation = 2, coolantSaltHeatPerMb = 37.5;
    /** Coolant salt coming back to a Primary Heat Exchanger, degrees C: the coldest it can bring the fuel salt to. */
    public double coolantSaltColdTemp = 460;
    /** Salt temperatures at full power and flow, degrees C: core inlet and outlet (as the Molten Salt Breeder Reactor). */
    public double msrInlet = 565, msrOutlet = 700;
    /** Fuel salt freezes here (FLiBe alone at 459 C); the plant fills only above {@code msrFillTemp}. */
    public double msrFreezeTemp = 500, msrFillTemp = 520;
    /** The vessel fails above this temperature, degrees C, and the salt leaks. */
    public double msrVesselLimit = 900;
    /** Trips: core outlet above, core inlet below (a cold slug), degrees C. */
    public double msrTripOutlet = 730, msrTripInlet = 530;
    /** The controller asks for a drain (the Freeze Plug's redstone output) after this long above this temperature. */
    public double msrDrainDemandTemp = 800, msrDrainDemandSeconds = 30;
    /** Graphite temperature follows the salt with this time constant, s. */
    public double msrGraphiteSeconds = 120;
    /** Reactivity per degree C of the mean core salt and of the graphite, in dollars (salt strongly negative, graphite slightly positive). */
    public double msrSaltCoefficient = -0.02, msrGraphiteCoefficient = 0.005;
    /** Delayed neutrons born outside the core at full flow, in dollars: lost while the salt flows, back when it stops. */
    public double msrPrecursorDollars = 0.4;
    /** Xenon worth at full power with the Sparger running, in dollars (without it, {@link #xenonDollars}). */
    public double msrSpargedXenonDollars = 0.3;
    /**
     * Fuel salt: k-infinity of the core at a fissile concentration c (1 = one Uranium-233 Oxide per bucket) is
     * {@code msrKMax * c / (c + msrKHalf)}, less U-238 and fission product absorption per unit per bucket.
     */
    public double msrKMax = 1.467, msrKHalf = 1.0 / 3, msrU235Worth = 0.9, msrU238Absorption = 0.01, msrFissionProductWorth = 0.03;
    /** Neutron leakage of the core: k is multiplied by 1 - this / mean interior side. */
    public double msrLeakage = 0.25;
    /** Fissile units a channel burns per hour at 100% power, and the hours fission products take to be swept or plated out. */
    public double msrBurnPerChannelHour = 0.1, msrFissionProductHours = 8;
    /** Highest fissile concentration a Salt Feed Port tops the salt up to (and the shutdown margin is judged at). */
    public double msrMaxConcentration = 1.3;
    /** Fissile in one enriching capsule, units. */
    public double msrCapsuleFissile = 0.1;
    // Breeding (Thorium becomes Pa-233, which decays into U-233) and the Salt Processing Unit.
    /**
     * Protactinium made per unit of fissile burnt, by a core at least {@code msrBreedingFullSide} inside with no help:
     * a burner. Each block of side short of that loses {@code msrBreedingLeakPerBlock} to leakage. A running Sparger,
     * salt kept clean of fission products, and protactinium kept out of the core each add up to their share, so only a
     * large core with all three makes more than it burns.
     */
    public double msrBreedingRatio = 0.9, msrBreedingLeakPerBlock = 0.06, msrBreedingSparging = 0.05, msrBreedingCleanSalt = 0.06,
            msrBreedingNoProtactinium = 0.06;
    public int msrBreedingFullSide = 7;
    /** Fission products and protactinium per bucket of salt at which the bonus for keeping them out is gone. */
    public double msrFissionProductDirty = 0.7, msrProtactiniumDirty = 1.4;
    /** Half-life of Pa-233, hours (27 days, on the 60 times clock xenon runs on), and what it absorbs, k per unit per bucket. */
    public double msrPaHalfLifeHours = 11, msrPaWorth = 0.01;
    /** Time constant, hours, of one Salt Processing Unit at full speed, taking out fission products and protactinium. */
    public double msrProcessHours = 1;
    /** Pa-233 one Protactinium Decay Tank holds, units. */
    public double msrDecayTankCapacity = 40;
    /** The unit skims off fissile above this many units per bucket: the seed's uranium first, then bred U-233. */
    public double msrBreedTarget = 1.1;
    /** Fissile one unit skims per hour at full speed, units. */
    public double msrSkimPerHour = 5;
    /** Processing Unit at full speed: rpm, fluorine mB per hour, waste mB per unit of fission products, UF6 mB per unit of seed. */
    public double msrProcessorFullRpm = 128, msrProcessorFluorinePerHour = 1000, msrProcessorWastePerUnit = 100, msrProcessorUf6PerUnit = 250;
    public double msrProcessorStress = 8;
    /** Frozen Fuel Salt from a leak: ticks to recover one block, fluorine it takes, waste it leaves, U-233 units it gives back. */
    public int msrSalvageTicks = 200, msrSalvageFluorine = 250, msrSalvageWaste = 250;
    /** Tritium a sparged channel sends to the Off-gas Tank per hour at 100% power, curies; and what a removal unit takes per tick. */
    public double msrTritiumCiPerChannelHour = 50, msrTritiumStripPerTick = 0.05;
    /** Fallout per curie of tritium let out of a broken Off-gas Tank. */
    public double msrTritiumFallout = 0.00001;

    /** Salt moved per tick while filling and draining, mB. */
    public double msrFillRate = 50, msrDrainRate = 100;
    /** Helium to push one bucket of salt up into the loop, mB, and helium each Sparger uses per hour of running. */
    public double msrFillHelium = 25, msrSpargerHeliumPerHour = 1000;
    /** Seconds for the Freeze Plug to melt without its fan, and to freeze again with it. */
    public double msrPlugMeltSeconds = 30, msrPlugFreezeSeconds = 10;
    /**
     * Heat a Salt Heater gives over a blaze burner (heated, superheated), per tick; and the temperature its thermostat
     * holds, degrees C. A heated burner only keeps salt warm, below its freezing point: melting it needs superheated
     * burners. Superheated ones hold it just under the core inlet, so they never fight the Primary Heat Exchanger.
     */
    public double msrHeaterHeat = 40, msrSuperHeaterHeat = 80, msrHeaterMaxTemp = 480, msrSuperHeaterMaxTemp = 560;
    /**
     * Heat capacity, per degree C: 1 mB of salt (full power heats a core's salt through in about 8 s with no flow, as in
     * the Molten Salt Breeder Reactor design), an empty loop block, an empty drain tank, a Sealed Graphite Block.
     */
    public double saltHeatCapacity = 0.09, msrPipeHeatCapacity = 20, msrTankHeatCapacity = 200, msrGraphiteHeatCapacity = 40;
    /** Heat lost at 700 C per tick: by a loop block, and by a drain tank (sized to shed decay heat by itself). */
    public double msrPipeLoss = 2, msrDrainTankLoss = 60;
    /** Heat the vessel loses by itself, share of the rated heat at 700 C. */
    public double msrVesselLoss = 0.01;
    /** Seconds the regulated Primary Heat Exchanger takes to bring the core inlet back to {@link #msrInlet}. */
    public double msrExchangerSeconds = 10;
    /** Fission gas half-life in the Off-gas Tank, s, and fallout per unit of gas let out. */
    public double offGasHalfLife = 600, offGasFallout = 0.0002;

    /** Mean core salt temperature at full power and flow, the reference of the salt and graphite feedback. */
    public double msrReferenceTemp() {
        return (msrInlet + msrOutlet) / 2;
    }

    /** k-infinity of fuel salt with the given fissile concentration, U-238 and fission products, per bucket. */
    public double msrK(double fissile, double u238, double fissionProducts) {
        if (fissile <= 0) return 0;
        return Math.max(0, msrKMax * fissile / (fissile + msrKHalf) - msrU238Absorption * u238 - msrFissionProductWorth * fissionProducts);
    }

    /** High outlet trip for CANDU-style cores: steam quality at the channel exit (any real boiling). */
    public double tripCanduQuality = 0.1;
    /** Heavy water an Electrolysis Cell gets from each mB of water it splits (natural water holds about 1 in 6,400). */
    public double heavyWaterYield = 0.01;
    /** Heat a shut-down graphite core loses by itself, share of a channel's rated heat (at rated fuel heat). */
    public double passiveLoss = 0.01;
    /** Fuel heat, share of the meltdown heat, above which zirconium cladding reacts with steam and makes hydrogen. */
    public double claddingLimit = 0.4;

    // --- Control rods.
    public double graphiteWorth = 0.03;
    public double boronWorth = 0.045;
    /**
     * Soluble boron in a PWR's water, dosed from Boric Acid in a Pressuriser: the dollars one item holds down in a core of
     * 16 channels (less in a bigger one), the most the water carries, and how fast it goes in and out, dollars a second.
     * It is added while the automatic rods hold more than {@code boronHoldHigh} dollars back, and diluted out while
     * they hold less than {@code boronHoldLow}.
     */
    public double boronPerItem = 2, boronMaxDollars = 45, boronRate = 0.03, boronHoldLow = 0.6, boronHoldHigh = 0.9;
    /**
     * Air in a hot pebble bed: its graphite burns while fission and decay heat are above this share of full power. Every
     * {@code graphiteFireTicks} it spreads fallout, and every third time it eats a Graphite Block.
     */
    public boolean graphiteFires = true;
    public double graphiteFireHeat = 0.01;
    public int graphiteFireTicks = 200;
    /** Fully inserted rods needed to cover the hottest-case core; below this the controller refuses to take control. */
    public double minShutdownMargin = 0.01;
    /** Strength of the graphite displacer's positive spike, as a fraction of the rod's worth. */
    public double graphiteTipFraction = 0.025;
    /** Share of the stroke over which the graphite tip adds reactivity. */
    public double graphiteTipLength = 0.2;
    /** Full-stroke times in seconds. */
    public double graphiteStroke = 20, graphiteScramStroke = 15, boronStroke = 10, boronScramStroke = 3;
    /**
     * ORM limit, as an insertion: graphite-tipped rods' inserted worth below what they would hold with every one at
     * this insertion (each tip past its displacer bump, so a SCRAM bites at once) is the limit, below which the ORM warning comes on and the RBMK ORM
     * interlock stops the regulator withdrawing them. A well-run core keeps more than this, since it refuels before its
     * excess falls below {@link #refuelExcessDollars}.
     */
    public double ormMinInsertion = 0.2;
    /**
     * Xenon flux tilt (RBMK only): while xenon is above its steady level at low power, the flux moves to the bottom of
     * the core, where the graphite tips enter, multiplying their positive scram by up to 1 + this.
     */
    public double fluxTiltGain = 3;
    /** Xenon above its steady level, relative to steady 100%, that gives the full tilt. */
    public double fluxTiltXenon = 0.3;

    // --- Regulator.
    /** Time constant of the power regulator, s. */
    public double regulatorTau = 15;
    /** Shortest period the regulator will raise power with, s. */
    public double regulatorMinPeriod = 25;
    /** Fastest power reduction the regulator asks for, 1/s. */
    public double regulatorMaxDownRate = 0.02;
    /** How fast the regulator may change reactivity, in dollars per second. */
    public double regulatorRampDollars = 0.05;

    // --- Xenon. Iodine-135 from fission decays into xenon-135, a strong absorber burnt away by the flux. Real half-lives
    // (6.6 h and 9.2 h) run 60 times faster. Xenon is counted relative to its level at steady 100% power, which the
    // fuel's multiplication factors already include, so a core at steady full power behaves as it did before xenon.
    /** Reactivity of the xenon in a core at steady 100% power, in dollars. 0 turns xenon off. */
    public double xenonDollars = 3.0;
    /** Half-lives of iodine-135 and xenon-135, s. */
    public double iodineHalfLife = 394, xenonHalfLife = 548;
    /**
     * Xenon burnt by the flux at 100% power, relative to its own decay. Sets how high xenon peaks after a trip: 5.5 gives
     * a peak of about 2.4 times the full-power level some 9 minutes after a trip from full power.
     */
    public double xenonBurnRatio = 5.5;
    /** Share of the xenon that comes through iodine; the rest is made directly by fission. */
    public double iodineShare = 0.95;
    /**
     * Excess reactivity, in dollars, the core must still have with the automatic rods fully out, through the coming
     * xenon peak, before an automatic restart. A core that will never have it, even with all its xenon decayed, asks
     * for fresh fuel instead.
     */
    public double restartExcessDollars = 0.5;

    // --- Decay heat: three exponential groups, fractions of full power, time constants in s.
    public double[] decayFractions = {0.02, 0.02, 0.025};
    public double[] decayTaus = {5, 200, 3000};

    // --- Protection system.
    public double tripPower = 1.15;
    /** Trip when the period is shorter than this, s. */
    public double tripPeriod = 10;
    /** Trip when the hottest rod passes this share of the meltdown heat. */
    public double tripFuelTemp = 0.6;
    /** Trip when less than this share of the heat made is carried away, over {@link #coolingWindowTicks}. */
    public double tripCooling = 0.5;
    public int coolingWindowTicks = 40;
    /** Cooling windows in a row that must fail before the trip. */
    public int coolingWindowsToTrip = 2;
    /** Trip when the coolant ports hold less cold coolant, or less room for hot coolant, than this share. */
    public double tripCoolantLevel = 0.25;
    /** Seconds all conditions must stay safe before an automatic restart. */
    public double restartDelay = 30;
    /** Trip when the flow at the ports stays below this share of what the core's thermal power needs for {@link #tripLowFlowSeconds}. */
    public double tripLowFlow = 0.6, tripLowFlowSeconds = 1;
    /** High coolant outlet temperature trip: Magnox gas outlet in degrees C; RBMK steam quality leaving the core. */
    public double tripMagnoxOutlet = 500, tripSteamQuality = 0.5;

    // --- Operator overrides.
    /** Whether Operator Override Panels work at all. */
    public boolean overridesAllowed = true;
    /** Highest target power with the Overpower override on. */
    public double overpowerLimit = 1.5;
    /** Shortest period the regulator raises power with under the Fast start override, s. */
    public double fastStartPeriod = 5;
    /** Seconds above 100% power, weighted by how far above (1 at 150%), an assembly takes before it fails. */
    public double fuelDamageLimit = 1800;

    // --- Steam explosion.
    /** A water-cooled core explodes when power passes this multiple of nominal... */
    public double explosionPower = 10;
    /** ...with more than this many full-power seconds of energy within {@link #explosionWindow} seconds. */
    public double explosionEnergy = 20, explosionWindow = 5;
    /** Whether an explosion breaks blocks, leaves debris blocks, and spreads fallout. */
    public boolean explosionDamage = true, explosionDebris = true, explosionFallout = true;
    /** Blast strength (as a TNT-style radius) per square root of full-power seconds, and its cap. */
    public double blastPerRootEnergy = 1.0, blastMax = 12;
    /** Blocks an explosion removes per tick (see Blast). */
    public int blastBlocksPerTick = 256;
    /** Fuelled channels of the reference core whose full-power seconds measure explosion energy in the world. */
    public int explosionReferenceChannels = 16;
    /** Deepest a containment wall counts, blocks: its rating is each shell block's own, added up to this depth. */
    public int containmentMaxThickness = 8;
    /** Fallout at the centre chunk, mSv/s per square root of full-power seconds, and its cap. */
    public double falloutPerRootEnergy = 0.05, falloutMax = 1.5;
    /** Game days for fallout to halve. */
    public double falloutHalfLifeDays = 5;

    // --- Containment and hydrogen.
    /** Largest interior a containment building may enclose, in blocks. */
    public int containmentMaxVolume = 4096;
    /** Pressure rating per block of shell thickness, in full-power seconds of explosion it holds: concrete, steel, DU. */
    public double ratingConcrete = 15, ratingSteel = 25, ratingDepletedUranium = 40;
    /** Hydrogen made per tick by a water-cooled channel whose fuel is past the cladding limit, in blocks of gas. */
    public double hydrogenPerChannel = 0.02;
    /** Hydrogen share of the interior at which it can ignite. */
    public double hydrogenIgnition = 0.04;
    /** Hydrogen one recombiner removes per tick, in blocks of gas. */
    public double recombinerRate = 0.01;

    // --- Enrichment (Gas Centrifuge columns).
    /** Below this speed a centrifuge separates nothing; at {@link #centrifugeFullRpm} it reaches its full separation factor. */
    public double centrifugeMinRpm = 64, centrifugeFullRpm = 256;
    /** Stage separation factor at full speed. */
    public double centrifugeAlpha = 1.3;
    /** Feed a whole column takes at full speed, mB of UF6 per tick. */
    public double centrifugeFeedRate = 0.5;
    /** Stress per block per RPM. */
    public double centrifugeStress = 8;
    /** No column enriches past this U-235 fraction: the upper limit of low-enriched uranium. */
    public double maxAssay = 0.20;

    // --- Calutron (electromagnetic isotope separation).
    /** Stress per RPM: 2,949,120 SU at 256 RPM, ten of Create's largest boilers. Below 256 RPM it does not run. */
    public double calutronStress = 11_520;
    /** Ticks for one Lithium-7 and for one HEU 33% uranium tetrafluoride. */
    public int calutronLithiumTicks = 2_400, calutronUraniumTicks = 6_000;

    /** Share of full separation a centrifuge reaches at this speed, 0 to 1. */
    public double centrifugeSpeedShare(float rpm) {
        return Math.clamp((Math.abs(rpm) - centrifugeMinRpm) / (centrifugeFullRpm - centrifugeMinRpm), 0, 1);
    }

    public static Params defaults() {
        return new Params();
    }

    /** Infinite multiplication factor of legacy fuel with the given share of its life used. */
    public double legacyK(double burnup) {
        return legacyKFresh - (legacyKFresh - legacyKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of LEU 2% in a graphite-light water core with the given share of its life used. */
    public double leu2K(double burnup) {
        return leu2KFresh - (leu2KFresh - leu2KEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of LEU 4.5% in a PWR core with the given share of its life used. */
    public double leu45K(double burnup) {
        return leu45KFresh - (leu45KFresh - leu45KEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of thorium + U-233 fuel in a graphite-CO2 core with the given share of its life used. */
    public double thoriumK(double burnup) {
        return thoriumKFresh - (thoriumKFresh - thoriumKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of a thorium blanket with the given share of its irradiation done. */
    public double blanketK(double burnup) {
        return blanketKFresh + (blanketKEnd - blanketKFresh) * Math.clamp(burnup, 0, 1);
    }

    /**
     * Rack heat (0 cold, 1 melting) one step of {@code ticks} later.
     *
     * @param hotAssemblies the stored assemblies' decay heat, in freshly discharged assemblies
     */
    /** Infinite multiplication factor of LEU 12% fuel pebbles in a pebble-bed core with the given share of their life used. */
    public double pebbleLeuK(double burnup) {
        return pebbleLeuKFresh - (pebbleLeuKFresh - pebbleLeuKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of thorium + U-233 fuel pebbles in a pebble-bed core with the given share of their life used. */
    public double pebbleThoriumK(double burnup) {
        return pebbleThoriumKFresh - (pebbleThoriumKFresh - pebbleThoriumKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Heat per pebble-bed channel at 100% power, relative to CNA's rod heat, for the gas cooling it. */
    public double pebbleHeat(boolean helium) {
        return helium ? pebbleHeliumHeat : pebbleNeonHeat;
    }

    public double rackHeat(double heat, double hotAssemblies, boolean underWater, int ticks) {
        if (underWater) return heat * Math.exp(-ticks / rackWaterTicks);
        double settles = hotAssemblies * rackAirTicks / rackMeltTicks;
        return settles + (heat - settles) * Math.exp(-ticks / rackAirTicks);
    }

    /** Infinite multiplication factor of a natural uranium CANDU bundle in a heavy-water core. */
    public double canduNaturalK(double burnup) {
        return canduNaturalKFresh - (canduNaturalKFresh - canduNaturalKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Infinite multiplication factor of a thorium + U-233 CANDU bundle in a heavy-water core. */
    public double canduThoriumK(double burnup) {
        return canduThoriumKFresh - (canduThoriumKFresh - canduThoriumKEnd) * Math.clamp(burnup, 0, 1);
    }

    /** Multiplier on a CANDU channel's k for its moderator level, 0 (drained) to 1 (full). */
    public double moderatorFactor(double level) {
        return canduDrainedFactor + (1 - canduDrainedFactor) * Math.clamp(level, 0, 1);
    }

    /** Infinite multiplication factor of natural uranium in a graphite-CO2 core with the given share of its life used. */
    public double naturalK(double burnup) {
        return naturalKFresh - (naturalKFresh - naturalKEnd) * Math.clamp(burnup, 0, 1);
    }

    /**
     * Share of a coolant-cooled rod's heat that full coolant flow carries away each tick, chosen so that a rod making
     * {@code heatPerRodAtFull} per tick settles at {@link #coolantRatedHeat} of {@code meltdownHeat}.
     */
    public double coolantRemovalRate(double heatPerRodAtFull, double meltdownHeat) {
        return heatPerRodAtFull / (coolantRatedHeat * meltdownHeat);
    }

    /** Steady xenon at the given power, relative to its level at 100%. */
    public double xenonEquilibrium(double power) {
        double p = Math.max(0, power);
        return (1 + xenonBurnRatio) * p / (1 + xenonBurnRatio * p);
    }

    public double iodineLambda() {
        return Math.log(2) / iodineHalfLife;
    }

    public double xenonLambda() {
        return Math.log(2) / xenonHalfLife;
    }

    public double worth(RodType type) {
        return type == RodType.GRAPHITE_TIPPED ? graphiteWorth : boronWorth;
    }

    public double stroke(RodType type, boolean scram) {
        if (type == RodType.GRAPHITE_TIPPED) return scram ? graphiteScramStroke : graphiteStroke;
        return scram ? boronScramStroke : boronStroke;
    }

    public double decayFraction() {
        double total = 0;
        for (double f : decayFractions) total += f;
        return total;
    }
}
