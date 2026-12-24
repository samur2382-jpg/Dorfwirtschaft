package de.dorfwirtschaft.core;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class DayStats {
    public int day;
    public int residents;
    public int paid;
    public int unpaid;
    public long taxes;
    public Map<String, Long> taxByGroup = new LinkedHashMap<>();
    public long[] distributed = new long[4];
    public Map<String, Long> spending = new LinkedHashMap<>();
    public long tradeVolume;
    public int trades;
    public long averageWealth;
    public long richest;
    public long poorest;
    public int struggling;
    public long treasury;
    public Map<Good, Long> prices = new EnumMap<>(Good.class);
}
