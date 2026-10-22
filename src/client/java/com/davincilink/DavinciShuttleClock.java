package com.davincilink;

/** Signed media time anchored to a monotonic clock; independent of client tick scheduling. */
public final class DavinciShuttleClock
{
    private double anchor;
    private double rate;
    private long stamp;

    public DavinciShuttleClock(double tick, long now)
    {
        this.anchor = tick;
        this.stamp = now;
    }

    public double position(long now)
    {
        return this.anchor + Math.max(0L, now - this.stamp) / 1_000_000_000D * 20D * this.rate;
    }

    public double rate()
    {
        return this.rate;
    }

    public void rate(double rate, long now)
    {
        this.anchor = this.position(now);
        this.stamp = now;
        this.rate = rate;
    }

    /** SDL physical J/K/L/Space; key repeats are filtered by the owning overlay. */
    public void press(int key, long now)
    {
        if (key == 14 || key == 44 && this.rate != 0D)
        {
            this.rate(0D, now);
        }
        else if (key == 44)
        {
            this.rate(1D, now);
        }
        else if (key == 13 || key == 15)
        {
            int direction = key == 13 ? -1 : 1;
            double speed = this.rate * direction > 0D ? Math.min(64D, Math.abs(this.rate) * 2D) : 1D;

            this.rate(direction * speed, now);
        }
    }
}
