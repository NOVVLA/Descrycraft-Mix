package dev.descrycraft.descrycraft.client;

/** Times are monotonic milliseconds. A second tap cancels the pending single. */
public final class FlightTap {
    public enum Action { NONE, SINGLE, TRIPLE }
    private int count;
    private long start;
    private boolean held;

    public void key(boolean down, long now) {
        if (down && !held && count < 3) {
            if (count == 0 || now - start > 650) {
                start = now;
                count = 0;
            }
            count++;
        }
        held = down;
    }

    public Action poll(long now) {
        if (count == 3) {
            count = 0;
            return Action.TRIPLE;
        }
        if (count == 0 || now - start <= 650) return Action.NONE;
        boolean single = count == 1;
        count = 0;
        return single ? Action.SINGLE : Action.NONE;
    }

    public void cancel() { count = 0; }
}
