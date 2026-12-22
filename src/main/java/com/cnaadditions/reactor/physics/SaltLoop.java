package com.cnaadditions.reactor.physics;

import java.util.Locale;
import net.minecraft.nbt.CompoundTag;

/**
 * The fuel salt of a molten salt reactor, independent of Minecraft so it can be tested on its own. One {@link #step}
 * is one game tick.
 * <p>
 * The salt is one well-mixed pool, as real fuel salt is: its makeup (U-233, U-235, U-238, thorium, Pa-233 and fission
 * products, in units where one bucket of U-233 fuel salt holds one unit of U-233) is the same wherever it is. Pipes,
 * pumps and tanks only decide where the volume is: in the loop (core and pipes) or in the Drain Tanks.
 * <p>
 * Breeding: neutrons the fuel does not need turn thorium into Pa-233, which decays into U-233. Salt Processing Units
 * clean out fission products, move protactinium into Decay Tanks where it decays out of the neutrons' way, and skim off
 * fissile above the target concentration. U-233 bred in the tanks is held there until the salt needs it.
 * <p>
 * Heat is followed in four places: the salt in the core (its outlet), the rest of the loop (the core inlet, with the
 * pipes' metal), the graphite, and the Drain Tanks. Fission and decay heat go into the salt wherever it is; the pumped
 * flow carries heat from the core to the loop, where the Primary Heat Exchanger takes it out; heaters keep the pipes
 * and tanks hot; everything loses a little heat to the air. Below {@link Params#msrFreezeTemp} the salt is solid and
 * does not flow.
 * <p>
 * Phases: drained (salt in the tanks, Freeze Plug open), filling (helium pressure pushes the salt up into the loop),
 * filled (the plug kept frozen by its fan holds the salt in), draining (the plug has melted and the salt falls back).
 */
public final class SaltLoop {
    public static final double DT = 0.05;
    private static final double TICKS_PER_HOUR = 72_000;
    private static final double AMBIENT = 20;

    public enum Phase {
        DRAINED, FILLING, FILLED, DRAINING;

        public String key() {
            return "cnaadditions.salt_phase." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the plant measured in the world this tick. */
    public static final class Inputs {
        /** Channels the core counts as (every 4 Sealed Graphite Blocks). */
        public int channels;
        /** Salt the core and the rest of the loop hold when full, mB. */
        public double coreVolume, loopVolume;
        /** Loop blocks outside the vessel, Sealed Graphite Blocks, and Drain Tanks. */
        public int loopBlocks, graphiteBlocks, drainTanks;
        /** Heat per tick of the core at 100%. */
        public double ratedHeat;
        /** Fission plus decay heat, and fission alone, share of full power (from the last core step). */
        public double thermalPower, fissionPower;
        /** High-Temperature Pumps' flow, mB/t. */
        public double pumpFlow;
        /** Heat the Primary Heat Exchangers' coolant salt can take this tick; and whether redstone sets them to full cooling. */
        public double exchangerCapacity;
        public boolean exchangerForced;
        /** Heat per tick of the Salt Heaters on the loop and on the Drain Tanks, and the hottest each set can bring them to. */
        public double loopHeat, drainHeat, loopHeaterMax = AMBIENT, drainHeaterMax = AMBIENT;
        /** An Encased Fan is blowing on the Freeze Plug. */
        public boolean fanRunning;
        /** The plant should be filled (target above zero, nothing stopping it). */
        public boolean wantFill;
        /** Helium the Off-gas Tanks hold for pushing the salt up, mB. */
        public double helium;
        /** The core's mean interior side (leakage), and whether a Sparger is sweeping the salt. */
        public double meanSide;
        public boolean sparging;
        /** Salt Processing Units at work, counted by their speed (1 = one at full speed). */
        public double processing;
        /** Pa-233 the Decay Tanks can hold, units. */
        public double paCapacity;
        /** The processing may skim fissile off: the core is not asking for make-up. */
        public boolean skim;
    }

    // State, all saved.
    private Phase phase = Phase.DRAINED;
    /** Salt in the whole plant, and in the loop (the rest is in the Drain Tanks), mB. */
    private double salt, inLoop;
    /** The pool's makeup, in units (see the class comment). */
    private double u233, u235, u238, thorium, fissionProducts;
    /** Pa-233 in the salt and in the Decay Tanks, and U-233 bred in the tanks and not yet needed, units. */
    private double pa, paTank, bred;
    /** Temperatures, degrees C. */
    private double core = AMBIENT, loop = AMBIENT, graphite = AMBIENT, drain = AMBIENT;
    /** Freeze Plug: 0 frozen solid, 1 melted open. */
    private double plug = 1;
    /** Flow through the core as a share of nominal: follows the pumps with their coastdown. */
    private double flow;
    private double overTempTime;
    private boolean drainDemand;
    // Results of the last step, not saved.
    private double exchanged, heliumUsed, ratio;
    /** What processing took out on the last step, units: fission products, the seed's U-235 and bred U-233. */
    private double removedProducts, skimmedSeed, skimmedU233;

    public void step(Inputs in, Params p) {
        exchanged = 0;
        heliumUsed = 0;
        double c = p.saltHeatCapacity;
        double full = in.coreVolume + in.loopVolume;
        double drained = Math.max(0, salt - inLoop);
        double coreSalt = coreSalt(in);
        double loopSalt = Math.max(0, inLoop - coreSalt);
        double cCore = coreSalt * c;
        double cLoop = loopSalt * c + Math.max(1, in.loopBlocks) * p.msrPipeHeatCapacity;
        double cDrain = drained * c + Math.max(1, in.drainTanks) * p.msrTankHeatCapacity;
        double cGraphite = Math.max(1, in.graphiteBlocks) * p.msrGraphiteHeatCapacity;
        double heat = Math.max(0, in.thermalPower) * in.ratedHeat;
        double heatLoop = salt > 0 ? heat * inLoop / salt : 0, heatDrain = salt > 0 ? heat * drained / salt : 0;

        // Flow: the pumps move the salt only while the loop is full and liquid.
        boolean moving = phase == Phase.FILLED && !frozen(p);
        double pumped = moving ? Math.clamp(in.pumpFlow / Math.max(1e-9, in.channels * p.msrCirculation), 0, 2) : 0;
        flow += (pumped - flow) * Math.min(1, DT / p.flowCoastdown);
        if (!moving) flow = Math.min(flow, pumped);
        double carried = moving ? Math.max(flow, 0.02) : 0; // a little natural circulation always
        double rise = p.msrOutlet - p.msrInlet;

        // Heat flows, per tick.
        double toLoop = coreSalt > 0 ? carried * in.ratedHeat * (core - loop) / rise : 0;
        double toGraphite = cGraphite / (p.msrGraphiteSeconds * 20) * ((coreSalt > 0 ? core : loop) - graphite);
        double lossCore = coreSalt > 0 ? p.msrVesselLoss * in.ratedHeat * (core - AMBIENT) / 680 : 0;
        double lossGraphite = coreSalt > 0 ? 0 : p.msrVesselLoss * in.ratedHeat * (graphite - AMBIENT) / 680;
        double lossLoop = Math.max(1, in.loopBlocks) * p.msrPipeLoss * (loop - AMBIENT) / 680;
        double lossDrain = Math.max(1, in.drainTanks) * p.msrDrainTankLoss * (drain - AMBIENT) / 680;
        if (loopSalt > 0 && !frozen(p)) {
            // Flat out, it takes what the temperature difference to the coolant salt allows: 1.5 times full power at
            // the normal inlet temperature, less as the fuel salt cools toward the coolant salt's.
            double wanted = in.exchangerForced ? 1.5 * in.ratedHeat * Math.max(0, loop - p.coolantSaltColdTemp) / (p.msrInlet - p.coolantSaltColdTemp)
                    : Math.max(0, toLoop + (loop - p.msrInlet) * cLoop / (p.msrExchangerSeconds * 20));
            exchanged = Math.clamp(wanted, 0, Math.max(0, in.exchangerCapacity));
        }

        if (coreSalt > 0) {
            core += (heatLoop - toLoop - toGraphite - lossCore) / cCore;
            graphite += (toGraphite) / cGraphite;
        } else {
            // An empty vessel: its graphite is warmed by the heated pipes around it, and cools.
            graphite += (toGraphite - lossGraphite) / cGraphite;
            core = graphite;
        }
        loop += (toLoop + heater(in.loopHeat, in.loopHeaterMax, loop) - exchanged - lossLoop) / cLoop;
        drain += (heatDrain + heater(in.drainHeat, in.drainHeaterMax, drain) - lossDrain) / cDrain;
        core = Math.max(AMBIENT, core);
        loop = Math.max(AMBIENT, loop);
        drain = Math.max(AMBIENT, drain);
        graphite = Math.max(AMBIENT, graphite);

        burn(in, p);
        decay(in, p);
        process(in, p);
        phases(in, p, full);
    }

    /** Salt Heaters' heat at a temperature: full until it nears what their thermostat holds, then none. */
    private static double heater(double heat, double max, double temp) {
        return heat * Math.clamp((max - temp) / 20, 0, 1);
    }

    /** Fission uses up the fissile and makes fission products; sparging and plating take some of them away. */
    private void burn(Inputs in, Params p) {
        ratio = breedingRatio(in, p);
        if (salt <= 0) return;
        double burnt = Math.max(0, in.fissionPower) * in.channels * p.msrBurnPerChannelHour / TICKS_PER_HOUR;
        double w233 = u233, w235 = p.msrU235Worth * u235, total = w233 + w235;
        if (burnt > 0 && total > 0) {
            burnt = Math.min(burnt, total);
            u233 = Math.max(0, u233 - burnt * w233 / total);
            u235 = Math.max(0, u235 - burnt * w235 / total / p.msrU235Worth);
            fissionProducts += burnt;
            // The spare neutrons: thorium becomes protactinium (less of it when the salt is short of thorium).
            double made = Math.min(thorium, burnt * ratio * Math.clamp(thorium / (salt / 1000) / 0.5, 0, 1));
            thorium -= made;
            pa += made;
        }
        fissionProducts *= 1 - 1 / (p.msrFissionProductHours * TICKS_PER_HOUR);
    }

    /**
     * Protactinium made per unit of fissile burnt: the core's size, and how clean the Sparger and the processing keep
     * the salt. See {@link Params#msrBreedingRatio}.
     */
    public double breedingRatio(Inputs in, Params p) {
        double buckets = Math.max(1e-9, salt / 1000);
        double r = p.msrBreedingRatio - p.msrBreedingLeakPerBlock * Math.max(0, p.msrBreedingFullSide - in.meanSide);
        if (in.sparging) r += p.msrBreedingSparging;
        r += p.msrBreedingCleanSalt * Math.clamp(1 - fissionProducts / buckets / p.msrFissionProductDirty, 0, 1);
        r += p.msrBreedingNoProtactinium * Math.clamp(1 - pa / buckets / p.msrProtactiniumDirty, 0, 1);
        return Math.max(0, r);
    }

    /**
     * Pa-233 decays into U-233. In the salt it only does so up to the concentration a Salt Feed Port could reach, so a
     * shut down core never ends up richer than its control rods were judged against; in the Decay Tanks it all does,
     * and the U-233 waits there until the salt falls below the target.
     */
    private void decay(Inputs in, Params p) {
        double share = 1 - Math.exp(-Math.log(2) / (p.msrPaHalfLifeHours * TICKS_PER_HOUR));
        double held = paTank * share;
        paTank -= held;
        bred += held;
        if (in.paCapacity <= 0) {
            // No tanks left: what they held is back in the salt's plumbing.
            pa += paTank;
            paTank = 0;
        } else if (paTank > in.paCapacity) {
            pa += paTank - in.paCapacity;
            paTank = in.paCapacity;
        }
        if (salt <= 0) return;
        double buckets = salt / 1000;
        double fissile = u233 + p.msrU235Worth * u235;
        double decayed = Math.min(pa * share, Math.max(0, p.msrMaxConcentration * buckets - fissile));
        pa -= decayed;
        u233 += decayed;
        double wanted = Math.clamp(p.msrBreedTarget * buckets - (u233 + p.msrU235Worth * u235), 0, bred);
        bred -= wanted;
        u233 += wanted;
    }

    /** What the Salt Processing Units do to the side stream: only while the salt flows round the loop. */
    private void process(Inputs in, Params p) {
        removedProducts = 0;
        skimmedSeed = 0;
        skimmedU233 = 0;
        if (in.processing <= 0 || salt <= 0 || phase != Phase.FILLED || frozen(p)) return;
        double share = Math.min(1, in.processing / (p.msrProcessHours * TICKS_PER_HOUR));
        removedProducts = fissionProducts * share;
        fissionProducts -= removedProducts;
        double moved = Math.min(pa * share, Math.max(0, in.paCapacity - paTank));
        pa -= moved;
        paTank += moved;
        if (!in.skim) return;
        // Skim: bred U-233 the salt has no use for, then fissile above the target, the seed's uranium first.
        double limit = p.msrSkimPerHour * in.processing / TICKS_PER_HOUR;
        double fromBred = Math.min(bred, limit);
        bred -= fromBred;
        skimmedU233 += fromBred;
        limit -= fromBred;
        double excess = u233 + p.msrU235Worth * u235 - p.msrBreedTarget * salt / 1000;
        if (excess <= 0 || limit <= 0) return;
        if (u235 > 1e-9) {
            double seed = Math.min(Math.min(u235, limit), excess / p.msrU235Worth);
            u238 *= 1 - seed / u235;
            u235 -= seed;
            skimmedSeed = seed;
        } else {
            double out = Math.min(Math.min(u233, limit), excess);
            u233 -= out;
            skimmedU233 += out;
        }
    }

    private void phases(Inputs in, Params p, double full) {
        double drained = Math.max(0, salt - inLoop);
        switch (phase) {
            case DRAINED -> {
                plug = 1;
                drainDemand = false;
                if (canFill(in, p, full)) phase = Phase.FILLING;
            }
            case FILLING -> {
                plug = 1;
                if (!in.wantFill || !in.fanRunning || drainDemand) {
                    phase = Phase.DRAINING;
                    return;
                }
                if (inLoop < full - 1e-6) {
                    if (drain < p.msrFreezeTemp) return; // frozen in the tanks: wait for the heaters
                    double moved = Math.min(Math.min(p.msrFillRate, full - inLoop), drained);
                    double gas = moved / 1000 * p.msrFillHelium;
                    if (moved <= 0 || in.helium < gas) return;
                    heliumUsed = gas;
                    move(in, moved);
                } else {
                    // Full: the fan freezes the plug, which then holds the salt up.
                    plug = 0.999;
                    phase = Phase.FILLED;
                }
            }
            case FILLED -> {
                plug = in.fanRunning ? Math.max(0, plug - DT / p.msrPlugFreezeSeconds) : plug + DT / p.msrPlugMeltSeconds;
                overTempTime = core > p.msrDrainDemandTemp ? overTempTime + DT : 0;
                if (overTempTime >= p.msrDrainDemandSeconds) drainDemand = true;
                if (plug >= 1) {
                    plug = 1;
                    phase = Phase.DRAINING;
                }
            }
            case DRAINING -> {
                plug = 1;
                if (frozen(p)) return; // salt frozen in the pipes cannot fall: the heaters must thaw it first
                double moved = Math.min(p.msrDrainRate, inLoop);
                if (moved > 0) {
                    double mixed = coreSalt(in) > 0 ? (core + loop) / 2 : loop;
                    double now = Math.max(0, salt - inLoop);
                    drain = now + moved > 0 ? (drain * now + mixed * moved) / (now + moved) : drain;
                    inLoop -= moved;
                }
                if (inLoop <= 1e-6) {
                    inLoop = 0;
                    phase = Phase.DRAINED;
                    drainDemand = false;
                    overTempTime = 0;
                    flow = 0;
                }
            }
        }
    }

    private boolean canFill(Inputs in, Params p, double full) {
        return in.wantFill && in.fanRunning && full > 0 && salt >= full && drain >= p.msrFillTemp && loop >= p.msrFillTemp
                && graphite >= p.msrFillTemp && in.helium >= p.msrFillRate / 1000 * p.msrFillHelium;
    }

    /** Moves salt from the tanks up into the loop, mixing its heat in. */
    private void move(Inputs in, double moved) {
        double coreBefore = coreSalt(in), loopBefore = Math.max(0, inLoop - coreBefore);
        inLoop += moved;
        double coreAfter = coreSalt(in), loopAfter = Math.max(0, inLoop - coreAfter);
        if (coreAfter > coreBefore) core = (core * coreBefore + drain * (coreAfter - coreBefore)) / coreAfter;
        if (loopAfter > loopBefore) loop = (loop * (loopBefore + 100) + drain * (loopAfter - loopBefore)) / (loopAfter + 100);
    }

    /** Salt in the core now, mB: the loop fills the core in step with its pipes. */
    public double coreSalt(Inputs in) {
        double full = in.coreVolume + in.loopVolume;
        return full <= 0 ? 0 : in.coreVolume * Math.clamp(inLoop / full, 0, 1);
    }

    // ---------------------------------------------------------------- reactivity

    /**
     * Reactivity, beyond the fuel's own, of the salt and graphite temperatures and of the delayed neutron precursors
     * the flow carries out of the core. Zero with the core at its full-power temperatures and no flow.
     */
    public double reactivity(Params p) {
        double ref = p.msrReferenceTemp();
        double rho = p.msrSaltCoefficient * (meanCoreTemp() - ref) + p.msrGraphiteCoefficient * (graphite - ref)
                - p.msrPrecursorDollars * Math.min(1, flow);
        return rho * p.beta;
    }

    /**
     * How fast a running Sparger strips xenon out of the salt, relative to its decay: enough that the xenon at full
     * power is worth only {@link Params#msrSpargedXenonDollars}. Little iodine then has time to become xenon after a
     * trip, so there is no restart pit.
     */
    public static double xenonStripping(Params p) {
        if (p.msrSpargedXenonDollars <= 0 || p.xenonDollars <= 0) return 0;
        double r = 1 + p.xenonBurnRatio;
        return Math.max(0, r * (p.xenonDollars / Math.min(p.msrSpargedXenonDollars, p.xenonDollars) - 1));
    }

    /** Mean salt temperature in the core: between inlet and outlet while it flows. */
    public double meanCoreTemp() {
        return flow > 0.01 ? (core + loop) / 2 : core;
    }

    /** Fissile per bucket of salt: 1 for U-233 fuel salt. U-235 counts at {@link Params#msrU235Worth}. */
    public double concentration(Params p) {
        return salt <= 0 ? 0 : (u233 + p.msrU235Worth * u235) / (salt / 1000);
    }

    /** k-infinity of the salt as it is now. */
    public double kInfinity(Params p) {
        if (salt <= 0) return 0;
        double buckets = salt / 1000;
        return Math.max(0, p.msrK(concentration(p), u238 / buckets, fissionProducts / buckets) - p.msrPaWorth * pa / buckets);
    }

    /** Neutron leakage factor of a core with the given interior size. */
    public static double leakage(double meanSide, Params p) {
        return Math.max(0.5, 1 - p.msrLeakage / Math.max(1, meanSide));
    }

    // ---------------------------------------------------------------- salt in and out

    /** Adds salt of the given makeup, per bucket. It goes to the Drain Tanks, where their heaters melt it in. */
    public void addSalt(double mb, double u233PerBucket, double u235PerBucket, double u238PerBucket, double thoriumPerBucket) {
        double buckets = mb / 1000;
        salt += mb;
        u233 += u233PerBucket * buckets;
        u235 += u235PerBucket * buckets;
        u238 += u238PerBucket * buckets;
        thorium += thoriumPerBucket * buckets;
    }

    /** Melts salt that was cleaned up after a leak back into the Drain Tanks, with everything it held. */
    public void addBack(double mb, double u233Units, double u235Units, double u238Units, double thoriumUnits, double products,
            double protactinium) {
        salt += mb;
        u233 += u233Units;
        u235 += u235Units;
        u238 += u238Units;
        thorium += thoriumUnits;
        fissionProducts += products;
        pa += protactinium;
    }

    /** Adds thorium with no volume to speak of (thorium tetrafluoride). */
    public void addThorium(double units) {
        thorium += units;
    }

    /** Adds fissile with no volume to speak of (an enriching capsule). */
    public void addFissile(double u233Units, double u235Units, double u238Units) {
        u233 += u233Units;
        u235 += u235Units;
        u238 += u238Units;
    }

    /**
     * Salt lost from the loop (a leak): it takes its share of the makeup with it. Returns what was lost, mB. The loop is
     * then empty: whatever the hole did not let out drained back into the tanks through the plug line.
     */
    public double leak(double mb) {
        double lost = Math.clamp(mb, 0, inLoop);
        if (salt > 0 && lost > 0) {
            double keep = 1 - lost / salt;
            u233 *= keep;
            u235 *= keep;
            u238 *= keep;
            thorium *= keep;
            fissionProducts *= keep;
            pa *= keep;
            salt -= lost;
        }
        inLoop = 0;
        phase = Phase.DRAINED;
        plug = 1;
        flow = 0;
        drainDemand = false;
        overTempTime = 0;
        return lost;
    }

    // ---------------------------------------------------------------- results

    public Phase phase() {
        return phase;
    }

    /** True when the core is full of salt and it can flow (the core counts as fuelled). */
    public boolean filled() {
        return phase == Phase.FILLED;
    }

    /** Salt frozen solid in the loop (pipes or core) while it is filled. */
    public boolean frozen(Params p) {
        return inLoop > 0 && (loop < p.msrFreezeTemp || core < p.msrFreezeTemp);
    }

    /** Salt in the tanks is frozen solid. */
    public boolean drainFrozen(Params p) {
        return salt - inLoop > 1 && drain < p.msrFreezeTemp;
    }

    public double salt() {
        return salt;
    }

    public double inLoop() {
        return inLoop;
    }

    /** Core outlet (the salt in the core), core inlet (the rest of the loop), graphite and Drain Tank temperatures, degrees C. */
    public double outletTemp() {
        return core;
    }

    public double inletTemp() {
        return loop;
    }

    public double graphiteTemp() {
        return graphite;
    }

    public double drainTemp() {
        return drain;
    }

    /** Flow through the core as a share of nominal. */
    public double flow() {
        return flow;
    }

    public double plug() {
        return plug;
    }

    /** The salt has stayed too hot: the plant wants its Freeze Plug's fan stopped to drain it. */
    public boolean drainDemand() {
        return drainDemand;
    }

    /** Heat the Primary Heat Exchangers took out on the last step, per tick. */
    public double exchanged() {
        return exchanged;
    }

    /** Helium used to push salt up on the last step, mB. */
    public double heliumUsed() {
        return heliumUsed;
    }

    public double u233() {
        return u233;
    }

    public double u235() {
        return u235;
    }

    public double u238() {
        return u238;
    }

    public double thorium() {
        return thorium;
    }

    public double fissionProducts() {
        return fissionProducts;
    }

    /** Pa-233 in the salt, Pa-233 in the Decay Tanks, and U-233 bred there and waiting, units. */
    public double protactinium() {
        return pa;
    }

    public double tankProtactinium() {
        return paTank;
    }

    public double bredU233() {
        return bred;
    }

    /** Pa-233 made per unit of fissile burnt, on the last step. */
    public double breedingRatio() {
        return ratio;
    }

    /** What processing took out on the last step, units: fission products, the seed's U-235, and bred U-233. */
    public double removedProducts() {
        return removedProducts;
    }

    public double skimmedSeed() {
        return skimmedSeed;
    }

    public double skimmedU233() {
        return skimmedU233;
    }

    /** Sets every temperature (tests, and a plant built hot). */
    public void setTemperatures(double core, double loop, double graphite, double drain) {
        this.core = core;
        this.loop = loop;
        this.graphite = graphite;
        this.drain = drain;
    }

    /** Sets the fission products in the salt and its protactinium (tests). */
    public void setBreeding(double fissionProducts, double protactinium) {
        this.fissionProducts = fissionProducts;
        this.pa = protactinium;
    }

    /** Sets the flow through the core, share of nominal (tests). */
    public void setFlow(double flow) {
        this.flow = flow;
    }

    /** Puts the plant straight into the filled state, at the pumps' flow, with the plug frozen (tests). */
    public void setFilled(Inputs in, Params p) {
        inLoop = Math.min(salt, in.coreVolume + in.loopVolume);
        phase = Phase.FILLED;
        plug = 0;
        flow = Math.clamp(in.pumpFlow / Math.max(1e-9, in.channels * p.msrCirculation), 0, 2);
    }

    // ---------------------------------------------------------------- saving

    public void save(CompoundTag tag) {
        tag.putString("Phase", phase.name());
        tag.putDouble("Salt", salt);
        tag.putDouble("InLoop", inLoop);
        tag.putDouble("U233", u233);
        tag.putDouble("U235", u235);
        tag.putDouble("U238", u238);
        tag.putDouble("Thorium", thorium);
        tag.putDouble("FissionProducts", fissionProducts);
        tag.putDouble("Pa", pa);
        tag.putDouble("PaTank", paTank);
        tag.putDouble("Bred", bred);
        tag.putDouble("Core", core);
        tag.putDouble("Loop", loop);
        tag.putDouble("Graphite", graphite);
        tag.putDouble("Drain", drain);
        tag.putDouble("Plug", plug);
        tag.putDouble("Flow", flow);
        tag.putDouble("OverTemp", overTempTime);
        tag.putBoolean("DrainDemand", drainDemand);
    }

    public void load(CompoundTag tag) {
        try {
            phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.DRAINED;
        }
        salt = tag.getDouble("Salt");
        inLoop = tag.getDouble("InLoop");
        u233 = tag.getDouble("U233");
        u235 = tag.getDouble("U235");
        u238 = tag.getDouble("U238");
        thorium = tag.getDouble("Thorium");
        fissionProducts = tag.getDouble("FissionProducts");
        pa = tag.getDouble("Pa");
        paTank = tag.getDouble("PaTank");
        bred = tag.getDouble("Bred");
        core = tag.contains("Core") ? tag.getDouble("Core") : AMBIENT;
        loop = tag.contains("Loop") ? tag.getDouble("Loop") : AMBIENT;
        graphite = tag.contains("Graphite") ? tag.getDouble("Graphite") : AMBIENT;
        drain = tag.contains("Drain") ? tag.getDouble("Drain") : AMBIENT;
        plug = tag.contains("Plug") ? tag.getDouble("Plug") : 1;
        flow = tag.getDouble("Flow");
        overTempTime = tag.getDouble("OverTemp");
        drainDemand = tag.getBoolean("DrainDemand");
    }
}
