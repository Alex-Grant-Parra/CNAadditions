package com.cnaadditions.fuel;

/** Runtime state of one refuelling port, kept on CNA's fuel acceptor block entity by mixin. */
public final class PortState {
    /** Ticks until the next automatic swap is allowed. */
    public int cooldown;
    public int checkIn;
    public boolean powered;
    /** Comparator output. */
    public int signal;
    /** Translation key of what the port last did or is waiting for. */
    public String status = "cnaadditions.port.status.idle";
}
